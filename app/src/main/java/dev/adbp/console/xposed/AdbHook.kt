package dev.adbp.console.xposed

import android.content.Context
import android.database.ContentObserver
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Message
import android.provider.Settings
import android.util.Base64
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicLong

/**
 * 运行在 system_server（LSPosed 作用域：系统框架）。
 *
 * 目标（Android 17 / SDK 37，本机 services.jar 反编译确认）：
 *  - com.android.server.adb.AdbService
 *  - com.android.server.adb.AdbDebuggingManager / AdbDebuggingHandler / AdbKeyStore
 * 只 hook 用到的几个方法，全部 try/catch 包裹，出错只写 LSPosed 日志，不影响系统启动。
 */
class AdbHook : IXposedHookLoadPackage {
    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        // LSPosed 新版本把 system_server 作用域显示为 system；旧版 Xposed API 模块
        // 拿到的 packageName 仍是 android（历史兼容）。两处都接受，非系统框架进程找不到
        // AdbService 时 install 会自己吞掉异常。
        if (lpparam.packageName != "android" && lpparam.packageName != "system") return
        AdbHookEntry.install(lpparam.classLoader)
    }
}

private const val TAG = "AdbLinkHook"
private const val KEY_CONFIG = "adb_link_config"
private const val KEY_CMD = "adb_link_cmd"
private const val KEY_STATE = "adb_link_state"
private const val KEY_RESULT = "adb_link_result"

private const val MSG_ALLOW = 3
private const val MSG_CONFIRM = 5
private const val MSG_PERSIST = 8
private const val MSG_ADBDWIFI_DISABLE = 12
private const val MSG_ADBDWIFI_ENABLE = 11
private const val MSG_PAIRING_CANCEL = 14
private const val MSG_PAIR_PAIRING_CODE = 15
private const val MSG_REQ_UNPAIR = 17
private const val MSG_RESPONSE_PAIRING_RESULT = 20
private const val MSG_RESPONSE_PAIRING_PORT = 21
private const val MSG_WIFI_DEVICE_CONNECTED = 22
private const val MSG_WIFI_DEVICE_DISCONNECTED = 23
private const val MSG_SERVER_CONNECTED = 24
private const val MSG_SERVER_DISCONNECTED = 25
private const val MSG_ADBD_SOCKET_CONNECTED = 26
private const val MSG_ADBD_SOCKET_DISCONNECTED = 27
private const val MSG_START_TLS_SERVICE = 32
private const val MSG_STOP_TLS_SERVICE = 33

private const val AUTOBOOT_GUARD_INTERVAL_MS = 1500L
private const val AUTOBOOT_GUARD_DURATION_MS = 120_000L

private object AdbHookEntry {
    @Volatile private var classLoader: ClassLoader? = null
    @Volatile private var managerClass: Class<*>? = null
    @Volatile private var service: Any? = null
    @Volatile private var manager: Any? = null
    @Volatile private var context: Context? = null
    @Volatile private var bridgeThread: HandlerThread? = null
    @Volatile private var bridgeHandler: Handler? = null
    @Volatile private var observersInstalled = false

    @Volatile private var pairActive = false
    @Volatile private var pairCode = ""
    @Volatile private var pairPort = 0

    private val lastCmdId = AtomicLong(0L)

    private val stateRunnable = Runnable {
        try {
            pushState()
        } catch (t: Throwable) {
            log("pushState failed: $t")
        }
    }

    fun log(msg: String) {
        try {
            XposedBridge.log("[$TAG] $msg")
        } catch (_: Throwable) {
        }
    }

    private data class HookConfig(
        val autoBootDev: Boolean,
        val autoBootUsb: Boolean,
        val autoBootWifi: Boolean,
        val autoTrustWifi: Boolean,
        val trustedFps: Set<String>,
        val mode: String = "wireless",
        val tcpPort: Int = 5555,
    )

    private fun sysProp(key: String, value: String) {
        val spClass = XposedHelpers.findClass("android.os.SystemProperties", classLoader)
        XposedHelpers.callStaticMethod(spClass, "set", key, value)
    }

    /**
     * 判断端口有没有在监听。
     * 不用 /proc/net/tcp：system_server 域在 Android 17 上读不到它（测试中一直返回 false），
     * 改成对 127.0.0.1:port 做一次短超时 TCP 连接，能连上就说明 adbd 在监听。
     */
    private fun isPortListening(port: Int): Boolean {
        if (port !in 1..65535) return false
        return try {
            java.net.Socket().use { socket ->
                socket.connect(java.net.InetSocketAddress("127.0.0.1", port), 450)
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun scheduleTcpCheck(port: Int, delayMs: Long, retry: Boolean) {
        val h = bridgeHandler ?: return
        h.postDelayed({
            try {
                val ctx = context ?: return@postDelayed
                val cfg = readConfig(ctx) ?: return@postDelayed
                if (cfg.mode != "tcp") return@postDelayed
                if (!isPortListening(port)) {
                    if (retry) {
                        log("TCP $port not listening yet, restarting adbd once")
                        try {
                            sysProp("ctl.restart", "adbd")
                        } catch (_: Throwable) {
                        }
                    } else {
                        log("TCP $port still not listening, fallback to wireless debugging")
                        // 兜底：TCP 端口没起来就把设备切回系统无线调试，避免失去远程连接。
                        // 注意 system_server 可能没有写 adb TCP 属性的权限，所以每一步单独 try，
                        // 至少把 adb_wifi_enabled=1 写下去，让系统无线调试能回来。
                        runCatching { sysProp("persist.adb.tls_server.enable", "1") }
                            .onFailure { log("fallback tls prop failed: $it") }
                        runCatching { sysProp("service.adb.tcp.port", "0") }
                            .onFailure { log("fallback service tcp prop failed: $it") }
                        runCatching { sysProp("persist.adb.tcp.port", "") }
                            .onFailure { log("fallback persist tcp prop failed: $it") }
                        runCatching { sysProp("ctl.restart", "adbd") }
                            .onFailure { log("fallback adbd restart failed: $it") }
                        runCatching {
                            Settings.Global.putInt(ctx.contentResolver, "adb_enabled", 1)
                            Settings.Global.putInt(ctx.contentResolver, "adb_wifi_enabled", 1)
                        }.onFailure { log("fallback settings failed: $it") }
                        writeResult(
                            ctx, 0L, false,
                            "兼容 TCP 端口 $port 未监听，已回退到系统无线调试"
                        )
                    }
                }
                scheduleState(150)
            } catch (t: Throwable) {
                log("tcp check failed: $t")
            }
        }, delayMs)
    }

    /** 切换连接模式。TCP 模式会让 adbd 重启一次，当前连接会断开。 */
    private fun switchMode(
        ctx: Context,
        mode: String,
        requestedPort: Int,
        rootApplied: Boolean,
    ): String {
        val cr = ctx.contentResolver
        val conf = readConfig(ctx)
        val port = requestedPort.takeIf { it in 1024..65535 }
            ?: conf?.tcpPort?.takeIf { it in 1024..65535 }
            ?: 5555
        if (rootApplied) {
            // App 的 root shell 已经写好了开关、属性和 adbd 重启；hook 只负责排检查与回写状态。
            // 这里不再重复写 Settings/属性，避免 system_server 因为 SELinux 写属性失败而打断流程。
            return if (mode == "tcp") {
                scheduleState(700)
                scheduleTcpCheck(port, 1800, true)
                scheduleTcpCheck(port, 4500, false)
                "正在切换到兼容 TCP 端口 $port（adbd 重启中）"
            } else {
                scheduleState(1400)
                "正在切回系统无线调试"
            }
        }
        // 兜底路径：命令不是 App 的 root helper 发出来的，尝试在系统服务里自己切（可能被 SELinux 拒绝）。
        Settings.Global.putInt(cr, "adb_enabled", 1)
        if (mode == "tcp") {
            Settings.Global.putInt(cr, "adb_wifi_enabled", 0)
            runCatching { sysProp("persist.adb.tls_server.enable", "0") }
                .onFailure { log("tcp mode tls prop failed: $it") }
            runCatching { sysProp("service.adb.tcp.port", port.toString()) }
                .onFailure { log("tcp mode service prop failed: $it") }
            runCatching { sysProp("persist.adb.tcp.port", port.toString()) }
                .onFailure { log("tcp mode persist prop failed: $it") }
            runCatching { sysProp("ctl.restart", "adbd") }
                .onFailure { log("tcp mode adbd restart failed: $it") }
            scheduleTcpCheck(port, 1800, true)
            scheduleTcpCheck(port, 4500, false)
            scheduleState(300)
            return "正在切换到兼容 TCP 端口 $port（adbd 重启中）"
        } else {
            runCatching { sysProp("service.adb.tcp.port", "0") }
                .onFailure { log("wireless mode service prop failed: $it") }
            runCatching { sysProp("persist.adb.tcp.port", "") }
                .onFailure { log("wireless mode persist prop failed: $it") }
            runCatching { sysProp("persist.adb.tls_server.enable", "1") }
                .onFailure { log("wireless mode tls prop failed: $it") }
            runCatching { sysProp("ctl.restart", "adbd") }
                .onFailure { log("wireless mode adbd restart failed: $it") }
            Settings.Global.putInt(cr, "adb_wifi_enabled", 1)
            scheduleState(1500)
            return "正在切回系统无线调试"
        }
    }

    fun install(cl: ClassLoader) {
        if (classLoader === cl) return
        classLoader = cl
        try {
            val adbService = XposedHelpers.findClass("com.android.server.adb.AdbService", cl)
            val adbManager = XposedHelpers.findClass("com.android.server.adb.AdbDebuggingManager", cl)
            managerClass = adbManager

            XposedHelpers.findAndHookMethod(
                adbService, "systemReady",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            beforeSystemReady(param.thisObject)
                        } catch (t: Throwable) {
                            log("systemReady before failed: $t")
                        }
                    }

                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            onServiceReady(param.thisObject)
                        } catch (t: Throwable) {
                            log("systemReady after failed: $t")
                        }
                    }
                })

            XposedHelpers.findAndHookMethod(
                adbService, "bootCompleted",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val ctx = context
                            if (ctx != null) {
                                // systemReady 已经执行完，这里重新写自启设置才不会被系统覆盖。
                                applyAutoBoot(ctx)
                                startAutoBootGuard()
                            }
                            val cfg = ctx?.let { readConfig(it) }
                            val usbOn = ctx != null && Settings.Global.getInt(
                                ctx.contentResolver, "adb_enabled", 0
                            ) != 0
                            if (cfg?.mode == "tcp" && (cfg.autoBootUsb || usbOn)) {
                                scheduleTcpCheck(cfg.tcpPort, 2500, true)
                                scheduleTcpCheck(cfg.tcpPort, 5500, false)
                            }
                        } catch (t: Throwable) {
                            log("boot autoboot/tcp check failed: $t")
                        }
                        scheduleState(300)
                    }
                })

            XposedHelpers.findAndHookMethod(
                adbService, "setAdbEnabledDoNotCallDirectly",
                Boolean::class.javaPrimitiveType, Byte::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        scheduleState(300)
                    }
                })

            val handlerClass = XposedHelpers.findClass(
                "com.android.server.adb.AdbDebuggingManager\$AdbDebuggingHandler", cl
            )

            XposedHelpers.findAndHookMethod(
                handlerClass, "verifyWifiNetwork",
                String::class.java, String::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            verifyWifiNetworkBefore(param)
                        } catch (t: Throwable) {
                            log("verifyWifiNetwork failed: $t")
                        }
                    }
                })

            XposedHelpers.findAndHookMethod(
                handlerClass, "handleMessage", Message::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            handleMessageBefore(param)
                        } catch (t: Throwable) {
                            log("handleMessage before failed: $t")
                        }
                    }

                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            handleMessageAfter(param)
                        } catch (t: Throwable) {
                            log("handleMessage after failed: $t")
                        }
                    }
                })

            XposedHelpers.findAndHookMethod(
                handlerClass, "updateUIPairCode", String::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val code = param.args.getOrNull(0) as? String
                            if (!code.isNullOrEmpty()) {
                                pairCode = code
                                pairActive = true
                                scheduleState(60)
                            }
                        } catch (t: Throwable) {
                            log("updateUIPairCode failed: $t")
                        }
                    }
                })

            log("hooks installed")
        } catch (t: Throwable) {
            log("install failed: $t")
        }
    }

    private fun readConfig(ctx: Context): HookConfig? {
        return try {
            val raw = Settings.Global.getString(ctx.contentResolver, KEY_CONFIG) ?: return null
            val json = JSONObject(String(Base64.decode(raw, Base64.DEFAULT), StandardCharsets.UTF_8))
            val fps = mutableSetOf<String>()
            val arr = json.optJSONArray("trustedKeys") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val fp = arr.optJSONObject(i)?.optString("fp").orEmpty()
                if (fp.isNotEmpty()) fps += fp.uppercase()
            }
            val legacyAutoBoot = json.optBoolean("autoBoot", false)
            HookConfig(
                autoBootDev = json.optBoolean("autoBootDev", legacyAutoBoot),
                autoBootUsb = json.optBoolean("autoBootUsb", legacyAutoBoot),
                autoBootWifi = json.optBoolean("autoBootWifi", legacyAutoBoot),
                autoTrustWifi = json.optBoolean("autoTrustWifi", false),
                trustedFps = fps,
                mode = if (json.optString("mode") == "tcp") "tcp" else "wireless",
                tcpPort = json.optInt("tcpPort", 5555).takeIf { it in 1024..65535 } ?: 5555,
            )
        } catch (t: Throwable) {
            log("readConfig failed: $t")
            null
        }
    }

    private fun beforeSystemReady(svc: Any) {
        val ctx = XposedHelpers.getObjectField(svc, "mContext") as? Context ?: return
        val cfg = readConfig(ctx) ?: return
        val props: List<Pair<String, String>> = if (cfg.mode == "tcp") {
            listOf(
                "persist.adb.tls_server.enable" to "0",
                "service.adb.tcp.port" to cfg.tcpPort.toString(),
                "persist.adb.tcp.port" to cfg.tcpPort.toString(),
            )
        } else {
            // 无线模式只清掉 TCP 属性；persist.adb.tls_server.enable 交给系统自己维护，
            // 不再无条件写 1（否则「开机自启无线调试」关着也会被强行打开）。
            listOf(
                "service.adb.tcp.port" to "0",
                "persist.adb.tcp.port" to "",
            )
        }
        for ((k, v) in props) {
            runCatching { sysProp(k, v) }.onFailure { log("set prop $k failed: ${it.message}") }
        }
        // 自启设置不能在这里写：AdbService.systemReady() 会按持久属性覆盖
        // ADB_ENABLED / ADB_WIFI_ENABLED。改到 systemReady 之后由 applyAutoBoot 写。
        log("boot mode=${cfg.mode} tcpPort=${cfg.tcpPort} autoDev=${cfg.autoBootDev} autoUsb=${cfg.autoBootUsb} autoWifi=${cfg.autoBootWifi}")
    }

    /**
     * 在 systemReady 之后按配置重新写三项开机自启设置。
     * 此时 AdbSettingsObserver 已经注册，写入会触发 AdbService.setAdbEnabled。
     */
    private fun applyAutoBoot(ctx: Context) {
        val cfg = readConfig(ctx) ?: return
        val cr = ctx.contentResolver
        try {
            // 开关为 false 时也明确写 0，否则系统会按上次持久属性自行恢复，
            // 看起来就像「开机自启」开关关不掉。
            Settings.Global.putInt(
                cr, "development_settings_enabled", if (cfg.autoBootDev) 1 else 0
            )
            if (cfg.mode == "tcp") {
                // TCP 兼容模式必须保持 USB 调试开启（adbd 的启用来源）
                Settings.Global.putInt(cr, "adb_enabled", 1)
                Settings.Global.putInt(cr, "adb_wifi_enabled", 0)
            } else {
                Settings.Global.putInt(cr, "adb_enabled", if (cfg.autoBootUsb) 1 else 0)
                Settings.Global.putInt(cr, "adb_wifi_enabled", if (cfg.autoBootWifi) 1 else 0)
            }
            log(
                "autoboot applied dev=${cfg.autoBootDev} usb=${cfg.autoBootUsb} wifi=${cfg.autoBootWifi} " +
                    "mode=${cfg.mode} nowDev=${settingInt(ctx, "development_settings_enabled")} " +
                    "nowUsb=${settingInt(ctx, "adb_enabled")} nowWifi=${settingInt(ctx, "adb_wifi_enabled")}"
            )
        } catch (t: Throwable) {
            log("autoboot apply failed: $t")
        }
        scheduleState(300)
    }

    private fun isWifiConnected(ctx: Context): Boolean {
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            cm.allNetworks.any { n ->
                cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * 开机后前两分钟内的自启守护。
     *
     * 实测（Android 17）：systemReady、bootCompleted 时写入三项设置后，
     * 系统在开机过程中还会再改回 0（例如无线调试在 Wi-Fi 未连上/网络未信任时
     * 会被 AdbDebuggingManager 写回 0，开发者选项/USB 也会被后续初始化覆盖）。
     * 这里在开机后 120 秒内每 1.5 秒检查一次：配置要求开的项如果被改成 0 就重新写 1，
     * 并记录日志。超过窗口后不再干预，避免用户手动关开关时被顶回来。
     */
    private var autoBootGuardUntil = 0L

    private val autoBootGuard = object : Runnable {
        override fun run() {
            val h = bridgeHandler ?: return
            if (android.os.SystemClock.elapsedRealtime() > autoBootGuardUntil) return
            val ctx = context ?: return
            try {
                enforceAutoBoot(ctx)
            } catch (t: Throwable) {
                log("autoboot guard failed: $t")
            }
            h.postDelayed(this, AUTOBOOT_GUARD_INTERVAL_MS)
        }
    }

    private fun startAutoBootGuard() {
        val h = bridgeHandler ?: return
        autoBootGuardUntil = android.os.SystemClock.elapsedRealtime() + AUTOBOOT_GUARD_DURATION_MS
        h.removeCallbacks(autoBootGuard)
        h.postDelayed(autoBootGuard, AUTOBOOT_GUARD_INTERVAL_MS)
    }

    private fun settingInt(ctx: Context, key: String): Int =
        try {
            Settings.Global.getInt(ctx.contentResolver, key, -1)
        } catch (_: Throwable) {
            -1
        }

    private fun enforceAutoBoot(ctx: Context) {
        val cfg = readConfig(ctx) ?: return
        val cr = ctx.contentResolver

        fun raise(key: String) {
            val cur = settingInt(ctx, key)
            if (cur == 1) return
            try {
                Settings.Global.putInt(cr, key, 1)
                log("autoboot guard: $key $cur -> 1")
            } catch (t: Throwable) {
                log("autoboot guard $key failed: $t")
            }
        }

        if (cfg.mode == "tcp") {
            if (cfg.autoBootDev) raise("development_settings_enabled")
            raise("adb_enabled")
            return
        }
        if (cfg.autoBootDev) raise("development_settings_enabled")
        if (cfg.autoBootUsb) raise("adb_enabled")
        // 无线调试要等 Wi-Fi 连上（且能通过可信网络校验）系统才会接受开启，
        // 未连上时写 1 会被系统立刻改回 0。
        if (cfg.autoBootWifi && isWifiConnected(ctx)) raise("adb_wifi_enabled")
    }

    private fun onServiceReady(svc: Any) {
        service = svc
        try {
            manager = XposedHelpers.getObjectField(svc, "mDebuggingManager")
        } catch (t: Throwable) {
            log("capture manager failed: $t")
        }
        try {
            context = XposedHelpers.getObjectField(svc, "mContext") as? Context
        } catch (t: Throwable) {
            log("capture context failed: $t")
        }
        ensureObservers()
        // systemReady 原方法刚刚把设置按持久属性覆盖过，这里再按自启配置写一次。
        context?.let {
            applyAutoBoot(it)
            startAutoBootGuard()
        }
        scheduleState(80)
    }

    private fun ensureObservers() {
        if (observersInstalled) return
        val ctx = context ?: return
        observersInstalled = true
        val thread = HandlerThread("AdbLinkBridge").also { it.start() }
        bridgeThread = thread
        val handler = Handler(thread.looper)
        bridgeHandler = handler

        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                val key = try {
                    uri?.lastPathSegment
                } catch (_: Throwable) {
                    null
                }
                if (key == KEY_CMD || key == null) {
                    try {
                        handleCommandSetting(ctx)
                    } catch (t: Throwable) {
                        log("handleCommandSetting failed: $t")
                    }
                }
            }
        }
        try {
            ctx.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(KEY_CMD), false, observer
            )
        } catch (t: Throwable) {
            observersInstalled = false
            log("register observer failed: $t")
        }

        // 诊断用：记录三项调试设置每次变化后的值，方便开机后确认是被谁改回去了。
        val settingObserver = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                val key = try {
                    uri?.lastPathSegment
                } catch (_: Throwable) {
                    null
                } ?: return
                try {
                    log("setting observed: $key=${settingInt(ctx, key)}")
                } catch (_: Throwable) {
                }
            }
        }
        for (key in listOf("adb_enabled", "adb_wifi_enabled", "development_settings_enabled")) {
            try {
                ctx.contentResolver.registerContentObserver(
                    Settings.Global.getUriFor(key), false, settingObserver
                )
            } catch (t: Throwable) {
                log("register setting observer failed: $key $t")
            }
        }
    }

    private fun handleCommandSetting(ctx: Context) {
        val raw = Settings.Global.getString(ctx.contentResolver, KEY_CMD) ?: return
        val json = try {
            JSONObject(String(Base64.decode(raw, Base64.DEFAULT), StandardCharsets.UTF_8))
        } catch (t: Throwable) {
            return
        }
        val id = json.optLong("id", 0L)
        if (id == 0L || id == lastCmdId.get()) return
        lastCmdId.set(id)

        val action = json.optString("action")
        var ok = true
        var msg = "完成"
        try {
            when (action) {
                "refresh" -> msg = "已刷新"
                "set_wifi" -> {
                    if (readConfig(ctx)?.mode == "tcp") {
                        throw IllegalStateException("当前是兼容 TCP 模式，先在设置里切回系统无线调试")
                    }
                    val value = json.optBoolean("value", false)
                    Settings.Global.putInt(ctx.contentResolver, "adb_wifi_enabled", if (value) 1 else 0)
                    msg = if (value) "无线调试已请求开启" else "无线调试已关闭"
                }

                "set_usb" -> {
                    val value = json.optBoolean("value", false)
                    if (!value && readConfig(ctx)?.mode == "tcp") {
                        throw IllegalStateException("兼容 TCP 模式需要保持 USB 调试开启以维持 adbd")
                    }
                    Settings.Global.putInt(ctx.contentResolver, "adb_enabled", if (value) 1 else 0)
                    msg = if (value) "USB 调试已请求开启" else "USB 调试已关闭"
                }

                "set_mode" -> {
                    val mode = json.optString("value", "wireless")
                    if (mode != "tcp" && mode != "wireless") {
                        throw IllegalArgumentException("未知连接模式：$mode")
                    }
                    msg = switchMode(
                        ctx, mode, json.optInt("port", 0), json.optBoolean("rootApplied", false)
                    )
                }

                "set_dev" -> {
                    val value = json.optBoolean("value", false)
                    Settings.Global.putInt(
                        ctx.contentResolver, "development_settings_enabled", if (value) 1 else 0
                    )
                    msg = if (value) "开发者选项已打开" else "开发者选项已关闭"
                }

                "add_key" -> {
                    val key = json.optString("key").trim()
                    msg = addKey(ctx, key)
                }

                "remove_key" -> {
                    val fp = json.optString("fp").trim()
                    if (fp.isEmpty()) throw IllegalArgumentException("缺少指纹")
                    val mgr = manager ?: throw IllegalStateException("系统 ADB 管理器尚未就绪")
                    try {
                        mergeAdbKeysFile(mgr)
                    } catch (t: Throwable) {
                        log("merge before remove failed: $t")
                    }
                    XposedHelpers.callMethod(mgr, "unpairDevice", fp)
                    msg = "已删除并断开该设备"
                    scheduleState(350)
                }

                "pair_start" -> {
                    if (Settings.Global.getInt(ctx.contentResolver, "adb_wifi_enabled", 0) == 0) {
                        Settings.Global.putInt(ctx.contentResolver, "adb_wifi_enabled", 1)
                    }
                    val mgr = manager ?: throw IllegalStateException("系统 ADB 管理器尚未就绪")
                    pairCode = ""
                    pairPort = 0
                    pairActive = true
                    XposedHelpers.callMethod(mgr, "enablePairingByPairingCode")
                    msg = "正在生成配对码"
                    scheduleState(150)
                }

                "pair_stop" -> {
                    val mgr = manager ?: throw IllegalStateException("系统 ADB 管理器尚未就绪")
                    XposedHelpers.callMethod(mgr, "disablePairing")
                    pairActive = false
                    pairCode = ""
                    pairPort = 0
                    msg = "已停止配对"
                    scheduleState(100)
                }

                else -> {
                    ok = false
                    msg = "未知命令：$action"
                }
            }
        } catch (t: Throwable) {
            ok = false
            msg = t.message ?: t.javaClass.simpleName
            log("command $action failed: $t")
        }

        writeResult(ctx, id, ok, msg)
        scheduleState(120)
    }

    /**
     * 把 /data/misc/adb/adb_keys 文件里已有、但系统内存密钥库还不认识的公钥合并进去。
     * 这样 add_key/remove_key 触发 persistKeyStore 重写文件时，不会把别处刚写入的密钥冲掉。
     */
    private fun mergeAdbKeysFile(mgr: Any) {
        try {
            val file = java.io.File("/data/misc/adb/adb_keys")
            if (!file.isFile) return
            val handler = XposedHelpers.getObjectField(mgr, "mHandler")
            val keyStore = XposedHelpers.getObjectField(handler, "mAdbKeyStore")
            val ts = file.lastModified().takeIf { it > 0 } ?: System.currentTimeMillis()
            file.forEachLine { raw ->
                val line = raw.trim()
                if (line.isNotEmpty() && !line.startsWith("#")) {
                    try {
                        XposedHelpers.callMethod(keyStore, "setLastConnectionTime", line, ts)
                    } catch (_: Throwable) {
                    }
                }
            }
        } catch (t: Throwable) {
            log("mergeAdbKeysFile failed: $t")
        }
    }

    private fun addKey(ctx: Context, key: String): String {
        if (key.isBlank()) throw IllegalArgumentException("公钥为空")
        val mgr = manager ?: throw IllegalStateException("系统 ADB 管理器尚未就绪")
        val handler = XposedHelpers.getObjectField(mgr, "mHandler")
        mergeAdbKeysFile(mgr)
        val keyStore = XposedHelpers.getObjectField(handler, "mAdbKeyStore")
        XposedHelpers.callMethod(
            keyStore, "setLastConnectionTime", key, System.currentTimeMillis()
        )
        XposedHelpers.callMethod(keyStore, "persistKeyStore")
        log("key added to system keystore")
        return "密钥已写入系统密钥库"
    }

    private fun writeResult(ctx: Context, id: Long, ok: Boolean, msg: String) {
        try {
            val json = JSONObject().put("id", id).put("ok", ok).put("msg", msg)
            val b64 = Base64.encodeToString(
                json.toString().toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP
            )
            Settings.Global.putString(ctx.contentResolver, KEY_RESULT, b64)
        } catch (t: Throwable) {
            log("writeResult failed: $t")
        }
    }

    private fun handleMessageBefore(param: XC_MethodHook.MethodHookParam) {
        val msg = param.args.getOrNull(0) as? Message ?: return
        if (msg.what != MSG_CONFIRM) return
        val key = msg.obj as? String ?: return
        val ctx = context ?: return
        val cfg = readConfig(ctx) ?: return
        if (cfg.trustedFps.isEmpty()) return
        val mgr = manager ?: return
        val cls = managerClass ?: return
        val fp = try {
            XposedHelpers.callStaticMethod(cls, "getFingerprints", key) as? String
        } catch (_: Throwable) {
            null
        } ?: return
        if (fp.isEmpty() || !cfg.trustedFps.contains(fp.uppercase())) return
        try {
            XposedHelpers.setObjectField(mgr, "mFingerprints", fp)
            XposedHelpers.callMethod(mgr, "allowDebugging", true, key)
            param.result = null
            log("auto-approved trusted key $fp")
            scheduleState(120)
        } catch (t: Throwable) {
            log("auto-approve failed: $t")
        }
    }

    private fun handleMessageAfter(param: XC_MethodHook.MethodHookParam) {
        val msg = param.args.getOrNull(0) as? Message ?: return
        when (msg.what) {
            MSG_PAIRING_CANCEL, MSG_RESPONSE_PAIRING_RESULT -> {
                pairActive = false
                pairCode = ""
                pairPort = 0
            }
            MSG_PAIR_PAIRING_CODE -> pairActive = true
            MSG_RESPONSE_PAIRING_PORT -> {
                val obj = msg.obj
                if (obj != null) {
                    try {
                        val p = XposedHelpers.callMethod(obj, "port") as? Int
                        if (p != null && p > 0) pairPort = p
                    } catch (_: Throwable) {
                    }
                }
            }
            MSG_ALLOW, MSG_CONFIRM, MSG_PERSIST, MSG_ADBDWIFI_ENABLE, MSG_ADBDWIFI_DISABLE,
            MSG_REQ_UNPAIR, MSG_WIFI_DEVICE_CONNECTED, MSG_WIFI_DEVICE_DISCONNECTED,
            MSG_SERVER_CONNECTED, MSG_SERVER_DISCONNECTED, MSG_ADBD_SOCKET_CONNECTED,
            MSG_ADBD_SOCKET_DISCONNECTED, MSG_START_TLS_SERVICE, MSG_STOP_TLS_SERVICE -> {
            }
        }
        scheduleState(140)
    }

    private fun verifyWifiNetworkBefore(param: XC_MethodHook.MethodHookParam) {
        val bssid = param.args.getOrNull(0) as? String ?: return
        val ssid = param.args.getOrNull(1) as? String ?: return
        if (bssid.isBlank() || ssid.isBlank()) return
        val ctx = context ?: return
        val cfg = readConfig(ctx) ?: return
        if (!cfg.autoTrustWifi) return
        val handler = param.thisObject
        val keyStore = XposedHelpers.getObjectField(handler, "mAdbKeyStore")
        val trusted = try {
            XposedHelpers.callMethod(keyStore, "isTrustedNetwork", bssid, ssid) as? Boolean
        } catch (_: Throwable) {
            null
        }
        if (trusted == true) return
        try {
            XposedHelpers.callMethod(keyStore, "addTrustedNetwork", bssid, ssid)
            log("auto-trust wifi ssid=$ssid bssid=$bssid")
            param.result = true
        } catch (t: Throwable) {
            log("auto-trust failed: $t")
        }
    }

    private fun scheduleState(delayMs: Long) {
        val h = bridgeHandler ?: return
        h.removeCallbacks(stateRunnable)
        h.postDelayed(stateRunnable, delayMs)
    }

    private fun pushState() {
        val mgr = manager ?: return
        val ctx = context ?: return
        val cr = ctx.contentResolver
        val json = JSONObject()
        json.put("hook", true)
        json.put("ts", System.currentTimeMillis())
        json.put("android", android.os.Build.VERSION.SDK_INT)
        json.put("usbEnabled", Settings.Global.getInt(cr, "adb_enabled", 0) != 0)
        json.put("wifiEnabled", Settings.Global.getInt(cr, "adb_wifi_enabled", 0) != 0)
        json.put("devSettings", Settings.Global.getInt(cr, "development_settings_enabled", 0) != 0)

        val cfg = readConfig(ctx)
        val mode = cfg?.mode ?: "wireless"
        val tcpPort = cfg?.tcpPort?.takeIf { it in 1024..65535 } ?: 5555
        json.put("mode", mode)
        json.put("tcpPort", tcpPort)
        json.put("tcpListening", if (mode == "tcp") isPortListening(tcpPort) else false)

        json.put("wifiActive", try {
            XposedHelpers.callMethod(mgr, "isAdbWifiEnabled") as? Boolean ?: false
        } catch (_: Throwable) {
            false
        })
        json.put("tlsPort", try {
            XposedHelpers.callMethod(mgr, "getAdbWirelessPort") as? Int ?: 0
        } catch (_: Throwable) {
            0
        })
        json.put("hostname", try {
            val opt = XposedHelpers.callMethod(mgr, "getAdbWirelessHostName")
            (opt as? java.util.Optional<*>)?.orElse(null) as? String ?: ""
        } catch (_: Throwable) {
            ""
        })

        var ssid = ""
        var bssid = ""
        // 先直接读系统当前的 Wi-Fi（实时），读不到再退回 ADB 管理器缓存的连接信息。
        try {
            val wm = ctx.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val info = wm?.connectionInfo
            if (info != null) {
                val liveSsid = (info.ssid ?: "").trim('"')
                val liveBssid = info.bssid ?: ""
                if (liveSsid.isNotEmpty() && !liveSsid.contains("unknown", ignoreCase = true)) {
                    ssid = liveSsid
                    if (liveBssid.isNotEmpty() && liveBssid != "02:00:00:00:00:00") {
                        bssid = liveBssid
                    }
                }
            }
        } catch (t: Throwable) {
            log("read current wifi failed: $t")
        }
        if (ssid.isEmpty() || bssid.isEmpty()) {
            try {
                val info = XposedHelpers.getObjectField(mgr, "mAdbConnectionInfo")
                val cachedSsid = (XposedHelpers.callMethod(info, "getSSID") as? String ?: "").trim('"')
                val cachedBssid = XposedHelpers.callMethod(info, "getBSSID") as? String ?: ""
                if (ssid.isEmpty() && cachedSsid.isNotEmpty()) ssid = cachedSsid
                if (bssid.isEmpty() && cachedBssid.isNotEmpty()) bssid = cachedBssid
            } catch (_: Throwable) {
            }
        }
        json.put("wifiSsid", ssid)
        json.put("wifiBssid", bssid)

        var trusted = false
        try {
            val handler = XposedHelpers.getObjectField(mgr, "mHandler")
            val keyStore = XposedHelpers.getObjectField(handler, "mAdbKeyStore")
            if (ssid.isNotEmpty() && bssid.isNotEmpty()) {
                trusted = XposedHelpers.callMethod(
                    keyStore, "isTrustedNetwork", bssid, ssid
                ) as? Boolean ?: false
            }
        } catch (_: Throwable) {
        }
        json.put("trustedWifi", trusted)

        val pairedArr = JSONArray()
        try {
            val cls = managerClass
            val map = XposedHelpers.callMethod(mgr, "getPairedDevices") as? Map<*, *>
            if (map != null) {
                for ((k, v) in map) {
                    val keyLine = k as? String ?: continue
                    if (v == null) continue
                    val fp = try {
                        if (cls == null) null
                        else XposedHelpers.callStaticMethod(cls, "getFingerprints", keyLine) as? String
                    } catch (_: Throwable) {
                        null
                    } ?: continue
                    var name = ""
                    var connected = false
                    try {
                        name = XposedHelpers.getObjectField(v, "name") as? String ?: ""
                        connected = XposedHelpers.getObjectField(v, "connected") as? Boolean ?: false
                    } catch (_: Throwable) {
                    }
                    pairedArr.put(
                        JSONObject()
                            .put("fp", fp)
                            .put("name", name)
                            .put("connected", connected)
                            .put("key", keyLine.trim())
                    )
                }
            }
        } catch (t: Throwable) {
            log("getPairedDevices failed: $t")
        }
        json.put("paired", pairedArr)
        json.put(
            "pairing",
            JSONObject()
                .put("active", pairActive)
                .put("code", pairCode)
                .put("port", pairPort)
        )

        val b64 = Base64.encodeToString(
            json.toString().toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP
        )
        Settings.Global.putString(cr, KEY_STATE, b64)
    }
}

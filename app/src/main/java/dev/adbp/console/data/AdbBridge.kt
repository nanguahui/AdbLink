package dev.adbp.console.data

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.topjohnwu.superuser.Shell
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class PairedKey(
    val fp: String,
    val name: String,
    val connected: Boolean,
    val key: String = "",
)

data class PairingInfo(
    val active: Boolean = false,
    val code: String = "",
    val port: Int = 0,
)

data class BridgeState(
    val hook: Boolean = false,
    val usbEnabled: Boolean = false,
    val wifiEnabled: Boolean = false,
    val wifiActive: Boolean = false,
    val tlsPort: Int = 0,
    val hostname: String = "",
    val wifiSsid: String = "",
    val wifiBssid: String = "",
    val mode: String = "wireless",
    val tcpPort: Int = 0,
    val tcpListening: Boolean = false,
    val paired: List<PairedKey> = emptyList(),
    val pairing: PairingInfo = PairingInfo(),
    val devSettings: Boolean = false,
    val trustedWifi: Boolean = false,
    val ts: Long = 0L,
)

data class CommandResult(
    val id: Long = 0L,
    val ok: Boolean = false,
    val msg: String = "",
)

object BridgeKeys {
    const val CONFIG = "adb_link_config"
    const val CMD = "adb_link_cmd"
    const val STATE = "adb_link_state"
    const val RESULT = "adb_link_result"
}

/**
 * App 与 system_server hook 之间的桥。
 *
 * - 状态与配置走 Settings.Global 的自定义键，值统一 base64(JSON)，避免 shell 引号问题。
 * - App 用 root 执行 `settings put` 写下行命令；hook 用系统 ContentResolver 写状态。
 * - 激活条件 = Root 实测可用 + hook 对 refresh 命令有回执，二者缺一不可。
 */
class AdbBridge(private val context: Context) {
    private val cr = context.contentResolver
    private val executor = Executors.newSingleThreadExecutor()
    private val nextId = AtomicLong(System.currentTimeMillis())
    private val mainHandler = Handler(Looper.getMainLooper())
    private val activationCheckQueued = AtomicBoolean(false)

    @Volatile
    private var rootShell: Shell? = null

    /** 本进程发的第一条命令 id。只有 >= 它的回执才算 hook 活着，避免把上次运行的旧结果当回执。 */
    @Volatile
    private var firstSentId: Long = Long.MAX_VALUE
    private var lastAckId: Long = 0L
    private var pendingAckId: Long = 0L

    private val ackTimeoutRunnable = Runnable {
        val id = pendingAckId
        if (id != 0L) {
            pendingAckId = 0L
            if (lastAckId < id) {
                hookOk = false
            }
        }
    }

    var state by mutableStateOf(BridgeState())
        private set
    var lastResult by mutableStateOf<CommandResult?>(null)
        private set
    var rootOk by mutableStateOf<Boolean?>(null)
        private set
    var hookOk by mutableStateOf<Boolean?>(null)
        private set

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            val name = uri?.lastPathSegment
            if (name == BridgeKeys.STATE || name == null) readState()
            if (name == BridgeKeys.RESULT || name == null) readResult()
        }
    }

    init {
        cr.registerContentObserver(Settings.Global.getUriFor(BridgeKeys.STATE), false, observer)
        cr.registerContentObserver(Settings.Global.getUriFor(BridgeKeys.RESULT), false, observer)
        readState()
        // 只用来记下已经存在的旧 result id，不把它当成本次会话的 hook 回执。
        readResult()
        lastResult = null
    }

    fun close() {
        try {
            cr.unregisterContentObserver(observer)
        } catch (_: Exception) {
        }
        mainHandler.removeCallbacksAndMessages(null)
        try {
            rootShell?.close()
        } catch (_: Throwable) {
        }
        rootShell = null
        executor.shutdownNow()
    }

    /** 首次启动：确认 Root 可用后再把当前配置推给 hook，并要求刷新一次状态。 */
    fun syncAndRefresh() {
        executor.execute {
            val check = execRoot("id -u")
            val isRoot = check.ok && check.out.firstOrNull()?.trim() == "0"
            rootOk = isRoot
            if (!isRoot) return@execute
            writeBootScriptBlocking(AppPrefs.mode, AppPrefs.tcpPort)
            writeConfigBlocking()
            writeCmdBlocking(JSONObject().put("id", nextId.incrementAndGet()).put("action", "refresh"))
        }
    }

    /**
     * 实测激活状态，供前台定时心跳、回到前台、网络变化和手动刷新调用：
     * 1. root shell 执行 `id -u`，输出 0 才算 Root 正常；
     * 2. Root 正常就发一条 refresh 命令，3 秒内没有 id 匹配的回执就判 hook 未工作。
     */
    fun checkActivation() {
        if (!activationCheckQueued.compareAndSet(false, true)) return
        executor.execute {
            try {
                val check = execRoot("id -u")
                val uid = check.out.firstOrNull()?.trim()
                val isRoot = check.ok && uid == "0"
                val wasRoot = rootOk
                rootOk = isRoot
                if (isRoot) {
                    if (wasRoot != true) {
                        // Root 是刚拿到的（比如启动时还没授权），补推一次开机脚本和配置。
                        writeBootScriptBlocking(AppPrefs.mode, AppPrefs.tcpPort)
                        writeConfigBlocking()
                    }
                    writeCmdBlocking(
                        JSONObject()
                            .put("id", nextId.incrementAndGet())
                            .put("action", "refresh")
                    )
                }
            } finally {
                activationCheckQueued.set(false)
            }
        }
    }

    /**
     * 切换传输模式：先由 root 写 adb 属性并重启 adbd，再通知 hook 做状态检查。
     * 放在 root shell 里做是因为 system_server 域通常没有写 service.adb.tcp.port 的 SELinux 权限。
     */
    fun applyMode(mode: String, port: Int) {
        executor.execute {
            val p = port.coerceIn(1024, 65535)
            val script = if (mode == "tcp") {
                "settings put global adb_enabled 1; " +
                    "settings put global adb_wifi_enabled 0; " +
                    "setprop persist.adb.tls_server.enable 0; " +
                    "setprop service.adb.tcp.port $p; " +
                    "setprop persist.adb.tcp.port $p; " +
                    "setprop ctl.restart adbd"
            } else {
                "settings put global adb_enabled 1; " +
                    "setprop service.adb.tcp.port 0; " +
                    "setprop persist.adb.tcp.port ''; " +
                    "setprop persist.adb.tls_server.enable 1; " +
                    "setprop ctl.restart adbd; " +
                    "settings put global adb_wifi_enabled 1"
            }
            // 先把开机脚本和命令写好，再执行会重启 adbd 的 root 脚本：
            // 这样即使重启 adbd 时 shell 会话受影响，hook 也已经收到 set_mode 并会安排端口检查。
            writeBootScriptBlocking(mode, p)
            val obj = JSONObject()
                .put("id", nextId.incrementAndGet())
                .put("action", "set_mode")
                .put("value", mode)
                .put("port", p)
                .put("rootApplied", true)
            writeCmdBlocking(obj)
            runRootScript(script)
        }
    }

    /** 只更新开机脚本（例如在无线模式下改了 TCP 端口，暂时不重启 adbd）。 */
    fun syncBootScript() {
        executor.execute { writeBootScriptBlocking(AppPrefs.mode, AppPrefs.tcpPort) }
    }

    private data class ExecResult(
        val ok: Boolean,
        val out: List<String>,
        val err: List<String>,
    )

    /** 只保留一个真正的 root shell；授权被拒绝或 shell 失效后下次检测会重新请求。 */
    private fun ensureRootShell(): Shell? {
        val current = rootShell
        if (current != null && current.isAlive && current.isRoot) return current
        try {
            current?.close()
        } catch (_: Throwable) {
        }
        rootShell = null
        return try {
            val fresh = Shell.Builder.create().setContext(context).setTimeout(20).build()
            if (fresh.isAlive && fresh.isRoot) {
                rootShell = fresh
                fresh
            } else {
                try {
                    fresh.close()
                } catch (_: Throwable) {
                }
                null
            }
        } catch (t: Throwable) {
            Log.w("AdbBridge", "root shell unavailable", t)
            null
        }
    }

    private fun execRoot(script: String): ExecResult {
        val sh = ensureRootShell()
        if (sh == null) {
            rootOk = false
            return ExecResult(false, emptyList(), listOf("root shell unavailable"))
        }
        return try {
            val out = mutableListOf<String>()
            val err = mutableListOf<String>()
            val result = sh.newJob().add(script).to(out, err).exec()
            ExecResult(result.isSuccess, out, err)
        } catch (t: Throwable) {
            Log.w("AdbBridge", "root exec failed", t)
            try {
                sh.close()
            } catch (_: Throwable) {
            }
            rootShell = null
            rootOk = false
            ExecResult(false, emptyList(), listOf(t.message ?: "root exec failed"))
        }
    }

    private fun runRootScript(script: String) {
        val result = execRoot(script)
        if (!result.ok) {
            Log.w("AdbBridge", "root script failed: ${result.err}")
        }
    }

    /**
     * TCP 兼容模式需要 service.adb.tcp.port 这种非持久属性在开机时重新写入。
     * 写一个 KernelSU / Magisk 通用的 post-fs-data.d 脚本；无线模式时删掉它。
     */
    private fun writeBootScriptBlocking(mode: String, port: Int) {
        try {
            if (mode == "tcp") {
                val p = port.coerceIn(1024, 65535)
                val script = "#!/system/bin/sh\n" +
                    "# generated by AdbLink: TCP compatible mode boot helper\n" +
                    "setprop persist.adb.tls_server.enable 0\n" +
                    "setprop service.adb.tcp.port $p\n" +
                    "setprop persist.adb.tcp.port $p\n"
                val b64 = Base64.encodeToString(
                    script.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP
                )
                val result = execRoot(
                    "mkdir -p /data/adb/post-fs-data.d && " +
                        "echo $b64 | base64 -d > /data/adb/post-fs-data.d/adblink_mode.sh && " +
                        "chmod 755 /data/adb/post-fs-data.d/adblink_mode.sh"
                )
                if (!result.ok) {
                    Log.w("AdbBridge", "write boot script failed: ${result.err}")
                }
            } else {
                execRoot("rm -f /data/adb/post-fs-data.d/adblink_mode.sh")
            }
        } catch (t: Throwable) {
            Log.w("AdbBridge", "write boot script exception", t)
        }
    }

    fun pushConfig() {
        executor.execute { writeConfigBlocking() }
    }

    fun sendCommand(action: String, configure: (JSONObject) -> Unit = {}) {
        executor.execute {
            val obj = JSONObject().put("id", nextId.incrementAndGet()).put("action", action)
            configure(obj)
            writeCmdBlocking(obj)
        }
    }

    private fun writeConfigBlocking() {
        writeSettingBlocking(BridgeKeys.CONFIG, AppPrefs.configBase64())
    }

    private fun writeCmdBlocking(obj: JSONObject): Boolean {
        val id = obj.optLong("id", 0L)
        if (id > 0 && firstSentId == Long.MAX_VALUE) {
            firstSentId = id
        }
        val b64 = Base64.encodeToString(
            obj.toString().toByteArray(StandardCharsets.UTF_8),
            Base64.NO_WRAP
        )
        val ok = writeSettingBlocking(BridgeKeys.CMD, b64)
        if (ok && id > 0) armAckTimeout(id)
        return ok
    }

    private fun writeSettingBlocking(key: String, value: String): Boolean {
        val result = execRoot("settings put global $key $value")
        if (!result.ok) {
            Log.w("AdbBridge", "settings put $key failed: ${result.err}")
        }
        return result.ok
    }

    /** 在发命令的线程上排队到主线程，给这条命令起一个 3 秒的等待回执定时器（只盯最早未确认那条）。 */
    private fun armAckTimeout(id: Long) {
        mainHandler.post {
            if (lastAckId >= id) return@post
            if (pendingAckId != 0L) return@post
            if (hookOk == false) return@post
            pendingAckId = id
            mainHandler.removeCallbacks(ackTimeoutRunnable)
            mainHandler.postDelayed(ackTimeoutRunnable, ACK_TIMEOUT_MS)
        }
    }

    fun readState() {
        val raw = try {
            Settings.Global.getString(cr, BridgeKeys.STATE)
        } catch (_: Exception) {
            null
        } ?: return
        try {
            val json = JSONObject(String(Base64.decode(raw, Base64.DEFAULT), StandardCharsets.UTF_8))
            val paired = mutableListOf<PairedKey>()
            val arr = json.optJSONArray("paired") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                paired += PairedKey(
                    fp = o.optString("fp"),
                    name = o.optString("name"),
                    connected = o.optBoolean("connected", false),
                    key = o.optString("key"),
                )
            }
            val p = json.optJSONObject("pairing")
            state = BridgeState(
                hook = json.optBoolean("hook", false),
                usbEnabled = json.optBoolean("usbEnabled", false),
                wifiEnabled = json.optBoolean("wifiEnabled", false),
                wifiActive = json.optBoolean("wifiActive", false),
                tlsPort = json.optInt("tlsPort", 0),
                hostname = json.optString("hostname"),
                wifiSsid = json.optString("wifiSsid"),
                wifiBssid = json.optString("wifiBssid"),
                mode = json.optString("mode", "wireless").ifEmpty { "wireless" },
                tcpPort = json.optInt("tcpPort", 0),
                tcpListening = json.optBoolean("tcpListening", false),
                paired = paired,
                pairing = PairingInfo(
                    active = p?.optBoolean("active", false) ?: false,
                    code = p?.optString("code").orEmpty(),
                    port = p?.optInt("port", 0) ?: 0,
                ),
                devSettings = json.optBoolean("devSettings", false),
                trustedWifi = json.optBoolean("trustedWifi", false),
                ts = json.optLong("ts", 0L),
            )
        } catch (t: Throwable) {
            Log.w("AdbBridge", "parse state failed", t)
        }
    }

    private fun readResult() {
        val raw = try {
            Settings.Global.getString(cr, BridgeKeys.RESULT)
        } catch (_: Exception) {
            null
        } ?: return
        try {
            val json = JSONObject(String(Base64.decode(raw, Base64.DEFAULT), StandardCharsets.UTF_8))
            val result = CommandResult(
                id = json.optLong("id", 0L),
                ok = json.optBoolean("ok", false),
                msg = json.optString("msg"),
            )
            lastResult = result
            val id = result.id
            if (id > lastAckId) {
                lastAckId = id
                if (firstSentId != Long.MAX_VALUE && id >= firstSentId) {
                    hookOk = true
                }
            }
            if (pendingAckId != 0L && id >= pendingAckId) {
                pendingAckId = 0L
                mainHandler.removeCallbacks(ackTimeoutRunnable)
            }
        } catch (_: Exception) {
        }
    }

    fun clearResult() {
        lastResult = null
    }

    private companion object {
        const val ACK_TIMEOUT_MS = 3000L
    }
}

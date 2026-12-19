package dev.adbp.console

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import dev.adbp.console.data.AdbBridge
import dev.adbp.console.data.AppPrefs
import dev.adbp.console.data.KeyUtil
import dev.adbp.console.data.NetAddress
import dev.adbp.console.data.NetInfo
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

class AdbViewModel(application: Application) : AndroidViewModel(application) {
    val bridge = AdbBridge(application)
    private val cm = application.getSystemService(ConnectivityManager::class.java)

    var addresses by mutableStateOf<List<NetAddress>>(emptyList())
        private set

    /** 界面是否在前台（RESUMED）。自动切换只在 App 前台时生效。 */
    private var foreground = false

    /** Root 和 LSPosed（系统框架 Hook）都正常才算激活，二者缺一不可。 */
    val isActivated: Boolean
        get() = bridge.rootOk == true && bridge.hookOk == true

    /** 还没检测出结果时为 true；界面用「正在检测权限…」而不是直接说未激活。 */
    val isCheckingActivation: Boolean
        get() = bridge.rootOk == null || (bridge.rootOk == true && bridge.hookOk == null)

    val missingPermissions: List<String>
        get() = buildList {
            if (bridge.rootOk == false) add("Root")
            if (bridge.hookOk == false) add("LSPosed")
        }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = onNetworkChanged()
        override fun onLost(network: Network) = onNetworkChanged()
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = onNetworkChanged()
    }

    init {
        AppPrefs.init(application)
        updateAddresses()
        try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, networkCallback, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
        }
        bridge.syncAndRefresh()
    }

    override fun onCleared() {
        try {
            cm.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
        }
        bridge.close()
        super.onCleared()
    }

    private fun onNetworkChanged() {
        updateAddresses()
        if (bridge.rootOk == true) {
            bridge.checkActivation()
        }
        maybeAutoSwitch()
    }

    fun updateAddresses() {
        addresses = NetInfo.addresses(getApplication())
    }

    /**
     * 由 MainActivity 在界面进入/离开前台时调用。
     * 进入前台时立刻按当前网络判断一次要不要自动切换。
     */
    fun setForeground(active: Boolean) {
        foreground = active
        if (active) maybeAutoSwitch()
    }

    private fun hasNetworkTransport(transport: Int): Boolean {
        return try {
            cm.allNetworks.any { n ->
                val caps = cm.getNetworkCapabilities(n) ?: return@any false
                caps.hasTransport(transport)
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * 仅 App 在前台、已激活、且“移动网络自动切换 TCP”开关打开时生效：
     * - 没有 Wi-Fi 且有移动网络 → 自动切到兼容 TCP 端口模式；
     * - 有 Wi-Fi → 自动切回接管系统无线调试。
     * 切模式会重启 adbd，当前 adb 连接会断开。
     */
    fun maybeAutoSwitch() {
        if (!foreground || !AppPrefs.autoSwitchTcp || !isActivated) return
        val hasWifi = hasNetworkTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val hasCellular = hasNetworkTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val target = when {
            hasWifi -> "wireless"
            hasCellular -> "tcp"
            else -> return
        }
        if (AppPrefs.mode != target) {
            setMode(target)
        }
    }

    fun setAutoSwitchTcp(enabled: Boolean) {
        if (!isActivated) return
        AppPrefs.updateAutoSwitchTcp(enabled)
        bridge.pushConfig()
        maybeAutoSwitch()
    }

    /**
     * 界面在前台时由 MainActivity 调用：每 1.5 秒实测一次 Root 并给 hook 发心跳。
     * Root 明确不可用时不再反复请求 su（避免一直弹授权框），
     * 等下次回到前台或手动点刷新再重新检测。
     */
    suspend fun runMonitor() {
        var first = true
        while (currentCoroutineContext().isActive) {
            if (first || bridge.rootOk != false) {
                bridge.checkActivation()
            }
            first = false
            delay(1500)
        }
    }

    fun refresh() {
        updateAddresses()
        bridge.checkActivation()
    }

    fun consumeResult() {
        val r = bridge.lastResult ?: return
        bridge.clearResult()
        // 自动刷新是静默操作，不弹 toast
        if (r.ok && r.msg == "已刷新") return
        val text = r.msg.ifBlank { if (r.ok) "完成" else "失败" }
        Toast.makeText(getApplication(), text, Toast.LENGTH_SHORT).show()
    }

    fun setUsb(enabled: Boolean) {
        if (!isActivated) return
        bridge.sendCommand("set_usb") { it.put("value", enabled) }
    }

    fun setWifi(enabled: Boolean) {
        if (!isActivated) return
        bridge.sendCommand("set_wifi") { it.put("value", enabled) }
    }

    fun setDevOptions(enabled: Boolean) {
        if (!isActivated) return
        bridge.sendCommand("set_dev") { it.put("value", enabled) }
    }

    /** 切换连接模式："wireless" 接管系统无线调试，"tcp" 用 adbd 的明文 TCP 端口。 */
    fun setMode(mode: String) {
        if (!isActivated) return
        AppPrefs.updateMode(mode)
        bridge.pushConfig()
        bridge.applyMode(AppPrefs.mode, AppPrefs.tcpPort)
    }

    /** 修改 TCP 兼容模式端口。只在 TCP 模式下会立即重启 adbd 应用新端口。 */
    fun setTcpPort(port: Int) {
        if (!isActivated) return
        AppPrefs.updateTcpPort(port)
        bridge.pushConfig()
        if (AppPrefs.mode == "tcp") {
            bridge.applyMode("tcp", AppPrefs.tcpPort)
        } else {
            bridge.syncBootScript()
        }
    }

    fun setShowIpv6(show: Boolean) {
        AppPrefs.updateShowIpv6(show)
    }

    fun pairStart() {
        if (!isActivated) return
        bridge.sendCommand("pair_start")
    }

    fun pairStop() {
        if (!isActivated) return
        bridge.sendCommand("pair_stop")
    }

    /** 返回 null 表示成功，否则返回给对话框显示的错误文字。 */
    fun addKey(raw: String): String? {
        if (!isActivated) {
            val missing = missingPermissions.joinToString("、")
            return if (missing.isEmpty()) "正在检测权限…" else "未激活（缺少 $missing 权限）"
        }
        val parsed = KeyUtil.parse(raw).getOrElse { return it.message ?: "公钥格式不对" }
        if (AppPrefs.trustedKeys.any { it.fp == parsed.fp }) return "这把公钥已经在信任名单里了"
        AppPrefs.addTrustedKey(parsed)
        bridge.pushConfig()
        bridge.sendCommand("add_key") { it.put("key", parsed.key) }
        return null
    }

    fun removeKey(fp: String) {
        if (!isActivated) return
        AppPrefs.removeTrustedKey(fp)
        bridge.pushConfig()
        bridge.sendCommand("remove_key") { it.put("fp", fp) }
    }

    fun setAutoBootDev(enabled: Boolean) {
        if (!isActivated) return
        AppPrefs.updateAutoBootDev(enabled)
        bridge.pushConfig()
    }

    fun setAutoBootUsb(enabled: Boolean) {
        if (!isActivated) return
        AppPrefs.updateAutoBootUsb(enabled)
        bridge.pushConfig()
    }

    fun setAutoBootWifi(enabled: Boolean) {
        if (!isActivated) return
        AppPrefs.updateAutoBootWifi(enabled)
        bridge.pushConfig()
    }

    fun setAutoTrustWifi(enabled: Boolean) {
        if (!isActivated) return
        AppPrefs.updateAutoTrustWifi(enabled)
        bridge.pushConfig()
    }
}

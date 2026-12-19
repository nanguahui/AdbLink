package dev.adbp.console.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets

/**
 * 密钥条目。
 *
 * [key] 是写进系统 adb 密钥库的整行公钥（base64 公钥 + 空格 + 注释），
 * [fp] 与 Android 框架 AdbDebuggingManager.getFingerprints() 的 MD5 指纹一致。
 */
data class TrustedKey(
    val fp: String,
    val key: String,
    val name: String,
)

/**
 * App 侧配置，同时作为写进 Settings.Global 的配置源，供 system_server 里的 hook 读取。
 */
object AppPrefs {
    private const val NAME = "adb_link_prefs"
    private lateinit var sp: SharedPreferences

    var uiMode by mutableStateOf("miuix")
        private set
    var themeMode by mutableIntStateOf(0)
        private set
    var keyColor by mutableIntStateOf(0)
        private set
    var colorStyle by mutableStateOf("TonalSpot")
        private set
    var colorSpec by mutableStateOf("SPEC_2025")
        private set
    var miuixMonet by mutableStateOf(false)
        private set

    /** Material 底栏样式："capsule" = 当前胶囊底栏；"liquid" = 液态玻璃底栏。 */
    var bottomBarStyle by mutableStateOf("capsule")
        private set

    /** "wireless" = 接管系统无线调试；"tcp" = 兼容 TCP 端口（adbd 明文监听，不依赖 Wi-Fi）。 */
    var mode by mutableStateOf("wireless")
        private set
    var tcpPort by mutableIntStateOf(5555)
        private set
    var showIpv6 by mutableStateOf(false)
        private set

    var autoBootDev by mutableStateOf(true)
        private set
    var autoBootUsb by mutableStateOf(true)
        private set
    var autoBootWifi by mutableStateOf(true)
        private set
    var autoTrustWifi by mutableStateOf(true)
        private set

    /** App 在前台时，移动网络（无 Wi-Fi）自动切到 TCP 兼容模式，连上 Wi-Fi 自动切回无线调试。 */
    var autoSwitchTcp by mutableStateOf(true)
        private set
    var trustedKeys by mutableStateOf<List<TrustedKey>>(emptyList())
        private set

    fun init(context: Context) {
        if (::sp.isInitialized) return
        sp = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        uiMode = sp.getString("ui_mode", "miuix") ?: "miuix"
        themeMode = sp.getInt("theme_mode", 0)
        keyColor = sp.getInt("key_color", 0)
        colorStyle = sp.getString("color_style", "TonalSpot") ?: "TonalSpot"
        colorSpec = sp.getString("color_spec", "SPEC_2025") ?: "SPEC_2025"
        miuixMonet = sp.getBoolean("miuix_monet", false)
        bottomBarStyle = sp.getString("bottom_bar_style", "capsule") ?: "capsule"
        mode = sp.getString("mode", "wireless") ?: "wireless"
        tcpPort = sp.getInt("tcp_port", 5555).coerceIn(1024, 65535)
        showIpv6 = sp.getBoolean("show_ipv6", false)
        // 旧版本只有一个 auto_boot 总开关，升级后用它作为三个新开关的初始值
        val legacyAutoBoot = sp.getBoolean("auto_boot", true)
        autoBootDev = sp.getBoolean("auto_boot_dev", legacyAutoBoot)
        autoBootUsb = sp.getBoolean("auto_boot_usb", legacyAutoBoot)
        autoBootWifi = sp.getBoolean("auto_boot_wifi", legacyAutoBoot)
        autoTrustWifi = sp.getBoolean("auto_trust_wifi", true)
        autoSwitchTcp = sp.getBoolean("auto_switch_tcp", true)
        trustedKeys = parseKeys(sp.getString("trusted_keys", "[]") ?: "[]")
    }

    private fun parseKeys(raw: String): List<TrustedKey> {
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val key = o.optString("key")
                    if (key.isNotBlank()) {
                        add(
                            TrustedKey(
                                fp = o.optString("fp"),
                                key = key,
                                name = o.optString("name"),
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun keysJson(keys: List<TrustedKey>): String {
        val arr = JSONArray()
        for (k in keys) {
            arr.put(JSONObject().put("fp", k.fp).put("key", k.key).put("name", k.name))
        }
        return arr.toString()
    }

    fun updateUiMode(value: String) {
        uiMode = value
        sp.edit().putString("ui_mode", value).apply()
    }

    fun updateThemeMode(value: Int) {
        themeMode = value
        sp.edit().putInt("theme_mode", value).apply()
    }

    fun updateKeyColor(value: Int) {
        keyColor = value
        sp.edit().putInt("key_color", value).apply()
    }

    fun updateColorStyle(value: String) {
        colorStyle = value
        sp.edit().putString("color_style", value).apply()
    }

    fun updateColorSpec(value: String) {
        colorSpec = value
        sp.edit().putString("color_spec", value).apply()
    }

    fun updateMiuixMonet(value: Boolean) {
        miuixMonet = value
        sp.edit().putBoolean("miuix_monet", value).apply()
    }

    fun updateBottomBarStyle(value: String) {
        bottomBarStyle = if (value == "liquid") "liquid" else "capsule"
        sp.edit().putString("bottom_bar_style", bottomBarStyle).apply()
    }

    fun updateMode(value: String) {
        mode = if (value == "tcp") "tcp" else "wireless"
        sp.edit().putString("mode", mode).apply()
    }

    fun updateTcpPort(value: Int) {
        tcpPort = value.coerceIn(1024, 65535)
        sp.edit().putInt("tcp_port", tcpPort).apply()
    }

    fun updateShowIpv6(value: Boolean) {
        showIpv6 = value
        sp.edit().putBoolean("show_ipv6", value).apply()
    }

    fun updateAutoBootDev(value: Boolean) {
        autoBootDev = value
        sp.edit().putBoolean("auto_boot_dev", value).apply()
    }

    fun updateAutoBootUsb(value: Boolean) {
        autoBootUsb = value
        sp.edit().putBoolean("auto_boot_usb", value).apply()
    }

    fun updateAutoBootWifi(value: Boolean) {
        autoBootWifi = value
        sp.edit().putBoolean("auto_boot_wifi", value).apply()
    }

    fun updateAutoTrustWifi(value: Boolean) {
        autoTrustWifi = value
        sp.edit().putBoolean("auto_trust_wifi", value).apply()
    }

    fun updateAutoSwitchTcp(value: Boolean) {
        autoSwitchTcp = value
        sp.edit().putBoolean("auto_switch_tcp", value).apply()
    }

    fun addTrustedKey(key: TrustedKey): Boolean {
        if (trustedKeys.any { it.fp == key.fp }) return false
        val next = trustedKeys + key
        trustedKeys = next
        sp.edit().putString("trusted_keys", keysJson(next)).apply()
        return true
    }

    fun removeTrustedKey(fp: String) {
        val next = trustedKeys.filterNot { it.fp.equals(fp, ignoreCase = true) }
        trustedKeys = next
        sp.edit().putString("trusted_keys", keysJson(next)).apply()
    }

    /** 写给 hook 的配置 JSON：自动开关 + 允许免弹窗自动授权的公钥指纹名单。 */
    fun configJson(): String {
        val keys = JSONArray()
        for (k in trustedKeys) {
            keys.put(JSONObject().put("fp", k.fp).put("key", k.key).put("name", k.name))
        }
        return JSONObject()
            .put("autoBootDev", autoBootDev)
            .put("autoBootUsb", autoBootUsb)
            .put("autoBootWifi", autoBootWifi)
            .put("autoTrustWifi", autoTrustWifi)
            .put("autoSwitchTcp", autoSwitchTcp)
            .put("mode", mode)
            .put("tcpPort", tcpPort)
            .put("trustedKeys", keys)
            .toString()
    }

    fun configBase64(): String =
        Base64.encodeToString(configJson().toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
}

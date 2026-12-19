package dev.adbp.console.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import dev.adbp.console.AdbViewModel
import dev.adbp.console.data.AppPrefs
import dev.adbp.console.data.BridgeState
import dev.adbp.console.data.NetAddress
import dev.adbp.console.data.NetInfo

data class RuntimeInfo(
    val mode: String,
    val port: Int,
    val running: Boolean,
    val title: String,
    val detail: String,
    val state: BridgeState,
    val addresses: List<NetAddress>,
    val activated: Boolean = true,
    val checking: Boolean = false,
    val missing: List<String> = emptyList(),
)

fun runtimeInfo(vm: AdbViewModel): RuntimeInfo {
    val activated = vm.isActivated
    val checking = vm.isCheckingActivation
    val missing = vm.missingPermissions

    // 未激活时不使用上次 hook 留下的旧状态，避免把过期端口、Wi-Fi 当成实时值显示。
    if (!activated) {
        val title = if (checking) {
            "正在检测权限…"
        } else {
            "未激活（缺少 ${missing.joinToString("、")} 权限）"
        }
        val detail = when {
            checking -> "正在确认 Root 权限和系统框架 Hook…"
            "Root" in missing && "LSPosed" in missing ->
                "请授予 Root 权限，并在 LSPosed 中启用模块、勾选「系统框架」后重启手机"
            "Root" in missing -> "请在 KernelSU / SukiSU 中授予本应用 Root 权限"
            "LSPosed" in missing -> "请在 LSPosed 中启用模块并勾选「系统框架」，然后重启手机"
            else -> "请检查 Root 权限与 LSPosed 系统框架作用域"
        }
        return RuntimeInfo(
            mode = AppPrefs.mode,
            port = 0,
            running = false,
            title = title,
            detail = detail,
            state = BridgeState(),
            addresses = emptyList(),
            activated = false,
            checking = checking,
            missing = missing,
        )
    }

    val state = vm.bridge.state
    val mode = AppPrefs.mode
    val tcpPort = AppPrefs.tcpPort
    val port = if (mode == "tcp") tcpPort else state.tlsPort
    val tcpConfirmed = mode == "tcp" && state.mode == "tcp" && state.tcpPort == tcpPort
    val running = if (mode == "tcp") {
        tcpConfirmed && state.tcpListening
    } else {
        state.wifiActive && state.tlsPort > 0
    }
    val title = when {
        mode == "tcp" -> when {
            running -> "兼容 TCP 模式运行中"
            state.hook -> "正在切换兼容 TCP 模式"
            else -> "兼容 TCP 模式"
        }
        running -> "无线调试运行中"
        state.wifiEnabled -> "正在启动无线调试"
        else -> "无线调试未开启"
    }
    val detail = when {
        mode == "tcp" && running -> "端口 $tcpPort · 不依赖 Wi-Fi"
        mode == "tcp" && state.hook -> "正在等待端口 $tcpPort 监听…"
        mode == "tcp" -> "端口 $tcpPort · Hook 未响应"
        running -> "端口 ${state.tlsPort} · ${state.hostname.ifEmpty { "主机名获取中" }}"
        state.wifiEnabled -> "等待系统分配 TLS 端口"
        else -> "打开无线调试开关即可接管系统无线调试"
    }
    val addresses = NetInfo.visibleAddresses(vm.addresses, AppPrefs.showIpv6)
    return RuntimeInfo(
        mode = mode,
        port = port,
        running = running,
        title = title,
        detail = detail,
        state = state,
        addresses = addresses,
        activated = true,
        checking = false,
        missing = emptyList(),
    )
}

/** 密钥页上的全部密钥：信任名单 + 系统密钥库里的已配对密钥，按指纹去重，返回完整公钥行。 */
fun backupKeyLines(vm: AdbViewModel): List<String> {
    val byFp = LinkedHashMap<String, String>()
    AppPrefs.trustedKeys.forEach { k ->
        if (k.fp.isNotEmpty() && k.key.isNotBlank()) {
            byFp[k.fp.uppercase()] = k.key
        }
    }
    vm.bridge.state.paired.forEach { p ->
        val fp = p.fp.uppercase()
        if (fp.isNotEmpty() && p.key.isNotBlank() && !byFp.containsKey(fp)) {
            byFp[fp] = p.key
        }
    }
    return byFp.values.filter { it.isNotBlank() }.distinct()
}

fun connectCommand(a: NetAddress, port: Int): String = "adb connect ${a.host}:$port"

fun displayConnectCommand(a: NetAddress, port: Int): String {
    val host = if (a.ip.contains(':')) "[${NetInfo.shortIpv6(a.ip)}]" else a.ip
    return "adb connect $host:$port"
}

/** 首页地址列表第二行只显示 IP 和端口，完整命令只在复制时使用。 */
fun displayAddress(a: NetAddress, port: Int): String = "${a.ip}:$port"

fun displayIp(a: NetAddress): String =
    if (a.ip.contains(':')) NetInfo.shortIpv6(a.ip) else a.ip

val uiModeOptions = listOf("miuix" to "Miuix", "material" to "Material 3")

val bottomBarStyleOptions = listOf(
    "capsule" to "胶囊底栏",
    "liquid" to "液态玻璃底栏",
)

val themeModeOptions = listOf(
    0 to "跟随系统",
    1 to "浅色",
    2 to "深色",
    3 to "Monet · 跟随系统",
    4 to "Monet · 浅色",
    5 to "Monet · 深色",
    6 to "深色 AMOLED",
)

val paletteOptions = listOf(
    "TonalSpot" to "色调点 (Tonal Spot)",
    "Neutral" to "中性 (Neutral)",
    "Vibrant" to "鲜艳 (Vibrant)",
    "Expressive" to "表现力 (Expressive)",
    "Content" to "内容 (Content)",
    "Rainbow" to "彩虹 (Rainbow)",
    "FruitSalad" to "水果沙拉 (Fruit Salad)",
    "Monochrome" to "单色 (Monochrome)",
    "Fidelity" to "保真 (Fidelity)",
)

val colorSpecOptions = listOf(
    "SPEC_2025" to "Expressive (2025)",
    "SPEC_2021" to "Material 3 (2021)",
)

val modeOptions = listOf("wireless" to "接管系统无线调试", "tcp" to "兼容 TCP 端口")

/**
 * 打开系统文件选择器挑 adbkey.pub，读到文本后回调。返回一个“去选文件”的函数。
 * MIME 用任意类型：有些文件管理器把 .pub 识别成 application/octet-stream。
 */
@Composable
fun rememberKeyFilePicker(onText: (String?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                if (bytes.size > 65536) error("too large")
                String(bytes, Charsets.UTF_8)
            }
        }.getOrNull()
        onText(text)
    }
    return { launcher.launch(arrayOf("*/*")) }
}

fun toast(context: Context, text: String) {
    android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
}

/** 打开系统保存对话框，把密钥页上的全部公钥导出成 adb_keys 文本文件。 */
@Composable
fun rememberKeyBackupSaver(
    keysProvider: () -> List<String>,
    onSaved: (Boolean) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = keysProvider().joinToString("\n")
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
            } ?: error("no output stream")
        }.isSuccess
        onSaved(ok)
    }
    return { launcher.launch("adb_keys_backup.txt") }
}

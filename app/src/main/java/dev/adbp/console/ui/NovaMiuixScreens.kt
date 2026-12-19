package dev.adbp.console.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sukisu.nova.ui.component.miuix.AppCard
import com.sukisu.nova.ui.component.miuix.AppScaffold
import com.sukisu.nova.ui.component.statustag.StatusTag
import com.sukisu.nova.ui.theme.LocalEnableBlur
import com.sukisu.nova.ui.theme.backgroundAwareCardColors
import com.sukisu.nova.ui.theme.isInDarkTheme
import com.sukisu.nova.ui.theme.keyColorOptions
import com.sukisu.nova.ui.util.BlurredBar
import com.sukisu.nova.ui.util.rememberBlurBackdrop
import androidx.compose.ui.input.nestedscroll.nestedScroll
import dev.adbp.console.AdbViewModel
import dev.adbp.console.BuildConfig
import dev.adbp.console.data.AppPrefs
import dev.adbp.console.data.NetAddress
import dev.adbp.console.data.NetInfo
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.isDynamicColor
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private val MiuixCardShape = RoundedCornerShape(CardDefaults.CornerRadius)

@Composable
private fun pageInsets(): WindowInsets =
    WindowInsets.systemBars.add(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal)

/* ------------------------------------------------------------------ 共用小部件 */

@Composable
private fun NoticeCard(
    text: String,
    error: Boolean = false,
) {
    val bg = if (error) colorScheme.errorContainer else colorScheme.surfaceContainer
    val fg = if (error) colorScheme.onErrorContainer else colorScheme.onSurfaceVariantSummary
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(color = bg),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (error) AppIcons.ErrorOutline else AppIcons.Info,
                contentDescription = null,
                tint = if (error) colorScheme.error else colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(18.dp),
            )
            Text(text = text, fontSize = 14.sp, color = fg)
        }
    }
}

@Composable
private fun MiuixCopyRow(
    copyText: String,
    title: String,
    subtitle: String? = null,
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                    color = colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        IconButton(onClick = {
            clipboard.setText(AnnotatedString(copyText))
            toast(context, "已复制")
        }) {
            Icon(
                imageVector = AppIcons.ContentCopy,
                contentDescription = "复制",
                tint = colorScheme.primary,
            )
        }
    }
}

@Composable
private fun MiuixAddressRow(
    label: String,
    address: String,
    copyText: String,
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copy = {
        clipboard.setText(AnnotatedString(copyText))
        toast(context, "已复制")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { copy() }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
            )
            Text(
                text = address,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                color = colorScheme.onSurfaceVariantSummary,
            )
        }
        IconButton(onClick = copy) {
            Icon(
                imageVector = AppIcons.ContentCopy,
                contentDescription = "复制",
                tint = colorScheme.primary,
            )
        }
    }
}

@Composable
private fun MiuixSpecSheet(rows: List<Pair<String, String>>) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        colors = backgroundAwareCardColors(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            rows.forEachIndexed { index, (label, value) ->
                if (index > 0) {
                    HorizontalDivider()
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = label,
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface,
                    )
                    Text(
                        text = value,
                        modifier = Modifier.weight(1f),
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ 状态页 */

@Composable
private fun MiuixHeroCard(info: RuntimeInfo, onClick: () -> Unit) {
    val isDark = isInDarkTheme()
    val accentColor = if (isDynamicColor) colorScheme.primary else Color(0xFF36D167)
    val tagBackground = when {
        isDynamicColor -> colorScheme.tertiaryContainer
        isDark -> Color(0xFF315D3E)
        else -> Color(0xFFB8E8C5)
    }
    val tagContent = when {
        isDynamicColor -> colorScheme.onTertiaryContainer
        isDark -> Color(0xFFB8E8C5)
        else -> Color(0xFF164A29)
    }
    val containerColor = when {
        !info.running -> colorScheme.surfaceContainer
        isDynamicColor -> colorScheme.secondaryContainer
        isDark -> Color(0xFF1A3825)
        else -> Color(0xFFDFFAE4)
    }
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MiuixCardShape),
        colors = CardDefaults.defaultColors(color = containerColor),
        onClick = onClick,
        showIndication = false,
        pressFeedbackType = PressFeedbackType.Tilt,
    ) {
        BoxWithConstraints {
            Icon(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(27.dp, 31.dp)
                    .size(150.dp),
                imageVector = if (info.running) AppIcons.CheckCircleOutline
                else AppIcons.ErrorOutline,
                tint = if (info.running) accentColor.copy(alpha = if (isDynamicColor) 0.8f else 1f)
                else colorScheme.error.copy(alpha = 0.7f),
                contentDescription = null,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 188.dp)
                    .padding(22.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatusTag(
                        label = when {
                            !info.activated -> "未激活"
                            info.running && info.mode == "tcp" -> "TCP 模式"
                            info.running -> "已接管"
                            info.mode == "tcp" -> "TCP 模式"
                            else -> "未开启"
                        },
                        contentColor = if (isDynamicColor && info.running) colorScheme.onPrimary else Color.White,
                        backgroundColor = if (info.running) accentColor else colorScheme.error,
                    )
                    if (info.activated && info.state.hook) {
                        StatusTag(
                            label = "LSPosed",
                            contentColor = tagContent,
                            backgroundColor = tagBackground,
                        )
                    }
                    if (info.activated && info.mode == "tcp") {
                        StatusTag(
                            label = "免 Wi-Fi",
                            contentColor = tagContent,
                            backgroundColor = tagBackground,
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = info.title,
                        fontSize = when {
                            info.title.length > 16 -> 22.sp
                            info.title.length > 7 -> 30.sp
                            else -> 36.sp
                        },
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = info.detail,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiuixStatsRow(info: RuntimeInfo) {
    val tiles = if (info.activated) {
        listOf(
            info.state.paired.size.toString() to "已配对设备",
            info.addresses.count { it.kind != "loopback" }.toString() to "连接地址",
            (if (info.port > 0) info.port.toString() else "—") to "当前端口",
        )
    } else {
        listOf(
            "—" to "已配对设备",
            "—" to "连接地址",
            "—" to "当前端口",
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        tiles.forEach { (value, label) ->
            AppCard(
                modifier = Modifier.weight(1f),
                colors = backgroundAwareCardColors(),
            ) {
                Column(
                    modifier = Modifier
                        .height(88.dp)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = value,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                    )
                    Text(
                        text = label,
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        color = colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiuixControlsCard(vm: AdbViewModel, info: RuntimeInfo) {
    val tcp = info.mode == "tcp"
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        colors = backgroundAwareCardColors(),
    ) {
        SwitchPreference(
            title = "开发者选项",
            startAction = {
                Icon(
                    AppIcons.DeveloperMode,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp),
                    tint = colorScheme.onBackground,
                )
            },
            checked = info.state.devSettings,
            enabled = info.activated,
            onCheckedChange = vm::setDevOptions,
        )
        SwitchPreference(
            title = "USB 调试",
            startAction = {
                Icon(
                    AppIcons.Usb,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp),
                    tint = colorScheme.onBackground,
                )
            },
            checked = info.state.usbEnabled,
            enabled = !tcp && info.activated,
            onCheckedChange = vm::setUsb,
        )
        SwitchPreference(
            title = "无线调试",
            startAction = {
                Icon(
                    AppIcons.Wifi,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp),
                    tint = colorScheme.onBackground,
                )
            },
            checked = info.state.wifiEnabled,
            enabled = !tcp && info.activated,
            onCheckedChange = vm::setWifi,
        )
    }
}

@Composable
private fun MiuixAddressCard(info: RuntimeInfo) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        colors = backgroundAwareCardColors(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("连接地址", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (info.port > 0) {
                info.addresses.forEach { a ->
                    MiuixAddressRow(
                        label = a.label,
                        address = displayAddress(a, info.port),
                        copyText = connectCommand(a, info.port),
                    )
                }
            }
        }
    }
}

@Composable
private fun MiuixInfoCard(vm: AdbViewModel, info: RuntimeInfo) {
    val state = info.state
    val rows = buildList {
        add("连接模式" to if (info.mode == "tcp") "兼容 TCP 端口" else "接管系统无线调试")
        add("无线端口" to if (state.tlsPort > 0) state.tlsPort.toString() else "未开启")
        add(
            "TCP 端口" to if (info.mode == "tcp") {
                "${info.port} · ${if (state.tcpListening) "监听中" else "未监听"}"
            } else "未使用"
        )
        add("主机名" to state.hostname.ifEmpty { "—" })
        add(
            "当前 Wi-Fi" to when {
                state.wifiSsid.isEmpty() -> "未连接"
                state.trustedWifi -> "${state.wifiSsid} · 可信"
                else -> "${state.wifiSsid} · 未信任"
            }
        )
        add("已配对设备" to state.paired.size.toString())
        add("系统框架 Hook" to if (state.hook) "已连接" else "未收到")
        add(
            "Root 写入" to when (vm.bridge.rootOk) {
                true -> "正常"
                false -> "失败，请检查 KernelSU 授权"
                null -> "尚未使用"
            }
        )
    }
    MiuixSpecSheet(rows)
}

@Composable
internal fun StatusScreenMiuix(vm: AdbViewModel, bottomInnerPadding: Dp) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop(enableBlur = LocalEnableBlur.current)
    val info = runtimeInfo(vm)

    AppScaffold(
        containerColor = colorScheme.surface,
        topBar = {
            BlurredBar(backdrop = backdrop, scrollBehavior = scrollBehavior) {
                TopAppBar(
                    color = Color.Transparent,
                    title = "ADB Link",
                    actions = {
                        IconButton(onClick = vm::refresh) {
                            Icon(
                                imageVector = AppIcons.Refresh,
                                contentDescription = "刷新",
                                tint = colorScheme.onBackground,
                            )
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            }
        },
        contentWindowInsets = pageInsets(),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScrollCompat(scrollBehavior)
                .padding(horizontal = 12.dp),
            contentPadding = innerPadding,
            overscrollEffect = null,
        ) {
            item {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MiuixHeroCard(info, onClick = vm::refresh)
                    if (!info.activated) {
                        NoticeCard(info.detail, error = !info.checking)
                    }
                    MiuixStatsRow(info)
                    MiuixControlsCard(vm, info)
                    if (info.activated) {
                        MiuixAddressCard(info)
                        MiuixInfoCard(vm, info)
                    }
                    Spacer(Modifier.height(bottomInnerPadding + 12.dp))
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ 密钥页 */

private fun keyRows(vm: AdbViewModel): List<KeyRowUi> {
    val trusted = AppPrefs.trustedKeys
    val paired = vm.bridge.state.paired
    val fps = (trusted.map { it.fp } + paired.map { it.fp }).filter { it.isNotEmpty() }.distinct()
    val trustedByFp = trusted.associateBy { it.fp }
    val pairedByFp = paired.associateBy { it.fp }
    return fps.map { fp ->
        val t = trustedByFp[fp]
        val p = pairedByFp[fp]
        KeyRowUi(
            fp = fp,
            name = t?.name?.takeIf { it.isNotBlank() } ?: p?.name.orEmpty(),
            inSystem = p != null,
            inTrusted = t != null,
            connected = p?.connected ?: false,
        )
    }
}

private data class KeyRowUi(
    val fp: String,
    val name: String,
    val inSystem: Boolean,
    val inTrusted: Boolean,
    val connected: Boolean,
)

@Composable
private fun MiuixKeyCard(
    row: KeyRowUi,
    onDelete: () -> Unit,
) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        colors = backgroundAwareCardColors(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Security,
                    contentDescription = null,
                    tint = colorScheme.onSecondaryContainer,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.name.ifEmpty { "未命名设备" },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    text = row.fp,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colorScheme.onSurfaceVariantSummary,
                    maxLines = 2,
                )
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (row.connected) {
                        StatusTag(
                            label = "已连接",
                            backgroundColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary,
                        )
                    }
                    if (row.inSystem) {
                        StatusTag(
                            label = "系统密钥库",
                            backgroundColor = colorScheme.tertiaryContainer,
                            contentColor = colorScheme.onTertiaryContainer,
                        )
                    }
                    if (row.inTrusted) {
                        StatusTag(
                            label = "信任名单",
                            backgroundColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = AppIcons.DeleteOutline,
                    contentDescription = "删除",
                    tint = colorScheme.error,
                )
            }
        }
    }
}

@Composable
internal fun KeysScreenMiuix(vm: AdbViewModel, bottomInnerPadding: Dp) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop(enableBlur = LocalEnableBlur.current)
    val context = LocalContext.current
    var showAdd by remember { mutableStateOf(false) }
    var keyText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<KeyRowUi?>(null) }

    val picker = rememberKeyFilePicker { text ->
        if (text == null) {
            toast(context, "读取文件失败，换一个文件试试")
        } else {
            val err = vm.addKey(text)
            if (err == null) {
                toast(context, "公钥已添加")
                showAdd = false
            } else {
                toast(context, err)
            }
        }
    }
    val backup = rememberKeyBackupSaver(keysProvider = { backupKeyLines(vm) }) { ok ->
        toast(context, if (ok) "公钥已备份" else "备份失败")
    }

    AppScaffold(
        containerColor = colorScheme.surface,
        topBar = {
            BlurredBar(backdrop = backdrop, scrollBehavior = scrollBehavior) {
                TopAppBar(
                    color = Color.Transparent,
                    title = "密钥",
                    actions = {},
                    scrollBehavior = scrollBehavior,
                )
            }
        },
        contentWindowInsets = pageInsets(),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScrollCompat(scrollBehavior)
                .padding(horizontal = 12.dp),
            contentPadding = innerPadding,
            overscrollEffect = null,
        ) {
            item {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        colors = backgroundAwareCardColors(),
                    ) {
                        ArrowPreference(
                            title = "从文件导入公钥",
                            startAction = {
                                Icon(
                                    AppIcons.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = colorScheme.onBackground,
                                )
                            },
                            onClick = { picker() },
                        )
                        ArrowPreference(
                            title = "粘贴公钥",
                            startAction = {
                                Icon(
                                    AppIcons.Add,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = colorScheme.onBackground,
                                )
                            },
                            onClick = { showAdd = true },
                        )
                        ArrowPreference(
                            title = "备份密钥",
                            startAction = {
                                Icon(
                                    AppIcons.Security,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = colorScheme.onBackground,
                                )
                            },
                            onClick = {
                                if (backupKeyLines(vm).isEmpty()) {
                                    toast(context, "没有可备份的密钥")
                                } else {
                                    backup()
                                }
                            },
                        )
                    }
                    val rows = keyRows(vm)
                    rows.forEach { row ->
                        MiuixKeyCard(row = row, onDelete = { pendingDelete = row })
                    }
                    Spacer(Modifier.height(bottomInnerPadding + 12.dp))
                }
            }
        }
    }

    if (showAdd) {
        OverlayDialog(
            show = true,
            title = "添加公钥",
            onDismissRequest = { showAdd = false },
        ) {
            TextField(
                value = keyText,
                onValueChange = {
                    keyText = it
                    error = null
                },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 6,
            )
            if (error != null) {
                Text(
                    text = error!!,
                    color = colorScheme.error,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Row(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    text = "校验并添加",
                    onClick = {
                        val err = vm.addKey(keyText)
                        if (err == null) {
                            keyText = ""
                            showAdd = false
                            toast(context, "公钥已添加")
                        } else {
                            error = err
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }

    pendingDelete?.let { row ->
        OverlayDialog(
            show = true,
            title = "删除密钥",
            onDismissRequest = { pendingDelete = null },
        ) {
            Text(
                "确定删除「${row.name.ifBlank { row.fp }}」吗？",
                fontSize = 15.sp,
            )
            Row(
                modifier = Modifier.padding(top = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    text = "取消",
                    onClick = { pendingDelete = null },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(20.dp))
                TextButton(
                    text = "删除",
                    onClick = {
                        vm.removeKey(row.fp)
                        pendingDelete = null
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ 配对页 */

@Composable
internal fun PairScreenMiuix(vm: AdbViewModel, bottomInnerPadding: Dp) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop(enableBlur = LocalEnableBlur.current)
    val state = vm.bridge.state
    val pairing = state.pairing
    val tcp = AppPrefs.mode == "tcp"
    val pairAddresses = NetInfo.visibleAddresses(vm.addresses, AppPrefs.showIpv6)
        .filter { it.kind != "loopback" }
    var starting by remember { mutableStateOf(false) }
    LaunchedEffect(pairing.active) {
        if (pairing.active) starting = false
    }
    LaunchedEffect(starting) {
        if (starting) {
            delay(4000)
            starting = false
        }
    }

    AppScaffold(
        containerColor = colorScheme.surface,
        topBar = {
            BlurredBar(backdrop = backdrop, scrollBehavior = scrollBehavior) {
                TopAppBar(
                    color = Color.Transparent,
                    title = "配对",
                    scrollBehavior = scrollBehavior,
                )
            }
        },
        contentWindowInsets = pageInsets(),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScrollCompat(scrollBehavior)
                .padding(horizontal = 12.dp),
            contentPadding = innerPadding,
            overscrollEffect = null,
        ) {
            item {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (tcp) {
                        NoticeCard(
                            "当前是兼容 TCP 模式，系统无线调试处于关闭状态。配对码只用于无线调试，先在设置里切回系统无线调试，或直接到密钥页导入公钥。"
                        )
                    } else if (!pairing.active) {
                        AppCard(
                            modifier = Modifier.fillMaxWidth(),
                            colors = backgroundAwareCardColors(),
                        ) {
                            Column(modifier = Modifier.padding(22.dp)) {
                                Text("用配对码连接新电脑", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "1. 点「开始配对」\n2. 电脑执行 adb pair IP:端口\n3. 输入 App 显示的 6 位配对码",
                                    fontSize = 14.sp,
                                    lineHeight = 22.sp,
                                    modifier = Modifier.padding(top = 10.dp),
                                )
                            }
                        }
                        if (starting) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PairingPulse(
                                    color = colorScheme.primary,
                                    size = 22.dp,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "正在启动配对…",
                                    fontSize = 15.sp,
                                    color = colorScheme.primary,
                                )
                            }
                        } else {
                            TextButton(
                                text = "开始配对",
                                onClick = {
                                    starting = true
                                    vm.pairStart()
                                },
                                enabled = state.hook,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                            )
                        }
                    } else {
                        AppCard(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.defaultColors(color = colorScheme.primaryContainer),
                        ) {
                            Column(modifier = Modifier.padding(22.dp)) {
                                StatusTag(
                                    label = "等待配对",
                                    backgroundColor = colorScheme.primary,
                                    contentColor = colorScheme.onPrimary,
                                )
                                AnimatedContent(
                                    targetState = pairing.code,
                                    transitionSpec = {
                                        (fadeIn(tween(300)) + scaleIn(initialScale = 0.92f)) togetherWith
                                            fadeOut(tween(150))
                                    },
                                    label = "pairingCode",
                                ) { code ->
                                    if (code.isEmpty()) {
                                        Row(
                                            modifier = Modifier.padding(top = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        ) {
                                            PairingPulse(
                                                color = colorScheme.onPrimaryContainer,
                                                size = 44.dp,
                                            )
                                            Text(
                                                text = "正在生成配对码…",
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colorScheme.onPrimaryContainer,
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = code,
                                            fontSize = 46.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 6.sp,
                                            color = colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(top = 10.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = if (pairing.port > 0) "配对端口 ${pairing.port}" else "系统正在分配配对端口…",
                                    fontSize = 14.sp,
                                    color = colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                        AppCard(
                            modifier = Modifier.fillMaxWidth(),
                            colors = backgroundAwareCardColors(),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Text("电脑上执行", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                if (pairing.port > 0) {
                                    pairAddresses.forEach { a ->
                                        val host = if (a.ip.contains(':')) "[${NetInfo.shortIpv6(a.ip)}]" else a.ip
                                        val full = if (a.ip.contains(':')) "[${a.ip}]" else a.ip
                                        MiuixCopyRow(
                                            copyText = "adb pair $full:${pairing.port}",
                                            title = "adb pair $host:${pairing.port}",
                                            subtitle = a.label,
                                        )
                                    }
                                } else {
                                    Text(
                                        "等待配对端口…",
                                        fontSize = 14.sp,
                                        color = colorScheme.onSurfaceVariantSummary,
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                }
                                if (pairing.code.isNotEmpty()) {
                                    MiuixCopyRow(
                                        copyText = pairing.code,
                                        title = pairing.code,
                                        subtitle = "6 位配对码",
                                    )
                                }
                            }
                        }
                        TextButton(
                            text = "停止配对",
                            onClick = vm::pairStop,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(bottomInnerPadding + 12.dp))
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ 设置页 */

@Composable
internal fun SettingsScreenMiuix(vm: AdbViewModel, bottomInnerPadding: Dp) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop(enableBlur = LocalEnableBlur.current)
    var showPortDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // 需要 Root + LSPosed 才能生效的设置项只在激活时可操作。
    val activated = vm.isActivated

    AppScaffold(
        containerColor = colorScheme.surface,
        topBar = {
            BlurredBar(backdrop = backdrop, scrollBehavior = scrollBehavior) {
                TopAppBar(
                    color = Color.Transparent,
                    title = "设置",
                    scrollBehavior = scrollBehavior,
                )
            }
        },
        contentWindowInsets = pageInsets(),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScrollCompat(scrollBehavior)
                .padding(horizontal = 12.dp),
            contentPadding = innerPadding,
            overscrollEffect = null,
        ) {
            item {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        colors = backgroundAwareCardColors(),
                    ) {
                        OverlayDropdownPreference(
                            title = "界面组件",
                            items = uiModeOptions.map { it.second },
                            startAction = {
                                Icon(
                                    AppIcons.DisplaySettings,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = colorScheme.onBackground,
                                )
                            },
                            selectedIndex = uiModeOptions.indexOfFirst { it.first == AppPrefs.uiMode }.coerceAtLeast(0),
                            onSelectedIndexChange = { AppPrefs.updateUiMode(uiModeOptions[it].first) },
                        )
                        OverlayDropdownPreference(
                            title = "主题模式",
                            items = themeModeOptions.map { it.second },
                            startAction = {
                                Icon(
                                    AppIcons.Palette,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = colorScheme.onBackground,
                                )
                            },
                            selectedIndex = themeModeOptions.indexOfFirst { it.first == AppPrefs.themeMode }.coerceAtLeast(0),
                            onSelectedIndexChange = { AppPrefs.updateThemeMode(themeModeOptions[it].first) },
                        )
                        OverlayDropdownPreference(
                            title = "调色板样式",
                            items = paletteOptions.map { it.second },
                            startAction = {
                                Icon(
                                    AppIcons.Palette,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = colorScheme.onBackground,
                                )
                            },
                            selectedIndex = paletteOptions.indexOfFirst { it.first == AppPrefs.colorStyle }.coerceAtLeast(0),
                            onSelectedIndexChange = { AppPrefs.updateColorStyle(paletteOptions[it].first) },
                        )
                        OverlayDropdownPreference(
                            title = "颜色规格",
                            items = colorSpecOptions.map { it.second },
                            startAction = {
                                Icon(
                                    AppIcons.Palette,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = colorScheme.onBackground,
                                )
                            },
                            selectedIndex = colorSpecOptions.indexOfFirst { it.first == AppPrefs.colorSpec }.coerceAtLeast(0),
                            onSelectedIndexChange = { AppPrefs.updateColorSpec(colorSpecOptions[it].first) },
                        )
                    }

                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        colors = backgroundAwareCardColors(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text("种子颜色", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Row(
                                modifier = Modifier
                                    .padding(top = 10.dp)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MiuixSeedDot(
                                    color = colorScheme.surfaceContainerHigh,
                                    selected = AppPrefs.keyColor == 0,
                                    label = "自动",
                                    onClick = { AppPrefs.updateKeyColor(0) },
                                )
                                keyColorOptions.forEach { c ->
                                    MiuixSeedDot(
                                        color = Color(c),
                                        selected = AppPrefs.keyColor == c,
                                        label = null,
                                        onClick = { AppPrefs.updateKeyColor(c) },
                                    )
                                }
                            }
                        }
                    }

                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        colors = backgroundAwareCardColors(),
                    ) {
                        OverlayDropdownPreference(
                            title = "连接模式",
                            items = modeOptions.map { it.second },
                            enabled = activated,
                            startAction = {
                                Icon(
                                    AppIcons.Link,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = colorScheme.onBackground,
                                )
                            },
                            selectedIndex = if (AppPrefs.mode == "tcp") 1 else 0,
                            onSelectedIndexChange = { vm.setMode(modeOptions[it].first) },
                        )
                        ArrowPreference(
                            title = "TCP 端口",
                            enabled = activated,
                            startAction = {
                                Icon(
                                    AppIcons.Link,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = colorScheme.onBackground,
                                )
                            },
                            onClick = { showPortDialog = true },
                        )
                        SwitchPreference(
                            title = "移动网络自动切换 TCP",
                            enabled = activated,
                            startAction = {
                                Icon(
                                    AppIcons.Wifi,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = colorScheme.onBackground,
                                )
                            },
                            checked = AppPrefs.autoSwitchTcp,
                            onCheckedChange = vm::setAutoSwitchTcp,
                        )
                        SwitchPreference(
                            title = "显示 IPv6 地址",
                            startAction = {
                                Icon(
                                    AppIcons.Info,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = colorScheme.onBackground,
                                )
                            },
                            checked = AppPrefs.showIpv6,
                            onCheckedChange = vm::setShowIpv6,
                        )
                    }

                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        colors = backgroundAwareCardColors(),
                    ) {
                        SwitchPreference(
                            title = "开机自启开发者模式",
                            startAction = {
                                Icon(
                                    AppIcons.DeveloperMode,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = colorScheme.onBackground,
                                )
                            },
                            checked = AppPrefs.autoBootDev,
                            enabled = activated,
                            onCheckedChange = vm::setAutoBootDev,
                        )
                        SwitchPreference(
                            title = "开机自启 USB 调试",
                            startAction = {
                                Icon(
                                    AppIcons.Usb,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = colorScheme.onBackground,
                                )
                            },
                            checked = AppPrefs.autoBootUsb,
                            enabled = activated,
                            onCheckedChange = vm::setAutoBootUsb,
                        )
                        SwitchPreference(
                            title = "开机自启无线调试",
                            startAction = {
                                Icon(
                                    AppIcons.Wifi,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = colorScheme.onBackground,
                                )
                            },
                            checked = AppPrefs.autoBootWifi,
                            enabled = activated,
                            onCheckedChange = vm::setAutoBootWifi,
                        )
                        SwitchPreference(
                            title = "自动信任当前 Wi-Fi",
                            startAction = {
                                Icon(
                                    AppIcons.Wifi,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = colorScheme.onBackground,
                                )
                            },
                            checked = AppPrefs.autoTrustWifi,
                            enabled = activated,
                            onCheckedChange = vm::setAutoTrustWifi,
                        )
                    }

                    Spacer(Modifier.height(bottomInnerPadding + 12.dp))
                }
            }
        }
    }

    if (showPortDialog) {
        var text by remember { mutableStateOf(AppPrefs.tcpPort.toString()) }
        var portError by remember { mutableStateOf<String?>(null) }
        OverlayDialog(
            show = true,
            title = "TCP 端口",
            onDismissRequest = { showPortDialog = false },
        ) {
            TextField(
                value = text,
                onValueChange = { value ->
                    if (value.length <= 5 && value.all { it.isDigit() }) {
                        text = value
                        portError = null
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 1,
            )
            if (portError != null) {
                Text(
                    portError!!,
                    color = colorScheme.error,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Row(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    text = "取消",
                    onClick = { showPortDialog = false },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(20.dp))
                TextButton(
                    text = "应用",
                    onClick = {
                        val p = text.toIntOrNull()
                        if (p == null || p !in 1024..65535) {
                            portError = "端口需要在 1024–65535 之间"
                        } else {
                            vm.setTcpPort(p)
                            showPortDialog = false
                            toast(context, if (AppPrefs.mode == "tcp") "正在重启 adbd 应用新端口" else "端口已保存")
                        }
                    },
                    enabled = vm.isActivated,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}

@Composable
private fun MiuixSeedDot(
    color: Color,
    selected: Boolean,
    label: String?,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (selected) colorScheme.primary else color),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    AppIcons.CheckCircleOutline,
                    contentDescription = "当前颜色",
                    tint = colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (label != null) {
            Text(
                label,
                fontSize = MiuixTheme.textStyles.body2.fontSize,
                color = colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

private fun Modifier.nestedScrollCompat(scrollBehavior: ScrollBehavior): Modifier =
    this.then(Modifier.nestedScroll(scrollBehavior.nestedScrollConnection))


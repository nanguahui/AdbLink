package dev.adbp.console.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sukisu.nova.ui.component.material.ExpressiveScaffold
import com.sukisu.nova.ui.component.material.IconTile
import com.sukisu.nova.ui.component.material.SegmentedColumn
import com.sukisu.nova.ui.component.material.SegmentedDropdownItem
import com.sukisu.nova.ui.component.material.SegmentedListItem
import com.sukisu.nova.ui.component.material.SegmentedSwitchItem
import com.sukisu.nova.ui.component.material.expressiveTopAppBarColors
import com.sukisu.nova.ui.component.statustag.StatusTag
import com.sukisu.nova.ui.theme.backgroundAwareColor
import com.sukisu.nova.ui.theme.keyColorOptions
import dev.adbp.console.AdbViewModel
import dev.adbp.console.BuildConfig
import dev.adbp.console.data.AppPrefs
import dev.adbp.console.data.NetInfo
import kotlinx.coroutines.delay

private val HeroShape = RoundedCornerShape(28.dp)
private val TileShape = RoundedCornerShape(22.dp)

/* ------------------------------------------------------------------ 共用 */

@Composable
private fun MaterialCopyRow(
    copyText: String,
    title: String,
    subtitle: String? = null,
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                clipboard.setText(AnnotatedString(copyText))
                toast(context, "已复制")
            }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = {
            clipboard.setText(AnnotatedString(copyText))
            toast(context, "已复制")
        }) {
            Icon(AppIcons.ContentCopy, contentDescription = "复制", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun MaterialSpecSheet(rows: List<Pair<String, String>>) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = TileShape,
        color = backgroundAwareColor(MaterialTheme.colorScheme.surfaceBright),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            rows.forEachIndexed { index, (label, value) ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = value,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}

@Composable
private fun MaterialNotice(text: String, error: Boolean = false) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = TileShape,
        color = if (error) MaterialTheme.colorScheme.errorContainer
        else MaterialTheme.colorScheme.surfaceBright,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (error) AppIcons.Warning else AppIcons.Info,
                contentDescription = null,
                tint = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (error) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialTopBar(
    title: String,
    scrollBehavior: androidx.compose.material3.TopAppBarScrollBehavior,
    actions: @Composable () -> Unit = {},
) {
    LargeFlexibleTopAppBar(
        title = { Text(title, maxLines = 1) },
        actions = { actions() },
        colors = expressiveTopAppBarColors(),
        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        scrollBehavior = scrollBehavior,
    )
}

/* ------------------------------------------------------------------ 状态页 */

private fun DrawScope.drawStatusRings(color: Color) {
    val center = Offset(size.width - 36.dp.toPx(), 32.dp.toPx())
    val stroke = 2.dp.toPx()
    drawCircle(color = color, radius = 112.dp.toPx(), center = center, style = Stroke(stroke))
    drawCircle(
        color = color,
        radius = 84.dp.toPx(),
        center = center,
        style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 8.dp.toPx()))),
    )
    drawCircle(color = color, radius = 56.dp.toPx(), center = center, style = Stroke(stroke))
    drawCircle(color = color, radius = 18.dp.toPx(), center = center)
}

private fun DrawScope.drawDashedBorder(color: Color) {
    val stroke = 2.dp.toPx()
    val radius = 28.dp.toPx() - stroke / 2
    drawRoundRect(
        color = color,
        topLeft = Offset(stroke / 2, stroke / 2),
        size = size.copy(width = size.width - stroke, height = size.height - stroke),
        cornerRadius = CornerRadius(radius, radius),
        style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
    )
}

@Composable
private fun MaterialHeroCard(info: RuntimeInfo, onClick: () -> Unit) {
    if (info.running) {
        val containerColor = backgroundAwareColor(MaterialTheme.colorScheme.primary)
        val contentColor = MaterialTheme.colorScheme.onPrimary
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(HeroShape),
            color = containerColor,
            contentColor = contentColor,
            shape = HeroShape,
            onClick = onClick,
        ) {
            BoxWithConstraints(
                modifier = Modifier.drawBehind { drawStatusRings(contentColor.copy(alpha = 0.18f)) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 188.dp)
                        .padding(22.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusTag(
                            label = if (info.mode == "tcp") "TCP 模式" else "已接管",
                            contentColor = containerColor,
                            backgroundColor = contentColor,
                        )
                        StatusTag(
                            label = "LSPosed 正常",
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            backgroundColor = MaterialTheme.colorScheme.tertiaryContainer,
                        )
                        if (info.mode == "tcp") {
                            StatusTag(
                                label = "免 Wi-Fi",
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                backgroundColor = MaterialTheme.colorScheme.secondaryContainer,
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = info.title,
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Black,
                        )
                        Text(
                            text = info.detail,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }
    } else {
        val outlineColor = MaterialTheme.colorScheme.outline
        val accentColor = MaterialTheme.colorScheme.error
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = backgroundAwareColor(MaterialTheme.colorScheme.surfaceBright),
            shape = HeroShape,
            onClick = onClick,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind { drawDashedBorder(outlineColor) }
                    .heightIn(min = 188.dp)
                    .padding(22.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (info.state.hook) AppIcons.Block else AppIcons.Warning,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = info.detail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = accentColor,
                    )
                }
                Text(
                    text = info.title,
                    style = if (info.title.length > 12) MaterialTheme.typography.headlineMedium
                    else MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Black,
                )
            }
        }
    }
}

@Composable
private fun MaterialStatsRow(info: RuntimeInfo) {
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tiles.forEach { (value, label) ->
            Surface(
                modifier = Modifier.weight(1f),
                shape = TileShape,
                color = backgroundAwareColor(MaterialTheme.colorScheme.surfaceBright),
            ) {
                Column(
                    modifier = Modifier
                        .height(88.dp)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = value,
                        style = if (value.length >= 5) MaterialTheme.typography.headlineSmall
                        else MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun MaterialControls(vm: AdbViewModel, info: RuntimeInfo) {
    val tcp = info.mode == "tcp"
    SegmentedColumn(modifier = Modifier.padding(horizontal = 16.dp)) {
        item {
            SegmentedSwitchItem(
                icon = AppIcons.DeveloperMode,
                title = "开发者选项",
                checked = info.state.devSettings,
                enabled = info.activated,
                onCheckedChange = vm::setDevOptions,
            )
        }
        item {
            SegmentedSwitchItem(
                icon = AppIcons.Usb,
                title = "USB 调试",
                checked = info.state.usbEnabled,
                enabled = !tcp && info.activated,
                onCheckedChange = vm::setUsb,
            )
        }
        item {
            SegmentedSwitchItem(
                icon = AppIcons.Wifi,
                title = "无线调试",
                checked = info.state.wifiEnabled,
                enabled = !tcp && info.activated,
                onCheckedChange = vm::setWifi,
            )
        }
    }
}

@Composable
internal fun StatusScreenMaterial(vm: AdbViewModel, bottomInnerPadding: Dp) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val info = runtimeInfo(vm)
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    ExpressiveScaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            MaterialTopBar(title = "ADB Link", scrollBehavior = scrollBehavior) {
                IconButton(onClick = vm::refresh) {
                    Icon(AppIcons.Refresh, contentDescription = "刷新")
                }
            }
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(top = 4.dp, bottom = bottomInnerPadding + 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { MaterialHeroCard(info, onClick = vm::refresh) }
            if (!info.activated) {
                item {
                    MaterialNotice(
                        info.detail,
                        error = !info.checking,
                    )
                }
            }
            item { MaterialStatsRow(info) }
            item { MaterialControls(vm, info) }
            item {
                SegmentedColumn(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    title = "连接地址",
                ) {
                    if (info.port <= 0) {
                        item {
                            SegmentedListItem(
                                leadingContent = { IconTile(AppIcons.Info, "连接地址") },
                                headlineContent = {
                                    Text(
                                        when {
                                            !info.activated && info.checking -> "正在检测权限…"
                                            !info.activated -> "未激活，无法获取连接地址"
                                            else -> "端口还没出来"
                                        }
                                    )
                                },
                            )
                        }
                    } else {
                        info.addresses.forEach { a ->
                            item {
                                SegmentedListItem(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(connectCommand(a, info.port)))
                                        toast(context, "已复制")
                                    },
                                    leadingContent = { IconTile(AppIcons.Link, a.label) },
                                    headlineContent = { Text(a.label, maxLines = 1) },
                                    supportingContent = {
                                        Text(
                                            text = displayAddress(a, info.port),
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 13.sp,
                                            maxLines = 2,
                                        )
                                    },
                                    trailingContent = {
                                        Icon(AppIcons.ContentCopy, contentDescription = "复制")
                                    },
                                )
                            }
                        }
                    }
                }
            }
            if (info.activated) {
            item {
                val rows = buildList {
                    add("连接模式" to if (info.mode == "tcp") "兼容 TCP 端口" else "接管系统无线调试")
                    add("无线端口" to if (info.state.tlsPort > 0) info.state.tlsPort.toString() else "未开启")
                    add(
                        "TCP 端口" to if (info.mode == "tcp") {
                            "${info.port} · ${if (info.state.tcpListening) "监听中" else "未监听"}"
                        } else "未使用"
                    )
                    add("主机名" to info.state.hostname.ifEmpty { "—" })
                    add(
                        "当前 Wi-Fi" to when {
                            info.state.wifiSsid.isEmpty() -> "未连接"
                            info.state.trustedWifi -> "${info.state.wifiSsid} · 可信"
                            else -> "${info.state.wifiSsid} · 未信任"
                        }
                    )
                    add("已配对设备" to info.state.paired.size.toString())
                    add("系统框架 Hook" to if (info.state.hook) "已连接" else "未收到")
                    add(
                        "Root 写入" to when (vm.bridge.rootOk) {
                            true -> "正常"
                            false -> "失败，请检查 KernelSU 授权"
                            null -> "尚未使用"
                        }
                    )
                }
                MaterialSpecSheet(rows)
            }
            }
        }
    }
}

/* ------------------------------------------------------------------ 密钥页 */

@Composable
private fun MaterialKeyTags(row: MaterialKeyRow) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (row.connected) {
            StatusTag(
                label = "已连接",
                backgroundColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        }
        if (row.inSystem) {
            StatusTag(
                label = "系统密钥库",
                backgroundColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
        if (row.inTrusted) {
            StatusTag(
                label = "信任名单",
                backgroundColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

private data class MaterialKeyRow(
    val fp: String,
    val name: String,
    val inSystem: Boolean,
    val inTrusted: Boolean,
    val connected: Boolean,
)

private fun materialKeyRows(vm: AdbViewModel): List<MaterialKeyRow> {
    val trusted = AppPrefs.trustedKeys
    val paired = vm.bridge.state.paired
    val fps = (trusted.map { it.fp } + paired.map { it.fp }).filter { it.isNotEmpty() }.distinct()
    val trustedByFp = trusted.associateBy { it.fp }
    val pairedByFp = paired.associateBy { it.fp }
    return fps.map { fp ->
        val t = trustedByFp[fp]
        val p = pairedByFp[fp]
        MaterialKeyRow(
            fp = fp,
            name = t?.name?.takeIf { it.isNotBlank() } ?: p?.name.orEmpty(),
            inSystem = p != null,
            inTrusted = t != null,
            connected = p?.connected ?: false,
        )
    }
}

@Composable
internal fun KeysScreenMaterial(vm: AdbViewModel, bottomInnerPadding: Dp) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val context = LocalContext.current
    var showAdd by remember { mutableStateOf(false) }
    var keyText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<MaterialKeyRow?>(null) }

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
    val rows = materialKeyRows(vm)
    val backup = rememberKeyBackupSaver(keysProvider = { backupKeyLines(vm) }) { ok ->
        toast(context, if (ok) "公钥已备份" else "备份失败")
    }

    ExpressiveScaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            MaterialTopBar(title = "密钥", scrollBehavior = scrollBehavior)
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(top = 4.dp, bottom = bottomInnerPadding + 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SegmentedColumn(modifier = Modifier.padding(horizontal = 16.dp)) {
                    item {
                        SegmentedListItem(
                            onClick = { picker() },
                            leadingContent = { IconTile(AppIcons.FolderOpen, "从文件导入") },
                            headlineContent = { Text("从文件导入公钥") },
                            trailingContent = { Icon(AppIcons.KeyboardArrowRight, contentDescription = null) },
                        )
                    }
                    item {
                        SegmentedListItem(
                            onClick = {
                                error = null
                                showAdd = true
                            },
                            leadingContent = { IconTile(AppIcons.Add, "粘贴公钥") },
                            headlineContent = { Text("粘贴公钥") },
                            trailingContent = { Icon(AppIcons.KeyboardArrowRight, contentDescription = null) },
                        )
                    }
                    item {
                        SegmentedListItem(
                            onClick = {
                                if (backupKeyLines(vm).isEmpty()) {
                                    toast(context, "没有可备份的密钥")
                                } else {
                                    backup()
                                }
                            },
                            leadingContent = { IconTile(AppIcons.Security, "备份密钥") },
                            headlineContent = { Text("备份密钥") },
                            trailingContent = { Icon(AppIcons.KeyboardArrowRight, contentDescription = null) },
                        )
                    }
                }
            }
            item {
                SegmentedColumn(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    title = "已授权设备 · ${rows.size}",
                ) {
                    if (rows.isEmpty()) {
                        item {
                            SegmentedListItem(
                                leadingContent = { IconTile(AppIcons.Security, "密钥") },
                                headlineContent = { Text("还没有密钥") },
                            )
                        }
                    } else {
                        rows.forEach { row ->
                            item {
                                SegmentedListItem(
                                    leadingContent = { IconTile(AppIcons.Security, row.name) },
                                    headlineContent = { Text(row.name.ifEmpty { "未命名设备" }, maxLines = 1) },
                                    supportingContent = {
                                        Column {
                                            Text(
                                                text = row.fp,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                            )
                                            MaterialKeyTags(row)
                                        }
                                    },
                                    trailingContent = {
                                        IconButton(onClick = { pendingDelete = row }) {
                                            Icon(
                                                AppIcons.DeleteOutline,
                                                contentDescription = "删除",
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("添加公钥") },
            text = {
                Column {
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = {
                            keyText = it
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 4,
                        maxLines = 7,
                        isError = error != null,
                    )
                    if (error != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val err = vm.addKey(keyText)
                    if (err == null) {
                        keyText = ""
                        showAdd = false
                        toast(context, "公钥已添加")
                    } else {
                        error = err
                    }
                }) { Text("校验并添加") }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) { Text("取消") }
            },
        )
    }

    pendingDelete?.let { row ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除密钥") },
            text = {
                Text("确定删除「${row.name.ifBlank { row.fp }}」吗？")
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.removeKey(row.fp)
                    pendingDelete = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}

/* ------------------------------------------------------------------ 配对页 */

@Composable
internal fun PairScreenMaterial(vm: AdbViewModel, bottomInnerPadding: Dp) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val state = vm.bridge.state
    val pairing = state.pairing
    val tcp = AppPrefs.mode == "tcp"
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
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

    ExpressiveScaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            MaterialTopBar(title = "配对", scrollBehavior = scrollBehavior)
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(top = 4.dp, bottom = bottomInnerPadding + 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (tcp) {
                item {
                    MaterialNotice(
                        "当前是兼容 TCP 模式，系统无线调试处于关闭状态。配对码只用于无线调试，先在设置里切回系统无线调试，或直接到密钥页导入公钥。"
                    )
                }
            } else if (!pairing.active) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = HeroShape,
                        color = backgroundAwareColor(MaterialTheme.colorScheme.surfaceBright),
                    ) {
                        Column(modifier = Modifier.padding(22.dp)) {
                            Text("用配对码连接新电脑", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "1. 点「开始配对」\n2. 电脑执行 adb pair IP:端口\n3. 输入 App 显示的 6 位配对码",
                                style = MaterialTheme.typography.bodyMedium,
                                lineHeight = 22.sp,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }
                }
                item {
                    Button(
                        onClick = {
                            starting = true
                            vm.pairStart()
                        },
                        enabled = state.hook && !starting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        if (starting) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                PairingPulse(
                                    color = LocalContentColor.current,
                                    size = 20.dp,
                                )
                                Text("正在启动配对…")
                            }
                        } else {
                            Text("开始配对")
                        }
                    }
                }
            } else {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = HeroShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Column(modifier = Modifier.padding(22.dp)) {
                            StatusTag(
                                label = "等待配对",
                                contentColor = MaterialTheme.colorScheme.primary,
                                backgroundColor = MaterialTheme.colorScheme.onPrimary,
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
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            size = 44.dp,
                                        )
                                        Text(
                                            text = "正在生成配对码…",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                } else {
                                    Text(
                                        text = code,
                                        fontSize = 46.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 6.sp,
                                        modifier = Modifier.padding(top = 10.dp),
                                    )
                                }
                            }
                            Text(
                                text = if (pairing.port > 0) "配对端口 ${pairing.port}" else "系统正在分配配对端口…",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
                if (pairing.port > 0) {
                    item {
                        SegmentedColumn(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            title = "电脑上执行",
                        ) {
                            pairAddresses.forEach { a ->
                                val host = if (a.ip.contains(':')) "[${NetInfo.shortIpv6(a.ip)}]" else a.ip
                                val full = if (a.ip.contains(':')) "[${a.ip}]" else a.ip
                                item {
                                    SegmentedListItem(
                                        onClick = {
                                            clipboard.setText(AnnotatedString("adb pair $full:${pairing.port}"))
                                            toast(context, "已复制")
                                        },
                                        leadingContent = { IconTile(AppIcons.Link, a.label) },
                                        headlineContent = {
                                            Text(
                                                "adb pair $host:${pairing.port}",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 13.sp,
                                                maxLines = 2,
                                            )
                                        },
                                        supportingContent = { Text(a.label) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (pairing.code.isNotEmpty()) {
                    item {
                        SegmentedColumn(modifier = Modifier.padding(horizontal = 16.dp), title = "配对码") {
                            item {
                                SegmentedListItem(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(pairing.code))
                                        toast(context, "已复制")
                                    },
                                    leadingContent = { IconTile(AppIcons.Security, "配对码") },
                                    headlineContent = { Text("${pairing.code}") },
                                    supportingContent = { Text("6 位配对码，点击复制") },
                                )
                            }
                        }
                    }
                }
                item {
                    TextButton(
                        onClick = vm::pairStop,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("停止配对") }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ 设置页 */

@Composable
private fun MaterialSeedCard() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = TileShape,
        color = backgroundAwareColor(MaterialTheme.colorScheme.surfaceBright),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text("种子颜色", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MaterialSeedDot(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    selected = AppPrefs.keyColor == 0,
                    label = "自动",
                    onClick = { AppPrefs.updateKeyColor(0) },
                )
                keyColorOptions.forEach { c ->
                    MaterialSeedDot(
                        color = Color(c),
                        selected = AppPrefs.keyColor == c,
                        label = null,
                        onClick = { AppPrefs.updateKeyColor(c) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MaterialSeedDot(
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
                .drawBehind { drawCircle(color = color) },
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    AppIcons.Check,
                    contentDescription = "当前颜色",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (label != null) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun SettingsScreenMaterial(vm: AdbViewModel, bottomInnerPadding: Dp) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    var showPort by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // 需要 Root + LSPosed 才能生效的设置项只在激活时可操作。
    val activated = vm.isActivated

    ExpressiveScaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            MaterialTopBar(title = "设置", scrollBehavior = scrollBehavior)
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(top = 4.dp, bottom = bottomInnerPadding + 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SegmentedColumn(modifier = Modifier.padding(horizontal = 16.dp)) {
                    item {
                        SegmentedDropdownItem(
                            icon = AppIcons.DisplaySettings,
                            title = "界面组件",
                            items = uiModeOptions.map { it.second },
                            selectedIndex = uiModeOptions.indexOfFirst { it.first == AppPrefs.uiMode }.coerceAtLeast(0),
                            onItemSelected = { AppPrefs.updateUiMode(uiModeOptions[it].first) },
                        )
                    }
                    if (AppPrefs.uiMode == "material") {
                        item {
                            SegmentedDropdownItem(
                                icon = AppIcons.WaterDrop,
                                title = "底栏样式",
                                items = bottomBarStyleOptions.map { it.second },
                                selectedIndex = bottomBarStyleOptions.indexOfFirst { it.first == AppPrefs.bottomBarStyle }.coerceAtLeast(0),
                                onItemSelected = { AppPrefs.updateBottomBarStyle(bottomBarStyleOptions[it].first) },
                            )
                        }
                    }
                    item {
                        SegmentedDropdownItem(
                            icon = AppIcons.Palette,
                            title = "主题模式",
                            items = themeModeOptions.map { it.second },
                            selectedIndex = themeModeOptions.indexOfFirst { it.first == AppPrefs.themeMode }.coerceAtLeast(0),
                            onItemSelected = { AppPrefs.updateThemeMode(themeModeOptions[it].first) },
                        )
                    }
                    item {
                        SegmentedDropdownItem(
                            icon = AppIcons.Palette,
                            title = "调色板样式",
                            items = paletteOptions.map { it.second },
                            selectedIndex = paletteOptions.indexOfFirst { it.first == AppPrefs.colorStyle }.coerceAtLeast(0),
                            onItemSelected = { AppPrefs.updateColorStyle(paletteOptions[it].first) },
                        )
                    }
                    item {
                        SegmentedDropdownItem(
                            icon = AppIcons.Palette,
                            title = "颜色规格",
                            items = colorSpecOptions.map { it.second },
                            selectedIndex = colorSpecOptions.indexOfFirst { it.first == AppPrefs.colorSpec }.coerceAtLeast(0),
                            onItemSelected = { AppPrefs.updateColorSpec(colorSpecOptions[it].first) },
                        )
                    }
                }
            }
            item { MaterialSeedCard() }
            item {
                SegmentedColumn(modifier = Modifier.padding(horizontal = 16.dp)) {
                    item {
                        SegmentedDropdownItem(
                            icon = AppIcons.Link,
                            title = "连接模式",
                            items = modeOptions.map { it.second },
                            enabled = activated,
                            selectedIndex = if (AppPrefs.mode == "tcp") 1 else 0,
                            onItemSelected = { vm.setMode(modeOptions[it].first) },
                        )
                    }
                    item {
                        SegmentedListItem(
                            onClick = { showPort = true },
                            enabled = activated,
                            leadingContent = { IconTile(AppIcons.Link, "TCP 端口") },
                            headlineContent = { Text("TCP 端口") },
                            trailingContent = { Icon(AppIcons.KeyboardArrowRight, contentDescription = null) },
                        )
                    }
                    item {
                        SegmentedSwitchItem(
                            icon = AppIcons.Wifi,
                            title = "移动网络自动切换 TCP",
                            summary = "仅 App 在前台时生效：无 Wi-Fi 自动切到兼容 TCP 端口，连上 Wi-Fi 自动切回无线调试",
                            checked = AppPrefs.autoSwitchTcp,
                            enabled = activated,
                            onCheckedChange = vm::setAutoSwitchTcp,
                        )
                    }
                    item {
                        SegmentedSwitchItem(
                            icon = AppIcons.Info,
                            title = "显示 IPv6 地址",
                            checked = AppPrefs.showIpv6,
                            onCheckedChange = vm::setShowIpv6,
                        )
                    }
                }
            }
            item {
                SegmentedColumn(modifier = Modifier.padding(horizontal = 16.dp)) {
                    item {
                        SegmentedSwitchItem(
                            icon = AppIcons.DeveloperMode,
                            title = "开机自启开发者模式",
                            checked = AppPrefs.autoBootDev,
                            enabled = activated,
                            onCheckedChange = vm::setAutoBootDev,
                        )
                    }
                    item {
                        SegmentedSwitchItem(
                            icon = AppIcons.Usb,
                            title = "开机自启 USB 调试",
                            checked = AppPrefs.autoBootUsb,
                            enabled = activated,
                            onCheckedChange = vm::setAutoBootUsb,
                        )
                    }
                    item {
                        SegmentedSwitchItem(
                            icon = AppIcons.Wifi,
                            title = "开机自启无线调试",
                            checked = AppPrefs.autoBootWifi,
                            enabled = activated,
                            onCheckedChange = vm::setAutoBootWifi,
                        )
                    }
                    item {
                        SegmentedSwitchItem(
                            icon = AppIcons.Wifi,
                            title = "自动信任当前 Wi-Fi",
                            checked = AppPrefs.autoTrustWifi,
                            enabled = activated,
                            onCheckedChange = vm::setAutoTrustWifi,
                        )
                    }
                }
            }
        }
    }

    if (showPort) {
        var text by remember { mutableStateOf(AppPrefs.tcpPort.toString()) }
        var portError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showPort = false },
            title = { Text("TCP 端口") },
            text = {
                Column {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { value ->
                            if (value.length <= 5 && value.all { it.isDigit() }) {
                                text = value
                                portError = null
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        isError = portError != null,
                    )
                    if (portError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(portError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val p = text.toIntOrNull()
                    if (p == null || p !in 1024..65535) {
                        portError = "端口需要在 1024–65535 之间"
                    } else {
                        vm.setTcpPort(p)
                        showPort = false
                        toast(context, if (AppPrefs.mode == "tcp") "正在重启 adbd 应用新端口" else "端口已保存")
                    }
                }, enabled = vm.isActivated) { Text("应用") }
            },
            dismissButton = {
                TextButton(onClick = { showPort = false }) { Text("取消") }
            },
        )
    }
}


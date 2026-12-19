package dev.adbp.console

import dev.adbp.console.ui.AppIcons

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sukisu.nova.ui.UiMode
import com.sukisu.nova.ui.component.FloatingBottomBar
import com.sukisu.nova.ui.component.FloatingBottomBarItem
import com.sukisu.nova.ui.component.splash.SplashScreen
import com.sukisu.nova.ui.theme.AdbLinkTheme
import com.sukisu.nova.ui.theme.ThemeController
import dev.adbp.console.data.AppPrefs
import dev.adbp.console.ui.KeysScreen
import dev.adbp.console.ui.PairScreen
import dev.adbp.console.ui.SettingsScreen
import dev.adbp.console.ui.StatusScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixLocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.springAnimateToPage

private enum class TabKind { STATUS, KEYS, PAIR, SETTINGS }

private data class TabItem(
    val kind: TabKind,
    val label: String,
    val filled: ImageVector,
    val outlined: ImageVector,
    val rounded: ImageVector,
)

/** 底栏所有页面；图标是 @Composable getter，所以列表在 @Composable 里构建。 */
@Composable
private fun appTabs(): List<TabItem> = listOf(
    TabItem(TabKind.STATUS, "状态", AppIcons.HomeFilled, AppIcons.HomeOutlined, AppIcons.Cottage),
    TabItem(TabKind.KEYS, "密钥", AppIcons.ShieldFilled, AppIcons.ShieldOutlined, AppIcons.Security),
    TabItem(TabKind.PAIR, "配对", AppIcons.LinkFilled, AppIcons.LinkOutlined, AppIcons.Link),
    TabItem(TabKind.SETTINGS, "设置", AppIcons.SettingsFilled, AppIcons.SettingsOutlined, AppIcons.Settings),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppPrefs.init(applicationContext)
        enableEdgeToEdge()
        setContent {
            val vm: AdbViewModel = viewModel()
            val appSettings = ThemeController.getAppSettings()
            val uiMode = UiMode.fromValue(AppPrefs.uiMode)

            AdbLinkTheme(appSettings = appSettings, uiMode = uiMode) {
                val result = vm.bridge.lastResult
                LaunchedEffect(result) {
                    if (result != null) vm.consumeResult()
                }

                var splashDone by rememberSaveable { mutableStateOf(false) }
                if (!splashDone) {
                    SplashScreen(
                        isReady = true,
                        onDismissed = { splashDone = true },
                    )
                } else {
                    AppShell(vm = vm, uiMode = uiMode)
                }
            }
        }
    }
}

@Composable
private fun AppShell(
    vm: AdbViewModel,
    uiMode: UiMode,
) {
    // 只在前台时检测激活状态：每 1.5 秒实测 Root + 给 hook 发心跳。
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, vm) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            vm.setForeground(true)
            try {
                vm.runMonitor()
            } finally {
                vm.setForeground(false)
            }
        }
    }

    val activated = vm.isActivated
    // 权限检测完成（从未激活变成已激活）后，按当前网络再判断一次自动切换。
    LaunchedEffect(activated) {
        if (activated) vm.maybeAutoSwitch()
    }
    val allTabs = appTabs()
    // 未激活（缺少 Root 或 LSPosed）时底栏只保留状态和设置。
    val tabs = if (activated) allTabs else allTabs.filter {
        it.kind == TabKind.STATUS || it.kind == TabKind.SETTINGS
    }
    // 激活状态变化时重建 pager/底栏：从 4 个 tab 变 2 个 tab 会回到「状态」页。
    key(activated) {
        AppTabsShell(vm, uiMode, tabs)
    }
}

@Composable
private fun AppTabsShell(
    vm: AdbViewModel,
    uiMode: UiMode,
    tabs: List<TabItem>,
) {
    // 来自 SukiSU-Nova：底栏和 HorizontalPager 共用同一份选中页状态。
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val mainPagerState = rememberMainPagerState(pagerState)
    val currentPage = pagerState.currentPage
    LaunchedEffect(currentPage) { mainPagerState.syncPage() }

    when (uiMode) {
        UiMode.Miuix -> {
            MiuixScaffold(
                containerColor = MiuixTheme.colorScheme.surface,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    MiuixBottomBar(tabs, mainPagerState.selectedPage, mainPagerState::animateToPage)
                },
            ) { padding ->
                PageHost(vm, mainPagerState, tabs, padding.calculateBottomPadding())
            }
        }

        UiMode.Material -> {
            val liquidBar = AppPrefs.bottomBarStyle == "liquid"
            val surfaceColor = MaterialTheme.colorScheme.surfaceContainer
            // 采集页面画面，供液态玻璃底栏做模糊和折射。只挂着不采样不产生额外开销。
            val backdrop = rememberLayerBackdrop {
                drawRect(surfaceColor)
                drawContent()
            }
            androidx.compose.material3.Scaffold(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (liquidBar) {
                        MaterialLiquidBottomBar(
                            tabs = tabs,
                            selected = mainPagerState.selectedPage,
                            onSelect = mainPagerState::animateToPage,
                            backdrop = backdrop,
                        )
                    } else {
                        MaterialBottomBar(
                            tabs = tabs,
                            selected = mainPagerState.selectedPage,
                            onSelect = mainPagerState::animateToPage,
                        )
                    }
                },
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (liquidBar) Modifier.layerBackdrop(backdrop) else Modifier)
                ) {
                    PageHost(vm, mainPagerState, tabs, padding.calculateBottomPadding())
                }
            }
        }
    }
}

@Composable
private fun PageHost(
    vm: AdbViewModel,
    mainPagerState: MainPagerState,
    tabs: List<TabItem>,
    bottomInnerPadding: Dp,
) {
    HorizontalPager(
        modifier = Modifier.fillMaxSize(),
        state = mainPagerState.pagerState,
        // 页面全部常驻：切页只是移动 pager，不销毁重建页面内容。
        beyondViewportPageCount = (tabs.size - 1).coerceAtLeast(0),
    ) { page ->
        when (tabs[page].kind) {
            TabKind.STATUS -> StatusScreen(vm, bottomInnerPadding)
            TabKind.KEYS -> KeysScreen(vm, bottomInnerPadding)
            TabKind.PAIR -> PairScreen(vm, bottomInnerPadding)
            TabKind.SETTINGS -> SettingsScreen(vm, bottomInnerPadding)
        }
    }
}

/**
 * pager 与底栏共用的选中页状态（来自 SukiSU-Nova 的 MainPagerState）。
 * 快速连续点击时取消上一次翻页动画再开新的，动画不会排队。
 */
private class MainPagerState(
    val pagerState: PagerState,
    private val coroutineScope: CoroutineScope,
    private val animatePageChanges: Boolean = true,
) {
    var selectedPage by mutableIntStateOf(pagerState.currentPage)
        private set

    var isNavigating by mutableStateOf(false)
        private set

    private var navJob: Job? = null

    fun animateToPage(targetIndex: Int) {
        if (targetIndex == selectedPage) return

        navJob?.cancel()

        selectedPage = targetIndex
        isNavigating = true

        navJob = coroutineScope.launch {
            val myJob = coroutineContext.job
            try {
                if (animatePageChanges) {
                    pagerState.springAnimateToPage(targetIndex)
                } else {
                    pagerState.scrollToPage(targetIndex)
                }
            } finally {
                if (navJob == myJob) {
                    isNavigating = false
                    if (pagerState.currentPage != targetIndex) {
                        selectedPage = pagerState.currentPage
                    }
                }
            }
        }
    }

    /** 页面被手势滑走时，把底栏选中项同步到 pager 的当前页。 */
    fun syncPage() {
        if (!isNavigating && selectedPage != pagerState.currentPage) {
            selectedPage = pagerState.currentPage
        }
    }
}

@Composable
private fun rememberMainPagerState(
    pagerState: PagerState,
    coroutineScope: CoroutineScope = rememberCoroutineScope(),
): MainPagerState = remember(pagerState, coroutineScope) {
    MainPagerState(pagerState, coroutineScope)
}

/** Miuix 标准底部导航条，来自 SukiSU-Nova 的 BottomBarMiuix。 */
@Composable
private fun MiuixBottomBar(tabs: List<TabItem>, selected: Int, onSelect: (Int) -> Unit) {
    NavigationBar(
        color = MiuixTheme.colorScheme.surface,
        content = {
            tabs.forEachIndexed { index, item ->
                NavigationBarItem(
                    modifier = Modifier.weight(1f),
                    icon = item.rounded,
                    label = item.label,
                    selected = selected == index,
                    onClick = { onSelect(index) },
                )
            }
        },
    )
}

/** Material 悬浮胶囊底栏，来自 SukiSU-Nova 的 BottomBarMaterial（非液态分支）。 */
@Composable
private fun MaterialBottomBar(tabs: List<TabItem>, selected: Int, onSelect: (Int) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 480.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shadowElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, item ->
                    val isSelected = index == selected
                    val containerColor by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        animationSpec = tween(180),
                        label = "nav_item_container",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(180),
                        label = "nav_item_content",
                    )
                    Row(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(containerColor)
                            .selectable(
                                selected = isSelected,
                                onClick = { onSelect(index) },
                                role = Role.Tab,
                            )
                            .padding(horizontal = if (isSelected) 16.dp else 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (isSelected) item.filled else item.outlined,
                            contentDescription = if (isSelected) null else item.label,
                            tint = contentColor,
                            modifier = Modifier.size(24.dp),
                        )
                        AnimatedVisibility(
                            visible = isSelected,
                            enter = fadeIn() + expandHorizontally(),
                            exit = fadeOut() + shrinkHorizontally(),
                        ) {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = contentColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 液态玻璃底栏，移植自 SukiSU-Nova 的 LiquidBottomBarMaterial。
 * 图形部分用 FloatingBottomBar（SukiSU-Nova 同款），配色沿用 Material。
 */
@Composable
private fun MaterialLiquidBottomBar(
    tabs: List<TabItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    backdrop: Backdrop,
) {
    val bottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        .let { inset -> if (inset != 0.dp) 8.dp + inset else 28.dp }

    Box(modifier = Modifier.fillMaxWidth()) {
        FloatingBottomBar(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .pointerInput(Unit) {
                    detectTapGestures { }
                }
                .padding(start = 28.dp, end = 28.dp, bottom = bottomPadding),
            selectedIndex = selected,
            onSelected = onSelect,
            backdrop = backdrop,
            tabsCount = tabs.size,
            isBlurEnabled = true,
            progressiveBlur = false,
            accentColor = MaterialTheme.colorScheme.primary,
            tabContentColor = MaterialTheme.colorScheme.onSurface,
            surfaceContainer = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) { activateTab ->
            tabs.forEachIndexed { index, item ->
                val isSelected = index == selected
                FloatingBottomBarItem(
                    selected = isSelected,
                    onClick = { activateTab(index) },
                    modifier = Modifier.defaultMinSize(minWidth = 76.dp),
                ) {
                    // FloatingBottomBar 用 Miuix 的 LocalContentColor 给指示器副本重新着色，
                    // 这里把那个颜色接到 Material 的 LocalContentColor 上，图标文字才能跟着变。
                    CompositionLocalProvider(
                        LocalContentColor provides MiuixLocalContentColor.current
                    ) {
                        Icon(
                            imageVector = if (isSelected) item.filled else item.outlined,
                            contentDescription = if (isSelected) null else item.label,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = item.label,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}


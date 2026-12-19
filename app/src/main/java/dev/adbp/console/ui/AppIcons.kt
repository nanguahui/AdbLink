package dev.adbp.console.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import dev.adbp.console.R

/**
 * 项目里用到的全部图标，来自本地矢量资源（res/drawable/ic_*.xml），
 * 用来替代整个 material-icons-extended 依赖（那一个依赖就占了 APK 大部分体积）。
 * 属性都是 @Composable getter，只能在 @Composable 里使用。
 */
object AppIcons {
    // Rounded 风格
    val Add: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_add)
    val Block: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_block)
    val Check: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_check)
    val CheckCircleOutline: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_check_circle_outline)
    val ContentCopy: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_content_copy)
    val Cottage: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_cottage)
    val DeleteOutline: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_delete_outline)
    val DeveloperMode: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_developer_mode)
    val DisplaySettings: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_display_settings)
    val ErrorOutline: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_error_outline)
    val FolderOpen: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_folder_open)
    val Info: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_info)
    val KeyboardArrowRight: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_keyboard_arrow_right)
    val Link: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_link)
    val Palette: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_palette)
    val Refresh: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_refresh)
    val Security: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_security)
    val Settings: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_settings)
    val Usb: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_usb)
    val Warning: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_warning)
    val WaterDrop: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_water_drop)
    val Wifi: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_rounded_wifi)

    // Filled 风格
    val CheckFilled: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_filled_check)
    val CloseFilled: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_filled_close)
    val HomeFilled: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_filled_home)
    val LinkFilled: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_filled_link)
    val SettingsFilled: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_filled_settings)
    val ShieldFilled: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_filled_shield)

    // Outlined 风格
    val HomeOutlined: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_outlined_home)
    val LinkOutlined: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_outlined_link)
    val SettingsOutlined: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_outlined_settings)
    val ShieldOutlined: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_outlined_shield)
}

package dev.adbp.console.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.sukisu.nova.ui.LocalUiMode
import com.sukisu.nova.ui.UiMode
import dev.adbp.console.AdbViewModel

@Composable
fun StatusScreen(vm: AdbViewModel, bottomInnerPadding: Dp) {
    when (LocalUiMode.current) {
        UiMode.Miuix -> StatusScreenMiuix(vm, bottomInnerPadding)
        UiMode.Material -> StatusScreenMaterial(vm, bottomInnerPadding)
    }
}

@Composable
fun KeysScreen(vm: AdbViewModel, bottomInnerPadding: Dp) {
    when (LocalUiMode.current) {
        UiMode.Miuix -> KeysScreenMiuix(vm, bottomInnerPadding)
        UiMode.Material -> KeysScreenMaterial(vm, bottomInnerPadding)
    }
}

@Composable
fun PairScreen(vm: AdbViewModel, bottomInnerPadding: Dp) {
    when (LocalUiMode.current) {
        UiMode.Miuix -> PairScreenMiuix(vm, bottomInnerPadding)
        UiMode.Material -> PairScreenMaterial(vm, bottomInnerPadding)
    }
}

@Composable
fun SettingsScreen(vm: AdbViewModel, bottomInnerPadding: Dp) {
    when (LocalUiMode.current) {
        UiMode.Miuix -> SettingsScreenMiuix(vm, bottomInnerPadding)
        UiMode.Material -> SettingsScreenMaterial(vm, bottomInnerPadding)
    }
}

package app

import androidx.compose.runtime.compositionLocalOf

class DesktopWindowController(
    val isFullscreen: () -> Boolean,
    val setFullscreen: (Boolean) -> Unit,
) {
    fun toggleFullscreen() {
        setFullscreen(!isFullscreen())
    }
}

val LocalDesktopWindowController = compositionLocalOf<DesktopWindowController?> { null }

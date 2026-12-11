package app.tracksmith

import androidx.compose.runtime.SideEffect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.tracksmith.ui.TracksmithApp
import java.awt.Dimension

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "TRACKSMITH",
        state = rememberWindowState(width = 1280.dp, height = 820.dp),
    ) {
        SideEffect {
            window.minimumSize = Dimension(960, 640)
        }
        TracksmithApp(DesktopProjectStore())
    }
}

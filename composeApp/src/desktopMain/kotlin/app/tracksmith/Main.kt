package app.tracksmith

import androidx.compose.foundation.background
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.tracksmith.ui.ChassisKey
import app.tracksmith.ui.ChassisType
import app.tracksmith.ui.TracksmithApp
import java.awt.Dimension

private val Bar = Color(0xFF070708)
private val Gold = Color(0xFFFFC14D)

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "TRACKSMITH",
        undecorated = true,
        state = rememberWindowState(width = 1280.dp, height = 820.dp),
    ) {
        SideEffect {
            window.minimumSize = Dimension(400, 640)
            window.background = java.awt.Color(7, 7, 8)
        }
        val frame = this
        TracksmithApp(DesktopProjectStore()) {
            frame.TitleBar(onClose = ::exitApplication)
        }
    }
}

@Composable
private fun androidx.compose.ui.window.FrameWindowScope.TitleBar(onClose: () -> Unit) {
    WindowDraggableArea {
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(Bar)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "TRACKSMITH",
                color = Gold,
                fontFamily = ChassisType.ui,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 2.sp,
            )
            Spacer(Modifier.weight(1f))
            ChassisKey(label = "–", active = false, onClick = { window.isMinimized = true })
            ChassisKey(
                label = "□",
                active = window.placement == WindowPlacement.Maximized,
                onClick = {
                    window.placement = if (window.placement == WindowPlacement.Maximized) {
                        WindowPlacement.Floating
                    } else {
                        WindowPlacement.Maximized
                    }
                },
            )
            ChassisKey(label = "×", active = false, onClick = onClose)
        }
    }
}

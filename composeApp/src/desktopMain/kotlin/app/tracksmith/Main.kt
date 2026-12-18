package app.tracksmith

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.tracksmith.ui.ChassisTip
import app.tracksmith.ui.ChassisType
import app.tracksmith.ui.TracksmithApp
import java.awt.AWTEvent
import java.awt.Dimension
import java.awt.Frame
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.event.MouseEvent
import java.awt.event.WindowStateListener
import javax.swing.JFrame
import javax.swing.SwingUtilities

private val Bar = Color(0xFF070708)
private val Gold = Color(0xFFFFC14D)
private val Glyph = Color(0xFFD2D2DA)
private val CloseHot = Color(0xFFE5484D)
private val BarHeight = 40.dp
private val CaptionWidth = 46.dp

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
            window.keepTaskbarVisible()
        }
        DisposableEffect(window) {
            var rewinding = false
            var settled = false
            val listener = WindowStateListener { event ->
                if (rewinding) return@WindowStateListener
                val maximized = event.newState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH
                if (!maximized) {
                    settled = false
                    return@WindowStateListener
                }
                val area = window.keepTaskbarVisible() ?: return@WindowStateListener
                val bounds = window.bounds
                val coversBar = bounds.x < area.x || bounds.y < area.y ||
                    bounds.width > area.width || bounds.height > area.height
                if (!coversBar || settled) return@WindowStateListener
                settled = true
                rewinding = true
                window.extendedState = Frame.NORMAL
                window.maximizedBounds = area
                window.extendedState = Frame.MAXIMIZED_BOTH
                rewinding = false
            }
            window.addWindowStateListener(listener)
            onDispose { window.removeWindowStateListener(listener) }
        }
        val frame = this
        TracksmithApp(DesktopProjectStore()) {
            frame.TitleBar(onClose = ::exitApplication)
        }
    }
}

@Composable
private fun FrameWindowScope.TitleBar(onClose: () -> Unit) {
    val density = LocalDensity.current
    DisposableEffect(window, density) {
        val barPx = with(density) { BarHeight.toPx() }
        val buttonsPx = with(density) { (CaptionWidth * 3).toPx() }
        val listener = java.awt.event.AWTEventListener { event ->
            val mouse = event as? MouseEvent ?: return@AWTEventListener
            if (mouse.id != MouseEvent.MOUSE_CLICKED || mouse.clickCount != 2 || mouse.button != MouseEvent.BUTTON1) return@AWTEventListener
            val component = mouse.component ?: return@AWTEventListener
            if (component !== window && !SwingUtilities.isDescendingFrom(component, window)) return@AWTEventListener
            val point = SwingUtilities.convertPoint(component, mouse.point, window)
            val onBar = point.y <= barPx && point.x < window.width - buttonsPx
            if (onBar) window.toggleZoom()
        }
        val toolkit = Toolkit.getDefaultToolkit()
        toolkit.addAWTEventListener(listener, AWTEvent.MOUSE_EVENT_MASK)
        onDispose { toolkit.removeAWTEventListener(listener) }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(BarHeight)
            .background(Bar),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WindowDraggableArea(Modifier.weight(1f).fillMaxHeight()) {
            Box(Modifier.fillMaxSize().padding(start = 14.dp), contentAlignment = Alignment.CenterStart) {
                Text(
                    "TRACKSMITH",
                    color = Gold,
                    fontFamily = ChassisType.ui,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 2.sp,
                )
            }
        }
        val zoomed = window.placement == WindowPlacement.Maximized
        CaptionButton(onClick = { window.isMinimized = true }, hint = "Minimizes the window.") { hovered ->
            CaptionGlyph(hovered) { color ->
                drawLine(
                    color,
                    Offset(1.dp.toPx(), size.height / 2f),
                    Offset(size.width - 1.dp.toPx(), size.height / 2f),
                    strokeWidth = 1.25.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        CaptionButton(
            onClick = { window.toggleZoom() },
            hint = if (zoomed) "Restores the window." else "Fills the screen above the taskbar.",
        ) { hovered ->
            CaptionGlyph(hovered) { color ->
                if (zoomed) restoreGlyph(color) else maximizeGlyph(color)
            }
        }
        CaptionButton(onClick = onClose, danger = true, hint = "Closes TRACKSMITH.") { hovered ->
            CaptionGlyph(hovered, danger = true) { color ->
                val inset = 2.4.dp.toPx()
                drawLine(
                    color,
                    Offset(inset, inset),
                    Offset(size.width - inset, size.height - inset),
                    strokeWidth = 1.25.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color,
                    Offset(size.width - inset, inset),
                    Offset(inset, size.height - inset),
                    strokeWidth = 1.25.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

private fun java.awt.Window.toggleZoom() {
    val composeWindow = this as? androidx.compose.ui.awt.ComposeWindow ?: return
    if (composeWindow.placement == WindowPlacement.Maximized) {
        composeWindow.placement = WindowPlacement.Floating
    } else {
        keepTaskbarVisible()
        composeWindow.placement = WindowPlacement.Maximized
    }
}

/** An undecorated window otherwise maximizes across the taskbar. */
private fun java.awt.Window.keepTaskbarVisible(): Rectangle? {
    val frame = this as? JFrame ?: return null
    val config = frame.graphicsConfiguration ?: return null
    val screen = config.bounds
    val insets = Toolkit.getDefaultToolkit().getScreenInsets(config)
    val area = Rectangle(
        screen.x + insets.left,
        screen.y + insets.top,
        (screen.width - insets.left - insets.right).coerceAtLeast(1),
        (screen.height - insets.top - insets.bottom).coerceAtLeast(1),
    )
    frame.maximizedBounds = area
    return area
}

@Composable
private fun CaptionButton(
    onClick: () -> Unit,
    danger: Boolean = false,
    hint: String = "",
    icon: @Composable (hovered: Boolean) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val fill = when {
        hovered && danger -> CloseHot
        hovered -> Color.White.copy(alpha = 0.08f)
        else -> Color.Transparent
    }
    ChassisTip(hint, Modifier.width(CaptionWidth).fillMaxHeight()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(fill)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            icon(hovered)
        }
    }
}

@Composable
private fun CaptionGlyph(
    hovered: Boolean,
    danger: Boolean = false,
    draw: androidx.compose.ui.graphics.drawscope.DrawScope.(Color) -> Unit,
) {
    val color = if (hovered && danger) Color.White else if (hovered) Color.White else Glyph
    Canvas(Modifier.size(11.dp)) {
        draw(color)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.maximizeGlyph(color: Color) {
    val inset = 0.6.dp.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(inset, inset),
        size = Size(size.width - inset * 2, size.height - inset * 2),
        cornerRadius = CornerRadius(1.5.dp.toPx()),
        style = Stroke(width = 1.15.dp.toPx()),
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.restoreGlyph(color: Color) {
    val stroke = Stroke(width = 1.15.dp.toPx())
    val radius = CornerRadius(1.2.dp.toPx())
    val shift = 2.4.dp.toPx()
    val box = Size(size.width - shift, size.height - shift)
    drawRoundRect(color, topLeft = Offset(0f, shift), size = box, cornerRadius = radius, style = stroke)
    drawRoundRect(Bar, topLeft = Offset(shift, 0f), size = box, cornerRadius = radius)
    drawRoundRect(color, topLeft = Offset(shift, 0f), size = box, cornerRadius = radius, style = stroke)
}

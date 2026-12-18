package app.tracksmith.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class ChassisColors(
    val void: Color,
    val panel: Color,
    val panelRaised: Color,
    val line: Color,
    val amber: Color,
    val amberDim: Color,
    val rec: Color,
    val text: Color,
    val muted: Color,
    val rubber: Color,
    val cell: Color,
    val playhead: Color,
    val local: Color,
)

data class ChassisMetrics(
    val keyHeight: Dp,
    val rowHeight: Dp,
    val gap: Dp,
)

private val amberColors = ChassisColors(
    void = Color(0xFF0B0C0E),
    panel = Color(0xFF161513),
    panelRaised = Color(0xFF221F1B),
    line = Color(0xFF3A342C),
    amber = Color(0xFFFFB000),
    amberDim = Color(0xFF8A5A00),
    rec = Color(0xFFE23B2F),
    text = Color(0xFFE7E1D6),
    muted = Color(0xFF8E877C),
    rubber = Color(0xFF2C2824),
    cell = Color(0xFF100F0D),
    playhead = Color(0x33FFB000),
    local = Color(0xFF3DDC97),
)

private val signalColors = ChassisColors(
    void = Color(0xFF07080C),
    panel = Color(0xFF12141A),
    panelRaised = Color(0xFF1C1F28),
    line = Color(0xFF2E3442),
    amber = Color(0xFFFFB000),
    amberDim = Color(0xFF8A5A00),
    rec = Color(0xFFFF3B30),
    text = Color(0xFFF2F4F8),
    muted = Color(0xFF8B93A7),
    rubber = Color(0xFF181B22),
    cell = Color(0xFF0C0E12),
    playhead = Color(0x33FFB000),
    local = Color(0xFF3DDC97),
)

val padAccents = listOf(
    Color(0xFFFF9F1C),
    Color(0xFF3DDC97),
    Color(0xFF2EE6FF),
    Color(0xFFC77DFF),
    Color(0xFFFFB000),
    Color(0xFF4C9AFF),
    Color(0xFF2EF2C5),
    Color(0xFFFF4FA3),
)

private val touchMetrics = ChassisMetrics(keyHeight = 48.dp, rowHeight = 40.dp, gap = 8.dp)
private val pointerMetrics = ChassisMetrics(keyHeight = 36.dp, rowHeight = 22.dp, gap = 8.dp)

val LocalChassisColors = staticCompositionLocalOf { amberColors }
val LocalFormFactor = staticCompositionLocalOf { FormFactor.Desktop }
val LocalChassisMetrics = staticCompositionLocalOf { pointerMetrics }
val LocalPadAccents = staticCompositionLocalOf { padAccents }

object Chassis {
    val void: Color @Composable get() = LocalChassisColors.current.void
    val panel: Color @Composable get() = LocalChassisColors.current.panel
    val panelRaised: Color @Composable get() = LocalChassisColors.current.panelRaised
    val line: Color @Composable get() = LocalChassisColors.current.line
    val amber: Color @Composable get() = LocalChassisColors.current.amber
    val amberDim: Color @Composable get() = LocalChassisColors.current.amberDim
    val rec: Color @Composable get() = LocalChassisColors.current.rec
    val text: Color @Composable get() = LocalChassisColors.current.text
    val muted: Color @Composable get() = LocalChassisColors.current.muted
    val rubber: Color @Composable get() = LocalChassisColors.current.rubber
    val cell: Color @Composable get() = LocalChassisColors.current.cell
    val playhead: Color @Composable get() = LocalChassisColors.current.playhead
    val local: Color @Composable get() = LocalChassisColors.current.local
}

fun colorsFor(look: ChassisLook): ChassisColors = when (look) {
    ChassisLook.Amber -> amberColors
    ChassisLook.Signal -> signalColors
}

@Composable
fun padAccent(index: Int): Color {
    val accents = LocalPadAccents.current
    return accents[index.mod(accents.size)]
}

@Composable
fun ChassisTheme(
    look: ChassisLook = ChassisLook.Amber,
    touchForced: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = colorsFor(look)
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.void)) {
        val form = when {
            maxWidth < 720.dp -> FormFactor.Phone
            maxWidth < 1100.dp -> FormFactor.Tablet
            else -> FormFactor.Desktop
        }
        val touch = touchForced || form != FormFactor.Desktop
        CompositionLocalProvider(
            LocalChassisColors provides colors,
            LocalFormFactor provides form,
            LocalChassisMetrics provides if (touch) touchMetrics else pointerMetrics,
            LocalPadAccents provides padAccents,
        ) {
            content()
        }
    }
}

@Composable
fun ChassisKey(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color? = null,
) {
    val metrics = LocalChassisMetrics.current
    val color = activeColor ?: Chassis.amber
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier
            .height(metrics.keyHeight)
            .widthIn(min = metrics.keyHeight)
            .clip(shape)
            .background(if (active) color.copy(alpha = 0.18f) else Chassis.panelRaised)
            .border(1.dp, if (active) color else Chassis.line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (active) color else Chassis.text,
            fontSize = if (metrics.keyHeight >= 48.dp) 13.sp else 11.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

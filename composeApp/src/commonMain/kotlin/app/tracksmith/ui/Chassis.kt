package app.tracksmith.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val TooltipPause = 400L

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
    void = Color(0xFF070708),
    panel = Color(0xFF121214),
    panelRaised = Color(0xFF1C1C20),
    line = Color(0xFF2C2C34),
    amber = Color(0xFFFFC14D),
    amberDim = Color(0xFF8A6420),
    rec = Color(0xFFFF4D3A),
    text = Color(0xFFF4F4F6),
    muted = Color(0xFF8E8E9A),
    rubber = Color(0xFF0E0E10),
    cell = Color(0xFF0C0C0E),
    playhead = Color(0x2EFFC14D),
    local = Color(0xFF3DDC97),
)

private val signalColors = ChassisColors(
    void = Color(0xFF06070C),
    panel = Color(0xFF10131C),
    panelRaised = Color(0xFF181C28),
    line = Color(0xFF2A3144),
    amber = Color(0xFF6AE4FF),
    amberDim = Color(0xFF1C6C80),
    rec = Color(0xFFFF4D6A),
    text = Color(0xFFF4F7FB),
    muted = Color(0xFF8B93A7),
    rubber = Color(0xFF0C0E14),
    cell = Color(0xFF0A0C12),
    playhead = Color(0x2E6AE4FF),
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
private val pointerMetrics = ChassisMetrics(keyHeight = 40.dp, rowHeight = 28.dp, gap = 8.dp)

val LocalChassisColors = staticCompositionLocalOf { amberColors }
val LocalFormFactor = staticCompositionLocalOf { FormFactor.Desktop }
val LocalChassisMetrics = staticCompositionLocalOf { pointerMetrics }
val LocalPadAccents = staticCompositionLocalOf { padAccents }
val LocalTouch = staticCompositionLocalOf { false }

object ChassisType {
    val ui = FontFamily.SansSerif
    val cell = FontFamily.Monospace
}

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
        val touch = touchForced
        CompositionLocalProvider(
            LocalChassisColors provides colors,
            LocalFormFactor provides form,
            LocalChassisMetrics provides if (touch) touchMetrics else pointerMetrics,
            LocalPadAccents provides padAccents,
            LocalTouch provides touch,
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun ChassisTip(
    hint: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (hint.isBlank()) {
        Box(modifier) { content() }
        return
    }
    val state = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Job?>(null) }
    fun arm() {
        pending?.cancel()
        pending = scope.launch {
            delay(TooltipPause)
            state.show()
        }
    }
    fun clear() {
        pending?.cancel()
        pending = null
        state.dismiss()
    }
    BoxWithConstraints(modifier) {
        val bounds = if (constraints.hasFixedWidth) Modifier.fillMaxWidth() else Modifier.wrapContentWidth()
        val stature = if (constraints.hasFixedHeight) Modifier.fillMaxHeight() else Modifier.wrapContentHeight()
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = {
                PlainTooltip {
                    Text(hint, fontFamily = ChassisType.ui, fontSize = 12.sp)
                }
            },
            state = state,
            modifier = bounds
                .then(stature)
                .onPointerEvent(PointerEventType.Enter) { arm() }
                .onPointerEvent(PointerEventType.Exit) { clear() }
                .pointerInput(state) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (down.type != PointerType.Touch) return@awaitEachGesture
                        val released = withTimeoutOrNull(TooltipPause) { waitForUpOrCancellation() }
                        if (released != null) return@awaitEachGesture
                        val shown = scope.launch { state.show() }
                        waitForUpOrCancellation()
                        shown.cancel()
                        state.dismiss()
                    }
                },
            enableUserInput = false,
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
    hint: String = "",
    height: Dp? = null,
    icon: (@Composable (Color) -> Unit)? = null,
) {
    ChassisTip(hint, modifier) {
        BoxWithConstraints {
            val tight = constraints.hasBoundedWidth &&
                constraints.minWidth == constraints.maxWidth &&
                constraints.maxWidth > 0
            KeyFace(
                label = label,
                active = active,
                onClick = onClick,
                modifier = if (tight) Modifier.fillMaxWidth() else Modifier,
                activeColor = activeColor,
                tight = tight,
                height = height,
                icon = icon,
            )
        }
    }
}

@Composable
private fun KeyFace(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color? = null,
    tight: Boolean = false,
    height: Dp? = null,
    icon: (@Composable (Color) -> Unit)? = null,
) {
    val metrics = LocalChassisMetrics.current
    val compact = LocalFormFactor.current != FormFactor.Desktop
    val keyHeight = height ?: metrics.keyHeight
    val color = activeColor ?: Chassis.amber
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .height(keyHeight)
            .then(if (tight) Modifier else Modifier.widthIn(min = keyHeight))
            .clip(shape)
            .background(if (active) color.copy(alpha = 0.22f) else Chassis.panelRaised)
            .border(1.dp, if (active) color else Chassis.line, shape)
            .clickable(role = if (icon == null) null else Role.Button, onClick = onClick)
            .then(if (icon == null) Modifier else Modifier.semantics {
                contentDescription = label
                selected = active
            })
            .padding(horizontal = if (compact) 6.dp else 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val foreground = if (active) color else Chassis.text
        if (icon != null) {
            icon(foreground)
        } else {
            Text(
                text = label,
                color = foreground,
                fontSize = if (keyHeight >= 48.dp) 13.sp else 12.sp,
                fontFamily = ChassisType.ui,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ChassisMark(text: String, color: Color = Chassis.muted) {
    Text(
        text,
        color = color,
        fontFamily = ChassisType.ui,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 1.2.sp,
    )
}

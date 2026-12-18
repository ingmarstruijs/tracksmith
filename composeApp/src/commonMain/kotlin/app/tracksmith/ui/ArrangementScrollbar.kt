package app.tracksmith.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.wheelScrollHorizontally(state: ScrollState, fromVerticalWheel: Boolean = true): Modifier =
    onPointerEvent(PointerEventType.Scroll) { event ->
        for (change in event.changes) {
            val delta = change.scrollDelta
            if (change.isConsumed) continue
            val horizontal = when {
                delta.x != 0f -> delta.x
                fromVerticalWheel && delta.y != 0f -> delta.y
                else -> 0f
            }
            if (horizontal != 0f && state.dispatchRawDelta(horizontal * 40.dp.toPx()) != 0f) change.consume()
        }
    }

@Composable
internal fun ArrangementScrollbar(
    state: ScrollState,
    modifier: Modifier = Modifier,
    description: String = "Arrangement scrollbar",
) {
    val overflow = state.maxValue
    val viewport = state.viewportSize
    // maxValue is Int.MAX_VALUE until the scroll container has been measured.
    if (overflow !in 1 until Int.MAX_VALUE || viewport <= 0) return

    val touch = LocalTouch.current
    val minimumThumb = with(LocalDensity.current) { (if (touch) 48.dp else 28.dp).toPx() }
    val geometry = ScrollbarGeometry(viewport.toFloat(), overflow, minimumThumb)
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val dragging by interactions.collectIsDraggedAsState()
    val thumb = if (hovered || dragging) ScrollThumbHot else ScrollThumb
    val track = Chassis.void
    val dragState = rememberDraggableState { delta ->
        state.dispatchRawDelta(geometry.scrollDelta(delta))
    }

    Box(
        modifier.fillMaxWidth()
            .height(if (touch) 24.dp else 12.dp)
            .wheelScrollHorizontally(state)
            .hoverable(interactions)
            .pointerHoverIcon(PointerIcon.Hand)
            .draggable(dragState, Orientation.Horizontal, interactionSource = interactions)
            .pointerInput(state, geometry) {
                detectTapGestures { point ->
                    val left = geometry.thumbStart(state.value)
                    if (point.x !in left..(left + geometry.thumbWidth)) {
                        state.dispatchRawDelta(geometry.scrollAt(point.x) - state.value)
                    }
                }
            }
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(state.value.toFloat() / overflow, 0f..1f)
                setProgress { progress ->
                    state.dispatchRawDelta(progress.coerceIn(0f, 1f) * overflow - state.value) != 0f
                }
            }
            .drawBehind {
                val thickness = (if (touch) 9.dp else 6.dp).toPx()
                val top = (size.height - thickness) / 2
                val radius = CornerRadius(thickness / 2)
                drawRoundRect(track, Offset(0f, top), Size(size.width, thickness), radius)
                drawRoundRect(
                    thumb,
                    Offset(geometry.thumbStart(state.value), top),
                    Size(geometry.thumbWidth, thickness),
                    radius,
                )
            },
    )
}

private val ScrollThumb = Color(0xFF2A2A32)
private val ScrollThumbHot = Color(0xFF3E3E48)

internal data class ScrollbarGeometry(val viewport: Float, val overflow: Int, val minimumThumb: Float) {
    val thumbWidth = (viewport * (viewport / (viewport + overflow)))
        .coerceAtLeast(minimumThumb.coerceAtMost(viewport / 2))
    private val travel = viewport - thumbWidth

    fun thumbStart(scroll: Int): Float = travel * (scroll.toFloat() / overflow)

    fun scrollDelta(drag: Float): Float = if (travel > 0) drag / travel * overflow else 0f

    fun scrollAt(trackX: Float): Float = scrollDelta(trackX - thumbWidth / 2).coerceIn(0f, overflow.toFloat())
}

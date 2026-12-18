package app.tracksmith.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tracksmith.domain.CellFormat
import app.tracksmith.domain.PadMode
import app.tracksmith.domain.Track
import app.tracksmith.sequencer.Workstation
import app.tracksmith.sequencer.WorkstationState
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun PadBank(
    state: WorkstationState,
    workstation: Workstation,
    modifier: Modifier = Modifier,
    onCoproducer: (() -> Unit)? = null,
    onVocal: (() -> Unit)? = null,
) {
    Column(
        modifier
            .background(Chassis.panel)
            .border(1.dp, Chassis.line)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(
                "PADS",
                color = Chassis.muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                letterSpacing = 1.5.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onVocal != null) {
                    ChassisKey(label = "VOCAL", active = false, onClick = onVocal)
                }
                if (onCoproducer != null) {
                    ChassisKey(label = "ASK", active = false, onClick = onCoproducer)
                }
            }
        }
        Text(
            "VOCAL reads the wav on the current pad and writes a melody, a kick, a hat, a tone, and a chop. ASK is groove, extend, and lyric.",
            color = Chassis.muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            PadMode.entries.forEach { mode ->
                ChassisKey(
                    label = shortMode(mode),
                    active = state.padMode == mode,
                    onClick = { workstation.setPadMode(mode) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Text(
            padModeHelp(state.padMode),
            color = Chassis.text,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
        )
        if (state.padMode == PadMode.SIXTEEN_LEVELS) {
            Text(
                "SLOT",
                color = Chassis.muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                state.project.kit.forEachIndexed { index, voice ->
                    ChassisKey(
                        label = voice.short,
                        active = state.levelSlot == index,
                        onClick = { workstation.setLevelSlot(index) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Text(
                "C-4 across the pads",
                color = Chassis.muted,
                fontSize = 11.sp,
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(4 to 8, 0 to 4).forEach { (start, end) ->
                Row(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (index in start until end) {
                        Pad(
                            workstation = workstation,
                            state = state,
                            index = index,
                            onHit = { velocity -> workstation.hitPad(index, velocity) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Pad(
    workstation: Workstation,
    state: WorkstationState,
    index: Int,
    onHit: (Int) -> Unit,
    modifier: Modifier,
) {
    val lit = index in state.litPads
    val accent = padAccent(index)
    val shape = RoundedCornerShape(10.dp)
    val border = when {
        lit -> accent
        state.learning == "pad:$index" -> Chassis.amber
        state.capturing && state.armedMicSlot == index -> Chassis.rec
        state.padMode == PadMode.MIC_SAMPLE && state.armedMicSlot == index -> Chassis.rec
        state.padMode == PadMode.PATTERN_TRIG && state.project.activePattern == index -> accent
        state.padMode == PadMode.PATTERN_TRIG && state.pendingPattern == index -> Chassis.amberDim
        else -> accent.copy(alpha = 0.7f)
    }
    Column(
        modifier
            .clip(shape)
            .background(if (lit) accent else accent.copy(alpha = 0.16f))
            .border(2.dp, border, shape)
            .semantics { contentDescription = "Pad ${index + 1}" }
            .wavDrop { name, bytes ->
                workstation.setCursor(index, state.cursorRow)
                workstation.loadWav(name, bytes)
            }
            .pointerInput(index) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val height = size.height.coerceAtLeast(1)
                    val fraction = (down.position.y / height).coerceIn(0f, 1f)
                    val velocity = (40 + fraction * 87).toInt().coerceIn(1, 127)
                    if (currentEvent.buttons.isSecondaryPressed) {
                        workstation.learnPad(index)
                        waitForUpOrCancellation()
                        return@awaitEachGesture
                    }
                    val released = withTimeoutOrNull(450) { waitForUpOrCancellation() }
                    if (released == null) {
                        workstation.inspectPad(index)
                        waitForUpOrCancellation()
                    } else {
                        onHit(velocity)
                    }
                }
            }
            .padding(8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PadMark(index = index, color = if (lit) Chassis.void else accent)
        Text(
            padTitle(state, index),
            color = if (lit) Chassis.void else Chassis.text,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            maxLines = 1,
        )
        Text(
            padCaption(state, index),
            color = if (lit) Chassis.void else Chassis.muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PadMark(index: Int, color: Color) {
    Canvas(Modifier.size(36.dp)) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        when (index) {
            0 -> drawCircle(color, radius = r * 0.72f, center = c)
            1 -> {
                drawCircle(color, radius = r * 0.85f, center = c, style = Stroke(width = 3f))
                drawCircle(color, radius = r * 0.28f, center = c)
            }
            2 -> drawLine(color, Offset(4f, c.y), Offset(size.width - 4f, c.y), strokeWidth = 4f, cap = StrokeCap.Round)
            3 -> drawCircle(color, radius = r * 0.45f, center = Offset(c.x, c.y + 4f))
            4 -> drawCircle(color, radius = r * 0.55f, center = c)
            5 -> drawLine(color, Offset(c.x, 4f), Offset(c.x, size.height - 4f), strokeWidth = 4f, cap = StrokeCap.Round)
            6 -> drawCircle(color, radius = r * 0.7f, center = c, style = Stroke(width = 4f))
            else -> drawCircle(color, radius = r * 0.9f, center = c, style = Stroke(width = 2f))
        }
    }
}

private fun padModeHelp(mode: PadMode): String = when (mode) {
    PadMode.DRUM_KIT -> "DRUM: each pad is one kit sound. REC writes it in that pad's column."
    PadMode.SIXTEEN_LEVELS -> "LEVELS: one sound, eight pitches from C-4 up. Pick the sound, then play."
    PadMode.PATTERN_TRIG -> "TRIG: pad 01 jumps to slot 01. While playing, the jump waits for the next row."
    PadMode.MIC_SAMPLE -> "MIC: tap a pad to record. Tap the same pad again to keep the take."
}

private fun shortMode(mode: PadMode): String = when (mode) {
    PadMode.DRUM_KIT -> "DRUM"
    PadMode.SIXTEEN_LEVELS -> "LEVELS"
    PadMode.PATTERN_TRIG -> "TRIG"
    PadMode.MIC_SAMPLE -> "MIC"
}

private fun padTitle(state: WorkstationState, index: Int): String = when (state.padMode) {
    PadMode.DRUM_KIT -> "%02d  %s".format(index + 1, state.project.kit[index].short)
    PadMode.SIXTEEN_LEVELS -> CellFormat.formatPitch(Track.DRUM_PITCH + index)
    PadMode.PATTERN_TRIG -> "SLOT %02d".format(index + 1)
    PadMode.MIC_SAMPLE -> "%02d".format(index + 1)
}

private fun padCaption(state: WorkstationState, index: Int): String = when (state.padMode) {
    PadMode.DRUM_KIT -> state.project.slotSamples.find { it.slot == index }?.name ?: "808 · drop wav"
    PadMode.SIXTEEN_LEVELS -> "one pitch of the chosen sound"
    PadMode.PATTERN_TRIG -> "jump to this slot"
    PadMode.MIC_SAMPLE -> when {
        state.capturing && state.armedMicSlot == index -> "REC"
        state.armedMicSlot == index -> "ARMED"
        else -> "ARM"
    }
}

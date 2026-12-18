package app.tracksmith.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
                    ChassisKey(label = "AI", active = false, onClick = onCoproducer)
                }
            }
        }
        PadMode.entries.chunked(2).forEach { rowModes ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowModes.forEach { mode ->
                    ChassisKey(
                        label = mode.label,
                        active = state.padMode == mode,
                        onClick = { workstation.setPadMode(mode) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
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
        if (state.padMode == PadMode.MIC_SAMPLE) {
            Text(
                "Arm a slot to receive the microphone.",
                color = Chassis.muted,
                fontSize = 11.sp,
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(2) { row ->
                Row(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(4) { column ->
                        val index = row * 4 + column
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
                        workstation.learnPad(index)
                        waitForUpOrCancellation()
                    } else {
                        onHit(velocity)
                    }
                }
            }
            .padding(8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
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

private fun padTitle(state: WorkstationState, index: Int): String = when (state.padMode) {
    PadMode.DRUM_KIT -> state.project.kit[index].short
    PadMode.SIXTEEN_LEVELS -> CellFormat.formatPitch(Track.DRUM_PITCH + index)
    PadMode.PATTERN_TRIG -> "%02d".format(index + 1)
    PadMode.MIC_SAMPLE -> "%02d".format(index + 1)
}

private fun padCaption(state: WorkstationState, index: Int): String = when (state.padMode) {
    PadMode.DRUM_KIT -> state.project.slotSamples.find { it.slot == index }?.name
        ?: state.project.kit[index].label
    PadMode.SIXTEEN_LEVELS -> "LVL"
    PadMode.PATTERN_TRIG -> "PTN"
    PadMode.MIC_SAMPLE -> when {
        state.capturing && state.armedMicSlot == index -> "REC"
        state.armedMicSlot == index -> "ARMED"
        else -> "ARM"
    }
}

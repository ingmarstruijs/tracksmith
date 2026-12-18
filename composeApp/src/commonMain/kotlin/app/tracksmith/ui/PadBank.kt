package app.tracksmith.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Color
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
    showTarget: Boolean = false,
) {
    val deck = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(deck)
            .background(Chassis.panel)
            .border(1.dp, Chassis.line, deck)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            ChassisMark("PADS")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onVocal != null) {
                    ChassisKey(
                        label = "VOCAL",
                        active = false,
                        onClick = onVocal,
                        hint = "Reads this pad and writes a melody on the next empty lane.",
                    )
                }
                if (onCoproducer != null) {
                    ChassisKey(label = "ASK", active = false, onClick = onCoproducer, hint = "Opens the command line.")
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            PadMode.entries.forEach { mode ->
                ChassisKey(
                    label = shortMode(mode),
                    active = state.padMode == mode,
                    onClick = { workstation.setPadMode(mode) },
                    modifier = Modifier.weight(1f),
                    hint = padModeHelp(mode),
                )
            }
        }
        Text(
            padModeHelp(state.padMode),
            color = Chassis.muted,
            fontFamily = ChassisType.ui,
            fontSize = 13.sp,
        )
        MicStrip(state)
        if (state.padMode == PadMode.SIXTEEN_LEVELS) {
            Text(
                "SLOT",
                color = Chassis.muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(4 until 8, 0 until 4).forEach { range ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        range.forEach { index ->
                            ChassisKey(
                                label = state.project.kit[index].short,
                                active = state.levelSlot == index,
                                onClick = { workstation.setLevelSlot(index) },
                                modifier = Modifier.weight(1f),
                                hint = "Sixteen levels of ${state.project.kit[index].short}.",
                            )
                        }
                    }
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
            val landing = if (state.padMode == PadMode.SIXTEEN_LEVELS) state.levelSlot else state.cursorChannel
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
                            targeted = showTarget && index == landing,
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
    targeted: Boolean,
    onHit: (Int) -> Unit,
    modifier: Modifier,
) {
    val lit = index in state.litPads
    val accent = padAccent(index)
    val shape = RoundedCornerShape(16.dp)
    val border = when {
        lit -> accent
        targeted -> Chassis.amber
        state.learning == "pad:$index" -> Chassis.amber
        state.capturing && state.armedMicSlot == index -> Chassis.rec
        state.padMode == PadMode.MIC_SAMPLE && state.armedMicSlot == index -> Chassis.rec
        state.padMode == PadMode.PATTERN_TRIG && state.project.activePattern == index -> accent
        state.padMode == PadMode.PATTERN_TRIG && state.pendingPattern == index -> Chassis.amberDim
        else -> accent.copy(alpha = 0.7f)
    }
    ChassisTip(padHint(state, index), modifier) {
    Column(
        Modifier
            .fillMaxSize()
            .clip(shape)
            .background(if (lit) accent else Chassis.panelRaised)
            .border(if (targeted && !lit) 2.dp else 1.dp, border, shape)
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
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(if (lit) Chassis.void.copy(alpha = 0.35f) else accent),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "%02d".format(index + 1),
                modifier = Modifier.padding(top = 8.dp),
                color = if (lit) Chassis.void.copy(alpha = 0.7f) else accent,
                fontFamily = ChassisType.ui,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
            )
            Text(
                padTitle(state, index),
                color = if (lit) Chassis.void else Chassis.text,
                fontFamily = ChassisType.ui,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                maxLines = 1,
            )
            Text(
                padCaption(state, index),
                color = if (lit) Chassis.void.copy(alpha = 0.75f) else Chassis.muted,
                fontFamily = ChassisType.ui,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    }
}

private fun padHint(state: WorkstationState, index: Int): String = when (state.padMode) {
    PadMode.MIC_SAMPLE -> "Pad ${index + 1}. Tap to record. Tap again to keep the take."
    PadMode.PATTERN_TRIG -> "Pad ${index + 1} loads pattern ${index + 1}."
    PadMode.SIXTEEN_LEVELS -> "Pad ${index + 1} plays ${state.project.kit[state.levelSlot].short} at one level."
    PadMode.DRUM_KIT -> "Pad ${index + 1}, ${state.project.kit[index].short}. A tap plays it. Hold reads the sample."
}

@Composable
private fun MicStrip(state: WorkstationState) {
    val listening = state.padMode == PadMode.MIC_SAMPLE
    val hot = listening && state.micLevel > 0.92f
    val bar = when {
        hot -> Chassis.rec
        listening && state.micOpen -> Chassis.local
        else -> Chassis.line
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                when {
                    listening && state.micOpen -> state.micName
                    listening -> "No microphone"
                    else -> "Open MIC for the microphone and its level"
                },
                color = if (listening && !state.micOpen) Chassis.rec else Chassis.text,
                fontFamily = ChassisType.ui,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (listening && state.capturing) {
                Text("REC", color = Chassis.rec, fontFamily = ChassisType.ui, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(Chassis.void),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(if (listening) state.micLevel.coerceIn(0f, 1f) else 0f)
                    .fillMaxHeight()
                    .background(bar),
            )
        }
    }
}

private fun padModeHelp(mode: PadMode): String = when (mode) {
    PadMode.DRUM_KIT -> "DRUM: each pad is one kit sound. REC writes it in that pad's column."
    PadMode.SIXTEEN_LEVELS -> "LEVELS: one sound, eight pitches from C-4 up. Pick the sound, then play."
    PadMode.PATTERN_TRIG -> "TRIG: pad 01 jumps to slot 01. While playing, the jump waits for the next row."
    PadMode.MIC_SAMPLE -> "MIC: the bar above is the mic level. Tap a pad to record. Tap it again to keep the take."
}

private fun shortMode(mode: PadMode): String = when (mode) {
    PadMode.DRUM_KIT -> "DRUM"
    PadMode.SIXTEEN_LEVELS -> "LEVELS"
    PadMode.PATTERN_TRIG -> "TRIG"
    PadMode.MIC_SAMPLE -> "MIC"
}

private fun padTitle(state: WorkstationState, index: Int): String = when (state.padMode) {
    PadMode.DRUM_KIT -> state.project.kit[index].short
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

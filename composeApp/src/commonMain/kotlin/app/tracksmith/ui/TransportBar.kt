package app.tracksmith.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tracksmith.domain.PadMode
import app.tracksmith.domain.Track
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import app.tracksmith.persist.ProjectStore
import kotlinx.coroutines.launch
import app.tracksmith.sequencer.Workstation
import app.tracksmith.sequencer.WorkstationState

@Composable
fun TransportBar(
    state: WorkstationState,
    workstation: Workstation,
    store: ProjectStore,
) {
    val scope = rememberCoroutineScope()
    val wavPicker = rememberFilePickerLauncher(
        type = FileKitType.File("wav"),
    ) { file ->
        if (file == null) return@rememberFilePickerLauncher
        scope.launch {
            val bytes = runCatching { file.readBytes() }.getOrNull()
            if (bytes == null) workstation.setStatus("WAV read failed")
            else workstation.loadWav(file.name, bytes)
        }
    }
    val slot = if (state.padMode == PadMode.SIXTEEN_LEVELS) state.levelSlot else state.cursorChannel
    val cutoff = state.project.slotSamples.find { it.slot == slot }?.cutoff ?: 127
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "TRACKSMITH",
            color = Chassis.amber,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            letterSpacing = 2.sp,
        )
        ChassisKey(
            label = "PLAY",
            active = state.playing,
            onClick = { if (state.playing) workstation.stop() else workstation.play() },
        )
        ChassisKey(label = "STOP", active = false, onClick = workstation::stop)
        ChassisKey(
            label = "REC",
            active = state.recording,
            onClick = workstation::toggleRecord,
            activeColor = Chassis.rec,
        )
        Text("BPM", color = Chassis.muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        BpmField(bpm = state.project.bpm, onCommit = workstation::setBpm)
        ChassisKey(label = "-", active = false, onClick = { workstation.setBpm(state.project.bpm - 1) })
        ChassisKey(label = "+", active = false, onClick = { workstation.setBpm(state.project.bpm + 1) })
        Text("LEN", color = Chassis.muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        Track.LENGTHS.sorted().forEach { rows ->
            ChassisKey(
                label = rows.toString(),
                active = state.project.patternLength == rows,
                onClick = { workstation.setPatternLength(rows) },
            )
        }
        Text("PTN", color = Chassis.muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        repeat(Track.PATTERNS) { index ->
            val pending = state.pendingPattern == index
            val active = state.project.activePattern == index
            ChassisKey(
                label = "%02d".format(index + 1),
                active = active || pending,
                activeColor = if (pending && !active) Chassis.amberDim else Chassis.amber,
                onClick = { workstation.requestPattern(index) },
            )
        }
        Text("OCT", color = Chassis.muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        ChassisKey(label = "-", active = false, onClick = { workstation.nudgeOctave(-1) })
        Text(
            state.octave.toString(),
            color = Chassis.text,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
        )
        ChassisKey(label = "+", active = false, onClick = { workstation.nudgeOctave(1) })
        Spacer(Modifier.width(8.dp))
        ChassisKey(label = "WAV", active = false, onClick = { wavPicker.launch() })
        ChassisKey(label = "MIDI", active = false, onClick = workstation::cycleMidi)
        ChassisKey(label = "SYNC", active = false, onClick = workstation::syncHardware)
        ChassisKey(label = "LEARN", active = state.learning != null, onClick = { workstation.learn("cutoff") })
        ChassisKey(label = "CUT-", active = false, onClick = { workstation.setCutoff(cutoff - 8) })
        Text(
            cutoff.toString(),
            color = Chassis.text,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
        )
        ChassisKey(label = "CUT+", active = false, onClick = { workstation.setCutoff(cutoff + 8) })
        ChassisKey(label = "SAVE", active = false, onClick = { save(workstation, store) })
        ChassisKey(label = "OPEN", active = false, onClick = { open(workstation, store) })
    }
}

@Composable
private fun BpmField(bpm: Int, onCommit: (Int) -> Unit) {
    var text by remember(bpm) { mutableStateOf(bpm.toString()) }
    BasicTextField(
        value = text,
        onValueChange = { next ->
            if (next.length <= 3 && next.all { it.isDigit() }) text = next
        },
        singleLine = true,
        textStyle = TextStyle(
            color = Chassis.text,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
        ),
        cursorBrush = SolidColor(Chassis.amber),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(
            onDone = {
                val value = text.toIntOrNull()
                if (value == null) text = bpm.toString() else onCommit(value)
            },
        ),
        modifier = Modifier
            .width(64.dp)
            .border(1.dp, Chassis.line)
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .onFocusChanged { focus ->
                if (!focus.isFocused) {
                    val value = text.toIntOrNull()
                    if (value == null) text = bpm.toString() else onCommit(value)
                }
            },
    )
}

private fun save(workstation: Workstation, store: ProjectStore) {
    runCatching { store.save(workstation.state.value.project) }
        .onSuccess { path ->
            workstation.setStatus(if (path == null) "Save cancelled" else "Saved $path")
        }
        .onFailure { error ->
            workstation.setStatus(error.message ?: "Save failed")
        }
}

private fun open(workstation: Workstation, store: ProjectStore) {
    runCatching { store.open() }
        .onSuccess { project ->
            if (project == null) workstation.setStatus("Open cancelled")
            else workstation.replaceProject(project)
        }
        .onFailure { error ->
            workstation.setStatus(error.message ?: "Open failed")
        }
}

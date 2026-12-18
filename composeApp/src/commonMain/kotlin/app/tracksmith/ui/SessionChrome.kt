package app.tracksmith.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tracksmith.domain.Project
import app.tracksmith.domain.Track
import app.tracksmith.handoff.ProjectHandoff
import app.tracksmith.persist.BenchCode
import app.tracksmith.persist.ProjectCodec
import app.tracksmith.persist.ProjectStore
import app.tracksmith.sequencer.Workstation
import app.tracksmith.sequencer.WorkstationState
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.launch

class ProjectDoors(
    val save: () -> Unit,
    val open: () -> Unit,
    val carry: () -> Unit,
    val catch: () -> Unit,
    val wav: () -> Unit,
)

@Composable
fun rememberProjectDoors(
    workstation: Workstation,
    store: ProjectStore,
    handoff: ProjectHandoff,
): ProjectDoors {
    val scope = rememberCoroutineScope()
    val wavPicker = rememberFilePickerLauncher(type = FileKitType.File("wav")) { file ->
        if (file == null) return@rememberFilePickerLauncher
        scope.launch {
            val bytes = runCatching { file.readBytes() }.getOrNull()
            if (bytes == null) workstation.setStatus("WAV read failed")
            else workstation.loadWav(file.name, bytes)
        }
    }
    val tsmPicker = rememberFilePickerLauncher(type = FileKitType.File("tsm")) { file ->
        if (file == null) {
            workstation.setStatus("Catch cancelled")
            return@rememberFilePickerLauncher
        }
        scope.launch {
            val text = runCatching { file.readBytes().decodeToString() }.getOrNull()
            val project = text?.let { runCatching { ProjectCodec.decode(it) }.getOrNull() }
            if (project == null) {
                workstation.setStatus("Not a .tsm")
                return@launch
            }
            workstation.replaceProject(project)
            val kept = runCatching { store.writeLocal(project) }.getOrNull()
            val where = if (kept.isNullOrBlank()) "" else " Kept $kept."
            workstation.setStatus("Caught bench ${BenchCode.of(project)}.$where")
        }
    }
    return remember(workstation, store, handoff, wavPicker, tsmPicker) {
        ProjectDoors(
            save = { saveProject(workstation, store) },
            open = { openProject(workstation, store) },
            carry = { carryProject(workstation, handoff) },
            catch = { tsmPicker.launch() },
            wav = { wavPicker.launch() },
        )
    }
}

private fun saveProject(workstation: Workstation, store: ProjectStore) {
    runCatching { store.save(workstation.state.value.project) }
        .onSuccess { path ->
            workstation.setStatus(if (path == null) "Save cancelled" else "Saved $path")
        }
        .onFailure { error -> workstation.setStatus(error.message ?: "Save failed") }
}

private fun openProject(workstation: Workstation, store: ProjectStore) {
    runCatching { store.open() }
        .onSuccess { project ->
            if (project == null) workstation.setStatus("Open cancelled")
            else workstation.replaceProject(project)
        }
        .onFailure { error -> workstation.setStatus(error.message ?: "Open failed") }
}

private fun carryProject(workstation: Workstation, handoff: ProjectHandoff) {
    val project = workstation.state.value.project
    val bytes = ProjectCodec.encode(project).encodeToByteArray()
    val code = BenchCode.of(project)
    val stem = project.name.filter { it.isLetterOrDigit() || it == '-' || it == ' ' }.trim().ifBlank { "project" }
    val result = runCatching { handoff.carry("$stem.tsm", bytes) }.getOrElse { error ->
        error.message ?: "Carry failed"
    }
    workstation.setStatus("Bench $code. $result")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransportCluster(
    state: WorkstationState,
    workstation: Workstation,
    showPlay: Boolean,
    showPatterns: Boolean,
    showStop: Boolean = true,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showPlay) {
            ChassisKey(
                label = if (state.playing) "STOP" else "PLAY",
                active = state.playing,
                onClick = { if (state.playing) workstation.stop() else workstation.play() },
            )
            if (showStop) {
                ChassisKey(label = "STOP", active = false, onClick = workstation::stop)
            }
            ChassisKey(
                label = "REC",
                active = state.recording,
                onClick = workstation::toggleRecord,
                activeColor = Chassis.rec,
            )
            Text("BPM", color = Chassis.muted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            BpmField(bpm = state.project.bpm, onCommit = workstation::setBpm)
            ChassisKey(label = "-", active = false, onClick = { workstation.setBpm(state.project.bpm - 1) })
            ChassisKey(label = "+", active = false, onClick = { workstation.setBpm(state.project.bpm + 1) })
        }
        if (showPatterns) {
            Text("LEN", color = Chassis.muted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            Track.LENGTHS.sorted().forEach { rows ->
                ChassisKey(
                    label = rows.toString(),
                    active = state.project.patternLength == rows,
                    onClick = { workstation.setPatternLength(rows) },
                )
            }
            Text("SLOT", color = Chassis.muted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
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
        }
    }
}

@Composable
private fun BpmField(bpm: Int, onCommit: (Int) -> Unit) {
    var text by remember(bpm) { mutableStateOf(bpm.toString()) }
    var armed by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = text,
        onValueChange = { next ->
            if (next.length <= 3 && next.all { it.isDigit() }) text = next
        },
        modifier = Modifier
            .width(88.dp)
            .onFocusChanged { focus ->
                if (focus.isFocused) {
                    armed = true
                } else if (armed) {
                    armed = false
                    val value = text.toIntOrNull()
                    if (value == null) text = bpm.toString() else onCommit(value)
                }
            },
        singleLine = true,
        textStyle = TextStyle(color = Chassis.text, fontFamily = FontFamily.Monospace, fontSize = 16.sp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            val value = text.toIntOrNull()
            if (value == null) text = bpm.toString() else onCommit(value)
        }),
        colors = fieldColors(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolDock(
    state: WorkstationState,
    workstation: Workstation,
    doors: ProjectDoors,
    showTransportExtras: Boolean,
    onPalette: () -> Unit,
    onHelp: () -> Unit,
) {
    val slot = if (state.padMode == app.tracksmith.domain.PadMode.SIXTEEN_LEVELS) {
        state.levelSlot
    } else {
        state.cursorChannel
    }
    val cutoff = state.project.slotSamples.find { it.slot == slot }?.cutoff ?: 127
    var lyric by remember { mutableStateOf("") }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Chassis.panel)
            .border(1.dp, Chassis.line)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DockBand(
            title = "MAKE",
            hint = "VOCAL turns the wav on this pad into a melody and new sounds. RHYTHM repeats that pad. ASK drafts a groove, an extension, or lyrics.",
        ) {
            ChassisKey(label = "VOCAL", active = false, onClick = {
                applyAccelerator("vocal", workstation, doors.asEffects())
            })
            ChassisKey(label = "RHYTHM", active = state.suggestRhythm, onClick = workstation::pullRhythm)
            ChassisKey(label = "GROOVE", active = false, onClick = {
                applyAccelerator("humanize", workstation, doors.asEffects())
            })
            ChassisKey(label = "EXTEND", active = false, onClick = {
                applyAccelerator("extend", workstation, doors.asEffects())
            })
            ChassisKey(label = "ASK", active = false, onClick = onPalette)
            ChassisKey(label = "UNDO", active = false, onClick = { applyAccelerator("undo", workstation, doors.asEffects()) })
            OutlinedTextField(
                value = lyric,
                onValueChange = { lyric = it },
                modifier = Modifier.width(220.dp),
                singleLine = true,
                textStyle = TextStyle(color = Chassis.text, fontFamily = FontFamily.Monospace, fontSize = 14.sp),
                placeholder = { Text("lyric, then Enter", color = Chassis.muted, fontFamily = FontFamily.Monospace) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    applyAccelerator("lyric $lyric", workstation, doors.asEffects())
                }),
                colors = fieldColors(),
            )
        }
        DockBand(
            title = "FILE",
            hint = "WAV loads onto the pad under the cursor. You can also drop a wav onto a pad. SAVE and OPEN stay on this machine.",
        ) {
            ChassisKey(label = "WAV", active = false, onClick = doors.wav)
            ChassisKey(label = "SAVE", active = false, onClick = doors.save)
            ChassisKey(label = "OPEN", active = false, onClick = doors.open)
            ChassisKey(label = "CARRY", active = false, onClick = doors.carry)
            ChassisKey(label = "CATCH", active = false, onClick = doors.catch)
            Text(
                "BENCH ${BenchCode.of(state.project)}",
                color = Chassis.amber,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        if (showTransportExtras) {
            DockBand(
                title = "HARDWARE",
                hint = "K1 cutoff, K2 level, K3 tune and K4 decay shape the selected pad. K5 tempo, K6 swing, K7 delay, K8 drive.",
            ) {
                ChassisKey(label = "MIDI", active = false, onClick = workstation::cycleMidi)
                ChassisKey(label = "SYNC", active = false, onClick = workstation::syncHardware)
                ChassisKey(
                    label = "LEARN",
                    active = state.learning != null,
                    onClick = { workstation.learn("cutoff") },
                )
                ChassisKey(label = "CUT-", active = false, onClick = { workstation.setCutoff(cutoff - 8) })
                Text(cutoff.toString(), color = Chassis.text, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
                ChassisKey(label = "CUT+", active = false, onClick = { workstation.setCutoff(cutoff + 8) })
                Text("OCT ${state.octave}", color = Chassis.muted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                ChassisKey(label = "OCT-", active = false, onClick = { workstation.nudgeOctave(-1) })
                ChassisKey(label = "OCT+", active = false, onClick = { workstation.nudgeOctave(1) })
                ChassisKey(label = "HELP", active = false, onClick = onHelp)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DockBand(
    title: String,
    hint: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = Chassis.amber, fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 1.sp)
        Text(hint, color = Chassis.muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}

private fun ProjectDoors.asEffects() = AcceleratorEffects(
    setLook = {},
    setTouch = {},
    setPage = {},
    save = save,
    open = open,
    carry = carry,
    catch = catch,
    wav = wav,
)

@Composable
fun ThemeKeys(look: ChassisLook, onLook: (ChassisLook) -> Unit) {
    ChassisKey(
        label = "AMBER",
        active = look == ChassisLook.Amber,
        onClick = { onLook(ChassisLook.Amber) },
    )
    ChassisKey(
        label = "SIGNAL",
        active = look == ChassisLook.Signal,
        onClick = { onLook(ChassisLook.Signal) },
    )
}

fun Project.benchLabel(): String = name.ifBlank { "Untitled" }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SongStrip(state: WorkstationState, workstation: Workstation) {
    val chain = state.project.chain
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "SONG is the bar order. Each chip is one bar of a SLOT. SLOT 01–08 are the patterns you edit. NEW starts empty.",
            color = Chassis.muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
        )
        if (chain.isEmpty()) {
            Text(
                "This song has no order yet, so the slot on screen loops.",
                color = Chassis.muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
            )
            ChassisKey(label = "NEW", active = false, onClick = workstation::newSong)
            return
        }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            "ORDER",
            color = Chassis.muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 10.dp, end = 2.dp),
        )
        ChassisKey(label = "NEW", active = false, onClick = workstation::newSong)
        chain.forEachIndexed { step, pattern ->
            val current = state.chainStep == step && state.project.activePattern == pattern
            ChassisKey(
                label = state.project.patterns[pattern].name,
                active = current,
                onClick = { workstation.requestChainStep(step) },
            )
        }
    }
    }
}

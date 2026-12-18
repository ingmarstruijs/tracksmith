package app.tracksmith.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tracksmith.domain.PadMode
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
                label = "PLAY",
                active = state.playing || state.chooseArrangement,
                onClick = { if (state.playing) workstation.restart() else workstation.requestPlay() },
            )
            if (state.chooseArrangement) {
                state.project.arrangements.forEachIndexed { index, item ->
                    ChassisKey(
                        label = item.name,
                        active = index == state.project.arrangement,
                        onClick = { workstation.playArrangement(index) },
                    )
                }
                ChassisKey(label = "CANCEL", active = false, onClick = workstation::dismissArrangementChoice)
            }
            if (showStop) {
                ChassisKey(label = "STOP", active = false, onClick = workstation::stop)
            } else if (state.playing) {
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
            MpkSlots(state, workstation)
        }
    }
}

@Composable
private fun MpkSlots(state: WorkstationState, workstation: Workstation) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("SLOT", color = Chassis.muted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        listOf(4 until 8, 0 until 4).forEach { range ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                range.forEach { index ->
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
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
            .background(Chassis.panel)
            .border(1.dp, Chassis.line, androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
            .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SampleLanding(state)
        SelectionProposal(state, workstation, Modifier.fillMaxWidth())
        DockBand(
            title = "MAKE",
            hint = "Each key uses the pad named above.",
        ) {
            var prompt by remember { mutableStateOf("tight kick") }
            Column(Modifier.width(180.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = TextStyle(color = Chassis.text, fontFamily = ChassisType.ui, fontSize = 14.sp),
                    placeholder = { Text("tight kick", color = Chassis.muted) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { workstation.forge(prompt) }),
                    colors = fieldColors(),
                )
                Text(
                    "Words for FORGE. Try tight kick, open hat, dark tom.",
                    color = Chassis.muted,
                    fontFamily = ChassisType.ui,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                )
            }
            JobKey("FORGE", "Builds that sound on this pad") { workstation.forge(prompt) }
            JobKey("VOCAL", "Reads this pad and writes a melody") {
                applyAccelerator("vocal", workstation, doors.asEffects())
            }
            JobKey("RHYTHM", "Puts this pad on the beats", active = state.suggestRhythm, onClick = workstation::pullRhythm)
            JobKey("GROOVE", "Pushes and pulls the velocities") {
                applyAccelerator("humanize", workstation, doors.asEffects())
            }
            JobKey("EXTEND", "Copies this slot into the next") {
                applyAccelerator("extend", workstation, doors.asEffects())
            }
            JobKey("ASK", "Opens the command line", onClick = onPalette)
            JobKey("UNDO", "Puts the last draft back") {
                applyAccelerator("undo", workstation, doors.asEffects())
            }
            Column(Modifier.width(220.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = lyric,
                    onValueChange = { lyric = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = TextStyle(color = Chassis.text, fontFamily = FontFamily.Monospace, fontSize = 14.sp),
                    placeholder = { Text("walk the line", color = Chassis.muted, fontFamily = FontFamily.Monospace) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        applyAccelerator("lyric $lyric", workstation, doors.asEffects())
                    }),
                    colors = fieldColors(),
                )
                Text(
                    "Enter writes one note per syllable, from the cursor.",
                    color = Chassis.muted,
                    fontFamily = ChassisType.ui,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                )
            }
        }
        DockBand(
            title = "FILE",
            hint = "Samples and the song stay on this machine. Dropping a wav on a pad does the same as WAV.",
        ) {
            JobKey("WAV", "Loads a sample onto this pad", onClick = doors.wav)
            JobKey("SAVE", "Writes the song file here", onClick = doors.save)
            JobKey("OPEN", "Reads a song file from here", onClick = doors.open)
            JobKey("CARRY", "Hands the file to another device", onClick = doors.carry)
            JobKey("CATCH", "Takes a file that arrived", onClick = doors.catch)
            Column(Modifier.width(112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "BENCH ${BenchCode.of(state.project)}",
                    color = Chassis.amber,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                )
                Text(
                    "Same code on both machines",
                    color = Chassis.muted,
                    fontFamily = ChassisType.ui,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        if (showTransportExtras) {
            DockBand(
                title = "HARDWARE",
                hint = "On the Mini, K1 cutoff, K2 level, K3 tune, K4 decay. K5 tempo, K6 swing, K7 delay, K8 drive.",
            ) {
                JobKey("MIDI", "Next MIDI input", onClick = workstation::cycleMidi)
                JobKey("SYNC", "Sends tempo, octave and knob names", onClick = workstation::syncHardware)
                JobKey("LEARN", "Move a knob to bind cutoff", active = state.learning != null) {
                    workstation.learn("cutoff")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        ChassisKey(label = "CUT-", active = false, onClick = { workstation.setCutoff(cutoff - 8) })
                        Text(cutoff.toString(), color = Chassis.text, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
                        ChassisKey(label = "CUT+", active = false, onClick = { workstation.setCutoff(cutoff + 8) })
                    }
                    Text(
                        "Filter on this pad",
                        color = Chassis.muted,
                        fontFamily = ChassisType.ui,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("OCT ${state.octave}", color = Chassis.muted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        ChassisKey(label = "OCT-", active = false, onClick = { workstation.nudgeOctave(-1) })
                        ChassisKey(label = "OCT+", active = false, onClick = { workstation.nudgeOctave(1) })
                    }
                    Text(
                        "Keybed octave, also on the Mini",
                        color = Chassis.muted,
                        fontFamily = ChassisType.ui,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                JobKey("HELP", "Opens this manual", onClick = onHelp)
            }
        }
    }
}

@Composable
private fun JobKey(
    label: String,
    job: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        Modifier.width(112.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ChassisKey(label = label, active = active, onClick = onClick, modifier = Modifier.fillMaxWidth())
        Text(
            job,
            color = Chassis.muted,
            fontFamily = ChassisType.ui,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            textAlign = TextAlign.Center,
        )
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
        ChassisMark(title, Chassis.amber)
        Text(hint, color = Chassis.muted, fontFamily = ChassisType.ui, fontSize = 12.sp)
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
fun SongStrip(state: WorkstationState, workstation: Workstation, onSave: () -> Unit) {
    val chain = state.project.chain
    val current = state.project.arrangements.getOrNull(state.project.arrangement)
    var name by remember(current?.name, state.project.arrangement) { mutableStateOf(current?.name ?: "Main") }
    val metrics = LocalChassisMetrics.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            ChassisMark("ARRANGEMENT")
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.width(160.dp),
                singleLine = true,
                textStyle = TextStyle(color = Chassis.text, fontFamily = ChassisType.ui, fontSize = 14.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { workstation.renameArrangement(name) }),
                colors = fieldColors(),
            )
            ChassisKey(label = "NEW", active = false, onClick = workstation::newArrangement)
            ChassisKey(label = "ADD", active = false, onClick = workstation::addBar)
            ChassisKey(label = "DROP", active = false, onClick = workstation::removeBar)
            ChassisKey(label = "SAVE", active = false, onClick = onSave)
        }
        Text(
            "Drag a bar to move it. + copies that bar. × removes it. ADD appends the slot on screen.",
            color = Chassis.muted,
            fontFamily = ChassisType.ui,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            Modifier
                .fillMaxWidth()
                .height(metrics.keyHeight)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            state.project.arrangements.forEachIndexed { index, item ->
                ChassisKey(
                    label = item.name,
                    active = index == state.project.arrangement,
                    onClick = { workstation.selectArrangement(index) },
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(metrics.keyHeight), contentAlignment = Alignment.CenterStart) {
            if (chain.isEmpty()) {
                Text(
                    "No bars yet, so the slot on screen loops.",
                    color = Chassis.muted,
                    fontFamily = ChassisType.ui,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                val bounds = remember { mutableStateMapOf<Int, Rect>() }
                var dragging by remember { mutableStateOf<Int?>(null) }
                var hover by remember { mutableStateOf<Int?>(null) }
                Row(
                    Modifier
                        .height(metrics.keyHeight)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    chain.forEachIndexed { step, pattern ->
                        val here = state.chainStep == step && state.project.activePattern == pattern
                        BarChip(
                            label = "${step + 1} ${state.project.patterns[pattern].name}",
                            active = here,
                            targeted = hover == step && dragging != null && dragging != step,
                            onOpen = { workstation.requestChainStep(step) },
                            onCopy = { workstation.duplicateBar(step) },
                            onRemove = { workstation.removeBar(step) },
                            onPlace = { bounds[step] = it },
                            onDrag = { point ->
                                dragging = step
                                hover = bounds.entries.firstOrNull { (_, rect) -> rect.contains(point) }?.key
                            },
                            onDrop = {
                                val target = hover
                                if (target != null && target != step) workstation.moveBar(step, target)
                                dragging = null
                                hover = null
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BarChip(
    label: String,
    active: Boolean,
    targeted: Boolean,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    onRemove: () -> Unit,
    onPlace: (Rect) -> Unit,
    onDrag: (Offset) -> Unit,
    onDrop: () -> Unit,
) {
    val metrics = LocalChassisMetrics.current
    val shape = RoundedCornerShape(10.dp)
    val color = if (targeted) Chassis.local else Chassis.amber
    var origin by remember { mutableStateOf(Offset.Zero) }
    val originNow = rememberUpdatedState(origin)
    val dragNow = rememberUpdatedState(onDrag)
    val dropNow = rememberUpdatedState(onDrop)
    Row(
        Modifier
            .height(metrics.keyHeight)
            .clip(shape)
            .background(if (active || targeted) color.copy(alpha = 0.22f) else Chassis.panelRaised)
            .border(1.dp, if (active || targeted) color else Chassis.line, shape)
            .onGloballyPositioned {
                origin = it.positionInRoot()
                onPlace(it.boundsInRoot())
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = if (active || targeted) color else Chassis.text,
            fontFamily = ChassisType.ui,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            maxLines = 1,
            modifier = Modifier
                .clickable(onClick = onOpen)
                .pointerInput(label) {
                    detectDragGestures(
                        onDrag = { change, _ -> dragNow.value(originNow.value + change.position) },
                        onDragEnd = { dropNow.value() },
                        onDragCancel = { dropNow.value() },
                    )
                }
                .padding(horizontal = 10.dp),
        )
        Text(
            "+",
            color = Chassis.muted,
            fontFamily = ChassisType.ui,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            modifier = Modifier.clickable(onClick = onCopy).padding(horizontal = 6.dp),
        )
        Text(
            "×",
            color = Chassis.muted,
            fontFamily = ChassisType.ui,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            modifier = Modifier.clickable(onClick = onRemove).padding(end = 8.dp),
        )
    }
}

@Composable
fun SampleLanding(state: WorkstationState) {
    val slot = if (state.padMode == PadMode.SIXTEEN_LEVELS) state.levelSlot else state.cursorChannel
    val voice = state.project.kit.getOrElse(slot) { state.project.kit.first() }
    val sample = state.project.slotSamples.find { it.slot == slot }?.name
    val pattern = state.project.patterns[state.project.activePattern].name
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Chassis.amber.copy(alpha = 0.14f))
            .border(1.dp, Chassis.amber, shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            (slot + 1).toString().padStart(2, '0'),
            color = Chassis.amber,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 32.sp,
        )
        Text(
            voice.short,
            color = Chassis.amber,
            fontFamily = ChassisType.ui,
            fontWeight = FontWeight.SemiBold,
            fontSize = 22.sp,
        )
        Column(Modifier.weight(1f)) {
            Text(
                "FORGE, WAV and RHYTHM land on this pad",
                color = Chassis.text,
                fontFamily = ChassisType.ui,
                fontSize = 13.sp,
            )
            Text(
                listOfNotNull(sample, "pattern $pattern").joinToString(" · "),
                color = Chassis.muted,
                fontFamily = ChassisType.ui,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
fun SelectionProposal(
    state: WorkstationState,
    workstation: Workstation,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val offer = state.selectionOffer() ?: return
    val from = state.project.kit.getOrElse(offer.channelStart) { state.project.kit.first() }.short
    val onto = state.project.kit.getOrNull(offer.melodyChannel)?.short
    val start = offer.rowStart.toString(16).uppercase().padStart(2, '0')
    val end = offer.rowEnd.toString(16).uppercase().padStart(2, '0')
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.then(
            if (compact) {
                Modifier
            } else {
                Modifier
                    .clip(shape)
                    .background(Chassis.panelRaised)
                    .border(1.dp, Chassis.line, shape)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            },
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "Rows $start–$end on $from",
            color = Chassis.text,
            fontFamily = ChassisType.ui,
            fontSize = if (compact) 12.sp else 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!compact) Spacer(Modifier.weight(1f))
        if (compact) {
            Text(
                "CONTINUE",
                color = Chassis.amber,
                fontFamily = ChassisType.ui,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                modifier = Modifier.clickable(onClick = workstation::continueSelection),
            )
            if (onto != null) {
                Text(
                    "MELODY $onto",
                    color = Chassis.amber,
                    fontFamily = ChassisType.ui,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable(onClick = workstation::melodyBeside),
                )
            }
        } else {
            ChassisKey(label = "CONTINUE", active = false, onClick = workstation::continueSelection)
            if (onto != null) {
                ChassisKey(label = "MELODY $onto", active = false, onClick = workstation::melodyBeside)
            }
        }
    }
}

@Composable
fun BenchPanel(
    state: WorkstationState,
    workstation: Workstation,
    doors: ProjectDoors,
    onPalette: () -> Unit,
    onHelp: () -> Unit,
    onDismiss: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            Modifier
                .align(Alignment.Center)
                .padding(24.dp)
                .widthIn(max = 880.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(Chassis.panel)
                .border(1.dp, Chassis.line, shape)
                .clickable {}
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            androidx.compose.foundation.layout.Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Bench",
                    color = Chassis.text,
                    fontFamily = ChassisType.ui,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 22.sp,
                    modifier = Modifier.weight(1f),
                )
                ChassisKey(label = "CLOSE", active = false, onClick = onDismiss)
            }
            ToolDock(state, workstation, doors, showTransportExtras = true, onPalette = onPalette, onHelp = onHelp)
        }
    }
}

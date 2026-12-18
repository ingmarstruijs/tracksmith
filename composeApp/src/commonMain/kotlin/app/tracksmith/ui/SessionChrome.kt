package app.tracksmith.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tracksmith.domain.PadMode
import app.tracksmith.domain.Project
import app.tracksmith.domain.Track
import app.tracksmith.handoff.ProjectHandoff
import app.tracksmith.persist.BenchCode
import app.tracksmith.persist.ProjectCodec
import app.tracksmith.persist.ProjectStore
import app.tracksmith.sequencer.ForgeOffer
import app.tracksmith.sequencer.Workstation
import app.tracksmith.sequencer.WorkstationState
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ProjectDoors(
    val newSong: () -> Unit,
    val save: () -> Unit,
    val saveAs: () -> Unit,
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
            newSong = { newProject(workstation, store) },
            save = { saveProject(workstation, store) },
            saveAs = { saveProjectAs(workstation, store) },
            open = { openProject(workstation, store) },
            carry = { carryProject(workstation, handoff) },
            catch = { tsmPicker.launch() },
            wav = { wavPicker.launch() },
        )
    }
}

private fun newProject(workstation: Workstation, store: ProjectStore) {
    if (workstation.newSong()) store.detach()
}

private fun saveProject(workstation: Workstation, store: ProjectStore) {
    runCatching { store.save(workstation.state.value.project) }
        .onSuccess { path ->
            workstation.setStatus(if (path == null) "Save cancelled" else "Saved $path")
        }
        .onFailure { error -> workstation.setStatus(error.message ?: "Save failed") }
}

private fun saveProjectAs(workstation: Workstation, store: ProjectStore) {
    runCatching { store.saveAs(workstation.state.value.project) }
        .onSuccess { path ->
            workstation.setStatus(if (path == null) "Save as cancelled" else "Saved $path")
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
    val compact = LocalFormFactor.current != FormFactor.Desktop
    val gap = if (compact) 4.dp else 8.dp
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        TransportKeys(state, workstation, showPlay, showPatterns, showStop)
    }
}

@Composable
fun TransportKeys(
    state: WorkstationState,
    workstation: Workstation,
    showPlay: Boolean,
    showPatterns: Boolean,
    showStop: Boolean = true,
) {
    if (showPlay) {
        ChassisKey(
            label = "Play",
            active = state.playing,
            onClick = { if (state.playing) workstation.restart() else workstation.requestPlay() },
            hint = "Plays the arrangement that is selected. While running, it restarts that arrangement.",
            icon = { TransportIcon(TransportGlyph.Play, it) },
        )
        if (showStop || state.playing) {
            ChassisKey(
                label = "Stop",
                active = false,
                onClick = workstation::stop,
                hint = "Stops the clock.",
                icon = { TransportIcon(TransportGlyph.Stop, it) },
            )
        }
        ChassisKey(
            label = "Record",
            active = state.recording,
            onClick = workstation::toggleRecord,
            activeColor = Chassis.rec,
            hint = "Pad hits and keyboard notes write into the grid. The microphone stays closed.",
            icon = { TransportIcon(TransportGlyph.Record, it) },
        )
        Text("BPM", color = Chassis.muted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        BpmField(bpm = state.project.bpm, onCommit = workstation::setBpm)
        ChassisKey(
            label = "-",
            active = false,
            onClick = { workstation.setBpm(state.project.bpm - 1) },
            hint = "Tempo down one BPM.",
        )
        ChassisKey(
            label = "+",
            active = false,
            onClick = { workstation.setBpm(state.project.bpm + 1) },
            hint = "Tempo up one BPM.",
        )
    }
    if (showPatterns) {
        Text("LEN", color = Chassis.muted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        Track.LENGTHS.sorted().forEach { rows ->
            ChassisKey(
                label = rows.toString(),
                active = state.project.patternLength == rows,
                onClick = { workstation.setPatternLength(rows) },
                hint = "This pattern is $rows rows long.",
            )
        }
    }
}

private enum class TransportGlyph { Play, Stop, Record }

@Composable
private fun TransportIcon(glyph: TransportGlyph, color: Color) {
    Canvas(Modifier.size(16.dp)) {
        when (glyph) {
            TransportGlyph.Play -> {
                val triangle = Path().apply {
                    moveTo(size.width * 0.22f, size.height * 0.08f)
                    lineTo(size.width * 0.9f, size.height / 2)
                    lineTo(size.width * 0.22f, size.height * 0.92f)
                    close()
                }
                drawPath(triangle, color)
            }
            TransportGlyph.Stop -> drawRect(
                color,
                topLeft = Offset(size.width * 0.14f, size.height * 0.14f),
                size = Size(size.width * 0.72f, size.height * 0.72f),
            )
            TransportGlyph.Record -> drawCircle(color, radius = size.minDimension * 0.39f)
        }
    }
}

@Composable
private fun SlotGrid(
    state: WorkstationState,
    workstation: Workstation,
    band: Dp,
) {
    listOf(4 until 8, 0 until 4).forEach { range ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            range.forEach { index ->
                val pending = state.pendingPattern == index
                val active = state.project.activePattern == index
                ChassisKey(
                    label = "%02d".format(index + 1),
                    active = active || pending,
                    activeColor = if (pending && !active) Chassis.amberDim else Chassis.amber,
                    onClick = { workstation.requestPattern(index) },
                    modifier = Modifier.weight(1f),
                    hint = "Loads pattern ${index + 1}. While playing, it waits for the next bar.",
                    height = band,
                )
            }
        }
    }
}

@Composable
private fun BpmField(bpm: Int, onCommit: (Int) -> Unit) {
    var text by remember(bpm) { mutableStateOf(bpm.toString()) }
    TouchField(
        value = text,
        onValueChange = { text = it },
        title = "BPM",
        modifier = Modifier.width(if (LocalFormFactor.current == FormFactor.Phone) 64.dp else 88.dp),
        digits = true,
        maxLength = 3,
        doneLabel = "SET",
        textStyle = TextStyle(color = Chassis.text, fontFamily = FontFamily.Monospace, fontSize = 16.sp),
        commitOnBlur = true,
        onDone = { typed ->
            val value = typed.toIntOrNull()
            if (value == null) text = bpm.toString() else onCommit(value)
        },
        onCancel = { text = bpm.toString() },
    )
}

@Composable
fun ControlDeck(state: WorkstationState, workstation: Workstation, modifier: Modifier = Modifier) {
    val form = LocalFormFactor.current
    val band = if (LocalTouch.current) 32.dp else 28.dp
    val slotWidth = when (form) {
        FormFactor.Phone -> 154.dp
        FormFactor.Tablet -> 178.dp
        FormFactor.Desktop -> 196.dp
    }
    val masterWidth = 128.dp
    val spectrumWidth = if (form == FormFactor.Phone) 108.dp else 140.dp
    val gap = if (form == FormFactor.Desktop) 8.dp else 6.dp
    val minimumWidth = 360.dp + slotWidth + masterWidth + spectrumWidth + gap * 3
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val scroll = rememberScrollState()
        val rowWidth = maxOf(minimumWidth, maxWidth)
        Row(
            Modifier
                .wheelScrollHorizontally(scroll)
                .horizontalScroll(scroll)
                .width(rowWidth)
                .height(band * 2 + 34.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            ControlSection("SONG", Modifier.weight(1f), "Tempo, swing, delay, drive") {
                SongKnobs(state, workstation)
            }
            ControlSection("SLOT", Modifier.width(slotWidth)) { SlotGrid(state, workstation, band) }
            ControlSection("MASTER", Modifier.width(masterWidth)) { MasterOut(state, workstation) }
            ControlSection("SPECTRUM", Modifier.width(spectrumWidth)) { Spectrum(workstation) }
        }
    }
}

@Composable
private fun ControlSection(
    label: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .fillMaxHeight()
            .clip(shape)
            .background(Chassis.panel)
            .border(1.dp, Chassis.line, shape)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (caption == null) {
            ChassisMark(label)
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChassisMark(label)
                Text(
                    caption,
                    color = Chassis.muted,
                    fontFamily = ChassisType.ui,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        content()
    }
}

@Composable
private fun SongKnobs(state: WorkstationState, workstation: Workstation) {
    val knobs = listOf(
        KnobRead(
            "K5", "TEMPO", state.project.bpm.toString(),
            ((state.project.bpm - Track.MIN_BPM).toFloat() / (Track.MAX_BPM - Track.MIN_BPM)).coerceIn(0f, 1f),
            "Beats / minute",
            "K5. Song tempo, from ${Track.MIN_BPM} to ${Track.MAX_BPM} BPM. Drag up or down to adjust.",
        ) { delta -> workstation.setBpm(state.project.bpm + delta) },
        KnobRead(
            "K6", "SWING", state.swing.toString(), state.swing / 127f,
            if (state.swing == 0) "Straight" else "Late offbeats",
            "K6. Pushes the offbeats later. 0 plays straight. Drag up or down to adjust.",
        ) { delta -> workstation.setSwing(state.swing + delta) },
        KnobRead(
            "K7", "DELAY", state.delay.toString(), state.delay / 127f,
            if (state.delay == 0) "Off" else "Echo",
            "K7. Slap echo on the whole mix. 0 is dry. Drag up or down to adjust.",
        ) { delta -> workstation.setDelay(state.delay + delta) },
        KnobRead(
            "K8", "DRIVE", state.drive.toString(), state.drive / 127f,
            if (state.drive == 0) "Clean" else "Soft clip",
            "K8. Soft clipping on the whole mix. 0 is clean. Drag up or down to adjust.",
        ) { delta -> workstation.setDrive(state.drive + delta) },
    )
    val scroll = rememberScrollState()
    Row(
        Modifier.fillMaxWidth().wheelScrollHorizontally(scroll).horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        knobs.forEach { knob -> KnobReadout(knob) }
    }
}

@Composable
private fun MasterOut(state: WorkstationState, workstation: Workstation) {
    val height = if (LocalTouch.current) 38.dp else 32.dp
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ChassisKey(
            label = "−",
            active = false,
            onClick = { workstation.setMaster(state.master - 4) },
            hint = "Master volume down.",
            modifier = Modifier.weight(1f),
            height = height,
        )
        Text(
            state.master.toString(),
            color = Chassis.text,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            modifier = Modifier.width(28.dp),
            textAlign = TextAlign.Center,
        )
        ChassisKey(
            label = "+",
            active = false,
            onClick = { workstation.setMaster(state.master + 4) },
            hint = "Master volume up. 0 is silent, 127 is full.",
            modifier = Modifier.weight(1f),
            height = height,
        )
    }
}

@Composable
private fun Spectrum(workstation: Workstation) {
    val bands by workstation.spectrum.collectAsState()
    ChassisTip("Spectrum of the master output.") {
        Row(
            Modifier.fillMaxWidth().height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            repeat(16) { index ->
                val amount = bands.getOrElse(index) { 0f }.coerceIn(0f, 1f)
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(amount.coerceAtLeast(0.06f))
                        .background(Chassis.amber.copy(alpha = 0.28f + 0.72f * amount)),
                )
            }
        }
    }
}

private data class KnobRead(
    val mark: String,
    val name: String,
    val value: String,
    val amount: Float,
    val meaning: String,
    val hint: String,
    val pixelsPerStep: Float = 3f,
    val onStep: (Int) -> Unit,
)

@Composable
private fun KnobReadout(knob: KnobRead) {
    val step = rememberUpdatedState(knob.onStep)
    val pxPerStep = rememberUpdatedState(knob.pixelsPerStep)
    ChassisTip(knob.hint, Modifier.width(84.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "${knob.mark} ${knob.name} ${knob.value}" }
                .pointerInput(knob.mark) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var moved = 0f
                        var sent = 0
                        while (true) {
                            val event = awaitPointerEvent()
                            val drag = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!drag.pressed) break
                            val dy = drag.position.y - drag.previousPosition.y
                            if (dy != 0f) {
                                drag.consume()
                                moved += dy
                                val steps = (moved / -pxPerStep.value).toInt()
                                if (steps != sent) {
                                    step.value(steps - sent)
                                    sent = steps
                                }
                            }
                        }
                    }
                },
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                "${knob.mark}  ${knob.name}",
                color = Chassis.muted,
                fontFamily = ChassisType.ui,
                fontSize = 10.sp,
                letterSpacing = 0.6.sp,
                maxLines = 1,
            )
            Text(
                knob.value,
                color = Chassis.text,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Chassis.line),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(knob.amount.coerceIn(0f, 1f))
                        .height(3.dp)
                        .background(Chassis.amber),
                )
            }
            Text(
                knob.meaning,
                color = Chassis.muted,
                fontFamily = ChassisType.ui,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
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
            hint = "FORGE stays a preview until KEEP. The outlined pad is where it lands.",
        ) {
            var prompt by remember { mutableStateOf("tight kick") }
            Column(Modifier.width(180.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TouchField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    title = "FORGE",
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "tight kick",
                    doneLabel = "FORGE",
                    suggestions = { promptMatches(forgePrompts, it) },
                    textStyle = TextStyle(color = Chassis.text, fontFamily = ChassisType.ui, fontSize = 14.sp),
                    onDone = { workstation.forge(it) },
                )
                Text(
                    "Words for FORGE. Try tight kick, open hat, dark tom.",
                    color = Chassis.muted,
                    fontFamily = ChassisType.ui,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                )
            }
            JobKey("FORGE", "Renders a take you can hear before keeping it") { workstation.forge(prompt) }
            state.forgeOffer?.let { ForgeDraft(it, workstation) }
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
                TouchField(
                    value = lyric,
                    onValueChange = { lyric = it },
                    title = "LYRIC",
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "walk the line",
                    doneLabel = "WRITE",
                    textStyle = TextStyle(color = Chassis.text, fontFamily = FontFamily.Monospace, fontSize = 14.sp),
                    onDone = { typed ->
                        applyAccelerator("lyric $typed", workstation, doors.asEffects())
                    },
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
            title = "SHARE",
            hint = "WAV loads a sample onto this pad. CARRY and CATCH move the song between machines. New, Open, Save and Save As are in the FILE menu.",
        ) {
            JobKey("WAV", "Loads a sample onto this pad", onClick = doors.wav)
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
                hint = "The knob strip shows K1–K8, the value, and what each one changes.",
            ) {
                JobKey("MIDI", "Next MIDI input", onClick = workstation::cycleMidi)
                JobKey("SYNC", "Sends tempo, octave and knob names", onClick = workstation::syncHardware)
                JobKey("LEARN", "Move a knob to bind cutoff", active = state.learning != null) {
                    workstation.learn("cutoff")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        ChassisKey(
                            label = "CUT-",
                            active = false,
                            onClick = { workstation.setCutoff(cutoff - 8) },
                            hint = "Filter down on this pad.",
                        )
                        Text(cutoff.toString(), color = Chassis.text, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
                        ChassisKey(
                            label = "CUT+",
                            active = false,
                            onClick = { workstation.setCutoff(cutoff + 8) },
                            hint = "Filter up on this pad.",
                        )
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
                        ChassisKey(
                            label = "OCT-",
                            active = false,
                            onClick = { workstation.nudgeOctave(-1) },
                            hint = "Keybed down one octave.",
                        )
                        ChassisKey(
                            label = "OCT+",
                            active = false,
                            onClick = { workstation.nudgeOctave(1) },
                            hint = "Keybed up one octave.",
                        )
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
        ChassisKey(label = label, active = active, onClick = onClick, modifier = Modifier.fillMaxWidth(), hint = job)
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
    newSong = newSong,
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
        hint = "Warm amber on black. The controls stay the same.",
    )
    ChassisKey(
        label = "SIGNAL",
        active = look == ChassisLook.Signal,
        onClick = { onLook(ChassisLook.Signal) },
        hint = "Cooler signal colors. The controls stay the same.",
    )
}

fun Project.benchLabel(): String = name.ifBlank { "Untitled" }

@Composable
fun FileMenu(doors: ProjectDoors) {
    var open by remember { mutableStateOf(false) }
    Box {
        ChassisKey(
            label = "FILE",
            active = open,
            onClick = { open = true },
            hint = "New, Open, Save, and Save As.",
        )
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = Chassis.panel,
        ) {
            fileCommand("New", "Ctrl+N", "Press twice. The second press starts an empty song at 128.") {
                open = false
                doors.newSong()
            }
            fileCommand("Open", "Ctrl+O", "Reads a song file from this machine.") {
                open = false
                doors.open()
            }
            fileCommand("Save", "Ctrl+S", "Writes the current file. The first time it asks where.") {
                open = false
                doors.save()
            }
            fileCommand("Save As", "Ctrl+Shift+S", "Writes a new file and keeps saving there.") {
                open = false
                doors.saveAs()
            }
        }
    }
}

@Composable
private fun fileCommand(label: String, shortcut: String, hint: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Text(label, color = Chassis.text, fontFamily = ChassisType.ui, fontSize = 14.sp)
                    Text(shortcut, color = Chassis.muted, fontFamily = ChassisType.ui, fontSize = 12.sp)
                }
                Text(hint, color = Chassis.muted, fontFamily = ChassisType.ui, fontSize = 11.sp)
            }
        },
        onClick = onClick,
    )
}

@Composable
fun SongTitle(
    name: String,
    onRename: (String) -> Unit,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fieldHeight: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    var text by remember(name) { mutableStateOf(name) }
    ChassisTip("Renames the song. Enter keeps the name.", modifier) {
        TouchField(
            value = text,
            onValueChange = { text = it },
            title = "SONG",
            modifier = Modifier.fillMaxWidth(),
            placeholder = "Untitled",
            maxLength = 32,
            doneLabel = "RENAME",
            textStyle = TextStyle(
                color = Chassis.text,
                fontFamily = ChassisType.ui,
                fontWeight = FontWeight.SemiBold,
                fontSize = fontSize,
            ),
            commitOnBlur = true,
            plain = true,
            fieldHeight = fieldHeight,
            onDone = { typed ->
                val cleaned = typed.trim()
                if (cleaned.isEmpty()) text = name else onRename(cleaned)
            },
            onCancel = { text = name },
        )
    }
}

@Composable
fun ArrangementDeck(state: WorkstationState, workstation: Workstation) {
    val band = if (LocalFormFactor.current == FormFactor.Phone) 36.dp else 32.dp
    SongStrip(state, workstation, band, Modifier.fillMaxWidth())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SongStrip(
    state: WorkstationState,
    workstation: Workstation,
    band: Dp,
    modifier: Modifier = Modifier,
) {
    val current = state.project.arrangements.getOrNull(state.project.arrangement)
    var confirmDelete by remember { mutableStateOf(false) }
    val phone = LocalFormFactor.current == FormFactor.Phone
    val chain = state.project.chain
    val barScroll = rememberScrollState()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (phone) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                ArrangementControls(state, workstation, band) { confirmDelete = true }
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ArrangementControls(state, workstation, band) { confirmDelete = true }
            }
        }
        ArrangementBars(state, workstation, band, barScroll, Modifier.fillMaxWidth())
        if (chain.isNotEmpty()) {
            ArrangementScrollbar(barScroll)
        }
        if (confirmDelete) {
            val title = current?.name ?: "this arrangement"
            ConfirmAction(
                title = "Delete $title?",
                body = "This removes the arrangement. The other arrangements stay in the song.",
                confirm = "DELETE",
                onConfirm = {
                    confirmDelete = false
                    workstation.deleteArrangement()
                },
                onDismiss = { confirmDelete = false },
            )
        }
    }
}

@Composable
private fun ArrangementControls(
    state: WorkstationState,
    workstation: Workstation,
    band: Dp,
    onDelete: () -> Unit,
) {
    ChassisMark("ARRANGEMENT")
    ArrangementPicker(state, workstation, band)
    ChassisKey(
        label = "NEW",
        active = false,
        onClick = workstation::newArrangement,
        hint = "Starts another arrangement.",
        height = band,
    )
    ChassisKey(
        label = "DELETE",
        active = false,
        onClick = {
            if (state.project.arrangements.size <= 1) workstation.deleteArrangement()
            else onDelete()
        },
        hint = "Asks, then removes this arrangement. The song keeps the last one.",
        height = band,
    )
    ChassisKey(
        label = "ADD",
        active = false,
        onClick = workstation::addBar,
        hint = "Appends the pattern on screen as one bar.",
        height = band,
    )
}

@Composable
private fun ArrangementPicker(state: WorkstationState, workstation: Workstation, band: Dp) {
    val selectedIndex = state.project.arrangement
    val items = state.project.arrangements
    val currentName = items.getOrNull(selectedIndex)?.name ?: "Main"
    var name by remember(currentName, selectedIndex) { mutableStateOf(currentName) }
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    val amber = Chassis.amber
    Box {
        Row(
            Modifier.width(if (LocalFormFactor.current == FormFactor.Phone) 124.dp else 152.dp)
                .height(band)
                .clip(shape)
                .background(amber.copy(alpha = 0.13f))
                .border(1.dp, amber.copy(alpha = 0.65f), shape),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChassisTip("Renames the active arrangement. Enter keeps the name.", Modifier.weight(1f)) {
                TouchField(
                    value = name,
                    onValueChange = { name = it },
                    title = "ARRANGEMENT NAME",
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                    maxLength = 24,
                    doneLabel = "RENAME",
                    textStyle = TextStyle(color = amber, fontFamily = ChassisType.ui, fontSize = 12.sp),
                    plain = true,
                    fieldHeight = band,
                    onDone = { typed ->
                        name = typed.trim().ifEmpty { currentName }
                        if (name != currentName) workstation.renameArrangement(name)
                    },
                    onCancel = { name = currentName },
                )
            }
            ChassisTip("Choose the active arrangement.") {
                Box(
                    Modifier.width(if (LocalTouch.current) 40.dp else 30.dp)
                        .height(band)
                        .drawBehind {
                            drawLine(amber.copy(alpha = 0.35f), Offset(0.5.dp.toPx(), 5.dp.toPx()),
                                Offset(0.5.dp.toPx(), size.height - 5.dp.toPx()))
                        }
                        .clickable(role = Role.Button, onClick = { open = true })
                        .semantics { contentDescription = "Choose arrangement" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("▾", color = amber, fontSize = 15.sp, modifier = Modifier.clearAndSetSemantics {})
                }
            }
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.widthIn(min = 176.dp, max = 260.dp),
            containerColor = Chassis.panel,
        ) {
            items.forEachIndexed { index, item ->
                val active = index == selectedIndex
                DropdownMenuItem(
                    text = { Text(item.name, color = if (active) amber else Chassis.text, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = if (active) ({ Text("✓", color = amber) }) else null,
                    modifier = Modifier.semantics { selected = active },
                    onClick = {
                        open = false
                        name = item.name
                        workstation.selectArrangement(index)
                    },
                )
            }
        }
    }
}

private val TouchBarActionSize = 48.dp
private val ArrangementMeter = 6.dp

@Composable
private fun ArrangementBars(
    state: WorkstationState,
    workstation: Workstation,
    band: Dp,
    barScroll: ScrollState,
    modifier: Modifier = Modifier,
) {
    val chain = state.project.chain
    val barHeight = if (LocalTouch.current) maxOf(band, TouchBarActionSize) else band
    val intoView = remember(chain.size) { List(chain.size) { BringIntoViewRequester() } }
    LaunchedEffect(state.chainStep, chain.size) {
        val step = state.chainStep
        if (step in intoView.indices) intoView[step].bringIntoView()
    }
    Column(modifier) {
        if (chain.isEmpty()) {
            Box(Modifier.height(band), contentAlignment = Alignment.CenterStart) {
                Text(
                    "No bars yet, so the slot on screen loops.",
                    color = Chassis.muted,
                    fontFamily = ChassisType.ui,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            val bounds = remember { mutableStateMapOf<Int, Rect>() }
            var dragging by remember { mutableStateOf<Int?>(null) }
            var hover by remember { mutableStateOf<Int?>(null) }
            var rowRect by remember { mutableStateOf<Rect?>(null) }
            val scope = rememberCoroutineScope()
            var coast by remember { mutableStateOf<Job?>(null) }
            val edge = with(LocalDensity.current) { 56.dp.toPx() }
            val length = state.project.patternLength.coerceAtLeast(1)
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(barHeight + ArrangementMeter)
                    .onGloballyPositioned { rowRect = it.boundsInRoot() }
                    .wheelScrollHorizontally(barScroll)
                    .horizontalScroll(barScroll),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                chain.forEachIndexed { step, pattern ->
                    val here = state.chainStep == step
                    val sounding = here && state.playing && state.project.activePattern == pattern
                    val progress = if (sounding && state.playheadRow != null) {
                        (state.playheadRow + 1f) / length
                    } else {
                        0f
                    }
                    val slot = "%02d".format(pattern + 1)
                    val patternName = state.project.patterns[pattern].name
                    BarChip(
                        label = if (patternName == slot) slot else "$slot $patternName",
                        active = here,
                        looping = state.loopStep == step,
                        progress = progress,
                        targeted = hover == step && dragging != null && dragging != step,
                        lifted = dragging == step,
                        height = barHeight,
                        modifier = Modifier.bringIntoViewRequester(intoView[step]),
                        onOpen = { workstation.requestChainStep(step) },
                        onLoop = { workstation.loopBar(step) },
                        onCopy = { workstation.duplicateBar(step) },
                        onRemove = { workstation.removeBar(step) },
                        onPlace = { bounds[step] = it },
                        onDrag = { point ->
                            dragging = step
                            hover = bounds.entries.firstOrNull { (_, rect) -> rect.contains(point) }?.key
                            val row = rowRect ?: return@BarChip
                            val delta = when {
                                point.x < row.left + edge -> -28f
                                point.x > row.right - edge -> 28f
                                else -> 0f
                            }
                            if (delta != 0f && coast?.isActive != true) {
                                coast = scope.launch { barScroll.scroll { scrollBy(delta) } }
                            }
                        },
                        onDrop = {
                            coast?.cancel()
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

@Composable
private fun BarChip(
    label: String,
    active: Boolean,
    looping: Boolean,
    progress: Float,
    targeted: Boolean,
    lifted: Boolean,
    height: Dp,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onLoop: () -> Unit,
    onCopy: () -> Unit,
    onRemove: () -> Unit,
    onPlace: (Rect) -> Unit,
    onDrag: (Offset) -> Unit,
    onDrop: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    val color = if (targeted) Chassis.local else Chassis.amber
    var origin by remember { mutableStateOf(Offset.Zero) }
    val originNow = rememberUpdatedState(origin)
    val dragNow = rememberUpdatedState(onDrag)
    val dropNow = rememberUpdatedState(onDrop)
    val openNow = rememberUpdatedState(onOpen)
    val filled = progress.coerceIn(0f, 1f)
    val meter = ArrangementMeter
    Column(
        modifier
            .height(height + meter)
            .drawWithContent {
                drawContent()
                val thickness = meter.toPx()
                val top = size.height - thickness
                drawRect(
                    color = color.copy(alpha = 0.55f),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, thickness),
                )
                if (filled > 0f) {
                    drawRect(
                        color = color,
                        topLeft = Offset(0f, top),
                        size = Size(size.width * filled, thickness),
                    )
                }
            }
            .clip(shape)
            .background(if (active || targeted || lifted) color.copy(alpha = 0.22f) else Chassis.panelRaised)
            .border(
                if (lifted || targeted || looping) 2.dp else 1.dp,
                if (active || targeted || lifted || looping) color else Chassis.line,
                shape,
            )
            .onGloballyPositioned { onPlace(it.boundsInRoot()) },
    ) {
        Row(
            Modifier.fillMaxWidth().height(height),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChassisTip("Drag this bar onto another to move it. A click shows it.") {
                Text(
                    label,
                    color = if (active || targeted || lifted) color else Chassis.text,
                    fontFamily = ChassisType.ui,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .onGloballyPositioned { origin = it.positionInRoot() }
                        .pointerInput(label) {
                            val slop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                down.consume()
                                val start = down.position
                                var moving = false
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        if (moving) dropNow.value() else openNow.value()
                                        break
                                    }
                                    change.consume()
                                    if (!moving && (change.position - start).getDistance() > slop) moving = true
                                    if (moving) dragNow.value(originNow.value + change.position)
                                }
                            }
                        }
                        .padding(horizontal = 10.dp),
                )
            }
            BarAction(
                "↻",
                if (looping) "Stop looping this bar" else "Loop this bar",
                if (looping) "This bar repeats. Press again to play the rest of the arrangement." else "Repeats this bar until you press it again.",
                onLoop,
                lit = looping,
            )
            BarAction("+", "Copy bar", "Copies this bar and puts the copy beside it.", onCopy)
            BarAction("×", "Remove bar", "Removes this bar.", onRemove)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(meter)
                .background(color.copy(alpha = 0.28f))
                .semantics { contentDescription = "Bar progress ${(filled * 100).toInt()} percent" },
        ) {
            Box(
                Modifier
                    .fillMaxWidth(filled)
                    .fillMaxHeight()
                    .background(color),
            )
        }
    }
}

@Composable
private fun BarAction(
    symbol: String,
    description: String,
    hint: String,
    onClick: () -> Unit,
    lit: Boolean = false,
) {
    val touch = LocalTouch.current
    val divider = Chassis.line
    val ink = if (lit) Chassis.amber else if (touch) Chassis.text else Chassis.muted
    ChassisTip(hint) {
        Box(
            (if (touch) {
                Modifier.width(TouchBarActionSize).drawBehind {
                    val x = 0.5.dp.toPx()
                    drawLine(divider, Offset(x, 8.dp.toPx()), Offset(x, size.height - 8.dp.toPx()))
                }
            } else {
                Modifier.widthIn(min = 28.dp)
            })
                .fillMaxHeight()
                .clickable(role = Role.Button, onClick = onClick)
                .semantics {
                    contentDescription = description
                    selected = lit
                }
                .then(if (touch) Modifier else Modifier.padding(horizontal = 4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                symbol,
                color = ink,
                fontFamily = ChassisType.ui,
                fontWeight = FontWeight.Bold,
                fontSize = if (touch) 22.sp else 14.sp,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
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
            ChassisTip("Repeats the selected block down the same lanes.") {
                Text(
                    "CONTINUE",
                    color = Chassis.amber,
                    fontFamily = ChassisType.ui,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable(onClick = workstation::continueSelection),
                )
            }
            if (onto != null) {
                ChassisTip("Writes a melody on $onto, on the same rows.") {
                    Text(
                        "MELODY $onto",
                        color = Chassis.amber,
                        fontFamily = ChassisType.ui,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        modifier = Modifier.clickable(onClick = workstation::melodyBeside),
                    )
                }
            }
        } else {
            ChassisKey(
                label = "CONTINUE",
                active = false,
                onClick = workstation::continueSelection,
                hint = "Repeats the selected block down the same lanes.",
            )
            if (onto != null) {
                ChassisKey(
                    label = "MELODY $onto",
                    active = false,
                    onClick = workstation::melodyBeside,
                    hint = "Writes a melody on $onto, on the same rows.",
                )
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
    docked: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(if (docked) 18.dp else 20.dp)
    if (docked) {
        Column(
            modifier
                .clip(shape)
                .background(Chassis.panel)
                .border(1.dp, Chassis.amber.copy(alpha = 0.75f), shape)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BenchHead(onDismiss)
            ToolDock(state, workstation, doors, showTransportExtras = true, onPalette = onPalette, onHelp = onHelp)
        }
        return
    }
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
            BenchHead(onDismiss)
            ToolDock(state, workstation, doors, showTransportExtras = true, onPalette = onPalette, onHelp = onHelp)
        }
    }
}

@Composable
private fun BenchHead(onDismiss: () -> Unit) {
    Row(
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
        ChassisKey(
            label = "CLOSE",
            active = false,
            onClick = onDismiss,
            hint = "Slides the bench away. A preview stays until you keep or drop it.",
        )
    }
}

@Composable
private fun ForgeDraft(offer: ForgeOffer, workstation: Workstation) {
    var confirmDrop by remember { mutableStateOf(false) }
    Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "${offer.name} · pad ${offer.slot + 1} · take ${offer.take + 1}",
            color = Chassis.amber,
            fontFamily = ChassisType.ui,
            fontSize = 12.sp,
        )
        Text(
            "Tune ${signed(offer.tune)}   decay ${signed(offer.decay)}   tone ${signed(offer.tone)}",
            color = Chassis.muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChassisKey(label = "HEAR", active = false, onClick = workstation::hearForge, hint = "Plays this take. The pad keeps its current sample.")
            ChassisKey(label = "ANOTHER", active = false, onClick = workstation::anotherForge, hint = "Renders a different take of the same words.")
            ChassisKey(label = "KEEP", active = false, onClick = workstation::keepForge, hint = "Puts this take on the pad.")
            ChassisKey(
                label = "DROP",
                active = false,
                onClick = { confirmDrop = true },
                hint = "Asks, then throws the preview away.",
            )
        }
        if (confirmDrop) {
            ConfirmAction(
                title = "Drop this take?",
                body = "This throws the preview away. The pad keeps its current sample.",
                confirm = "DROP",
                onConfirm = {
                    confirmDrop = false
                    workstation.discardForge()
                },
                onDismiss = { confirmDrop = false },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChassisKey(label = "TUNE-", active = false, onClick = { workstation.nudgeForge(tune = -1) }, hint = "Pitch down one semitone.")
            ChassisKey(label = "TUNE+", active = false, onClick = { workstation.nudgeForge(tune = 1) }, hint = "Pitch up one semitone.")
            ChassisKey(label = "SHORT", active = false, onClick = { workstation.nudgeForge(decay = -12) }, hint = "Shorter decay.")
            ChassisKey(label = "LONG", active = false, onClick = { workstation.nudgeForge(decay = 12) }, hint = "Longer decay.")
            ChassisKey(label = "DARK", active = false, onClick = { workstation.nudgeForge(tone = -1) }, hint = "Darker, less highs.")
            ChassisKey(label = "BRIGHT", active = false, onClick = { workstation.nudgeForge(tone = 1) }, hint = "Brighter, more highs.")
        }
    }
}

private fun signed(value: Int): String = if (value > 0) "+$value" else value.toString()

@Composable
private fun ConfirmAction(
    title: String,
    body: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            ChassisKey(
                label = confirm,
                active = true,
                activeColor = Chassis.rec,
                onClick = onConfirm,
                hint = "",
            )
        },
        dismissButton = {
            ChassisKey(label = "CANCEL", active = false, onClick = onDismiss, hint = "")
        },
        title = {
            Text(title, fontFamily = ChassisType.ui, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        },
        text = {
            Text(body, fontFamily = ChassisType.ui, fontSize = 14.sp)
        },
        shape = RoundedCornerShape(18.dp),
        containerColor = Chassis.panel,
        titleContentColor = Chassis.text,
        textContentColor = Chassis.muted,
    )
}

package app.tracksmith.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.collectAsState
import app.tracksmith.audio.AudioSequencerClock
import app.tracksmith.audio.VoiceEngine
import app.tracksmith.audio.openPcmOutput
import app.tracksmith.domain.CellFormat
import app.tracksmith.domain.Project
import app.tracksmith.handoff.ProjectHandoff
import app.tracksmith.handoff.projectHandoff
import app.tracksmith.midi.UniversalMidiManager
import app.tracksmith.midi.openMidiPort
import app.tracksmith.midi.platformProfileStore
import app.tracksmith.persist.ProjectStore
import app.tracksmith.sequencer.Workstation
import app.tracksmith.sequencer.WorkstationState

@Composable
fun TracksmithApp(store: ProjectStore, chrome: @Composable () -> Unit = {}) {
    val workstation = remember {
        val engine = VoiceEngine()
        val clock = AudioSequencerClock(engine, openPcmOutput())
        lateinit var station: Workstation
        val midi = UniversalMidiManager(
            port = openMidiPort(),
            store = platformProfileStore(),
            onPad = { pad, velocity -> station.hitPad(pad, velocity) },
            onNote = { pitch, velocity -> station.enterPitch(pitch, velocity) },
            onTransport = { target ->
                when (target) {
                    "play" -> station.togglePlay()
                    "stop" -> station.stop()
                    "rec" -> station.toggleRecord()
                }
            },
            onCutoff = { value -> station.setCutoff(value) },
            onStatus = { text -> station.setStatus(text) },
            onLearned = { target -> station.learned(target) },
            onDevice = { name -> station.setMidiDevice(name) },
            onPattern = { index -> station.requestPattern(index) },
            onControl = { target, value ->
                when (target) {
                    "level" -> station.setLevel(value)
                    "tune" -> station.setTune(value)
                    "decay" -> station.setDecay(value)
                    "tempo" -> station.setTempoKnob(value)
                    "swing" -> station.setSwing(value)
                    "delay" -> station.setDelay(value)
                    "drive" -> station.setDrive(value)
                }
            },
        )
        station = Workstation(Project.demo(), clock, engine, midi)
        midi.follow(station.state.value.project.bpm, station.state.value.octave)
        midi.start()
        station
    }
    DisposableEffect(workstation) {
        onDispose { workstation.close() }
    }
    val handoff = remember { projectHandoff() }
    var lookName by rememberSaveable { mutableStateOf(ChassisLook.Amber.name) }
    var touch by rememberSaveable { mutableStateOf(false) }
    val look = ChassisLook.valueOf(lookName)
    ChassisTheme(look = look, touchForced = touch) {
        Column(Modifier.fillMaxSize()) {
            chrome()
            Box(Modifier.weight(1f)) {
        WorkstationScreen(
            workstation = workstation,
            store = store,
            handoff = handoff,
            look = look,
            touch = touch,
            onLook = { lookName = it.name },
            onTouch = { touch = it },
        )
            }
        }
    }
}

@Composable
fun WorkstationScreen(
    workstation: Workstation,
    store: ProjectStore,
    handoff: ProjectHandoff,
    look: ChassisLook,
    touch: Boolean,
    onLook: (ChassisLook) -> Unit,
    onTouch: (Boolean) -> Unit,
) {
    val state by workstation.state.collectAsState()
    val doors = rememberProjectDoors(workstation, store, handoff)
    val form = LocalFormFactor.current
    var palette by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var bench by remember { mutableStateOf(false) }
    var pageName by rememberSaveable { mutableStateOf(PhonePage.Pads.name) }
    val page = PhonePage.valueOf(pageName)
    val touchUi = LocalTouch.current
    var session by remember { mutableStateOf<TextSession?>(null) }
    val shortcutFocus = remember { FocusRequester() }
    var screenHasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(screenHasFocus) {
        // A dismissed text editor or a page without keyboard controls can leave no focus target.
        // Keep screen-level shortcuts available without taking focus from a child.
        if (!screenHasFocus) shortcutFocus.requestFocus()
    }
    val effects = AcceleratorEffects(
        setLook = onLook,
        setTouch = onTouch,
        setPage = { pageName = it.name },
        save = doors.save,
        open = doors.open,
        newSong = doors.newSong,
        carry = doors.carry,
        catch = doors.catch,
        wav = doors.wav,
    )
    val openGo = {
        if (touchUi) {
            palette = false
            session = TextSession(
                title = "GO",
                value = "",
                doneLabel = "RUN",
                suggestions = { Accelerator.hints(it).take(8) },
                pickRuns = true,
                onDone = { line ->
                    val known = applyAccelerator(line, workstation, effects)
                    if (!known) workstation.setStatus("No such command. Try humanize, carry, ptn 2.")
                },
            )
        } else {
            palette = true
        }
    }
    CompositionLocalProvider(LocalTextDashboard provides { session = it }) {
    Box(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val command = event.isCtrlPressed || event.isMetaPressed
                when {
                    command && event.key == Key.N -> {
                        doors.newSong()
                        true
                    }
                    command && event.key == Key.O -> {
                        doors.open()
                        true
                    }
                    command && event.isShiftPressed && event.key == Key.S -> {
                        doors.saveAs()
                        true
                    }
                    command && event.key == Key.S -> {
                        doors.save()
                        true
                    }
                    command && event.key == Key.K -> {
                        openGo()
                        help = false
                        true
                    }
                    event.key == Key.F1 -> {
                        help = true
                        palette = false
                        settings = false
                        true
                    }
                    event.key == Key.Escape && session != null -> {
                        session?.onCancel()
                        session = null
                        true
                    }
                    event.key == Key.Escape && palette -> {
                        palette = false
                        true
                    }
                    event.key == Key.Escape && bench -> {
                        bench = false
                        true
                    }
                    event.key == Key.Escape && help -> {
                        help = false
                        true
                    }
                    event.key == Key.Escape && settings -> {
                        settings = false
                        true
                    }
                    else -> false
                }
            }
            .focusRequester(shortcutFocus)
            .onFocusChanged { screenHasFocus = it.hasFocus }
            .focusTarget(),
    ) {
        when (form) {
            FormFactor.Phone -> PhoneBench(
                state = state,
                workstation = workstation,
                doors = doors,
                page = page,
                look = look,
                onPage = { pageName = it.name },
                onLook = onLook,
                onPalette = openGo,
                onHelp = { help = true },
                onSettings = { settings = true },
                onBench = { bench = !bench },
                bench = bench,
                effects = effects,
            )
            FormFactor.Tablet, FormFactor.Desktop -> BenchFrame(
                state = state,
                workstation = workstation,
                doors = doors,
                form = form,
                look = look,
                touch = touch,
                onLook = onLook,
                onTouch = onTouch,
                onPalette = openGo,
                onHelp = { help = true },
                onSettings = { settings = true },
                onBench = { bench = !bench },
                bench = bench,
                onDismissBench = { bench = false },
            )
        }
        AnimatedVisibility(
            visible = bench && form == FormFactor.Phone,
            enter = slideInHorizontally(tween(220)) { it } + fadeIn(tween(180)),
            exit = slideOutHorizontally(tween(180)) { it } + fadeOut(tween(120)),
        ) {
            BenchPanel(
                state = state,
                workstation = workstation,
                doors = doors,
                onPalette = openGo,
                onHelp = { help = true },
                onDismiss = { bench = false },
            )
        }
        if (settings) {
            SettingsPanel(
                look = look,
                touch = touch,
                onLook = onLook,
                onTouch = onTouch,
                onDismiss = { settings = false },
            )
        }
        if (help) {
            HelpPanel(onDismiss = { help = false })
        }
        if (palette) {
            CommandPalette(
                onRun = { line ->
                    val known = applyAccelerator(line, workstation, effects)
                    if (!known) workstation.setStatus("No such command. Try humanize, carry, ptn 2.")
                    palette = false
                },
                onDismiss = { palette = false },
            )
        }
        val typing = session
        if (typing != null) {
            TextDashboard(
                session = typing,
                onValue = { next ->
                    typing.onChange(next)
                    session = typing.copy(value = next)
                },
                onDone = { typed ->
                    typing.onChange(typed)
                    typing.onDone(typed)
                    session = null
                },
                onCancel = {
                    typing.onCancel()
                    session = null
                },
                onPick = { picked ->
                    if (typing.pickRuns) {
                        typing.onDone(picked)
                        session = null
                    } else {
                        typing.onChange(picked)
                        session = typing.copy(value = picked)
                    }
                },
            )
        }
    }
    }
}

fun statusLine(state: WorkstationState): String {
    val cell = state.project.patterns[state.project.activePattern]
        .channels[state.cursorChannel]
        .cells[state.cursorRow]
    val channel = (state.cursorChannel + 1).toString().padStart(2, '0')
    val row = state.cursorRow.toString(16).uppercase().padStart(2, '0')
    return "CH $channel  RW $row   ${CellFormat.format(cell)}    ${state.status}"
}

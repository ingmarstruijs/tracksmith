package app.tracksmith.sequencer

import app.tracksmith.audio.VoiceEngine
import app.tracksmith.audio.WavPcm
import app.tracksmith.audio.persistSample
import app.tracksmith.audio.readPersistedSample
import app.tracksmith.domain.Cell
import app.tracksmith.domain.CellFormat
import app.tracksmith.domain.PadMode
import app.tracksmith.domain.Project
import app.tracksmith.domain.SlotSample
import app.tracksmith.domain.Track
import app.tracksmith.vocal.VocalAccompaniment
import app.tracksmith.midi.UniversalMidiManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class WorkstationState(
    val project: Project,
    val cursorChannel: Int,
    val cursorRow: Int,
    val playheadRow: Int?,
    val playing: Boolean,
    val recording: Boolean,
    val padMode: PadMode,
    val levelSlot: Int,
    val armedMicSlot: Int?,
    val capturing: Boolean,
    val learning: String?,
    val litPads: Set<Int>,
    val pendingPattern: Int?,
    val octave: Int,
    val chainStep: Int,
    val midiDevice: String,
    val status: String,
)

class Workstation(
    initial: Project,
    private val clock: SequencerClock = MockSequencerClock(),
    private val engine: VoiceEngine = VoiceEngine(),
    private val midi: UniversalMidiManager? = null,
) {
    private val mutex = Mutex()
    private val flashScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var project: Project = initial.normalized()
    private var cursorChannel: Int = 0
    private var cursorRow: Int = 0
    private var nextRow: Int = 0
    private var playheadRow: Int? = null
    private var playing: Boolean = false
    private var recording: Boolean = false
    private var padMode: PadMode = PadMode.DRUM_KIT
    private var levelSlot: Int = 0
    private var armedMicSlot: Int? = null
    private var capturing: Boolean = false
    private var learning: String? = null
    private var litPads: Set<Int> = emptySet()
    private var pendingPattern: Int? = null
    private var chainStep: Int = 0
    private var followChain: Boolean = true
    private var chainJump: Boolean = false
    private var octave: Int = 4
    private var midiDevice: String = "No MIDI"
    private var status: String = "Ready"
    private val flashToken = IntArray(Track.PADS)
    private var undoProject: Project? = null
    private var undoSlots: List<Int> = emptyList()
    private var undoVocalSlot: Int? = null
    private val _state = MutableStateFlow(snapshot())
    val state: StateFlow<WorkstationState> = _state.asStateFlow()

    fun play() {
        val bpm = runBlocking {
            mutex.withLock {
                if (playing) return@withLock null
                playing = true
                nextRow = cursorRow.coerceIn(0, project.patternLength - 1)
                val chain = project.chain
                if (chain.isNotEmpty() && chainStep in chain.indices && chain[chainStep] == project.activePattern) {
                    followChain = true
                } else {
                    val at = chain.indexOf(project.activePattern)
                    followChain = at >= 0
                    if (at >= 0) chainStep = at
                }
                chainJump = false
                status = if (followChain) project.patterns[project.activePattern].name else "Playing"
                publish()
                project.bpm
            }
        } ?: return
        clock.start(bpm) { onClockTick() }
    }

    fun stop() {
        clock.stop()
        update {
            playing = false
            playheadRow = null
            pendingPattern = null
            chainJump = false
            litPads = emptySet()
            status = "Stopped"
        }
    }

    fun togglePlay() {
        val start = runBlocking { mutex.withLock { !playing } }
        if (start) play() else stop()
    }

    fun toggleRecord() {
        update {
            recording = !recording
            status = if (recording) "Record" else "Record off"
        }
    }

    fun setBpm(bpm: Int) {
        val clamped = bpm.coerceIn(Track.MIN_BPM, Track.MAX_BPM)
        update {
            project = project.copy(bpm = clamped).normalized()
            status = "$clamped BPM"
        }
        clock.setBpm(clamped)
    }

    fun setPatternLength(rows: Int) {
        update {
            project = project.copy(patternLength = rows).normalized()
            cursorRow = cursorRow.coerceIn(0, project.patternLength - 1)
            nextRow = nextRow.coerceIn(0, project.patternLength - 1)
            status = "${project.patternLength} rows"
        }
    }

    fun requestPattern(index: Int) {
        update {
            chainJump = false
            applyPatternRequest(index)
        }
    }

    fun requestChainStep(step: Int) {
        update {
            val chain = project.chain
            if (step !in chain.indices) return@update
            chainStep = step
            followChain = true
            chainJump = true
            applyPatternRequest(chain[step])
        }
    }

    fun setPadMode(mode: PadMode) {
        update {
            padMode = mode
            status = mode.label
        }
    }

    fun setLevelSlot(slot: Int) {
        update { levelSlot = slot.coerceIn(0, Track.PADS - 1) }
    }

    fun nudgeOctave(delta: Int) {
        update { octave = (octave + delta).coerceIn(0, 8) }
    }

    fun setOctave(value: Int) {
        update {
            octave = value.coerceIn(0, 8)
            status = "Octave $octave"
        }
    }

    fun setCursor(channel: Int, row: Int) {
        update {
            cursorChannel = channel.coerceIn(0, Track.CHANNELS - 1)
            cursorRow = row.coerceIn(0, project.patternLength - 1)
        }
    }

    fun moveCursor(channels: Int, rows: Int) {
        update {
            cursorChannel = (cursorChannel + channels).mod(Track.CHANNELS)
            cursorRow = (cursorRow + rows).mod(project.patternLength)
        }
    }

    fun jumpToRow(row: Int) {
        update { cursorRow = row.coerceIn(0, project.patternLength - 1) }
    }

    fun enterPitch(pitch: Int, velocity: Int = Track.DEFAULT_VOLUME) {
        update {
            val instrument = (if (padMode == PadMode.SIXTEEN_LEVELS) levelSlot else cursorChannel) + 1
            val row = cursorRow
            val level = velocity.coerceIn(1, 127)
            write(cursorChannel, row, pitch, instrument, level)
            engine.noteOn(instrument - 1, level, pitch)
            cursorRow = (row + 1) % project.patternLength
        }
    }

    fun clearCell() {
        update {
            project = project.withCell(project.activePattern, cursorChannel, cursorRow, Cell())
            status = CellFormat.format(Cell())
        }
    }

    fun hitPad(index: Int, velocity: Int) {
        if (index !in 0 until Track.PADS) return
        val vel = velocity.coerceIn(1, 127)
        update {
            when (padMode) {
                PadMode.DRUM_KIT -> {
                    light(index)
                    engine.noteOn(index, vel, Track.DRUM_PITCH)
                    if (recording) {
                        val row = if (playing) playheadRow ?: cursorRow else cursorRow
                        write(index, row, Track.DRUM_PITCH, index + 1, vel)
                        if (!playing) cursorRow = (row + 1) % project.patternLength
                        cursorChannel = index
                    }
                }
                PadMode.SIXTEEN_LEVELS -> {
                    light(index)
                    val pitch = Track.DRUM_PITCH + index
                    engine.noteOn(levelSlot, vel, pitch)
                    if (recording) {
                        val row = if (playing) playheadRow ?: cursorRow else cursorRow
                        write(cursorChannel, row, pitch, levelSlot + 1, vel)
                        if (!playing) cursorRow = (row + 1) % project.patternLength
                    }
                }
                PadMode.PATTERN_TRIG -> applyPatternRequest(index)
                PadMode.MIC_SAMPLE -> {
                    if (capturing && armedMicSlot != null && armedMicSlot != index) {
                        commitMic(armedMicSlot ?: index)
                    }
                    if (capturing && armedMicSlot == index) {
                        commitMic(index)
                        capturing = false
                    } else {
                        engine.startCapture(index)
                        armedMicSlot = index
                        capturing = true
                        light(index)
                        status = "Recording slot ${index + 1}"
                    }
                }
            }
        }
    }

    fun onClockTick() {
        update {
            if (!playing) return@update
            pendingPattern?.let { index ->
                project = project.copy(activePattern = index)
                pendingPattern = null
                if (chainJump) {
                    chainJump = false
                    followChain = true
                    status = project.patterns[index].name
                } else {
                    followChain = false
                }
            } ?: advanceChain()
            val length = project.patternLength
            val row = nextRow.mod(length)
            playheadRow = row
            val pads = mutableSetOf<Int>()
            project.patterns[project.activePattern].channels.forEach { channel ->
                val cell = channel.cells.getOrNull(row) ?: return@forEach
                val pitch = cell.pitch
                if (pitch != null && cell.instrument in 1..Track.PADS) {
                    pads += cell.instrument - 1
                    engine.noteOn(cell.instrument - 1, cell.volume.coerceAtLeast(1), pitch)
                }
            }
            litPads = pads.toSet()
            for (i in flashToken.indices) flashToken[i]++
            nextRow = (row + 1) % length
        }
    }

    fun accompanyVocal() {
        if (playingNow()) {
            setStatus("Stop the transport first")
            return
        }
        val slot = runBlocking { mutex.withLock { sampleSlot() } }
        val pcm = engine.peek(slot)
        if (pcm == null) {
            setStatus("Load or record a vocal on this pad")
            return
        }
        val plan = VocalAccompaniment.plan(pcm, state.value.project, slot)
        if (!plan.voiced) {
            setStatus(plan.detail)
            return
        }
        val previous = state.value.project
        val stored = plan.shots.map { shot ->
            val path = persistSample(shot.slot, WavPcm.encode(shot.pcm))
            engine.load(shot.slot, shot.pcm, shot.root, 127)
            SlotSample(shot.slot, shot.name, path, root = shot.root)
        }
        engine.load(slot, pcm, plan.rootMidi, 127)
        val vocal = previous.slotSamples.find { it.slot == slot }
            ?: SlotSample(slot, "vocal", root = plan.rootMidi)
        undoProject = previous
        undoSlots = stored.map { it.slot }
        undoVocalSlot = slot
        update {
            var next = project.withSlotSample(vocal.copy(root = plan.rootMidi, name = vocal.name.ifBlank { "vocal" }))
            stored.forEach { sample -> next = next.withSlotSample(sample) }
            plan.cells.forEach { placed ->
                next = next.withCell(next.activePattern, placed.channel, placed.row, placed.cell)
            }
            project = next
            status = plan.detail
        }
    }

    fun undo() {
        val previous = undoProject
        if (previous == null) {
            setStatus("Nothing to undo")
            return
        }
        undoSlots.forEach { engine.clear(it) }
        val slot = undoVocalSlot
        val restored = slot?.let { index -> previous.slotSamples.find { it.slot == index } }
        val pcm = slot?.let { engine.peek(it) }
        if (slot != null && pcm != null) {
            engine.load(slot, pcm, restored?.root ?: Track.DRUM_PITCH, restored?.cutoff ?: 127)
        }
        undoProject = null
        undoSlots = emptyList()
        undoVocalSlot = null
        revise(previous, "Undone")
    }

    fun loadWav(name: String, bytes: ByteArray) {
        val pcm = WavPcm.decode(bytes)
        if (pcm == null) {
            setStatus("WAV needs PCM")
            return
        }
        val slot = runBlocking { mutex.withLock { sampleSlot() } }
        val path = persistSample(slot, WavPcm.encode(pcm))
        engine.load(slot, pcm, Track.DRUM_PITCH, 127)
        update {
            project = project.withSlotSample(SlotSample(slot, name, path))
            status = "Slot ${slot + 1} $name"
        }
    }

    fun learn(target: String) {
        val manager = midi
        if (manager == null) {
            setStatus("No MIDI")
            return
        }
        manager.learn(target)
        update {
            learning = target
            status = "MIDI learn $target"
        }
    }

    fun learnPad(index: Int) {
        learn("pad:$index")
    }

    fun learned(target: String) {
        update {
            learning = null
            status = "Learned $target"
        }
    }

    fun cycleMidi() {
        midi?.cycleInput() ?: setStatus("No MIDI")
    }

    fun syncHardware() {
        midi?.syncHardware() ?: setStatus("No MIDI")
    }

    fun setCutoff(value: Int) {
        val cutoff = value.coerceIn(1, 127)
        update {
            val slot = sampleSlot()
            val existing = project.slotSamples.find { it.slot == slot }
            val sample = (existing ?: SlotSample(slot, project.kit[slot].label)).copy(cutoff = cutoff)
            project = project.withSlotSample(sample)
            engine.setCutoff(slot, cutoff)
            status = "Cutoff $cutoff"
        }
    }

    fun revise(next: Project, statusText: String) {
        val normalized = next.normalized()
        update {
            project = normalized
            cursorRow = cursorRow.coerceIn(0, project.patternLength - 1)
            nextRow = nextRow.coerceIn(0, project.patternLength - 1)
            status = statusText
        }
    }

    fun replaceProject(loaded: Project) {
        clock.stop()
        val normalized = loaded.normalized()
        normalized.slotSamples.forEach { slot ->
            val path = slot.path ?: return@forEach
            val bytes = readPersistedSample(path) ?: return@forEach
            val pcm = WavPcm.decode(bytes) ?: return@forEach
            engine.load(slot.slot, pcm, slot.root, slot.cutoff)
        }
        update {
            project = normalized
            playing = false
            recording = false
            playheadRow = null
            cursorChannel = 0
            cursorRow = 0
            nextRow = 0
            pendingPattern = null
            chainStep = 0
            followChain = true
            chainJump = false
            litPads = emptySet()
            capturing = false
            learning = null
            status = "Opened ${project.name}"
        }
    }

    fun setStatus(text: String) {
        update { status = text }
    }

    fun setMidiDevice(name: String) {
        update { midiDevice = name.ifBlank { "No MIDI" } }
    }

    fun close() {
        midi?.close()
        clock.close()
        flashScope.cancel()
    }

    private fun playingNow(): Boolean = runBlocking { mutex.withLock { playing } }

    private fun sampleSlot(): Int =
        if (padMode == PadMode.SIXTEEN_LEVELS) levelSlot else cursorChannel

    private fun commitMic(slot: Int) {
        val taken = engine.stopCapture()
        armedMicSlot = slot
        if (taken == null) {
            status = "Mic empty"
            return
        }
        val path = persistSample(slot, WavPcm.encode(taken))
        engine.load(slot, taken, Track.DRUM_PITCH, 127)
        project = project.withSlotSample(SlotSample(slot, "mic", path))
        status = "Sampled slot ${slot + 1}"
    }

    private fun applyPatternRequest(index: Int) {
        if (index !in 0 until Track.PATTERNS) return
        if (playing) {
            pendingPattern = index
            status = "Pattern ${index + 1} on next row"
        } else {
            project = project.copy(activePattern = index)
            pendingPattern = null
            status = "Pattern ${index + 1}"
        }
    }

    private fun write(channel: Int, row: Int, pitch: Int, instrument: Int, volume: Int) {
        val safeRow = row.coerceIn(0, project.patternLength - 1)
        val safeChannel = channel.coerceIn(0, Track.CHANNELS - 1)
        val existing = project.patterns[project.activePattern].channels[safeChannel].cells[safeRow]
        val cell = Cell(pitch, instrument, volume, existing.effect)
        project = project.withCell(project.activePattern, safeChannel, safeRow, cell)
        status = CellFormat.format(cell.clamped())
    }

    private fun light(pad: Int) {
        litPads = litPads + pad
        if (playing) return
        val token = ++flashToken[pad]
        flashScope.launch {
            delay(90)
            mutex.withLock {
                if (flashToken[pad] != token) return@withLock
                litPads = litPads - pad
                publish()
            }
        }
    }

    private fun update(block: () -> Unit) {
        runBlocking {
            mutex.withLock {
                block()
                publish()
            }
        }
    }

    private fun publish() {
        _state.value = snapshot()
    }

    private fun snapshot() = WorkstationState(
        project = project,
        cursorChannel = cursorChannel,
        cursorRow = cursorRow,
        playheadRow = playheadRow,
        playing = playing,
        recording = recording,
        padMode = padMode,
        levelSlot = levelSlot,
        armedMicSlot = armedMicSlot,
        capturing = capturing,
        learning = learning,
        litPads = litPads.toSet(),
        pendingPattern = pendingPattern,
        octave = octave,
        chainStep = chainStep,
        midiDevice = midiDevice,
        status = status,
    )

    private fun advanceChain() {
        val chain = project.chain
        if (!followChain || chain.isEmpty() || playheadRow == null || nextRow != 0) return
        chainStep = (chainStep.coerceIn(0, chain.lastIndex) + 1) % chain.size
        val index = chain[chainStep]
        if (index == project.activePattern) return
        project = project.copy(activePattern = index)
        status = project.patterns[index].name
    }
}

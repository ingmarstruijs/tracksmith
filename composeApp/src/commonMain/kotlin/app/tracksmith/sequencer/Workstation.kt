package app.tracksmith.sequencer

import app.tracksmith.audio.ForgedSample
import app.tracksmith.audio.SampleForge
import app.tracksmith.audio.VoiceEngine
import app.tracksmith.audio.WavPcm
import app.tracksmith.audio.persistSample
import app.tracksmith.audio.DemoKit
import app.tracksmith.audio.readPersistedSample
import app.tracksmith.domain.Arrangement
import app.tracksmith.domain.Cell
import app.tracksmith.domain.CellFormat
import app.tracksmith.domain.PadMode
import app.tracksmith.domain.Project
import app.tracksmith.domain.SlotSample
import app.tracksmith.domain.Track
import app.tracksmith.vocal.VocalAccompaniment
import app.tracksmith.midi.AkaiMpkMiniDriver
import app.tracksmith.midi.UniversalMidiManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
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
    val mutedColumns: Set<Int>,
    val padMode: PadMode,
    val levelSlot: Int,
    val armedMicSlot: Int?,
    val capturing: Boolean,
    val learning: String?,
    val litPads: Set<Int>,
    val pendingPattern: Int?,
    val octave: Int,
    val chainStep: Int,
    val loopStep: Int,
    val midiDevice: String,
    val suggestRhythm: Boolean,
    val selecting: Boolean,
    val anchorChannel: Int,
    val anchorRow: Int,
    val chooseArrangement: Boolean,
    val micOpen: Boolean,
    val micName: String,
    val micLevel: Float,
    val forgeOffer: ForgeOffer?,
    val swing: Int,
    val delay: Int,
    val drive: Int,
    val master: Int,
    val status: String,
) {
    fun selectionOffer(): SelectionOffer? {
        if (!selecting) return null
        val rowStart = minOf(anchorRow, cursorRow)
        val rowEnd = maxOf(anchorRow, cursorRow)
        val channelStart = minOf(anchorChannel, cursorChannel)
        val channelEnd = maxOf(anchorChannel, cursorChannel)
        if (rowStart == rowEnd && channelStart == channelEnd) return null
        var melody = (channelEnd + 1) % Track.CHANNELS
        var guard = 0
        while (melody in channelStart..channelEnd && guard < Track.CHANNELS) {
            melody = (melody + 1) % Track.CHANNELS
            guard += 1
        }
        val melodyChannel = if (melody in channelStart..channelEnd) -1 else melody
        return SelectionOffer(rowStart, rowEnd, channelStart, channelEnd, melodyChannel)
    }

    fun covers(channel: Int, row: Int): Boolean {
        if (!selecting) return channel == cursorChannel && row == cursorRow
        val channelStart = minOf(anchorChannel, cursorChannel)
        val channelEnd = maxOf(anchorChannel, cursorChannel)
        val rowStart = minOf(anchorRow, cursorRow)
        val rowEnd = maxOf(anchorRow, cursorRow)
        return channel in channelStart..channelEnd && row in rowStart..rowEnd
    }
}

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
    private var mutedColumns: Set<Int> = emptySet()
    private var padMode: PadMode = PadMode.DRUM_KIT
    private var levelSlot: Int = 0
    private var armedMicSlot: Int? = null
    private var capturing: Boolean = false
    private var learning: String? = null
    private var litPads: Set<Int> = emptySet()
    private var pendingPattern: Int? = null
    private var chainStep: Int = 0
    private var loopStep: Int = -1
    private var followChain: Boolean = true
    private var chainJump: Boolean = false
    private var octave: Int = 4
    private var midiDevice: String = "No MIDI"
    private var suggestRhythm: Boolean = false
    private var selecting: Boolean = false
    private var anchorChannel: Int = 0
    private var anchorRow: Int = 0
    private var confirmNew: Boolean = false
    private var chooseArrangement: Boolean = false
    private var micOpen: Boolean = false
    private var micName: String = "No microphone"
    private var micLevel: Float = 0f
    private var micJob: Job? = null
    private var forgeDraft: ForgedSample? = null
    private var forgeSlot: Int = 0
    private var forgeTake: Int = 0
    private var forgeTune: Int = 0
    private var forgeDecay: Int = 0
    private var forgeTone: Int = 0
    private var forgePrompt: String = ""
    private var swingAmount: Int = 0
    private var delayMix: Int = 0
    private var driveAmount: Int = 0
    private var masterAmount: Int = 127
    private var clip: Clip? = null
    private var status: String = "Ready"
    private val flashToken = IntArray(Track.PADS)
    private var undoProject: Project? = null
    private var undoSlots: List<Int> = emptyList()
    private var undoVocalSlot: Int? = null
    private val _state = MutableStateFlow(snapshot())
    val state: StateFlow<WorkstationState> = _state.asStateFlow()
    val spectrum: StateFlow<FloatArray> get() = engine.spectrum

    init {
        mountSamples(project)
        publish()
    }

    fun restart() {
        clock.stop()
        update {
            playing = false
            playheadRow = null
            pendingPattern = null
            chainJump = false
            litPads = emptySet()
            cursorRow = 0
            nextRow = 0
            if (project.chain.isNotEmpty()) {
                chainStep = 0
                followChain = true
                project = project.copy(activePattern = project.chain[0])
            }
        }
        play()
    }

    fun requestPlay() {
        val index = runBlocking {
            mutex.withLock {
                if (playing) return@withLock -2
                chooseArrangement = false
                project.arrangement
            }
        }
        if (index >= 0) playArrangement(index)
    }

    fun playArrangement(index: Int) {
        val chosen = state.value.project.arrangements.getOrNull(index) ?: return
        if (chosen.bars.isEmpty()) {
            selectArrangement(index)
            update {
                chooseArrangement = false
                status = "${chosen.name} has no bars."
            }
            return
        }
        selectArrangement(index)
        update {
            chooseArrangement = false
            cursorRow = 0
            nextRow = 0
            chainStep = 0
        }
        play()
    }

    fun dismissArrangementChoice() {
        update {
            chooseArrangement = false
            status = "Play cancelled."
        }
    }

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
                confirmNew = false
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
            chooseArrangement = false
            status = "Stopped"
        }
    }

    fun togglePlay() {
        val start = runBlocking { mutex.withLock { !playing } }
        if (start) requestPlay() else stop()
    }

    fun toggleColumnMute(column: Int) {
        if (column !in 0 until Track.CHANNELS) return
        update {
            val mute = column !in mutedColumns
            mutedColumns = if (mute) mutedColumns + column else mutedColumns - column
            if (mute) engine.stopTrackerChannel(column)
            status = "Column ${column + 1} ${if (mute) "muted" else "unmuted"}"
        }
    }

    fun toggleRecord() {
        update {
            recording = !recording
            status = if (recording) {
                "REC on. Pad hits and keys go into the grid."
            } else {
                "REC off. Pads and keys play, the grid stays."
            }
        }
    }

    fun setBpm(bpm: Int, hardware: Boolean = true) {
        val clamped = bpm.coerceIn(Track.MIN_BPM, Track.MAX_BPM)
        val shown = AkaiMpkMiniDriver.deviceBpm(clamped)
        update {
            project = project.copy(bpm = clamped).normalized()
            status = if (shown == clamped) "$clamped BPM" else "$clamped BPM, MPK shows $shown"
        }
        clock.setBpm(clamped)
        if (hardware) pushHardware()
    }

    fun setTempoKnob(value: Int) {
        setBpm(AkaiMpkMiniDriver.tempoFromKnob(value, Track.MIN_BPM, Track.MAX_BPM), hardware = false)
    }

    fun setLevel(value: Int) = setPadLevel(sampleSlot(), value)

    fun nudgePadLevel(slot: Int, delta: Int) {
        if (delta == 0) return
        val current = runBlocking {
            mutex.withLock { project.slotSamples.find { it.slot == slot }?.level ?: 127 }
        }
        setPadLevel(slot, current + delta)
    }

    fun setPadLevel(slot: Int, value: Int) {
        if (slot !in 0 until Track.PADS) return
        val level = value.coerceIn(0, 127)
        update {
            val existing = project.slotSamples.find { it.slot == slot }
            val sample = (existing ?: SlotSample(slot, project.kit[slot].label)).copy(level = level)
            project = project.withSlotSample(sample)
            status = "Pad ${slot + 1} level $level"
        }
        engine.setLevel(slot, level)
    }

    fun setTune(value: Int) = setPadTune(sampleSlot(), AkaiMpkMiniDriver.tuneOffset(value))

    fun nudgePadTune(slot: Int, delta: Int) {
        if (delta == 0) return
        val current = runBlocking {
            mutex.withLock {
                (project.slotSamples.find { it.slot == slot }?.root ?: Track.DRUM_PITCH) - Track.DRUM_PITCH
            }
        }
        setPadTune(slot, current + delta)
    }

    fun setPadTune(slot: Int, semitones: Int) {
        if (slot !in 0 until Track.PADS) return
        val offset = semitones.coerceIn(-24, 24)
        val root = (Track.DRUM_PITCH + offset).coerceIn(0, Track.MAX_PITCH)
        update {
            val existing = project.slotSamples.find { it.slot == slot }
            val sample = (existing ?: SlotSample(slot, project.kit[slot].label)).copy(root = root)
            project = project.withSlotSample(sample)
            status = if (offset >= 0) "Pad ${slot + 1} tune +$offset" else "Pad ${slot + 1} tune $offset"
        }
        engine.setRoot(slot, root)
    }

    fun setDecay(value: Int) = setPadDecay(sampleSlot(), value)

    fun nudgePadDecay(slot: Int, delta: Int) {
        if (delta == 0) return
        val current = runBlocking {
            mutex.withLock { project.slotSamples.find { it.slot == slot }?.decay ?: 127 }
        }
        setPadDecay(slot, current + delta)
    }

    fun setPadDecay(slot: Int, value: Int) {
        if (slot !in 0 until Track.PADS) return
        val decay = value.coerceIn(1, 127)
        update {
            val existing = project.slotSamples.find { it.slot == slot }
            val sample = (existing ?: SlotSample(slot, project.kit[slot].label)).copy(decay = decay)
            project = project.withSlotSample(sample)
            status = "Pad ${slot + 1} decay $decay"
        }
        engine.setDecay(slot, decay)
    }

    fun setSwing(value: Int) {
        val swing = value.coerceIn(0, 127)
        swingAmount = swing
        clock.setSwing(swing)
        update { status = if (swing == 0) "Swing straight" else "Swing $swing" }
    }

    fun setDelay(value: Int) {
        val mix = value.coerceIn(0, 127)
        delayMix = mix
        engine.setDelay(mix)
        update { status = if (mix == 0) "Delay off" else "Delay $mix" }
    }

    fun setDrive(value: Int) {
        val amount = value.coerceIn(0, 127)
        driveAmount = amount
        engine.setDrive(amount)
        update { status = if (amount == 0) "Drive off" else "Drive $amount" }
    }

    fun setMaster(value: Int) {
        val amount = value.coerceIn(0, 127)
        masterAmount = amount
        engine.setMaster(amount)
        update { status = if (amount == 0) "Master off" else "Master $amount" }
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

    fun loopBar(step: Int) {
        update {
            if (step !in project.chain.indices) return@update
            if (loopStep == step) {
                loopStep = -1
                status = "Loop off."
                return@update
            }
            loopStep = step
            chainStep = step
            followChain = true
            chainJump = true
            val pattern = project.chain[step]
            applyPatternRequest(pattern)
            status = "Looping ${project.patterns[pattern].name}."
        }
    }

    fun setPadMode(mode: PadMode) {
        update {
            if (padMode == PadMode.MIC_SAMPLE && mode != PadMode.MIC_SAMPLE && capturing) {
                commitMic(armedMicSlot ?: 0)
                capturing = false
            }
            padMode = mode
            status = when (mode) {
                PadMode.DRUM_KIT -> "DRUM. REC writes pad hits into the grid."
                PadMode.MIC_SAMPLE -> "MIC opens the microphone. The bar is its level."
                else -> mode.label
            }
        }
        followMic(mode == PadMode.MIC_SAMPLE)
    }

    fun setLevelSlot(slot: Int) {
        update { levelSlot = slot.coerceIn(0, Track.PADS - 1) }
    }

    fun nudgeOctave(delta: Int) {
        update {
            octave = (octave + delta).coerceIn(0, 8)
            status = octaveStatus(octave)
        }
        pushHardware()
    }

    fun setOctave(value: Int) {
        update {
            octave = value.coerceIn(0, 8)
            status = octaveStatus(octave)
        }
        pushHardware()
    }

    private fun octaveStatus(value: Int): String {
        val shown = AkaiMpkMiniDriver.deviceOctave(value)
        return if (shown == value) "Octave $value" else "Octave $value, MPK stays at $shown"
    }

    private fun pushHardware() {
        midi?.follow(state.value.project.bpm, state.value.octave)
    }

    fun setCursor(channel: Int, row: Int) {
        update {
            cursorChannel = channel.coerceIn(0, Track.CHANNELS - 1)
            cursorRow = row.coerceIn(0, project.patternLength - 1)
            anchorChannel = cursorChannel
            anchorRow = cursorRow
            selecting = false
        }
    }

    fun selectBlock(channel: Int, row: Int, channelTo: Int, rowTo: Int) {
        update {
            val last = project.patternLength - 1
            anchorChannel = channel.coerceIn(0, Track.CHANNELS - 1)
            anchorRow = row.coerceIn(0, last)
            cursorChannel = channelTo.coerceIn(0, Track.CHANNELS - 1)
            cursorRow = rowTo.coerceIn(0, last)
            selecting = anchorChannel != cursorChannel || anchorRow != cursorRow
        }
    }

    fun addBar(slot: Int = -1) {
        update {
            val chosen = if (slot in 0 until Track.PATTERNS) slot else project.activePattern
            val bars = project.chain + chosen
            project = project.withActiveArrangement(bars)
            status = "Added ${project.patterns[chosen].name}. SAVE writes this arrangement with the song."
        }
    }

    fun removeBar(step: Int = -1) {
        update {
            if (project.chain.isEmpty()) {
                status = "This arrangement has no bars."
                return@update
            }
            val index = if (step in project.chain.indices) step else chainStep.coerceIn(0, project.chain.lastIndex)
            val bars = project.chain.filterIndexed { at, _ -> at != index }
            project = project.withActiveArrangement(bars)
            chainStep = index.coerceAtMost(bars.lastIndex.coerceAtLeast(0))
            loopStep = when {
                loopStep == index -> -1
                loopStep > index -> loopStep - 1
                else -> loopStep
            }
            status = "Removed bar ${index + 1}."
        }
    }

    fun moveBar(from: Int, to: Int) {
        update {
            if (from !in project.chain.indices || to !in project.chain.indices || from == to) return@update
            val bars = project.chain.toMutableList()
            val bar = bars.removeAt(from)
            bars.add(to, bar)
            project = project.withActiveArrangement(bars)
            chainStep = to
            loopStep = when {
                loopStep < 0 -> loopStep
                loopStep == from -> to
                from < to && loopStep in (from + 1)..to -> loopStep - 1
                to < from && loopStep in to until from -> loopStep + 1
                else -> loopStep
            }
            val name = project.patterns[bar].name
            status = "Moved $name to bar ${to + 1}."
        }
    }

    fun duplicateBar(step: Int) {
        update {
            if (step !in project.chain.indices) return@update
            val bars = project.chain.toMutableList()
            bars.add(step + 1, bars[step])
            project = project.withActiveArrangement(bars)
            chainStep = step + 1
            if (loopStep > step) loopStep += 1
            val name = project.patterns[bars[step]].name
            status = "Copied $name after bar ${step + 1}."
        }
    }

    fun newArrangement() {
        update {
            val books = project.arrangements.ifEmpty { listOf(Arrangement("Main", project.chain)) }
            val name = "Take ${books.size + 1}"
            val next = books + Arrangement(name, emptyList())
            project = project.copy(
                arrangements = next,
                arrangement = next.lastIndex,
                chain = emptyList(),
            ).normalized()
            chainStep = 0
            loopStep = -1
            followChain = false
            status = "$name is empty. ADD puts the slot on screen at the end. The previous arrangement stays in the song."
        }
    }

    fun selectArrangement(index: Int) {
        update {
            if (index !in project.arrangements.indices) return@update
            val chosen = project.arrangements[index]
            project = project.copy(arrangement = index, chain = chosen.bars).normalized()
            chainStep = 0
            loopStep = -1
            followChain = chosen.bars.isNotEmpty()
            if (chosen.bars.isNotEmpty()) {
                project = project.copy(activePattern = chosen.bars.first())
            }
            status = "${chosen.name}. ${chosen.bars.size} bars."
        }
    }

    fun deleteArrangement() {
        update {
            if (project.arrangements.size <= 1) {
                status = "The song keeps this arrangement."
                return@update
            }
            val index = project.arrangement.coerceIn(0, project.arrangements.lastIndex)
            val removed = project.arrangements[index].name
            val books = project.arrangements.filterIndexed { at, _ -> at != index }
            val next = index.coerceAtMost(books.lastIndex)
            val chosen = books[next]
            project = project.copy(
                arrangements = books,
                arrangement = next,
                chain = chosen.bars,
            ).normalized()
            chainStep = 0
            loopStep = -1
            followChain = chosen.bars.isNotEmpty()
            if (chosen.bars.isNotEmpty()) {
                project = project.copy(activePattern = chosen.bars.first())
            }
            status = "Removed $removed. ${chosen.name} is on screen."
        }
    }

    fun renameSong(name: String) {
        val cleaned = name.trim().take(32)
        if (cleaned.isEmpty()) return
        update {
            project = project.copy(name = cleaned).normalized()
            status = cleaned
        }
    }

    fun renameArrangement(name: String) {
        val cleaned = name.trim().take(24)
        if (cleaned.isEmpty()) return
        update {
            project = project.withActiveArrangement(project.chain, cleaned)
            status = cleaned
        }
    }

    fun forge(prompt: String) {
        val slot = runBlocking { mutex.withLock { sampleSlot() } }
        forgeSlot = slot
        forgePrompt = prompt.ifBlank { SampleForge.voiceName(slot) }
        forgeTake = 0
        forgeTune = 0
        forgeDecay = 0
        forgeTone = 0
        publishForge("Preview. HEAR it, try ANOTHER, or KEEP it on pad ${slot + 1}.")
    }

    fun hearForge() {
        val draft = forgeDraft ?: return
        engine.preview(draft.pcm, draft.root, draft.root)
        setStatus("Playing ${draft.name}. KEEP puts it on pad ${forgeSlot + 1}.")
    }

    fun anotherForge() {
        if (forgeDraft == null) return
        forgeTake = (forgeTake + 1) % 5
        publishForge("Another take of ${forgePrompt}.")
    }

    fun nudgeForge(tune: Int = 0, decay: Int = 0, tone: Int = 0) {
        if (forgeDraft == null) return
        forgeTune = (forgeTune + tune).coerceIn(-12, 12)
        forgeDecay = (forgeDecay + decay).coerceIn(-48, 48)
        forgeTone = (forgeTone + tone).coerceIn(-4, 4)
        publishForge("Preview tuned ${signed(forgeTune)} st.")
    }

    fun keepForge() {
        val draft = forgeDraft ?: return
        val slot = forgeSlot
        val path = persistSample(slot, WavPcm.encode(draft.pcm))
        engine.load(slot, draft.pcm, draft.root, 127)
        forgeDraft = null
        update {
            project = project.withSlotSample(SlotSample(slot, draft.name, path, root = draft.root))
            status = "Kept ${draft.name} on pad ${slot + 1}."
        }
    }

    fun discardForge() {
        if (forgeDraft == null) return
        forgeDraft = null
        update { status = "Preview discarded." }
    }

    private fun publishForge(message: String) {
        val forged = SampleForge.render(
            forgePrompt,
            take = forgeTake,
            tune = forgeTune,
            decayBias = forgeDecay,
            cutoffBias = forgeTone * 0.12f,
        )
        forgeDraft = forged
        update { status = message }
    }

    private fun signed(value: Int): String = if (value > 0) "+$value" else value.toString()

    fun moveCursor(channels: Int, rows: Int, extend: Boolean = false) {
        update {
            cursorChannel = (cursorChannel + channels).mod(Track.CHANNELS)
            cursorRow = (cursorRow + rows).mod(project.patternLength)
            if (extend) {
                selecting = true
            } else {
                anchorChannel = cursorChannel
                anchorRow = cursorRow
                selecting = false
            }
        }
    }

    fun inspectPad(index: Int) {
        if (index !in 0 until Track.PADS) return
        update {
            cursorChannel = index
            anchorChannel = index
            anchorRow = cursorRow
            selecting = false
            val sample = project.slotSamples.find { it.slot == index }
            val sound = sample?.name ?: project.kit[index].label
            status = "Pad ${index + 1} $sound. Drop a wav here. Right-click learns MIDI. RHYTHM repeats this pad."
        }
    }

    fun newSong(): Boolean {
        var replaced = false
        update {
            if (!confirmNew) {
                confirmNew = true
                status = "New again replaces this song with an empty one at 128."
                return@update
            }
            confirmNew = false
            suggestRhythm = false
            project = Project(name = "Untitled", bpm = 128).normalized()
            mutedColumns = emptySet()
            chainStep = 0
            loopStep = -1
            followChain = false
            cursorChannel = 0
            cursorRow = 0
            anchorChannel = 0
            anchorRow = 0
            selecting = false
            playheadRow = null
            replaced = true
            status = "Empty song. SLOT is one pattern. SONG is the bar order, still empty, so SLOT 01 loops."
        }
        if (replaced) pushHardware()
        return replaced
    }

    fun continueSelection() {
        update {
            val offer = snapshot().selectionOffer()
            if (offer == null) {
                status = "Select a block first."
                return@update
            }
            if (offer.rowEnd >= project.patternLength - 1) {
                status = "That block already reaches the end of the pattern."
                return@update
            }
            undoProject = project
            undoSlots = emptyList()
            undoVocalSlot = null
            val pattern = project.patterns[project.activePattern]
            val span = offer.rowEnd - offer.rowStart + 1
            for (row in (offer.rowEnd + 1) until project.patternLength) {
                val source = offer.rowStart + (row - offer.rowStart) % span
                for (channel in offer.channelStart..offer.channelEnd) {
                    val cell = pattern.channels[channel].cells[source]
                    project = project.withCell(project.activePattern, channel, row, cell)
                }
            }
            val lane = project.kit[offer.channelStart].short
            status = "Continued $lane from row ${offer.rowStart.toString(16).uppercase()}."
        }
    }

    fun melodyBeside() {
        update {
            val offer = snapshot().selectionOffer()
            if (offer == null) {
                status = "Select a block first."
                return@update
            }
            if (offer.melodyChannel !in 0 until Track.CHANNELS) {
                status = "Every lane is in the selection."
                return@update
            }
            val pattern = project.patterns[project.activePattern]
            val span = offer.rowEnd - offer.rowStart + 1
            val hits = BooleanArray(span) { offset ->
                val row = offer.rowStart + offset
                (offer.channelStart..offer.channelEnd).any { channel ->
                    pattern.channels[channel].cells[row].pitch != null
                }
            }
            if (hits.none { it }) {
                status = "That block has no notes to follow."
                return@update
            }
            undoProject = project
            undoSlots = emptyList()
            undoVocalSlot = null
            val degrees = intArrayOf(0, 3, 7, 10, 12)
            var step = 0
            var notes = 0
            for (row in offer.rowStart until project.patternLength) {
                if (!hits[(row - offer.rowStart) % span]) continue
                val pitch = (Track.DRUM_PITCH + 12 + degrees[step % degrees.size]).coerceIn(0, Track.MAX_PITCH)
                project = project.withCell(
                    project.activePattern,
                    offer.melodyChannel,
                    row,
                    Cell(pitch, offer.melodyChannel + 1, 0x58, 0),
                )
                step += 1
                notes += 1
            }
            val from = project.kit[offer.channelStart].short
            val onto = project.kit[offer.melodyChannel].short
            status = "Melody on $onto follows $from. $notes notes."
        }
    }

    fun pullRhythm() {
        update {
            confirmNew = false
            suggestRhythm = false
            val slot = sampleSlot()
            val instrument = slot + 1
            var wrote = 0
            for (row in 0 until project.patternLength) {
                val beat = row % 4 == 0
                val offbeat = row % 4 == 2
                if (!beat && !offbeat) continue
                val volume = if (beat) Track.DEFAULT_VOLUME else 0x40
                project = project.withCell(
                    project.activePattern,
                    slot,
                    row,
                    Cell(Track.DRUM_PITCH, instrument, volume, 0),
                )
                wrote += 1
            }
            val name = project.slotSamples.find { it.slot == slot }?.name ?: project.kit[slot].short
            status = "Rhythm wrote $name on downbeats and offbeats. $wrote hits."
        }
    }

    fun clearRow() {
        update {
            confirmNew = false
            for (channel in 0 until Track.CHANNELS) {
                project = project.withCell(project.activePattern, channel, cursorRow, Cell())
            }
            selecting = false
            status = "Cleared row ${cursorRow.toString(16).uppercase().padStart(2, '0')}"
        }
    }

    fun clearColumn() {
        update {
            confirmNew = false
            for (row in 0 until project.patternLength) {
                project = project.withCell(project.activePattern, cursorChannel, row, Cell())
            }
            selecting = false
            status = "Cleared column ${cursorChannel + 1}"
        }
    }

    fun clearSelection() {
        update {
            confirmNew = false
            val (channelStart, channelEnd, rowStart, rowEnd) = selectionBounds()
            for (row in rowStart..rowEnd) {
                for (channel in channelStart..channelEnd) {
                    project = project.withCell(project.activePattern, channel, row, Cell())
                }
            }
            selecting = false
            anchorChannel = cursorChannel
            anchorRow = cursorRow
            status = "Cleared"
        }
    }

    fun copySelection() {
        update {
            val (channelStart, channelEnd, rowStart, rowEnd) = selectionBounds()
            clip = Clip(
                channels = channelEnd - channelStart + 1,
                rows = rowEnd - rowStart + 1,
                cells = capture(channelStart, channelEnd, rowStart, rowEnd),
            )
            status = "Copied ${clip?.rows}×${clip?.channels}"
        }
    }

    fun pasteSelection() {
        update {
            val taken = clip
            if (taken == null) {
                status = "Nothing copied"
                return@update
            }
            confirmNew = false
            paste(cursorChannel, cursorRow, taken)
            status = "Pasted ${taken.rows}×${taken.channels}"
        }
    }

    fun duplicateSelection() {
        update {
            confirmNew = false
            val (channelStart, channelEnd, rowStart, rowEnd) = selectionBounds()
            val taken = Clip(
                channels = channelEnd - channelStart + 1,
                rows = rowEnd - rowStart + 1,
                cells = capture(channelStart, channelEnd, rowStart, rowEnd),
            )
            clip = taken
            paste(channelStart, rowEnd + 1, taken)
            status = "Duplicated below the selection"
        }
    }

    fun jumpToRow(row: Int) {
        update { cursorRow = row.coerceIn(0, project.patternLength - 1) }
    }

    fun enterPitch(pitch: Int, velocity: Int = Track.DEFAULT_VOLUME) {
        update {
            val instrument = (if (padMode == PadMode.SIXTEEN_LEVELS) levelSlot else cursorChannel) + 1
            val level = velocity.coerceIn(1, 127)
            engine.noteOn(instrument - 1, level, pitch)
            if (!recording) return@update
            val row = if (playing) playheadRow ?: cursorRow else cursorRow
            write(cursorChannel, row, pitch, instrument, level)
            if (!playing) cursorRow = (row + 1) % project.patternLength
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
                        status = "Recording pad ${index + 1}. Tap it again to keep the take."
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
            project.patterns[project.activePattern].channels.forEachIndexed { column, channel ->
                if (column in mutedColumns) return@forEachIndexed
                val cell = channel.cells.getOrNull(row) ?: return@forEachIndexed
                val pitch = cell.pitch
                if (pitch != null && cell.instrument in 1..Track.PADS) {
                    pads += cell.instrument - 1
                    engine.noteOn(cell.instrument - 1, cell.volume.coerceAtLeast(1), pitch, trackerChannel = column)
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
        val factory = factorySample(slot)
        if (pcm == null || (factory != null && pcm.contentEquals(factory))) {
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
            suggestRhythm = true
            status = "${plan.detail} RHYTHM repeats the pad under the cursor."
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
            suggestRhythm = true
            status = "Slot ${slot + 1} $name is on this pad. RHYTHM repeats it on the downbeats and offbeats."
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

    fun setCutoff(value: Int) = setPadCutoff(sampleSlot(), value)

    fun nudgePadCutoff(slot: Int, delta: Int) {
        if (delta == 0) return
        val current = runBlocking {
            mutex.withLock { project.slotSamples.find { it.slot == slot }?.cutoff ?: 127 }
        }
        setPadCutoff(slot, current + delta)
    }

    fun setPadCutoff(slot: Int, value: Int) {
        if (slot !in 0 until Track.PADS) return
        val cutoff = value.coerceIn(1, 127)
        update {
            val existing = project.slotSamples.find { it.slot == slot }
            val sample = (existing ?: SlotSample(slot, project.kit[slot].label)).copy(cutoff = cutoff)
            project = project.withSlotSample(sample)
            engine.setCutoff(slot, cutoff)
            status = "Pad ${slot + 1} cutoff $cutoff"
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
        mountSamples(normalized)
        update {
            project = normalized
            playing = false
            recording = false
            mutedColumns = emptySet()
            playheadRow = null
            cursorChannel = 0
            cursorRow = 0
            nextRow = 0
            pendingPattern = null
            chainStep = 0
            loopStep = -1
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
            status = "No microphone, or the take was silent."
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
            status = "Slot ${index + 1} on the next row"
        } else {
            project = project.copy(activePattern = index)
            pendingPattern = null
            status = "Slot ${index + 1}"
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

    private fun factorySample(slot: Int): FloatArray? {
        val path = project.slotSamples.find { it.slot == slot }?.path ?: return null
        if (!path.startsWith("bundled:")) return null
        val bytes = DemoKit.wav(path.removePrefix("bundled:")) ?: return null
        return WavPcm.decode(bytes)
    }

    private fun mountSamples(loaded: Project) {
        loaded.slotSamples.forEach { slot ->
            engine.setLevel(slot.slot, slot.level)
            engine.setDecay(slot.slot, slot.decay)
            engine.setRoot(slot.slot, slot.root)
            engine.setCutoff(slot.slot, slot.cutoff)
            val path = slot.path ?: return@forEach
            val bytes = if (path.startsWith("bundled:")) {
                DemoKit.wav(path.removePrefix("bundled:"))
            } else {
                readPersistedSample(path)
            } ?: return@forEach
            val pcm = WavPcm.decode(bytes) ?: return@forEach
            engine.load(slot.slot, pcm, slot.root, slot.cutoff)
        }
        driveAmount = 0
        engine.setDrive(0)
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
        mutedColumns = mutedColumns,
        padMode = padMode,
        levelSlot = levelSlot,
        armedMicSlot = armedMicSlot,
        capturing = capturing,
        learning = learning,
        litPads = litPads.toSet(),
        pendingPattern = pendingPattern,
        octave = octave,
        chainStep = chainStep,
        loopStep = loopStep,
        midiDevice = midiDevice,
        suggestRhythm = suggestRhythm,
        selecting = selecting,
        anchorChannel = anchorChannel,
        anchorRow = anchorRow,
        chooseArrangement = chooseArrangement,
        micOpen = micOpen,
        micName = micName,
        micLevel = micLevel,
        forgeOffer = forgeDraft?.let {
            ForgeOffer(
                slot = forgeSlot,
                name = it.name,
                take = forgeTake,
                tune = forgeTune,
                decay = forgeDecay,
                tone = forgeTone,
            )
        },
        swing = swingAmount,
        delay = delayMix,
        drive = driveAmount,
        master = masterAmount,
        status = status,
    )

    private fun followMic(on: Boolean) {
        clock.listenMic(on)
        micJob?.cancel()
        micJob = null
        if (!on) {
            update {
                micOpen = false
                micLevel = 0f
                micName = "No microphone"
            }
            return
        }
        micJob = flashScope.launch {
            while (isActive) {
                val meter = clock.micMeter()
                update {
                    micOpen = meter.open
                    micName = meter.name
                    micLevel = meter.level
                }
                delay(66)
            }
        }
    }

    private fun selectionBounds(): Selection {
        if (!selecting) return Selection(cursorChannel, cursorChannel, cursorRow, cursorRow)
        return Selection(
            channelStart = minOf(anchorChannel, cursorChannel),
            channelEnd = maxOf(anchorChannel, cursorChannel),
            rowStart = minOf(anchorRow, cursorRow),
            rowEnd = maxOf(anchorRow, cursorRow),
        )
    }

    private fun capture(channelStart: Int, channelEnd: Int, rowStart: Int, rowEnd: Int): List<Cell> {
        val pattern = project.patterns[project.activePattern]
        val cells = mutableListOf<Cell>()
        for (row in rowStart..rowEnd) {
            for (channel in channelStart..channelEnd) {
                cells += pattern.channels[channel].cells[row]
            }
        }
        return cells
    }

    private fun paste(channel: Int, row: Int, taken: Clip) {
        var index = 0
        for (dy in 0 until taken.rows) {
            for (dx in 0 until taken.channels) {
                val cell = taken.cells[index]
                index += 1
                val targetChannel = channel + dx
                val targetRow = row + dy
                if (targetChannel in 0 until Track.CHANNELS && targetRow in 0 until project.patternLength) {
                    project = project.withCell(project.activePattern, targetChannel, targetRow, cell)
                }
            }
        }
    }

    private fun advanceChain() {
        val chain = project.chain
        if (!followChain || chain.isEmpty() || playheadRow == null || nextRow != 0) return
        val here = chainStep.coerceIn(0, chain.lastIndex)
        if (loopStep == here) {
            chainStep = here
            return
        }
        chainStep = (here + 1) % chain.size
        val index = chain[chainStep]
        if (index == project.activePattern) return
        project = project.copy(activePattern = index)
        status = project.patterns[index].name
    }
}

data class ForgeOffer(
    val slot: Int,
    val name: String,
    val take: Int,
    val tune: Int,
    val decay: Int,
    val tone: Int,
)

data class SelectionOffer(
    val rowStart: Int,
    val rowEnd: Int,
    val channelStart: Int,
    val channelEnd: Int,
    val melodyChannel: Int,
)

private data class Selection(
    val channelStart: Int,
    val channelEnd: Int,
    val rowStart: Int,
    val rowEnd: Int,
)

private data class Clip(
    val channels: Int,
    val rows: Int,
    val cells: List<Cell>,
)

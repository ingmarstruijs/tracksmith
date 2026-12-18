package app.tracksmith.midi

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MidiLearnTest {
    @Test
    fun factoryPadsAndLearn() {
        val port = FakeMidiPort()
        val store = MemoryProfileStore()
        val pads = mutableListOf<Pair<Int, Int>>()
        val notes = mutableListOf<Int>()
        val transport = mutableListOf<String>()
        val learned = mutableListOf<String>()
        val manager = UniversalMidiManager(
            port = port,
            store = store,
            onPad = { pad, velocity -> pads += pad to velocity },
            onNote = { pitch, _ -> notes += pitch },
            onTransport = { transport += it },
            onCutoff = {},
            onStatus = {},
            onLearned = { learned += it },
        )
        manager.start()
        assertEquals(1, port.sent.count { it.kind == MidiKind.SYSEX })
        port.emit(MidiMessage(MidiKind.NOTE_ON, channel = 9, data1 = 36, data2 = 110))
        assertEquals(listOf(0 to 110), pads)
        port.emit(MidiMessage(MidiKind.NOTE_ON, channel = 0, data1 = 72, data2 = 80))
        assertEquals(listOf(72), notes)

        manager.learn("play")
        port.emit(MidiMessage(MidiKind.NOTE_ON, channel = 0, data1 = 60, data2 = 100))
        assertEquals(listOf("play"), learned)
        port.emit(MidiMessage(MidiKind.NOTE_ON, channel = 0, data1 = 60, data2 = 100))
        port.emit(MidiMessage(MidiKind.NOTE_OFF, channel = 0, data1 = 60, data2 = 0))
        port.emit(MidiMessage(MidiKind.NOTE_ON, channel = 0, data1 = 60, data2 = 90))
        assertEquals(listOf("play", "play"), transport)
        assertEquals("note", store.saved?.bindings?.find { it.target == "play" }?.kind)
    }

    @Test
    fun ramProgramKeepsTheDeviceDumpAndWritesPads() {
        val base = ByteArray(AkaiMpkMiniDriver.PROGRAM_BYTES)
        base[0] = 0xF0.toByte()
        base[1] = 0x47
        base[3] = 0x49
        base[4] = 0x67
        base[253] = 0xF7.toByte()
        assertTrue(AkaiMpkMiniDriver.isProgramDump(base))
        val written = AkaiMpkMiniDriver.ramProgram(base, intArrayOf(40, 41, 42, 43, 44, 45, 46, 47), 74)
        kotlin.test.assertNotNull(written)
        assertEquals(0x64, written[4].toInt() and 0xFF)
        assertEquals(0x76, written[6].toInt() and 0xFF)
        assertEquals(40, written[44].toInt() and 0xFF)
        assertEquals(47, written[65].toInt() and 0xFF)
        assertEquals(74, written[93].toInt() and 0xFF)
        assertEquals(0, written[AkaiMpkMiniDriver.TEMPO].toInt() and 0xFF)
        assertEquals(120, written[AkaiMpkMiniDriver.TEMPO + 1].toInt() and 0xFF)
        assertEquals(4, written[AkaiMpkMiniDriver.KEYBED_OCTAVE].toInt() and 0xFF)
        val fast = AkaiMpkMiniDriver.ramProgram(base, IntArray(8) { 36 + it }, 70, bpm = 128, keyOctave = 5)
        kotlin.test.assertNotNull(fast)
        assertEquals(1, fast[AkaiMpkMiniDriver.TEMPO].toInt() and 0xFF)
        assertEquals(0, fast[AkaiMpkMiniDriver.TEMPO + 1].toInt() and 0xFF)
        assertEquals(5, fast[AkaiMpkMiniDriver.KEYBED_OCTAVE].toInt() and 0xFF)
        assertEquals(44, fast[AkaiMpkMiniDriver.BANK_B].toInt() and 0xFF)
        assertEquals(51, fast[AkaiMpkMiniDriver.BANK_B + 21].toInt() and 0xFF)
        assertEquals(9, AkaiMpkMiniDriver.queryRam().size)
    }

    @Test
    fun programDumpReceivesTheAppTempoAndOctave() {
        val port = FakeMidiPort()
        val manager = UniversalMidiManager(
            port = port,
            store = MemoryProfileStore(),
            onPad = { _, _ -> },
            onNote = { _, _ -> },
            onTransport = {},
            onCutoff = {},
            onStatus = {},
            onLearned = {},
        )
        manager.follow(128, 5)
        manager.start()
        val dump = ByteArray(AkaiMpkMiniDriver.PROGRAM_BYTES)
        dump[0] = 0xF0.toByte()
        dump[1] = 0x47
        dump[3] = 0x49
        dump[4] = 0x67
        dump[253] = 0xF7.toByte()
        port.emit(MidiMessage(MidiKind.SYSEX, sysex = dump))
        val sent = port.sent.last { it.kind == MidiKind.SYSEX }.sysex
        kotlin.test.assertNotNull(sent)
        assertEquals(1, sent[AkaiMpkMiniDriver.TEMPO].toInt() and 0xFF)
        assertEquals(0, sent[AkaiMpkMiniDriver.TEMPO + 1].toInt() and 0xFF)
        assertEquals(5, sent[AkaiMpkMiniDriver.KEYBED_OCTAVE].toInt() and 0xFF)
        val tempoName = AkaiMpkMiniDriver.KNOB_BLOCK + 4 * AkaiMpkMiniDriver.KNOB_STRIDE + 4
        assertEquals('T'.code, sent[tempoName].toInt() and 0xFF)
        assertEquals(74, sent[tempoName - 3].toInt() and 0xFF)
    }

    @Test
    fun eightKnobsReachTheirJobs() {
        val port = FakeMidiPort()
        val controls = mutableListOf<Pair<String, Int>>()
        val manager = UniversalMidiManager(
            port = port,
            store = MemoryProfileStore(),
            onPad = { _, _ -> },
            onNote = { _, _ -> },
            onTransport = {},
            onCutoff = {},
            onStatus = {},
            onLearned = {},
            onControl = { target, value -> controls += target to value },
        )
        manager.start()
        port.emit(MidiMessage(MidiKind.CC, channel = 0, data1 = 71, data2 = 40))
        port.emit(MidiMessage(MidiKind.CC, channel = 0, data1 = 74, data2 = 64))
        assertEquals(listOf("level" to 40, "tempo" to 64), controls)
        assertEquals(40, AkaiMpkMiniDriver.tempoFromKnob(0))
        assertEquals(300, AkaiMpkMiniDriver.tempoFromKnob(127))
        assertEquals(0, AkaiMpkMiniDriver.tuneOffset(64))
    }

    @Test
    fun padBanksOnChannelTenPlayPadsAndKeysStayNotes() {
        val port = FakeMidiPort()
        val pads = mutableListOf<Int>()
        val notes = mutableListOf<Int>()
        val slots = mutableListOf<Int>()
        val manager = UniversalMidiManager(
            port = port,
            store = MemoryProfileStore(),
            onPad = { pad, _ -> pads += pad },
            onNote = { pitch, _ -> notes += pitch },
            onPattern = { slots += it },
            onTransport = {},
            onCutoff = {},
            onStatus = {},
            onLearned = {},
        )
        manager.start()
        port.emit(MidiMessage(MidiKind.NOTE_ON, channel = 9, data1 = 36, data2 = 90))
        port.emit(MidiMessage(MidiKind.NOTE_ON, channel = 9, data1 = 44, data2 = 90))
        port.emit(MidiMessage(MidiKind.NOTE_ON, channel = 0, data1 = 44, data2 = 90))
        assertEquals(listOf(0), pads)
        assertEquals(listOf(0), slots)
        assertEquals(listOf(44), notes)
    }

    @Test
    fun mk2DoesNotReceiveTheMk3Query() {
        val port = FakeMidiPort("MPKmini2")
        val manager = UniversalMidiManager(
            port = port,
            store = MemoryProfileStore(),
            onPad = { _, _ -> },
            onNote = { _, _ -> },
            onTransport = {},
            onCutoff = {},
            onStatus = {},
            onLearned = {},
        )
        manager.start()
        assertEquals(0, port.sent.size)
    }

    @Test
    fun mpkWinsOverASavedMapperAndThePrimaryPortWinsOverTheSecond() {
        assertEquals(1, preferredInput(listOf("Microsoft MIDI Mapper", "MPK mini 3"), "Microsoft MIDI Mapper"))
        assertEquals(
            1,
            preferredInput(listOf("MIDIIN2 (MPK mini 3)", "MPK mini 3"), ""),
        )
        val choice = chooseMidi(
            listOf(
                MidiEndpoint("MPK mini 3", transmits = true, receives = false, id = 0),
                MidiEndpoint("MPK mini 3", transmits = false, receives = true, id = 1),
            ),
            "MPK mini 3",
            "MPK mini 3",
        )
        assertEquals(0, choice.input?.id)
        assertEquals(1, choice.output?.id)
    }

    @Test
    fun k1CutoffWorksOnMpkEvenWithStaleProfileOrAlternateChannel() {
        val port = FakeMidiPort("MPK mini 3")
        val store = MemoryProfileStore().apply {
            saved = HardwareProfile(
                name = "Akai MPK Mini",
                device = "MPK mini 3",
                bindings = listOf(MidiBinding("cutoff", "note", channel = 9, number = 36)),
            )
        }
        val cutoffs = mutableListOf<Int>()
        val manager = UniversalMidiManager(
            port = port,
            store = store,
            onPad = { _, _ -> },
            onNote = { _, _ -> },
            onTransport = {},
            onCutoff = { cutoffs += it },
            onStatus = {},
            onLearned = {},
        )
        manager.start()
        port.emit(MidiMessage(MidiKind.CC, channel = 0, data1 = 70, data2 = 42))
        port.emit(MidiMessage(MidiKind.CC, channel = 2, data1 = 70, data2 = 88))
        assertEquals(listOf(42, 88), cutoffs)
    }
}

private class FakeMidiPort(private val device: String = "MPK mini 3") : MidiPort {
    val sent = mutableListOf<MidiMessage>()
    private var listener: ((MidiMessage) -> Unit)? = null

    override fun inputs(): List<String> = listOf(device)
    override fun outputs(): List<String> = listOf(device)
    override fun open(input: String?, output: String?) = Unit
    override fun send(message: MidiMessage) { sent += message }
    override fun setListener(listener: (MidiMessage) -> Unit) { this.listener = listener }
    override fun close() = Unit
    override fun isOpen(): Boolean = true
    override fun connectionLabel(): String = device

    fun emit(message: MidiMessage) { listener?.invoke(message) }
}

private class MemoryProfileStore : ProfileStore {
    var saved: HardwareProfile? = null
    override fun load(): HardwareProfile? = saved
    override fun save(profile: HardwareProfile) { saved = profile }
}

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
        assertEquals(9, AkaiMpkMiniDriver.queryRam().size)
    }
}

private class FakeMidiPort : MidiPort {
    val sent = mutableListOf<MidiMessage>()
    private var listener: ((MidiMessage) -> Unit)? = null

    override fun inputs(): List<String> = listOf("MPK mini 3")
    override fun outputs(): List<String> = listOf("MPK mini 3")
    override fun open(input: String?, output: String?) = Unit
    override fun send(message: MidiMessage) { sent += message }
    override fun setListener(listener: (MidiMessage) -> Unit) { this.listener = listener }
    override fun close() = Unit

    fun emit(message: MidiMessage) { listener?.invoke(message) }
}

private class MemoryProfileStore : ProfileStore {
    var saved: HardwareProfile? = null
    override fun load(): HardwareProfile? = saved
    override fun save(profile: HardwareProfile) { saved = profile }
}

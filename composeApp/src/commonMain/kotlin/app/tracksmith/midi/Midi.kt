package app.tracksmith.midi

import kotlinx.serialization.Serializable

enum class MidiKind {
    NOTE_ON,
    NOTE_OFF,
    CC,
    SYSEX,
}

data class MidiMessage(
    val kind: MidiKind,
    val channel: Int = 0,
    val data1: Int = 0,
    val data2: Int = 0,
    val sysex: ByteArray? = null,
)

@Serializable
data class MidiBinding(
    val target: String,
    val kind: String,
    val channel: Int,
    val number: Int,
) {
    fun matches(message: MidiMessage): Boolean {
        if (channel != message.channel || number != message.data1) return false
        return when (kind) {
            "note" -> message.kind == MidiKind.NOTE_ON || message.kind == MidiKind.NOTE_OFF
            "cc" -> message.kind == MidiKind.CC
            else -> false
        }
    }
}

@Serializable
data class HardwareProfile(
    val name: String = "Default",
    val device: String = "",
    val bindings: List<MidiBinding> = emptyList(),
) {
    fun withBinding(target: String, kind: String, channel: Int, number: Int): HardwareProfile {
        val next = bindings.filterNot {
            it.target == target || (it.kind == kind && it.channel == channel && it.number == number)
        } + MidiBinding(target, kind, channel, number)
        return copy(bindings = next)
    }
}

interface MidiPort {
    fun inputs(): List<String>
    fun outputs(): List<String>
    fun open(input: String?, output: String?)
    fun send(message: MidiMessage)
    fun setListener(listener: (MidiMessage) -> Unit)
    fun close()
    fun isOpen(): Boolean
    fun connectionLabel(): String
}

interface ProfileStore {
    fun load(): HardwareProfile?
    fun save(profile: HardwareProfile)
}

expect fun openMidiPort(): MidiPort

expect fun platformProfileStore(): ProfileStore

fun decodeMidi(bytes: ByteArray): MidiMessage? {
    if (bytes.isEmpty()) return null
    val status = bytes[0].toInt() and 0xFF
    if (status == 0xF0) return MidiMessage(MidiKind.SYSEX, sysex = bytes)
    if (bytes.size < 3 || status < 0x80) return null
    val command = status and 0xF0
    val channel = status and 0x0F
    val data1 = bytes[1].toInt() and 0x7F
    val data2 = bytes[2].toInt() and 0x7F
    return when (command) {
        0x90 -> if (data2 == 0) {
            MidiMessage(MidiKind.NOTE_OFF, channel, data1, data2)
        } else {
            MidiMessage(MidiKind.NOTE_ON, channel, data1, data2)
        }
        0x80 -> MidiMessage(MidiKind.NOTE_OFF, channel, data1, data2)
        0xB0 -> MidiMessage(MidiKind.CC, channel, data1, data2)
        else -> null
    }
}

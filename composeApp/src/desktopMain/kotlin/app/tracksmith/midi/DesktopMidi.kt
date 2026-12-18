package app.tracksmith.midi

import java.io.File
import javax.sound.midi.MidiDevice
import javax.sound.midi.MidiSystem
import javax.sound.midi.Receiver
import javax.sound.midi.ShortMessage
import javax.sound.midi.SysexMessage

actual fun openMidiPort(): MidiPort = DesktopMidiPort()

actual fun platformProfileStore(): ProfileStore = FileProfileStore(
    File(System.getProperty("user.home"), "Tracksmith/midi-profile.json"),
)

private class DesktopMidiPort : MidiPort {
    private var inputDevice: MidiDevice? = null
    private var outputDevice: MidiDevice? = null
    private var receiver: Receiver? = null
    private var listener: ((MidiMessage) -> Unit)? = null
    private var label: String = "No MIDI input"

    override fun inputs(): List<String> = listed().filter { it.endpoint.transmits }.map { it.endpoint.name }

    override fun outputs(): List<String> = listed().filter { it.endpoint.receives }.map { it.endpoint.name }

    override fun open(input: String?, output: String?) {
        closeDevices()
        val found = listed()
        val choice = chooseMidi(found.map { it.endpoint }, input, output)
        val inputInfo = found.firstOrNull { it.endpoint.id == choice.input?.id }?.info
        val outputInfo = found.firstOrNull { it.endpoint.id == choice.output?.id }?.info
        if (inputInfo == null) {
            label = "No MIDI input"
            return
        }
        try {
            val device = MidiSystem.getMidiDevice(inputInfo)
            device.open()
            inputDevice = device
            device.transmitter.receiver = Incoming()
            label = inputInfo.name
        } catch (error: Exception) {
            label = error.message?.ifBlank { null } ?: "MIDI unavailable"
            closeDevices()
            return
        }
        if (outputInfo == null || outputInfo == inputInfo) {
            receiver = runCatching { inputDevice?.receiver }.getOrNull()
            if (receiver == null) label = "${inputInfo.name} · no output"
            return
        }
        try {
            val device = MidiSystem.getMidiDevice(outputInfo)
            device.open()
            outputDevice = device
            receiver = device.receiver
        } catch (_: Exception) {
            label = "${inputInfo.name} · no output"
        }
    }

    override fun send(message: MidiMessage) {
        val active = receiver ?: return
        val midi = try {
            when (message.kind) {
                MidiKind.SYSEX -> {
                    val data = message.sysex ?: return
                    SysexMessage(data, data.size)
                }
                MidiKind.NOTE_OFF -> ShortMessage(0x80 or (message.channel and 0x0F), message.data1, message.data2)
                MidiKind.CC -> ShortMessage(0xB0 or (message.channel and 0x0F), message.data1, message.data2)
                MidiKind.NOTE_ON -> ShortMessage(0x90 or (message.channel and 0x0F), message.data1, message.data2)
            }
        } catch (_: Exception) {
            return
        }
        try {
            active.send(midi, -1)
        } catch (_: Exception) {
        }
    }

    override fun setListener(listener: (MidiMessage) -> Unit) {
        this.listener = listener
    }

    override fun close() {
        closeDevices()
    }

    override fun isOpen(): Boolean = inputDevice != null

    override fun connectionLabel(): String = label

    private fun closeDevices() {
        receiver = null
        inputDevice?.close()
        if (outputDevice !== inputDevice) outputDevice?.close()
        inputDevice = null
        outputDevice = null
    }

    private fun listed(): List<Listed> {
        return MidiSystem.getMidiDeviceInfo().mapIndexedNotNull { index, info ->
            if (info.name.contains("Gervill") || info.name.contains("Real Time Sequencer")) return@mapIndexedNotNull null
            val device = try {
                MidiSystem.getMidiDevice(info)
            } catch (_: Exception) {
                return@mapIndexedNotNull null
            }
            Listed(
                info = info,
                endpoint = MidiEndpoint(
                    name = info.name,
                    transmits = device.maxTransmitters != 0,
                    receives = device.maxReceivers != 0,
                    id = index,
                ),
            )
        }
    }

    private inner class Incoming : Receiver {
        override fun send(message: javax.sound.midi.MidiMessage, timeStamp: Long) {
            val decoded = decodeMidi(message.message) ?: return
            listener?.invoke(decoded)
        }

        override fun close() = Unit
    }

    private class Listed(val info: MidiDevice.Info, val endpoint: MidiEndpoint)
}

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

    override fun inputs(): List<String> = devices().filter { it.second.maxTransmitters != 0 }.map { it.first.name }

    override fun outputs(): List<String> = devices().filter { it.second.maxReceivers != 0 }.map { it.first.name }

    override fun open(input: String?, output: String?) {
        closeDevices()
        val found = devices()
        val inputInfo = found.firstOrNull { it.first.name == input && it.second.maxTransmitters != 0 }?.first
        val outputInfo = found.firstOrNull { it.first.name == output && it.second.maxReceivers != 0 }?.first
        if (inputInfo != null && inputInfo.name == outputInfo?.name) {
            val device = MidiSystem.getMidiDevice(inputInfo)
            device.open()
            inputDevice = device
            outputDevice = device
            receiver = runCatching { device.receiver }.getOrNull()
            device.transmitter.receiver = Incoming(listener)
        } else {
            if (inputInfo != null) {
                val device = MidiSystem.getMidiDevice(inputInfo)
                device.open()
                inputDevice = device
                device.transmitter.receiver = Incoming(listener)
            }
            if (outputInfo != null) {
                val device = MidiSystem.getMidiDevice(outputInfo)
                device.open()
                outputDevice = device
                receiver = runCatching { device.receiver }.getOrNull()
            }
        }
    }

    override fun send(message: MidiMessage) {
        val active = receiver ?: return
        val midi = when (message.kind) {
            MidiKind.SYSEX -> {
                val data = message.sysex ?: return
                SysexMessage(data, data.size)
            }
            MidiKind.NOTE_OFF -> ShortMessage(0x80 or (message.channel and 0x0F), message.data1, message.data2)
            MidiKind.CC -> ShortMessage(0xB0 or (message.channel and 0x0F), message.data1, message.data2)
            MidiKind.NOTE_ON -> ShortMessage(0x90 or (message.channel and 0x0F), message.data1, message.data2)
        }
        active.send(midi, -1)
    }

    override fun setListener(listener: (MidiMessage) -> Unit) {
        this.listener = listener
    }

    override fun close() {
        closeDevices()
    }

    private fun closeDevices() {
        receiver = null
        inputDevice?.close()
        if (outputDevice !== inputDevice) outputDevice?.close()
        inputDevice = null
        outputDevice = null
    }

    private fun devices(): List<Pair<MidiDevice.Info, MidiDevice>> =
        MidiSystem.getMidiDeviceInfo().mapNotNull { info ->
            try {
                if (info.name.contains("Gervill") || info.name.contains("Real Time Sequencer")) return@mapNotNull null
                info to MidiSystem.getMidiDevice(info)
            } catch (_: Exception) {
                null
            }
        }

    private class Incoming(private val listener: ((MidiMessage) -> Unit)?) : Receiver {
        override fun send(message: javax.sound.midi.MidiMessage, timeStamp: Long) {
            listener?.invoke(decodeMidi(message.message) ?: return)
        }

        override fun close() = Unit
    }
}

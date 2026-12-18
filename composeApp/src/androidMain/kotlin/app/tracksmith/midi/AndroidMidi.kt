package app.tracksmith.midi

import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiReceiver
import android.os.Handler
import android.os.Looper
import app.tracksmith.AndroidContext
import java.io.File

actual fun openMidiPort(): MidiPort = AndroidMidiPort()

actual fun platformProfileStore(): ProfileStore = FileProfileStore(
    File(AndroidContext.context.filesDir, "midi-profile.json"),
)

private class AndroidMidiPort : MidiPort {
    private val manager: MidiManager? = runCatching {
        AndroidContext.context.getSystemService(MidiManager::class.java)
    }.getOrNull()
    private val handler = Handler(Looper.getMainLooper())
    private var inputDevice: MidiDevice? = null
    private var outputDevice: MidiDevice? = null
    private var sender: android.media.midi.MidiInputPort? = null
    private var listener: ((MidiMessage) -> Unit)? = null
    private val pending = ArrayList<Byte>()
    private var queued: MidiMessage? = null
    private var label: String = "No MIDI input"
    private var opened: Boolean = false

    override fun inputs(): List<String> = infos().filter { it.outputPortCount > 0 }.map { it.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI" }

    override fun outputs(): List<String> = infos().filter { it.inputPortCount > 0 }.map { it.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI" }

    override fun open(input: String?, output: String?) {
        close()
        label = input ?: "No MIDI input"
        val info = infos()
        val inputInfo = info.firstOrNull { nameOf(it) == input && it.outputPortCount > 0 }
        val outputInfo = info.firstOrNull { nameOf(it) == output && it.inputPortCount > 0 }
        opened = inputInfo != null
        val midi = manager ?: return
        if (inputInfo != null && inputInfo.id == outputInfo?.id) {
            midi.openDevice(inputInfo, { device ->
                inputDevice = device
                outputDevice = device
                sender = device.openInputPort(0)
                opened = true
                connectInput(device)
                flush()
            }, handler)
            return
        }
        if (inputInfo != null) {
            midi.openDevice(inputInfo, { device ->
                inputDevice = device
                opened = true
                connectInput(device)
            }, handler)
        }
        if (outputInfo != null) {
            midi.openDevice(outputInfo, { device ->
                outputDevice = device
                sender = device.openInputPort(0)
                opened = true
                flush()
            }, handler)
        }
    }

    override fun send(message: MidiMessage) {
        val port = sender
        if (port == null) {
            queued = message
            return
        }
        write(port, message)
    }

    override fun isOpen(): Boolean = opened

    override fun connectionLabel(): String = label

    private fun flush() {
        val message = queued ?: return
        val port = sender ?: return
        queued = null
        write(port, message)
    }

    private fun write(port: android.media.midi.MidiInputPort, message: MidiMessage) {
        val bytes = when (message.kind) {
            MidiKind.SYSEX -> message.sysex ?: return
            MidiKind.NOTE_ON -> byteArrayOf((0x90 or (message.channel and 0x0F)).toByte(), message.data1.toByte(), message.data2.toByte())
            MidiKind.NOTE_OFF -> byteArrayOf((0x80 or (message.channel and 0x0F)).toByte(), message.data1.toByte(), message.data2.toByte())
            MidiKind.CC -> byteArrayOf((0xB0 or (message.channel and 0x0F)).toByte(), message.data1.toByte(), message.data2.toByte())
        }
        try {
            port.send(bytes, 0, bytes.size)
        } catch (_: Exception) {
        }
    }

    override fun setListener(listener: (MidiMessage) -> Unit) {
        this.listener = listener
    }

    override fun close() {
        queued = null
        opened = false
        sender?.close()
        sender = null
        inputDevice?.close()
        if (outputDevice !== inputDevice) outputDevice?.close()
        inputDevice = null
        outputDevice = null
    }

    private fun connectInput(device: MidiDevice) {
        device.openOutputPort(0)?.connect(object : MidiReceiver() {
            override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
                decodePacket(msg, offset, count)
            }
        })
    }

    private fun decodePacket(msg: ByteArray, offset: Int, count: Int) {
        for (index in offset until (offset + count).coerceAtMost(msg.size)) {
            val value = msg[index].toInt() and 0xFF
            if (value == 0xF0) pending.clear()
            pending.add(msg[index])
            if (value == 0xF7 || (pending.size >= 3 && (pending[0].toInt() and 0xF0) in 0x80..0xE0 && pending[0].toInt() and 0xFF != 0xF0)) {
                val bytes = ByteArray(pending.size) { pending[it] }
                pending.clear()
                val decoded = decodeMidi(bytes) ?: continue
                listener?.invoke(decoded)
            }
        }
    }

    private fun infos(): Array<MidiDeviceInfo> {
        val midi = manager ?: return emptyArray()
        @Suppress("DEPRECATION")
        return midi.devices ?: emptyArray()
    }

    private fun nameOf(info: MidiDeviceInfo): String =
        info.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI"
}

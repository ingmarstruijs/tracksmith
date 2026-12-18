package app.tracksmith.audio

import java.io.File
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import javax.sound.sampled.TargetDataLine

actual fun openPcmOutput(): PcmOutput = DesktopPcmOutput()

private class DesktopPcmOutput : PcmOutput {
    private val line: SourceDataLine? = openLine()
    private val bytes = ByteArray(256 * 2)

    override fun write(samples: FloatArray) {
        val active = line
        if (active == null) {
            Thread.sleep((samples.size * 1000L / 48_000L).coerceAtLeast(1L))
            return
        }
        try {
            val pcm = if (bytes.size == samples.size * 2) bytes else ByteArray(samples.size * 2)
            floatToPcm16(samples, pcm)
            active.write(pcm, 0, pcm.size)
        } catch (_: Exception) {
        }
    }

    override fun close() {
        line?.run {
            stop()
            flush()
            close()
        }
    }

    private fun openLine(): SourceDataLine? = try {
        val format = AudioFormat(48_000f, 16, 1, true, false)
        AudioSystem.getSourceDataLine(format).also { line ->
            line.open(format, 4_096)
            line.start()
        }
    } catch (_: Exception) {
        null
    }
}

internal actual fun describeMic(): String = try {
    AudioSystem.getMixerInfo().firstOrNull { info ->
        AudioSystem.getMixer(info).targetLineInfo.isNotEmpty()
    }?.name?.takeIf { it.isNotBlank() } ?: "No microphone"
} catch (_: Exception) {
    "No microphone"
}

internal actual fun openMicReader(): MicReader? = try {
    val format = AudioFormat(48_000f, 16, 1, true, false)
    val line = AudioSystem.getTargetDataLine(format)
    line.open(format, 4_096)
    line.start()
    DesktopMic(line)
} catch (_: Exception) {
    null
}

private class DesktopMic(private val line: TargetDataLine) : MicReader {
    private val bytes = ByteArray(4096)

    override fun poll(into: FloatArray): Int {
        val available = line.available() / 2
        if (available <= 0) return 0
        val frames = minOf(available, into.size, bytes.size / 2)
        val got = line.read(bytes, 0, frames * 2)
        val count = got / 2
        for (index in 0 until count) {
            val value = (bytes[index * 2].toInt() and 0xFF) or ((bytes[index * 2 + 1].toInt() and 0xFF) shl 8)
            val signed = if (value and 0x8000 != 0) value or -0x10000 else value
            into[index] = signed / 32768f
        }
        return count
    }

    override fun close() {
        line.stop()
        line.flush()
        line.close()
    }
}

internal actual fun persistSample(slot: Int, wav: ByteArray): String? = try {
    val dir = File(System.getProperty("user.home"), "Tracksmith/samples")
    dir.mkdirs()
    val file = File(dir, "slot-$slot.wav")
    file.writeBytes(wav)
    file.absolutePath
} catch (_: Exception) {
    null
}

internal actual fun readPersistedSample(path: String): ByteArray? = try {
    val file = File(path)
    if (file.isFile) file.readBytes() else null
} catch (_: Exception) {
    null
}

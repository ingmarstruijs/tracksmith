package app.tracksmith.audio

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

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

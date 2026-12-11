package app.tracksmith.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

actual fun openPcmOutput(): PcmOutput = AndroidPcmOutput()

private class AndroidPcmOutput : PcmOutput {
    private val track: AudioTrack? = openTrack()
    private val bytes = ByteArray(256 * 2)

    override fun write(samples: FloatArray) {
        val active = track
        if (active == null) {
            Thread.sleep((samples.size * 1000L / 48_000L).coerceAtLeast(1L))
            return
        }
        try {
            val pcm = if (bytes.size == samples.size * 2) bytes else ByteArray(samples.size * 2)
            floatToPcm16(samples, pcm)
            active.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
        } catch (_: Exception) {
        }
    }

    override fun close() {
        track?.run {
            pause()
            flush()
            release()
        }
    }

    private fun openTrack(): AudioTrack? = try {
        val min = AudioTrack.getMinBufferSize(
            48_000,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(48_000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(min.coerceAtLeast(4_096))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
            .also { it.play() }
    } catch (_: Exception) {
        null
    }
}

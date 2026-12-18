package app.tracksmith.audio

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import app.tracksmith.AndroidContext
import java.io.File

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

internal actual fun describeMic(): String = try {
    val manager = AndroidContext.context.getSystemService(AudioManager::class.java)
    val inputs = manager.getDevices(AudioManager.GET_DEVICES_INPUTS)
    val mic = inputs.firstOrNull { device ->
        device.isSource && device.type != AudioDeviceInfo.TYPE_TELEPHONY
    }
    mic?.productName?.toString()?.takeIf { it.isNotBlank() }
        ?: if (inputs.isEmpty()) "No microphone" else "Microphone"
} catch (_: Exception) {
    "No microphone"
}

internal actual fun openMicReader(): MicReader? = try {
    val min = AudioRecord.getMinBufferSize(
        48_000,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_FLOAT,
    )
    val record = AudioRecord(
        MediaRecorder.AudioSource.MIC,
        48_000,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_FLOAT,
        min.coerceAtLeast(4_096),
    )
    if (record.state != AudioRecord.STATE_INITIALIZED) {
        record.release()
        null
    } else {
        record.startRecording()
        AndroidMic(record)
    }
} catch (_: Exception) {
    null
}

private class AndroidMic(private val record: AudioRecord) : MicReader {
    override fun poll(into: FloatArray): Int {
        val count = record.read(into, 0, into.size, AudioRecord.READ_NON_BLOCKING)
        return if (count > 0) count else 0
    }

    override fun close() {
        record.stop()
        record.release()
    }
}

internal actual fun persistSample(slot: Int, wav: ByteArray): String? = try {
    val dir = File(AndroidContext.context.filesDir, "samples")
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

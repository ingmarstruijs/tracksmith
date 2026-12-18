package app.tracksmith.audio

import app.tracksmith.domain.Track
import app.tracksmith.sequencer.SequencerClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

class AudioSequencerClock(
    private val engine: VoiceEngine,
    private val output: PcmOutput,
) : SequencerClock {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val job: Job?
    private var mic: MicReader? = null
    private val micBuffer = FloatArray(2048)

    @Volatile
    private var alive: Boolean = true

    @Volatile
    private var ticking: Boolean = false

    @Volatile
    private var bpm: Int = 120

    @Volatile
    private var swing: Int = 0

    @Volatile
    private var rowParity: Int = 0

    @Volatile
    private var onTick: (() -> Unit)? = null

    @Volatile
    private var rowSamplesLeft: Int = 0

    @Volatile
    private var nativeMode: Int = 0

    init {
        nativeMode = startNativeAudio { input, rendered, frames ->
            if (engine.isCapturing() && nativeMode == 2) engine.appendCapture(input, frames)
            render(rendered, frames)
        }
        job = if (nativeMode == 0) {
            scope.launch {
                val mix = FloatArray(256)
                while (isActive && alive) {
                    pumpMicrophone()
                    render(mix, mix.size)
                    output.write(mix)
                }
            }
        } else {
            null
        }
    }

    override fun start(bpm: Int, onTick: () -> Unit) {
        this.bpm = bpm.coerceIn(Track.MIN_BPM, Track.MAX_BPM)
        this.onTick = onTick
        rowSamplesLeft = 0
        rowParity = 0
        ticking = true
    }

    override fun setSwing(amount: Int) {
        swing = amount.coerceIn(0, 127)
    }

    override fun stop() {
        ticking = false
    }

    override fun setBpm(bpm: Int) {
        this.bpm = bpm.coerceIn(Track.MIN_BPM, Track.MAX_BPM)
    }

    override fun close() {
        alive = false
        ticking = false
        mic?.close()
        mic = null
        stopNativeAudio()
        output.close()
        runBlocking { withTimeoutOrNull(500) { job?.join() } }
        scope.cancel()
    }

    private fun pumpMicrophone() {
        if (!engine.isCapturing()) {
            mic?.close()
            mic = null
            return
        }
        if (mic == null) mic = openMicReader()
        val count = mic?.poll(micBuffer) ?: 0
        if (count > 0) engine.appendCapture(micBuffer, count)
    }

    private fun render(destination: FloatArray, frames: Int) {
        var produced = 0
        while (produced < frames) {
            if (ticking && rowSamplesLeft <= 0) {
                onTick?.invoke()
                rowSamplesLeft = swungSamples(bpm, swing, rowParity)
                rowParity = rowParity xor 1
            }
            val count = if (ticking) minOf(rowSamplesLeft, frames - produced) else frames - produced
            if (count <= 0) break
            engine.render(destination, produced, count)
            if (ticking) rowSamplesLeft -= count
            produced += count
        }
    }
}

internal fun samplesPerRow(bpm: Int): Int {
    val safe = bpm.coerceIn(Track.MIN_BPM, Track.MAX_BPM)
    return (48_000.0 * 60.0 / safe / 4.0).toInt().coerceAtLeast(1)
}

internal fun swungSamples(bpm: Int, swing: Int, parity: Int): Int {
    val base = samplesPerRow(bpm)
    val skew = (base * (swing.coerceIn(0, 127) / 127.0) * 0.45).toInt()
    return if (parity == 0) base + skew else (base - skew).coerceAtLeast(1)
}

internal fun floatToPcm16(samples: FloatArray, bytes: ByteArray) {
    for (index in samples.indices) {
        val value = (samples[index].coerceIn(-1f, 1f) * 32767f).toInt()
        bytes[index * 2] = (value and 0xFF).toByte()
        bytes[index * 2 + 1] = ((value shr 8) and 0xFF).toByte()
    }
}

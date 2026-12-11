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
    private val synth: DrumSynth,
    private val output: PcmOutput,
) : SequencerClock {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val job: Job

    @Volatile
    private var alive: Boolean = true

    @Volatile
    private var ticking: Boolean = false

    @Volatile
    private var bpm: Int = 120

    @Volatile
    private var onTick: (() -> Unit)? = null

    @Volatile
    private var rowSamplesLeft: Int = 0

    init {
        job = scope.launch {
            val frames = 256
            val mix = FloatArray(frames)
            while (isActive && alive) {
                var produced = 0
                while (produced < frames) {
                    if (ticking && rowSamplesLeft <= 0) {
                        onTick?.invoke()
                        rowSamplesLeft = samplesPerRow(bpm)
                    }
                    val count = if (ticking) {
                        minOf(rowSamplesLeft, frames - produced)
                    } else {
                        frames - produced
                    }
                    synth.render(mix, produced, count)
                    if (ticking) rowSamplesLeft -= count
                    produced += count
                }
                output.write(mix)
            }
        }
    }

    override fun start(bpm: Int, onTick: () -> Unit) {
        this.bpm = bpm.coerceIn(Track.MIN_BPM, Track.MAX_BPM)
        this.onTick = onTick
        rowSamplesLeft = 0
        ticking = true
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
        output.close()
        runBlocking { withTimeoutOrNull(500) { job.join() } }
        scope.cancel()
    }
}

internal fun samplesPerRow(bpm: Int): Int {
    val safe = bpm.coerceIn(Track.MIN_BPM, Track.MAX_BPM)
    return (48_000.0 * 60.0 / safe / 4.0).toInt().coerceAtLeast(1)
}

internal fun floatToPcm16(samples: FloatArray, bytes: ByteArray) {
    for (index in samples.indices) {
        val value = (samples[index].coerceIn(-1f, 1f) * 32767f).toInt()
        bytes[index * 2] = (value and 0xFF).toByte()
        bytes[index * 2 + 1] = ((value shr 8) and 0xFF).toByte()
    }
}

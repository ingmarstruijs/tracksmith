package app.tracksmith.sequencer

import app.tracksmith.domain.Track

data class MicMeter(
    val open: Boolean,
    val name: String,
    val level: Float,
)

interface SequencerClock {
    fun start(bpm: Int, onTick: () -> Unit)
    fun stop()
    fun setBpm(bpm: Int)
    fun setSwing(amount: Int) = Unit
    fun listenMic(enabled: Boolean) = Unit
    fun micMeter(): MicMeter = MicMeter(open = false, name = "No microphone", level = 0f)
    fun close() {
        stop()
    }
}

object RowTiming {
    const val ROWS_PER_BEAT = 4

    fun millis(bpm: Int): Long {
        val safe = bpm.coerceIn(Track.MIN_BPM, Track.MAX_BPM)
        return (60_000.0 / safe / ROWS_PER_BEAT).toLong().coerceAtLeast(1)
    }
}

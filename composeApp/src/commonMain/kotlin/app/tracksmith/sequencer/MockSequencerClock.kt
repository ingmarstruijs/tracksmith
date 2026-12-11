package app.tracksmith.sequencer

import app.tracksmith.domain.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class MockSequencerClock : SequencerClock {
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineName("tracksmith-clock"),
    )
    private var job: Job? = null

    @Volatile
    private var bpm: Int = 120

    @Volatile
    private var running: Boolean = false

    override fun start(bpm: Int, onTick: () -> Unit) {
        this.bpm = bpm.coerceIn(Track.MIN_BPM, Track.MAX_BPM)
        if (job?.isActive == true) return
        running = true
        job = scope.launch {
            while (isActive && running) {
                try {
                    onTick()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    running = false
                    break
                }
                delay(RowTiming.millis(this@MockSequencerClock.bpm))
            }
        }
    }

    override fun stop() {
        running = false
        val current = job ?: return
        current.cancel()
        runBlocking { current.join() }
        job = null
    }

    override fun setBpm(bpm: Int) {
        this.bpm = bpm.coerceIn(Track.MIN_BPM, Track.MAX_BPM)
    }

    override fun close() {
        stop()
        scope.cancel()
    }
}

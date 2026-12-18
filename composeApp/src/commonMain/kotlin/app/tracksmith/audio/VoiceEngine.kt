package app.tracksmith.audio

import app.tracksmith.domain.Track
import kotlin.math.abs
import kotlin.math.pow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class VoiceEngine(
    val synth: DrumSynth = DrumSynth(),
) {
    private val mutex = Mutex()
    private val frames = arrayOfNulls<FloatArray>(Track.PADS)
    private val roots = IntArray(Track.PADS) { Track.DRUM_PITCH }
    private val cutoffs = IntArray(Track.PADS) { 127 }
    private val voices = Array(Track.PADS) { SampleVoice() }
    private var captureSlot: Int? = null
    private var captured = FloatArray(0)
    private var capturedCount = 0

    fun peek(slot: Int): FloatArray? {
        if (slot !in frames.indices) return null
        return runBlocking { mutex.withLock { frames[slot]?.copyOf() } }
    }

    fun clear(slot: Int) {
        if (slot !in frames.indices) return
        runBlocking {
            mutex.withLock {
                frames[slot] = null
                voices[slot].alive = false
            }
        }
    }

    fun load(slot: Int, pcm: FloatArray, root: Int, cutoff: Int) {
        if (slot !in frames.indices) return
        runBlocking {
            mutex.withLock {
                frames[slot] = pcm
                roots[slot] = root.coerceIn(0, Track.MAX_PITCH)
                cutoffs[slot] = cutoff.coerceIn(1, 127)
            }
        }
    }

    fun setCutoff(slot: Int, cutoff: Int) {
        if (slot !in cutoffs.indices) return
        runBlocking { mutex.withLock { cutoffs[slot] = cutoff.coerceIn(1, 127) } }
    }

    fun noteOn(slot: Int, velocity: Int, pitch: Int) {
        if (slot !in frames.indices || velocity <= 0) return
        var cutoff = 1f
        val played = runBlocking {
            mutex.withLock {
                cutoff = cutoffs[slot] / 127f
                val sample = frames[slot] ?: return@withLock false
                val voice = voices[slot]
                voice.pcm = sample
                voice.position = 0.0
                voice.ratio = 2.0.pow((pitch - roots[slot]) / 12.0)
                voice.level = velocity.coerceIn(1, 127) / 127f
                voice.low = 0f
                voice.alive = true
                true
            }
        }
        if (!played) synth.noteOn(slot, velocity, pitch, cutoff)
    }

    fun render(destination: FloatArray, offset: Int, count: Int) {
        runBlocking {
            mutex.withLock {
                synth.render(destination, offset, count)
                for (index in 0 until count) {
                    var extra = 0f
                    for (slot in voices.indices) {
                        extra += voices[slot].next(cutoffs[slot] / 127f)
                    }
                    val mixed = destination[offset + index] + extra
                    destination[offset + index] = mixed / (1f + abs(mixed))
                }
            }
        }
    }

    fun isCapturing(): Boolean = captureSlot != null

    fun startCapture(slot: Int) {
        if (slot !in frames.indices) return
        runBlocking {
            mutex.withLock {
                captureSlot = slot
                captured = FloatArray(48_000)
                capturedCount = 0
            }
        }
    }

    fun appendCapture(input: FloatArray, count: Int) {
        if (captureSlot == null || count <= 0) return
        runBlocking {
            mutex.withLock {
                if (captureSlot == null) return@withLock
                val limit = 48_000 * 4
                for (index in 0 until count) {
                    if (capturedCount >= limit) break
                    if (capturedCount == captured.size) {
                        captured = captured.copyOf((captured.size * 2).coerceAtMost(limit))
                    }
                    captured[capturedCount] = input[index]
                    capturedCount += 1
                }
            }
        }
    }

    fun stopCapture(): FloatArray? {
        return runBlocking {
            mutex.withLock {
                captureSlot = null
                if (capturedCount < 64) {
                    capturedCount = 0
                    null
                } else {
                    val taken = captured.copyOf(capturedCount)
                    capturedCount = 0
                    taken
                }
            }
        }
    }

    private class SampleVoice {
        var pcm: FloatArray? = null
        var position: Double = 0.0
        var ratio: Double = 1.0
        var level: Float = 0f
        var low: Float = 0f
        var alive: Boolean = false

        fun next(cutoff: Float): Float {
            val buffer = pcm
            if (!alive || buffer == null || buffer.size < 2) return 0f
            val index = position.toInt()
            if (index >= buffer.lastIndex) {
                alive = false
                return 0f
            }
            val fraction = (position - index).toFloat()
            val sample = buffer[index] * (1f - fraction) + buffer[index + 1] * fraction
            low += (sample - low) * cutoff
            position += ratio
            return low * level
        }
    }
}

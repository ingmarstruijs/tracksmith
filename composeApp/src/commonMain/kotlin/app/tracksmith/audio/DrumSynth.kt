package app.tracksmith.audio

import app.tracksmith.domain.Track
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DrumSynth {
    private val mutex = Mutex()
    private val voices = Array(Track.PADS) { Voice() }
    private val gains = FloatArray(Track.PADS) { 1f }
    private val decays = IntArray(Track.PADS) { 127 }
    private val roots = IntArray(Track.PADS) { Track.DRUM_PITCH }
    private val cutoffs = FloatArray(Track.PADS) { 1f }

    fun setGain(slot: Int, gain: Float) {
        if (slot !in gains.indices) return
        runBlocking { mutex.withLock { gains[slot] = gain.coerceIn(0f, 1f) } }
    }

    fun setCutoff(slot: Int, alpha: Float) {
        if (slot !in cutoffs.indices) return
        val clamped = alpha.coerceIn(0.005f, 1f)
        runBlocking {
            mutex.withLock {
                cutoffs[slot] = clamped
                voices[slot].setCutoff(clamped)
            }
        }
    }

    fun setDecay(slot: Int, decay: Int) {
        if (slot !in decays.indices) return
        runBlocking { mutex.withLock { decays[slot] = decay.coerceIn(1, 127) } }
    }

    fun setRoot(slot: Int, root: Int) {
        if (slot !in roots.indices) return
        val next = root.coerceIn(0, Track.MAX_PITCH)
        runBlocking {
            mutex.withLock {
                val previous = roots[slot]
                roots[slot] = next
                if (previous != next) {
                    voices[slot].retune(2.0.pow((previous - next) / 12.0))
                }
            }
        }
    }

    fun noteOn(
        slot: Int,
        velocity: Int,
        pitch: Int = Track.DRUM_PITCH,
        cutoff: Float = 1f,
        trackerChannel: Int? = null,
    ) {
        if (slot !in voices.indices || velocity <= 0) return
        val ratio = 2.0.pow((pitch - Track.DRUM_PITCH) / 12.0)
        runBlocking {
            mutex.withLock {
                voices[slot].trigger(
                    slot,
                    velocity.coerceIn(1, 127) / 127f,
                    ratio * 2.0.pow((Track.DRUM_PITCH - roots[slot]) / 12.0),
                    cutoff.coerceIn(0.005f, 1f),
                    trackerChannel,
                )
            }
        }
    }

    fun stopTrackerChannel(channel: Int) {
        runBlocking { mutex.withLock { voices.forEach { it.stopFrom(channel) } } }
    }

    fun render(destination: FloatArray, offset: Int, count: Int) {
        runBlocking {
            mutex.withLock {
                for (index in 0 until count) {
                    var sample = 0f
                    for (slot in voices.indices) {
                        sample += voices[slot].next(decays[slot], gains[slot])
                    }
                    destination[offset + index] = softClip(sample * 0.55f)
                }
            }
        }
    }

    private fun softClip(sample: Float): Float {
        val limited = sample.coerceIn(-1.5f, 1.5f)
        return limited / (1f + abs(limited))
    }
}

private class Voice {
    private var kind: Int = 0
    private var level: Float = 0f
    private var ratio: Double = 1.0
    private var cutoff: Float = 1f
    private var low: Float = 0f
    private var low2: Float = 0f
    private var sampleIndex: Int = 0
    private var phase: Double = 0.0
    private var highPass: Float = 0f
    private var noise: Int = 0x1234567
    private var active: Boolean = false
    private var env: Float = 1f
    private var trackerChannel: Int? = null

    fun trigger(kind: Int, level: Float, ratio: Double, cutoff: Float, trackerChannel: Int?) {
        this.kind = kind
        this.level = level
        this.ratio = ratio
        this.cutoff = cutoff
        this.trackerChannel = trackerChannel
        low = 0f
        low2 = 0f
        sampleIndex = 0
        phase = 0.0
        highPass = 0f
        env = 1f
        active = true
    }

    fun setCutoff(alpha: Float) {
        cutoff = alpha
    }

    fun stopFrom(channel: Int) {
        if (trackerChannel == channel) active = false
    }

    fun retune(factor: Double) {
        ratio *= factor
    }

    fun next(decay: Int, gain: Float): Float {
        if (!active) return 0f
        val time = sampleIndex / SAMPLE_RATE
        sampleIndex += 1
        val raw = when (kind) {
            0 -> kick(time)
            1 -> snare(time)
            2 -> hat(time)
            3 -> clap(time)
            4 -> tom(time)
            5 -> rim(time)
            6 -> cowbell(time)
            else -> cymbal(time)
        }
        val filtered = if (cutoff >= 0.999f) {
            low = raw
            low2 = raw
            raw
        } else {
            low += (raw - low) * cutoff
            low2 += (low - low2) * cutoff
            low2
        }
        if (decay < 127) {
            val tau = 0.02 + (decay / 127.0) * 0.55
            env *= exp(-1.0 / (SAMPLE_RATE * tau)).toFloat()
        }
        if (time > 1.2 || env < 0.001f) active = false
        return filtered * level * gain * env
    }

    private fun kick(time: Double): Float {
        val freq = (48.0 + 130.0 * exp(-time * 28.0)) * ratio
        phase += TAU * freq / SAMPLE_RATE
        val body = sin(phase) * exp(-time * 7.0)
        val click = if (time < 0.004) noise() * (1.0 - time / 0.004) else 0.0
        return (body * 0.95 + click * 0.35).toFloat()
    }

    private fun snare(time: Double): Float {
        phase += TAU * 180.0 * ratio / SAMPLE_RATE
        val tone = sin(phase) * exp(-time * 28.0)
        val noise = noise() * exp(-time * 14.0)
        return (tone * 0.35 + noise * 0.75).toFloat()
    }

    private fun hat(time: Double): Float {
        val bright = highPassed()
        return (bright * exp(-time * 45.0)).toFloat()
    }

    private fun clap(time: Double): Float {
        val bursts = if (time < 0.02 || (time in 0.028..0.04)) 1.0 else 0.35
        return (noise() * bursts * exp(-time * 16.0)).toFloat()
    }

    private fun tom(time: Double): Float {
        val freq = (95.0 + 40.0 * exp(-time * 18.0)) * ratio
        phase += TAU * freq / SAMPLE_RATE
        return (sin(phase) * exp(-time * 8.0)).toFloat()
    }

    private fun rim(time: Double): Float {
        phase += TAU * 420.0 * ratio / SAMPLE_RATE
        val tone = sin(phase) * exp(-time * 60.0)
        val click = if (time < 0.006) noise() else 0.0
        return (tone * 0.45 + click * 0.7).toFloat()
    }

    private fun cowbell(time: Double): Float {
        phase += TAU * 587.0 * ratio / SAMPLE_RATE
        val a = sin(phase)
        val b = sin(phase * (845.0 / 587.0))
        return ((a * 0.6 + b * 0.4) * exp(-time * 10.0)).toFloat()
    }

    private fun cymbal(time: Double): Float {
        return (highPassed() * exp(-time * 4.5)).toFloat()
    }

    private fun highPassed(): Double {
        val raw = noise().toFloat()
        val out = raw - highPass
        highPass += (raw - highPass) * 0.2f
        return out.toDouble()
    }

    private fun noise(): Double {
        noise = noise xor (noise shl 13)
        noise = noise xor (noise ushr 17)
        noise = noise xor (noise shl 5)
        return (noise and 0xFFFF) / 32768.0 - 1.0
    }

    private companion object {
        const val SAMPLE_RATE = 48_000.0
        const val TAU = PI * 2.0
    }
}

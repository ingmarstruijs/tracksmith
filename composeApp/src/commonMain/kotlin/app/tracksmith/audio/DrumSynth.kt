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

    fun noteOn(slot: Int, velocity: Int, pitch: Int = Track.DRUM_PITCH, cutoff: Float = 1f) {
        if (slot !in voices.indices || velocity <= 0) return
        val ratio = 2.0.pow((pitch - Track.DRUM_PITCH) / 12.0)
        runBlocking {
            mutex.withLock {
                voices[slot].trigger(
                    slot,
                    velocity.coerceIn(1, 127) / 127f,
                    ratio,
                    cutoff.coerceIn(0.02f, 1f),
                )
            }
        }
    }

    fun render(destination: FloatArray, offset: Int, count: Int) {
        runBlocking {
            mutex.withLock {
                for (index in 0 until count) {
                    var sample = 0f
                    for (voice in voices) sample += voice.next()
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
    private var sampleIndex: Int = 0
    private var phase: Double = 0.0
    private var highPass: Float = 0f
    private var noise: Int = 0x1234567
    private var active: Boolean = false

    fun trigger(kind: Int, level: Float, ratio: Double, cutoff: Float) {
        this.kind = kind
        this.level = level
        this.ratio = ratio
        this.cutoff = cutoff
        low = 0f
        sampleIndex = 0
        phase = 0.0
        highPass = 0f
        active = true
    }

    fun next(): Float {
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
        low += (raw - low) * cutoff
        if (time > 1.2) active = false
        return low * level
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

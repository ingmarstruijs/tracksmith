package app.tracksmith.audio

import app.tracksmith.domain.Track
import kotlin.math.abs
import kotlin.math.pow
import kotlinx.coroutines.flow.StateFlow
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
    private val gains = FloatArray(Track.PADS) { 1f }
    private val decays = IntArray(Track.PADS) { 127 }
    private val voices = Array(Track.PADS) { SampleVoice() }
    private val preview = SampleVoice()
    private var previewCutoff: Float = 1f
    private val delay = SlapDelay()
    private var delayMix: Float = 0f
    private var drive: Float = 0f
    private var master: Float = 1f
    private val spectrumMeter = SpectrumMeter()
    val spectrum: StateFlow<FloatArray> = spectrumMeter.bands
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

    fun setLevel(slot: Int, level: Int) {
        if (slot !in gains.indices) return
        val gain = level.coerceIn(0, 127) / 127f
        runBlocking { mutex.withLock { gains[slot] = gain } }
        synth.setGain(slot, gain)
    }

    fun setDecay(slot: Int, decay: Int) {
        if (slot !in decays.indices) return
        val clamped = decay.coerceIn(1, 127)
        runBlocking { mutex.withLock { decays[slot] = clamped } }
        synth.setDecay(slot, clamped)
    }

    fun setRoot(slot: Int, root: Int) {
        if (slot !in roots.indices) return
        val next = root.coerceIn(0, Track.MAX_PITCH)
        runBlocking {
            mutex.withLock {
                val previous = roots[slot]
                roots[slot] = next
                val voice = voices[slot]
                if (voice.alive && previous != next) {
                    voice.ratio *= 2.0.pow((previous - next) / 12.0)
                }
            }
        }
        synth.setRoot(slot, next)
    }

    fun setDelay(mix: Int) {
        delayMix = mix.coerceIn(0, 127) / 127f
    }

    fun setDrive(amount: Int) {
        drive = amount.coerceIn(0, 127) / 127f
    }

    fun setMaster(amount: Int) {
        master = amount.coerceIn(0, 127) / 127f
    }

    fun preview(pcm: FloatArray, root: Int, pitch: Int) {
        runBlocking {
            mutex.withLock {
                preview.pcm = pcm.copyOf()
                preview.position = 0.0
                preview.ratio = 2.0.pow((pitch - root) / 12.0)
                preview.level = 0.9f
                preview.low = 0f
                preview.env = 1f
                preview.alive = true
                previewCutoff = 1f
            }
        }
    }

    fun noteOn(slot: Int, velocity: Int, pitch: Int, trackerChannel: Int? = null) {
        if (slot !in frames.indices || velocity <= 0) return
        runBlocking {
            mutex.withLock {
                val sample = frames[slot]
                if (sample == null) {
                    synth.noteOn(slot, velocity, pitch, cutoffs[slot] / 127f, trackerChannel)
                    return@withLock
                }
                val voice = voices[slot]
                voice.pcm = sample
                voice.position = 0.0
                voice.ratio = 2.0.pow((pitch - roots[slot]) / 12.0)
                voice.level = velocity.coerceIn(1, 127) / 127f
                voice.low = 0f
                voice.env = 1f
                voice.alive = true
                voice.trackerChannel = trackerChannel
            }
        }
    }

    fun stopTrackerChannel(channel: Int) {
        runBlocking {
            mutex.withLock {
                // A pad can be shared by multiple columns or played live.
                for (voice in voices) {
                    if (voice.trackerChannel == channel) voice.alive = false
                }
                synth.stopTrackerChannel(channel)
            }
        }
    }

    fun render(destination: FloatArray, offset: Int, count: Int) {
        runBlocking {
            mutex.withLock {
                synth.render(destination, offset, count)
                for (index in 0 until count) {
                    var extra = 0f
                    for (slot in voices.indices) {
                        extra += voices[slot].next(cutoffs[slot] / 127f, gains[slot], decays[slot])
                    }
                    extra += preview.next(previewCutoff, 1f, 127)
                    var mixed = destination[offset + index] + extra
                    if (delayMix > 0f) mixed = delay.process(mixed, delayMix)
                    val driven = mixed * (1f + drive * 6f)
                    val heard = driven / (1f + abs(driven)) * master
                    destination[offset + index] = heard
                    spectrumMeter.push(heard)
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
        var env: Float = 1f
        var alive: Boolean = false
        var trackerChannel: Int? = null

        fun next(cutoff: Float, gain: Float, decay: Int): Float {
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
            if (decay < 127) {
                val tau = 0.02 + (decay / 127.0) * (buffer.size / 48_000.0).coerceAtLeast(0.05)
                env *= kotlin.math.exp(-1.0 / (48_000.0 * tau)).toFloat()
            }
            position += ratio
            if (env < 0.001f) alive = false
            return low * level * gain * env
        }
    }
}

private class SlapDelay {
    private val buffer = FloatArray(1 shl 15)
    private var pos = 0

    fun process(dry: Float, mix: Float): Float {
        val readAt = (pos - 12_000) and (buffer.size - 1)
        val wet = buffer[readAt]
        buffer[pos] = dry + wet * 0.35f
        pos = (pos + 1) and (buffer.size - 1)
        return dry + wet * mix
    }
}

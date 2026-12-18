package app.tracksmith.audio

import app.tracksmith.domain.Track
import kotlin.math.abs

data class ForgedSample(
    val name: String,
    val pcm: FloatArray,
    val root: Int,
)

object SampleForge {
    fun voiceName(slot: Int): String = when (slot.coerceIn(0, 7)) {
        0 -> "kick"
        1 -> "snare"
        2 -> "hat"
        3 -> "clap"
        4 -> "tom"
        5 -> "rim"
        6 -> "bell"
        else -> "cymbal"
    }

    fun render(
        prompt: String,
        take: Int = 0,
        tune: Int = 0,
        decayBias: Int = 0,
        cutoffBias: Float = 0f,
    ): ForgedSample {
        val spec = spec(prompt, take)
        val decay = (spec.decay + decayBias).coerceIn(1, 127)
        val root = (spec.root + tune).coerceIn(0, Track.MAX_PITCH)
        val cutoff = (spec.cutoff + cutoffBias).coerceIn(0.05f, 1f)
        val synth = DrumSynth()
        synth.setDecay(spec.voice, decay)
        synth.setRoot(spec.voice, root)
        synth.noteOn(spec.voice, spec.velocity, root, cutoff)
        val frames = (48_000 * (0.12f + decay / 127f * 0.7f)).toInt()
        val raw = FloatArray(frames)
        synth.render(raw, 0, raw.size)
        return ForgedSample(spec.name, trim(raw), root)
    }

    internal fun spec(prompt: String, take: Int = 0): Spec {
        val text = prompt.lowercase()
        val voice = when {
            "hat" in text -> 2
            "snare" in text || "snr" in text -> 1
            "clap" in text -> 3
            "tom" in text -> 4
            "rim" in text -> 5
            "bell" in text -> 6
            "cym" in text || "crash" in text || "ride" in text -> 7
            else -> 0
        }
        val decay = when {
            "long" in text || "open" in text -> 96
            "tight" in text || "short" in text || "closed" in text -> 16
            else -> 52
        }
        val shift = when {
            "high" in text || "bright" in text -> 12
            "low" in text || "dark" in text -> -12
            else -> 0
        } + (take % 5) - 2
        val root = (Track.DRUM_PITCH + shift).coerceIn(0, Track.MAX_PITCH)
        val cutoff = when {
            "dark" in text || "low" in text -> 0.35f
            "bright" in text || "high" in text -> 1f
            else -> 0.72f
        }
        val frames = (48_000 * (0.12f + decay / 127f * 0.7f)).toInt()
        val label = prompt.trim().ifBlank { voiceName(voice) }.take(24)
        return Spec(voice, label, decay, root, root, 110, cutoff, frames)
    }

    private fun trim(frames: FloatArray): FloatArray {
        var end = frames.lastIndex
        while (end > 64 && abs(frames[end]) < 0.002f) end -= 1
        return frames.copyOf(end + 1)
    }

    internal data class Spec(
        val voice: Int,
        val name: String,
        val decay: Int,
        val root: Int,
        val pitch: Int,
        val velocity: Int,
        val cutoff: Float,
        val frames: Int,
    )
}

package app.tracksmith.vocal

import app.tracksmith.audio.DrumSynth
import app.tracksmith.coproducer.CoproducerDrafts
import app.tracksmith.domain.Cell
import app.tracksmith.domain.Project
import app.tracksmith.domain.Track
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

class PlacedCell(val channel: Int, val row: Int, val cell: Cell)

class VocalShot(val slot: Int, val name: String, val pcm: FloatArray, val root: Int)

class VocalPlan(
    val voiced: Boolean,
    val rootMidi: Int,
    val melodyChannel: Int,
    val noteCount: Int,
    val cells: List<PlacedCell>,
    val shots: List<VocalShot>,
    val detail: String,
)

object VocalAccompaniment {
    private val noteNames = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val pentatonic = intArrayOf(0, 3, 5, 7, 10)
    private const val RATE = 48_000
    private const val TAU = PI * 2.0

    fun plan(pcm: FloatArray, project: Project, vocalSlot: Int): VocalPlan {
        val slot = vocalSlot.coerceIn(0, Track.PADS - 1)
        val pitches = rowPitches(pcm, project.patternLength)
        val voiced = pitches.filterNotNull()
        if (voiced.isEmpty()) {
            return VocalPlan(
                voiced = false,
                rootMidi = Track.DRUM_PITCH,
                melodyChannel = 0,
                noteCount = 0,
                cells = emptyList(),
                shots = emptyList(),
                detail = "No pitch in that take.",
            )
        }
        val root = rootOf(voiced)
        val snapped = pitches.map { midi -> midi?.let { snap(it, root) } }
        val emptyChannels = emptyChannels(project)
        val melodyChannel = emptyChannels.firstOrNull() ?: (Track.CHANNELS - 1)
        val vocalChannel = emptyChannels.getOrNull(1)
        val kickChannel = emptyChannels.getOrNull(2)
        val hatChannel = emptyChannels.getOrNull(3)
        val freePads = (0 until Track.PADS).filter { index ->
            index != slot && project.slotSamples.none { it.slot == index }
        }.ifEmpty {
            (Track.PADS - 1 downTo 0).filter { it != slot }
        }
        val shots = shots(pcm, root, freePads)
        val tone = shots.firstOrNull { it.name == "tone" }
        val kick = shots.firstOrNull { it.name == "kick" }
        val hat = shots.firstOrNull { it.name == "hat" }
        val cells = mutableListOf<PlacedCell>()
        var notes = 0
        snapped.forEachIndexed { row, midi ->
            if (midi == null || tone == null) return@forEachIndexed
            notes += 1
            cells += PlacedCell(
                melodyChannel,
                row,
                Cell(midi, tone.slot + 1, Track.DEFAULT_VOLUME, 0),
            )
        }
        if (vocalChannel != null) {
            cells += PlacedCell(
                vocalChannel,
                0,
                Cell(root, slot + 1, Track.DEFAULT_VOLUME, 0),
            )
        }
        if (kickChannel != null && kick != null) {
            val step = (project.patternLength / 4).coerceAtLeast(1)
            for (row in 0 until project.patternLength step step) {
                cells += PlacedCell(kickChannel, row, Cell(Track.DRUM_PITCH, kick.slot + 1, Track.DEFAULT_VOLUME, 0))
            }
        }
        if (hatChannel != null && hat != null) {
            val step = (project.patternLength / 8).coerceAtLeast(1)
            for (row in 0 until project.patternLength step step) {
                cells += PlacedCell(hatChannel, row, Cell(Track.DRUM_PITCH, hat.slot + 1, 0x40, 0))
            }
        }
        val pads = shots.joinToString(" ") { "${it.slot + 1}:${it.name}" }
        val detail = "Melody on channel ${melodyChannel + 1} follows the vocal in ${noteNames[root.mod(12)]}. " +
            "$notes notes. Samples $pads. ${CoproducerDrafts.MODEL_MISSING}"
        return VocalPlan(true, root, melodyChannel, notes, cells, shots, detail)
    }

    fun sine(freq: Double, seconds: Double): FloatArray {
        val count = (RATE * seconds).toInt()
        return FloatArray(count) { index ->
            sin(TAU * freq * index / RATE).toFloat() * 0.6f
        }
    }

    private fun shots(pcm: FloatArray, root: Int, freePads: List<Int>): List<VocalShot> {
        val made = mutableListOf<Pair<String, FloatArray>>()
        made += "tone" to synthShot(kind = 4, pitch = root)
        made += "kick" to synthShot(kind = 0, pitch = root)
        made += "hat" to synthShot(kind = 2, pitch = Track.DRUM_PITCH)
        chop(pcm)?.let { made += "vox" to it }
        return made.take(freePads.size).mapIndexed { index, (name, frames) ->
            val rootPitch = if (name == "kick" || name == "hat") Track.DRUM_PITCH else root
            VocalShot(freePads[index], name, frames, rootPitch)
        }
    }

    private fun synthShot(kind: Int, pitch: Int): FloatArray {
        val synth = DrumSynth()
        synth.noteOn(kind, 112, pitch)
        val frames = FloatArray(RATE / 4)
        synth.render(frames, 0, frames.size)
        return frames
    }

    private fun chop(pcm: FloatArray): FloatArray? {
        if (pcm.size < 1_000) return null
        val length = (RATE * 0.18).toInt().coerceAtMost(pcm.size)
        var bestAt = 0
        var best = 0.0
        val hop = 256
        var at = 0
        while (at + length <= pcm.size) {
            var energy = 0.0
            for (index in at until at + length) energy += pcm[index] * pcm[index]
            if (energy > best) {
                best = energy
                bestAt = at
            }
            at += hop
        }
        if (best < 1e-4) return null
        val out = FloatArray(length)
        for (index in 0 until length) {
            val fadeIn = (index / 240f).coerceAtMost(1f)
            val fadeOut = ((length - index) / 960f).coerceAtMost(1f)
            out[index] = pcm[bestAt + index] * fadeIn * fadeOut
        }
        return out
    }

    private fun rowPitches(pcm: FloatArray, rows: Int): List<Int?> {
        if (pcm.isEmpty() || rows <= 0) return emptyList()
        return List(rows) { row ->
            val start = row * pcm.size / rows
            val end = ((row + 1) * pcm.size / rows).coerceAtMost(pcm.size)
            pitchIn(pcm, start, end)
        }
    }

    private fun pitchIn(pcm: FloatArray, start: Int, end: Int): Int? {
        val found = mutableListOf<Int>()
        var pos = start
        while (pos + 200 < end) {
            val count = (end - pos).coerceAtMost(2048)
            fundamental(pcm, pos, count)?.let { found += it }
            pos += 512
        }
        if (found.isEmpty()) return null
        found.sort()
        return found[found.size / 2]
    }

    private fun fundamental(pcm: FloatArray, offset: Int, count: Int): Int? {
        if (count < 400 || offset + count > pcm.size) return null
        var energy = 0.0
        for (index in 0 until count) {
            val sample = pcm[offset + index].toDouble()
            energy += sample * sample
        }
        if (energy < 0.02) return null
        val maxLag = (count / 2).coerceAtMost(600)
        val minLag = 60
        if (maxLag <= minLag) return null
        var bestLag = -1
        var best = 0.0
        for (lag in minLag..maxLag) {
            var corr = 0.0
            val limit = count - lag
            for (index in 0 until limit) {
                corr += pcm[offset + index] * pcm[offset + index + lag]
            }
            if (corr > best) {
                best = corr
                bestLag = lag
            }
        }
        if (bestLag < 0 || best < energy * 0.25) return null
        val freq = RATE.toDouble() / bestLag
        val midi = (69.0 + 12.0 * ln(freq / 440.0) / ln(2.0)).roundToInt()
        return midi.takeIf { it in 0..Track.MAX_PITCH }
    }

    private fun rootOf(voiced: List<Int>): Int {
        val counts = IntArray(12)
        voiced.forEach { counts[it.mod(12)] += 1 }
        val pc = counts.indices.maxBy { counts[it] }
        val octave = voiced.map { it / 12 }.sorted()[voiced.size / 2]
        return (octave * 12 + pc).coerceIn(0, Track.MAX_PITCH)
    }

    private fun snap(midi: Int, root: Int): Int {
        val relative = (midi - root).mod(12)
        var nearest = pentatonic[0]
        var distance = 12
        for (step in pentatonic) {
            val delta = (step - relative).mod(12)
            val wrapped = if (delta > 6) delta - 12 else delta
            if (kotlin.math.abs(wrapped) < distance) {
                distance = kotlin.math.abs(wrapped)
                nearest = relative + wrapped
            }
        }
        return (midi + (nearest - relative)).coerceIn(0, Track.MAX_PITCH)
    }

    private fun emptyChannels(project: Project): List<Int> {
        val pattern = project.patterns[project.activePattern]
        return (0 until Track.CHANNELS).filter { channel ->
            pattern.channels[channel].cells.none { it.pitch != null }
        }
    }
}

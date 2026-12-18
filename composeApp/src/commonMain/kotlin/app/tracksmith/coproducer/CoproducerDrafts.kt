package app.tracksmith.coproducer

import app.tracksmith.domain.Cell
import app.tracksmith.domain.Project
import app.tracksmith.domain.Track

data class Draft(
    val project: Project,
    val changed: Boolean,
    val detail: String,
)

object CoproducerDrafts {
    const val MODEL_MISSING = "Local model is not loaded."

    fun humanize(project: Project): Draft {
        val index = project.activePattern
        var next = project
        var notes = 0
        project.patterns[index].channels.forEachIndexed { channel, lane ->
            lane.cells.forEachIndexed { row, cell ->
                if (cell.pitch == null) return@forEachIndexed
                notes += 1
                val nudge = if (row % 2 == 0) -6 else 8
                val volume = (cell.volume + nudge).coerceIn(1, 127)
                val delay = 0xD00 + (row % 4) * 2
                next = next.withCell(index, channel, row, cell.copy(volume = volume, effect = delay))
            }
        }
        val pattern = "%02d".format(index + 1)
        return if (notes == 0) {
            Draft(project, changed = false, detail = "Humanize found no notes on pattern $pattern.")
        } else {
            Draft(next, changed = true, detail = "Humanize draft on pattern $pattern.")
        }
    }

    fun extend(project: Project): Draft {
        val source = project.activePattern
        val target = (source + 1) % Track.PATTERNS
        var next = project
        project.patterns[source].channels.forEachIndexed { channel, lane ->
            lane.cells.forEachIndexed { row, cell ->
                if (row < project.patternLength) {
                    next = next.withCell(target, channel, row, cell)
                }
            }
        }
        val ghosts = project.patternLength * 3 / 4
        for (row in ghosts until project.patternLength step 2) {
            val existing = next.patterns[target].channels[2].cells[row]
            if (existing.pitch == null) {
                next = next.withCell(target, 2, row, Cell(Track.DRUM_PITCH, 3, 0x40, 0))
            }
        }
        val from = "%02d".format(source + 1)
        val into = "%02d".format(target + 1)
        return Draft(next, changed = true, detail = "Extended pattern $from into $into.")
    }

    fun lyric(project: Project, channel: Int, startRow: Int, text: String): Draft {
        val parts = syllables(text)
        if (parts.isEmpty()) {
            return Draft(project, changed = false, detail = "Lyric needs words.")
        }
        val lane = channel.coerceIn(0, Track.CHANNELS - 1)
        var row = startRow.coerceIn(0, project.patternLength - 1)
        var next = project
        parts.forEach { syllable ->
            val cell = Cell(pitchFor(syllable), instrument = 1, volume = Track.DEFAULT_VOLUME, effect = 0)
            next = next.withCell(project.activePattern, lane, row, cell)
            row = (row + 1) % project.patternLength
        }
        return Draft(next, changed = true, detail = "Lyric wrote ${parts.size} syllables.")
    }

    fun syllables(text: String): List<String> {
        val words = text.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        return words.flatMap { word ->
            var groups = Regex("[aeiouy]+").findAll(word).count()
            if (word.endsWith("e") && groups > 1) groups -= 1
            val count = groups.coerceAtLeast(1)
            if (count == 1) {
                listOf(word)
            } else {
                val size = (word.length + count - 1) / count
                word.chunked(size).filter { it.isNotBlank() }
            }
        }
    }

    private fun pitchFor(syllable: String): Int {
        val scale = intArrayOf(0, 3, 5, 7, 10)
        val degree = syllable.sumOf { it.code } % scale.size
        return (Track.DRUM_PITCH + scale[degree]).coerceIn(0, Track.MAX_PITCH)
    }
}

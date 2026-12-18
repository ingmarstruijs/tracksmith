package app.tracksmith.domain

import kotlinx.serialization.Serializable

@Serializable
data class Project(
    val name: String = "Untitled",
    val bpm: Int = 120,
    val patternLength: Int = 16,
    val patterns: List<Pattern> = List(Track.PATTERNS) { Pattern.empty(16, it) },
    val kit: List<DrumVoice> = DrumVoice.entries,
    val slotSamples: List<SlotSample> = emptyList(),
    val activePattern: Int = 0,
) {
    fun normalized(): Project {
        val rows = if (patternLength in Track.LENGTHS) patternLength else 16
        val kitFull = if (kit.size >= Track.PADS) {
            kit.take(Track.PADS)
        } else {
            kit + DrumVoice.entries.drop(kit.size).take(Track.PADS - kit.size)
        }
        val fitted = patterns.take(Track.PATTERNS).mapIndexed { index, pattern ->
            pattern.fitted(rows, index)
        }
        val patternsFull = if (fitted.size >= Track.PATTERNS) {
            fitted
        } else {
            fitted + List(Track.PATTERNS - fitted.size) { Pattern.empty(rows, fitted.size + it) }
        }
        return copy(
            name = name.ifBlank { "Untitled" },
            bpm = bpm.coerceIn(Track.MIN_BPM, Track.MAX_BPM),
            patternLength = rows,
            patterns = patternsFull,
            kit = kitFull,
            slotSamples = slotSamples
                .filter { it.slot in 0 until Track.PADS }
                .distinctBy { it.slot }
                .map { slot ->
                    slot.copy(
                        name = slot.name.ifBlank { "sample" },
                        cutoff = slot.cutoff.coerceIn(1, 127),
                        root = slot.root.coerceIn(0, Track.MAX_PITCH),
                    )
                },
            activePattern = activePattern.coerceIn(0, Track.PATTERNS - 1),
        )
    }

    fun withSlotSample(sample: SlotSample): Project {
        val next = slotSamples.filterNot { it.slot == sample.slot } + sample
        return copy(slotSamples = next).normalized()
    }

    fun withCell(patternIndex: Int, channel: Int, row: Int, cell: Cell): Project {
        val nextPatterns = patterns.toMutableList()
        val pattern = nextPatterns[patternIndex]
        val nextChannels = pattern.channels.toMutableList()
        val nextCells = nextChannels[channel].cells.toMutableList()
        nextCells[row] = cell.clamped()
        nextChannels[channel] = Channel(nextCells)
        nextPatterns[patternIndex] = pattern.copy(channels = nextChannels)
        return copy(patterns = nextPatterns)
    }

    companion object {
        fun demo(): Project {
            var project = Project()
            val kick = Cell(Track.DRUM_PITCH, 1, Track.DEFAULT_VOLUME, 0)
            val snare = Cell(Track.DRUM_PITCH, 2, Track.DEFAULT_VOLUME, 0)
            val hat = Cell(Track.DRUM_PITCH, 3, 0x50, 0)
            for (row in listOf(0, 4, 8, 12)) {
                project = project.withCell(0, 0, row, kick)
            }
            for (row in listOf(4, 12)) {
                project = project.withCell(0, 1, row, snare)
            }
            for (row in 0 until 16 step 2) {
                project = project.withCell(0, 2, row, hat)
            }
            return project.normalized()
        }
    }
}

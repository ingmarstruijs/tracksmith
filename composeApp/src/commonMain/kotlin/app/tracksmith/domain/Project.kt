package app.tracksmith.domain

import kotlinx.serialization.Serializable

@Serializable
data class Arrangement(
    val name: String = "Main",
    val bars: List<Int> = emptyList(),
)

@Serializable
data class Project(
    val name: String = "Untitled",
    val bpm: Int = 120,
    val patternLength: Int = 16,
    val patterns: List<Pattern> = List(Track.PATTERNS) { Pattern.empty(16, it) },
    val kit: List<DrumVoice> = DrumVoice.entries,
    val slotSamples: List<SlotSample> = emptyList(),
    val activePattern: Int = 0,
    val chain: List<Int> = emptyList(),
    val arrangements: List<Arrangement> = emptyList(),
    val arrangement: Int = 0,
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
                        level = slot.level.coerceIn(0, 127),
                        decay = slot.decay.coerceIn(1, 127),
                    )
                },
            activePattern = activePattern.coerceIn(0, Track.PATTERNS - 1),
            chain = library(chain, arrangements)[arrangement.coerceIn(0, library(chain, arrangements).lastIndex)].bars,
            arrangements = library(chain, arrangements),
            arrangement = arrangement.coerceIn(0, library(chain, arrangements).lastIndex),
        )
    }

    private fun library(chain: List<Int>, arrangements: List<Arrangement>): List<Arrangement> {
        val cleaned = arrangements.map { item ->
            item.copy(
                name = item.name.ifBlank { "Arrangement" }.take(24),
                bars = item.bars.filter { it in 0 until Track.PATTERNS },
            )
        }
        return cleaned.ifEmpty {
            listOf(Arrangement("Main", chain.filter { it in 0 until Track.PATTERNS }))
        }
    }

    fun withActiveArrangement(bars: List<Int>, name: String? = null): Project {
        val books = arrangements.ifEmpty { listOf(Arrangement("Main", chain)) }.toMutableList()
        val index = arrangement.coerceIn(0, books.lastIndex)
        val current = books[index]
        books[index] = current.copy(name = name ?: current.name, bars = bars)
        return copy(arrangements = books, arrangement = index, chain = bars).normalized()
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
        fun demo(): Project = DemoSong.project()
    }
}

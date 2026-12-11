package app.tracksmith.domain

import kotlinx.serialization.Serializable

@Serializable
data class Channel(
    val cells: List<Cell> = emptyList(),
)

@Serializable
data class Pattern(
    val name: String,
    val channels: List<Channel>,
) {
    fun fitted(rows: Int, index: Int): Pattern {
        val fittedChannels = channels.take(Track.CHANNELS).map { channel ->
            val kept = channel.cells.take(rows).map { it.clamped() }
            val padded = if (kept.size >= rows) kept else kept + List(rows - kept.size) { Cell() }
            Channel(padded)
        }
        val channelsFull = if (fittedChannels.size >= Track.CHANNELS) {
            fittedChannels
        } else {
            fittedChannels + List(Track.CHANNELS - fittedChannels.size) {
                Channel(List(rows) { Cell() })
            }
        }
        return copy(
            name = name.ifBlank { "%02d".format(index + 1) },
            channels = channelsFull,
        )
    }

    companion object {
        fun empty(rows: Int, index: Int): Pattern = Pattern(
            name = "%02d".format(index + 1),
            channels = List(Track.CHANNELS) { Channel(List(rows) { Cell() }) },
        )
    }
}

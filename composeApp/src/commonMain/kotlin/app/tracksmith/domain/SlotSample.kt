package app.tracksmith.domain

import kotlinx.serialization.Serializable

@Serializable
data class SlotSample(
    val slot: Int,
    val name: String,
    val path: String? = null,
    val cutoff: Int = 127,
    val root: Int = Track.DRUM_PITCH,
    val level: Int = 127,
    val decay: Int = 127,
)

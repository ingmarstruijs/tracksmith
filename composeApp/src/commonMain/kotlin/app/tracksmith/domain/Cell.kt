package app.tracksmith.domain

import kotlinx.serialization.Serializable

@Serializable
data class Cell(
    val pitch: Int? = null,
    val instrument: Int = 0,
    val volume: Int = 0,
    val effect: Int = 0,
) {
    fun clamped(): Cell = copy(
        pitch = pitch?.coerceIn(0, Track.MAX_PITCH),
        instrument = instrument.coerceIn(0, 255),
        volume = volume.coerceIn(0, 127),
        effect = effect.coerceIn(0, 0xFFF),
    )
}

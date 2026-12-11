package app.tracksmith.domain

object Track {
    const val CHANNELS = 8
    const val PADS = 8
    const val PATTERNS = 8
    const val MIN_BPM = 40
    const val MAX_BPM = 300
    const val DRUM_PITCH = 48
    const val DEFAULT_VOLUME = 0x64
    const val MAX_PITCH = 119
    val LENGTHS = setOf(16, 32, 64)
}

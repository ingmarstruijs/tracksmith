package app.tracksmith.domain

object TrackerKeys {
    private const val LOWER = "zsxdcvgbhnjm"
    private const val UPPER = "q2w3er5t6y7u"

    fun pitch(char: Char, octave: Int): Int? {
        val c = char.lowercaseChar()
        val lower = LOWER.indexOf(c)
        if (lower >= 0) return pitchAt(octave, lower)
        val upper = UPPER.indexOf(c)
        if (upper >= 0) return pitchAt(octave + 1, upper)
        return null
    }

    private fun pitchAt(octave: Int, semitone: Int): Int? {
        if (octave !in 0..9) return null
        return (octave * 12 + semitone).takeIf { it in 0..Track.MAX_PITCH }
    }
}

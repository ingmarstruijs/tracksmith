package app.tracksmith.domain

object CellFormat {
    private val names = arrayOf(
        "C-", "C#", "D-", "D#", "E-", "F-", "F#", "G-", "G#", "A-", "A#", "B-",
    )
    private val token = Regex(
        """^([A-G][-#][0-9]|---)\s+([0-9A-Fa-f]{2})\s+([0-9A-Fa-f]{2})\s+([0-9A-Fa-f]{3})$""",
    )

    fun format(cell: Cell): String {
        val note = cell.pitch?.let { formatPitch(it) } ?: "---"
        return "$note ${hex(cell.instrument, 2)} ${hex(cell.volume, 2)} ${hex(cell.effect, 3)}"
    }

    fun formatPitch(pitch: Int): String {
        val safe = pitch.coerceIn(0, Track.MAX_PITCH)
        return "${names[safe % 12]}${safe / 12}"
    }

    fun parse(text: String): Cell? {
        val match = token.matchEntire(text.trim()) ?: return null
        val noteToken = match.groupValues[1]
        val instrument = match.groupValues[2].toInt(16)
        val volume = match.groupValues[3].toInt(16)
        val effect = match.groupValues[4].toInt(16)
        if (volume > 127) return null
        val pitch = if (noteToken == "---") null else parsePitch(noteToken) ?: return null
        return Cell(pitch, instrument, volume, effect)
    }

    private fun parsePitch(token: String): Int? {
        val name = token.substring(0, 2)
        val octave = token[2].digitToInt()
        val semitone = names.indexOf(name)
        if (semitone < 0) return null
        return (octave * 12 + semitone).takeIf { it in 0..Track.MAX_PITCH }
    }

    private fun hex(value: Int, width: Int) =
        value.toString(16).uppercase().padStart(width, '0')
}

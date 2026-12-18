package app.tracksmith.ui

data class TouchEdit(val value: String, val shift: Boolean)

fun applyTouchKey(
    value: String,
    key: String,
    shift: Boolean,
    digits: Boolean = false,
    maxLength: Int? = null,
): TouchEdit {
    when (key) {
        "SHIFT" -> return TouchEdit(value, !shift)
        "DEL" -> return TouchEdit(value.dropLast(1), shift)
        "SPACE" -> {
            if (digits) return TouchEdit(value, shift)
            return TouchEdit("$value ", false)
        }
    }
    if (key.length != 1) return TouchEdit(value, shift)
    val typed = if (shift) key[0].uppercaseChar() else key[0]
    if (digits && !typed.isDigit()) return TouchEdit(value, shift)
    if (maxLength != null && value.length >= maxLength) return TouchEdit(value, shift)
    return TouchEdit(value + typed, false)
}

fun promptMatches(options: List<String>, query: String): List<String> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return options
    return options.filter { q in it.lowercase() }
}

val forgePrompts = listOf("tight kick", "open hat", "dark tom", "clap", "rim", "ride")

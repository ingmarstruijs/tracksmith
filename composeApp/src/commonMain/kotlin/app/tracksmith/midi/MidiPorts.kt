package app.tracksmith.midi

data class MidiEndpoint(
    val name: String,
    val transmits: Boolean,
    val receives: Boolean,
    val id: Int,
)

data class MidiChoice(
    val input: MidiEndpoint?,
    val output: MidiEndpoint?,
)

fun chooseMidi(endpoints: List<MidiEndpoint>, inputName: String?, outputName: String?): MidiChoice {
    val input = endpoints.firstOrNull { it.name == inputName && it.transmits }
    val separateOut = endpoints.firstOrNull { endpoint ->
        endpoint.name == outputName && endpoint.receives && endpoint.id != input?.id
    }
    val output = separateOut ?: input?.takeIf { it.receives && it.name == outputName }
    return MidiChoice(input, output)
}

fun preferredInput(names: List<String>, saved: String): Int {
    if (names.isEmpty()) return -1
    val mpk = names.indices
        .filter { AkaiMpkMiniDriver.matches(names[it]) }
        .maxWithOrNull(compareBy({ portRank(names[it]) }, { -it }))
    if (mpk != null) {
        val savedIndex = names.indexOf(saved)
        if (savedIndex >= 0 && AkaiMpkMiniDriver.matches(saved)) return savedIndex
        return mpk
    }
    val savedIndex = if (saved.isNotBlank()) names.indexOf(saved) else -1
    return if (savedIndex >= 0) savedIndex else 0
}

private fun portRank(name: String): Int {
    val normalized = name.lowercase()
    if (!AkaiMpkMiniDriver.matches(normalized)) return 0
    if (normalized.contains("midiin2") || normalized.contains("midiout2") || normalized.contains("port 2")) return 1
    return 2
}

package app.tracksmith.domain

import kotlinx.serialization.Serializable

@Serializable
enum class DrumVoice(val label: String, val short: String) {
    KICK("808 Kick", "KCK"),
    SNARE("808 Snare", "SNR"),
    HAT("808 Hat", "HAT"),
    CLAP("808 Clap", "CLP"),
    TOM("808 Tom", "TOM"),
    RIM("808 Rim", "RIM"),
    COWBELL("808 Cowbell", "CWB"),
    CYMBAL("808 Cymbal", "CYM"),
}

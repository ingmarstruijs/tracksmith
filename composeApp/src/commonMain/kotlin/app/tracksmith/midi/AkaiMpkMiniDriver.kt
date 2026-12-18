package app.tracksmith.midi

object AkaiMpkMiniDriver {
    const val PROGRAM_BYTES = 254

    fun matches(deviceName: String): Boolean {
        val name = deviceName.lowercase()
        return name.contains("mpk") && name.contains("mini")
    }

    fun isMk3(deviceName: String): Boolean {
        val name = deviceName.lowercase()
        return name.contains("mini 3") || name.contains("mini3") || name.contains("mk3") || name.contains("mk 3")
    }

    const val BANK_B = 68

    fun padFor(channel: Int, note: Int): Int? {
        if (channel != 9 || note !in 36..43) return null
        return note - 36
    }

    fun slotFor(channel: Int, note: Int): Int? {
        if (channel != 9 || note !in 44..51) return null
        return note - 44
    }

    fun factoryProfile(device: String): HardwareProfile = HardwareProfile(
        name = "Akai MPK Mini",
        device = device,
        bindings = buildList {
            repeat(8) { pad ->
                add(MidiBinding("pad:$pad", "note", channel = 9, number = 36 + pad))
            }
            KNOBS.forEach { knob ->
                add(MidiBinding(knob.target, "cc", channel = 0, number = knob.cc))
            }
        },
    )

    fun withFactoryKnobs(profile: HardwareProfile): HardwareProfile {
        var next = profile
        KNOBS.forEach { knob ->
            if (next.bindings.none { it.target == knob.target && it.kind == "cc" }) {
                next = next.withBinding(knob.target, "cc", 0, knob.cc)
            }
        }
        return next
    }

    fun queryRam(): ByteArray = byteArrayOf(
        0xF0.toByte(),
        0x47,
        0x7F,
        0x49,
        0x66,
        0x00,
        0x01,
        0x00,
        0xF7.toByte(),
    )

    fun isProgramDump(data: ByteArray): Boolean {
        if (data.size != PROGRAM_BYTES) return false
        return u(data, 0) == 0xF0 &&
            u(data, 1) == 0x47 &&
            u(data, 3) == 0x49 &&
            (u(data, 4) == 0x67 || u(data, 4) == 0x64) &&
            u(data, 253) == 0xF7
    }

    data class Knob(val target: String, val cc: Int, val name: String)

    val KNOBS = listOf(
        Knob("cutoff", 70, "CUTOFF"),
        Knob("level", 71, "LEVEL"),
        Knob("tune", 72, "TUNE"),
        Knob("decay", 73, "DECAY"),
        Knob("tempo", 74, "TEMPO"),
        Knob("swing", 75, "SWING"),
        Knob("delay", 76, "DELAY"),
        Knob("drive", 77, "DRIVE"),
    )

    const val KNOB_BLOCK = 92
    const val KNOB_STRIDE = 20

    fun tempoFromKnob(value: Int, min: Int = 40, max: Int = 300): Int {
        val span = max - min
        return min + (value.coerceIn(0, 127) * span) / 127
    }

    fun tuneOffset(value: Int): Int = ((value.coerceIn(0, 127) - 64) * 24) / 64

    const val KEYBED_OCTAVE = 27
    const val TEMPO = 35
    const val DEVICE_BPM_MIN = 60
    const val DEVICE_BPM_MAX = 240

    fun deviceBpm(bpm: Int): Int = bpm.coerceIn(DEVICE_BPM_MIN, DEVICE_BPM_MAX)

    fun deviceOctave(octave: Int): Int = octave.coerceIn(0, 7)

    fun tempoBytes(bpm: Int): Pair<Int, Int> {
        val shown = deviceBpm(bpm)
        return (shown shr 7) to (shown and 0x7F)
    }

    fun hardwareMatches(
        program: ByteArray,
        bpm: Int,
        keyOctave: Int,
        controls: IntArray = IntArray(KNOBS.size) { KNOBS[it].cc },
    ): Boolean {
        if (!isProgramDump(program)) return false
        val (high, low) = tempoBytes(bpm)
        if (u(program, KEYBED_OCTAVE) != deviceOctave(keyOctave)) return false
        if (u(program, TEMPO) != high || u(program, TEMPO + 1) != low) return false
        for (pad in 0 until 8) {
            if (u(program, BANK_B + pad * 3) != 44 + pad) return false
        }
        return knobsMatch(program, controls)
    }

    fun knobsMatch(program: ByteArray, controls: IntArray): Boolean {
        for (index in KNOBS.indices) {
            val at = KNOB_BLOCK + index * KNOB_STRIDE
            val cc = controls.getOrElse(index) { KNOBS[index].cc }.coerceIn(0, 127)
            if (u(program, at) != 0 || u(program, at + 1) != cc) return false
            if (u(program, at + 2) != 0 || u(program, at + 3) != 127) return false
            val name = KNOBS[index].name.padEnd(16, ' ').take(16)
            for (char in name.indices) {
                if (u(program, at + 4 + char) != name[char].code) return false
            }
        }
        return true
    }

    fun ramProgram(
        base: ByteArray,
        padNotes: IntArray,
        cutoffCc: Int,
        bpm: Int = 120,
        keyOctave: Int = 4,
        controls: IntArray? = null,
    ): ByteArray? {
        if (!isProgramDump(base)) return null
        val out = base.copyOf()
        out[2] = 0x7F
        out[4] = 0x64
        out[5] = 0x01
        out[6] = 0x76
        out[7] = 0x00
        out[253] = 0xF7.toByte()
        val (tempoHigh, tempoLow) = tempoBytes(bpm)
        out[TEMPO] = tempoHigh.toByte()
        out[TEMPO + 1] = tempoLow.toByte()
        out[KEYBED_OCTAVE] = deviceOctave(keyOctave).toByte()
        for (pad in 0 until 8) {
            val note = padNotes.getOrElse(pad) { 36 + pad }
            if (note in 0..127) out[44 + pad * 3] = note.toByte()
            out[BANK_B + pad * 3] = (44 + pad).toByte()
        }
        for (index in KNOBS.indices) {
            val at = KNOB_BLOCK + index * KNOB_STRIDE
            val cc = controls?.getOrNull(index) ?: if (index == 0) cutoffCc else KNOBS[index].cc
            out[at] = 0
            out[at + 1] = cc.coerceIn(0, 127).toByte()
            out[at + 2] = 0
            out[at + 3] = 127
            KNOBS[index].name.padEnd(16, ' ').take(16).forEachIndexed { char, letter ->
                out[at + 4 + char] = letter.code.toByte()
            }
        }
        return out
    }

    private fun u(data: ByteArray, index: Int): Int = data[index].toInt() and 0xFF
}

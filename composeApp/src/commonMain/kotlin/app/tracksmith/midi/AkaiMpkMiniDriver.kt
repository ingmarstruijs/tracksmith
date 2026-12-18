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
            add(MidiBinding("cutoff", "cc", channel = 0, number = 70))
        },
    )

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

    fun hardwareMatches(program: ByteArray, bpm: Int, keyOctave: Int): Boolean {
        if (!isProgramDump(program)) return false
        val (high, low) = tempoBytes(bpm)
        if (u(program, KEYBED_OCTAVE) != deviceOctave(keyOctave)) return false
        if (u(program, TEMPO) != high || u(program, TEMPO + 1) != low) return false
        for (pad in 0 until 8) {
            if (u(program, BANK_B + pad * 3) != 44 + pad) return false
        }
        return true
    }

    fun ramProgram(
        base: ByteArray,
        padNotes: IntArray,
        cutoffCc: Int,
        bpm: Int = 120,
        keyOctave: Int = 4,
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
        out[92] = 0
        out[93] = cutoffCc.coerceIn(0, 127).toByte()
        out[94] = 0
        out[95] = 127
        "CUTOFF".padEnd(16, ' ').take(16).forEachIndexed { index, char ->
            out[96 + index] = char.code.toByte()
        }
        return out
    }

    private fun u(data: ByteArray, index: Int): Int = data[index].toInt() and 0xFF
}

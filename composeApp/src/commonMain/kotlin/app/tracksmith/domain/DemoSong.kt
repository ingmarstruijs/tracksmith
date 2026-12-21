package app.tracksmith.domain

/**
 * Riot Faint: dark punk hardcore terror at 200 BPM.
 * Sixteen steps is one bar. Pads are a distorted kick, punk snare, tight hat,
 * gated reverse bass, metallic stab, and three shouted vocals.
 * Play walks [Project.chain] from the pattern on screen.
 */
internal object DemoSong {
    private const val KICK = 1
    private const val SNARE = 2
    private const val HAT = 3
    private const val BASS = 4
    private const val STAB = 5
    private const val HEY = 6
    private const val RIOT = 7
    private const val FUTURE = 8

    private const val E1 = 28
    private const val G1 = 31
    private const val A1 = 33
    private const val B1 = 35
    private const val D2 = 38
    private const val E2 = 40
    private const val B3 = 59
    private const val D4 = 62
    private const val E4 = 64
    private const val G4 = 67

    fun project(): Project {
        val names = listOf("RIOT", "BUILD", "DROP", "BREAK", "DROP2", "FILL", "VOCAL", "OUTRO")
        var project = Project(name = "Riot Faint", bpm = 200)
        project = project.riot(0)
        project = project.build(1)
        project = project.drop(2)
        project = project.breakDown(3)
        project = project.drop2(4)
        project = project.fill(5)
        project = project.vocal(6)
        project = project.outro(7)
        return project.copy(
            patterns = project.patterns.mapIndexed { index, pattern ->
                pattern.copy(name = names[index])
            },
            chain = listOf(0, 0, 1, 2, 2, 2, 5, 3, 6, 1, 4, 4, 4, 5, 2, 7),
            slotSamples = kit(),
        ).normalized()
    }

    private fun kit(): List<SlotSample> = listOf(
        SlotSample(0, "terror kick", "bundled:terror/kick.wav", cutoff = 118, root = Track.DRUM_PITCH, level = 127, decay = 48),
        SlotSample(1, "punk snare", "bundled:terror/snare.wav", cutoff = 122, root = Track.DRUM_PITCH, level = 112, decay = 70),
        SlotSample(2, "terror hat", "bundled:terror/hat.wav", cutoff = 127, root = Track.DRUM_PITCH, level = 92, decay = 28),
        SlotSample(3, "reverse bass", "bundled:terror/bass.wav", cutoff = 96, root = E1, level = 108, decay = 64),
        SlotSample(4, "metal stab", "bundled:terror/stab.wav", cutoff = 110, root = E4, level = 100, decay = 72),
        SlotSample(5, "hey terror", "bundled:terror/vocal-hey.wav", cutoff = 118, root = Track.DRUM_PITCH, level = 108, decay = 110),
        SlotSample(6, "riot shout", "bundled:terror/vocal-riot.wav", cutoff = 120, root = Track.DRUM_PITCH, level = 118, decay = 127),
        SlotSample(7, "no future", "bundled:terror/vocal-nofuture.wav", cutoff = 118, root = Track.DRUM_PITCH, level = 114, decay = 127),
    )

    private fun Project.riot(pattern: Int): Project {
        var next = drums(pattern, snare = true, hats = true)
        next = next.stab(pattern, mapOf(2 to E4, 6 to B3, 10 to G4, 14 to E4), volumes = mapOf(2 to 96, 6 to 88, 10 to 94, 14 to 90))
        return next.note(pattern, 6, 8, RIOT, volume = 108)
    }

    private fun Project.build(pattern: Int): Project {
        var next = drums(pattern, snare = true, hats = true)
        next = next.bass(
            pattern,
            mapOf(1 to E1, 3 to E1, 5 to G1, 7 to E1, 9 to A1, 11 to E1, 13 to B1, 15 to E2),
            mapOf(1 to 100, 3 to 92, 5 to 96, 7 to 100, 9 to 94, 11 to 100, 13 to 96, 15 to 104),
        )
        next = next.stab(pattern, mapOf(2 to E4, 6 to G4, 10 to B3, 14 to E4), volumes = mapOf(2 to 100, 6 to 96, 10 to 92, 14 to 108))
        next = next.note(pattern, 5, 0, HEY, volume = 92)
        next = next.note(pattern, 5, 14, HEY, volume = 110)
        return next.note(pattern, 6, 0, RIOT, volume = 100)
    }

    private fun Project.drop(pattern: Int): Project {
        var next = drums(pattern, snare = true, hats = true)
        next = next.note(pattern, 1, 7, SNARE, volume = 72)
        next = next.note(pattern, 1, 15, SNARE, volume = 80)
        next = next.bass(
            pattern,
            mapOf(1 to E1, 2 to E1, 3 to G1, 5 to E1, 6 to A1, 7 to E1, 9 to E1, 10 to B1, 11 to G1, 13 to E1, 14 to D2, 15 to E2),
            mapOf(1 to 112, 2 to 96, 3 to 104, 5 to 112, 6 to 98, 7 to 108, 9 to 112, 10 to 100, 11 to 104, 13 to 114, 14 to 100, 15 to 110),
        )
        next = next.stab(pattern, mapOf(2 to E4, 6 to G4, 10 to B3, 14 to E4), volumes = mapOf(2 to 108, 6 to 100, 10 to 96, 14 to 112))
        next = next.note(pattern, 5, 0, HEY, volume = 92)
        next = next.note(pattern, 6, 8, RIOT, volume = 114)
        return next.note(pattern, 7, 0, FUTURE, volume = 100)
    }

    private fun Project.breakDown(pattern: Int): Project {
        var next = this
        next = next.note(pattern, 0, 0, KICK, volume = 90)
        next = next.note(pattern, 0, 10, KICK, volume = 78)
        for (row in listOf(0, 3, 4, 6, 8, 10, 11, 12, 14)) {
            next = next.note(pattern, 1, row, SNARE, volume = 96)
        }
        for (row in 0 until 16) {
            next = next.note(pattern, 2, row, HAT, volume = if (row % 2 == 0) 40 else 64)
        }
        next = next.stab(pattern, mapOf(4 to E4, 12 to B3), volumes = mapOf(4 to 80, 12 to 76))
        next = next.note(pattern, 5, 0, HEY, volume = 108)
        next = next.note(pattern, 6, 0, RIOT, volume = 118)
        return next.note(pattern, 7, 8, FUTURE, volume = 112)
    }

    private fun Project.drop2(pattern: Int): Project {
        var next = drums(pattern, snare = true, hats = true)
        next = next.note(pattern, 1, 7, SNARE, volume = 76)
        next = next.note(pattern, 1, 11, SNARE, volume = 70)
        next = next.note(pattern, 1, 15, SNARE, volume = 86)
        next = next.bass(
            pattern,
            mapOf(1 to E1, 2 to G1, 3 to E1, 5 to E1, 6 to A1, 7 to B1, 9 to E1, 10 to D2, 11 to E1, 13 to E1, 14 to G1, 15 to E2),
            mapOf(1 to 116, 2 to 100, 3 to 110, 5 to 116, 6 to 102, 7 to 108, 9 to 116, 10 to 104, 11 to 110, 13 to 118, 14 to 104, 15 to 114),
        )
        next = next.stab(
            pattern,
            mapOf(2 to G4, 6 to E4, 9 to B3, 10 to D4, 14 to E4),
            volumes = mapOf(2 to 110, 6 to 104, 9 to 98, 10 to 100, 14 to 116),
        )
        next = next.note(pattern, 5, 0, HEY, volume = 92)
        next = next.note(pattern, 5, 8, HEY, volume = 92)
        next = next.note(pattern, 6, 4, RIOT, volume = 108)
        return next.note(pattern, 7, 12, FUTURE, volume = 114)
    }

    private fun Project.fill(pattern: Int): Project {
        var next = this
        for (row in listOf(0, 4, 8)) next = next.note(pattern, 0, row, KICK, volume = 120)
        for (row in listOf(4, 10, 12, 13, 14, 15)) next = next.note(pattern, 1, row, SNARE, volume = 110)
        for (row in 0 until 16 step 2) next = next.note(pattern, 2, row, HAT, volume = 80)
        next = next.stab(pattern, mapOf(12 to E4, 13 to G4, 14 to B3, 15 to E4), volumes = mapOf(12 to 100, 13 to 104, 14 to 108, 15 to 120))
        next = next.note(pattern, 5, 0, HEY, volume = 100)
        next = next.note(pattern, 5, 12, HEY, volume = 118)
        return next.note(pattern, 7, 8, FUTURE, volume = 100)
    }

    private fun Project.vocal(pattern: Int): Project {
        var next = this
        next = next.note(pattern, 0, 0, KICK, volume = 100)
        next = next.note(pattern, 0, 8, KICK, volume = 92)
        next = next.note(pattern, 1, 4, SNARE, volume = 100)
        next = next.note(pattern, 1, 12, SNARE, volume = 100)
        for (row in 0 until 16 step 2) next = next.note(pattern, 2, row, HAT, volume = 56)
        next = next.stab(pattern, mapOf(2 to E4, 10 to B3), volumes = mapOf(2 to 72, 10 to 70))
        next = next.note(pattern, 5, 14, HEY, volume = 88)
        next = next.note(pattern, 6, 0, RIOT, volume = 122)
        return next.note(pattern, 7, 6, FUTURE, volume = 118)
    }

    private fun Project.outro(pattern: Int): Project {
        var next = this
        next = next.note(pattern, 0, 0, KICK, volume = 110)
        next = next.note(pattern, 0, 8, KICK, volume = 80)
        next = next.note(pattern, 1, 4, SNARE, volume = 90)
        for (row in 0 until 12 step 2) {
            next = next.note(pattern, 2, row, HAT, volume = (74 - row * 3).coerceAtLeast(24))
        }
        next = next.stab(pattern, mapOf(2 to E4, 10 to B3), volumes = mapOf(2 to 70, 10 to 60))
        next = next.note(pattern, 5, 0, HEY, volume = 84)
        return next.note(pattern, 6, 0, RIOT, volume = 96)
    }

    private fun Project.drums(pattern: Int, snare: Boolean, hats: Boolean): Project {
        var next = this
        for (row in 0 until 16) {
            if (row % 4 == 0) next = next.note(pattern, 0, row, KICK, volume = 127)
            if (hats) next = next.note(pattern, 2, row, HAT, volume = if (row % 2 == 0) 90 else 44)
        }
        if (snare) {
            next = next.note(pattern, 1, 4, SNARE, volume = 118)
            next = next.note(pattern, 1, 12, SNARE, volume = 118)
        }
        return next
    }

    private fun Project.bass(pattern: Int, notes: Map<Int, Int>, volumes: Map<Int, Int>): Project {
        var next = this
        notes.forEach { (row, pitch) ->
            next = next.note(pattern, 3, row, BASS, pitch = pitch, volume = volumes[row] ?: 100)
        }
        return next
    }

    private fun Project.stab(pattern: Int, notes: Map<Int, Int>, volumes: Map<Int, Int>): Project {
        var next = this
        notes.forEach { (row, pitch) ->
            next = next.note(pattern, 4, row, STAB, pitch = pitch, volume = volumes[row] ?: 96)
        }
        return next
    }

    private fun Project.note(
        pattern: Int,
        channel: Int,
        row: Int,
        instrument: Int,
        pitch: Int = Track.DRUM_PITCH,
        volume: Int = Track.DEFAULT_VOLUME,
    ): Project = withCell(pattern, channel, row, Cell(pitch, instrument, volume, 0))
}

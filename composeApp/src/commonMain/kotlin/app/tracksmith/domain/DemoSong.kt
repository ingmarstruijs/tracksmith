package app.tracksmith.domain

/**
 * The song the workstation opens with. Sixteen steps is one bar.
 * Play walks [Project.chain] from the pattern on screen.
 */
internal object DemoSong {
    private const val KICK = 1
    private const val SNARE = 2
    private const val HAT = 3
    private const val CLAP = 4
    private const val TOM = 5
    private const val RIM = 6
    private const val BELL = 7
    private const val CYMBAL = 8

    private const val A2 = 45
    private const val E2 = 40
    private const val G2 = 43
    private const val C3 = 48
    private const val E3 = 52
    private const val A3 = 57
    private const val C4 = 60
    private const val D4 = 62
    private const val E4 = 64
    private const val G4 = 67

    fun project(): Project {
        val names = listOf("VERSE", "LIFT", "HOOK", "BREAK", "DROP", "OUTRO", "VERSE B", "HOOK B")
        var project = Project(name = "Night Drive", bpm = 108)
        project = project.verse(0)
        project = project.lift(1)
        project = project.hook(2, crash = false)
        project = project.breakDown(3)
        project = project.drop(4)
        project = project.outro(5)
        project = project.verseB(6)
        project = project.hook(7, crash = true)
        return project.copy(
            patterns = project.patterns.mapIndexed { index, pattern ->
                pattern.copy(name = names[index])
            },
            chain = listOf(0, 0, 6, 6, 1, 2, 2, 7, 7, 3, 3, 2, 7, 4, 4, 5),
        ).normalized()
    }

    private fun Project.verse(pattern: Int): Project {
        var next = groove(pattern)
        next = next.bass(pattern, mapOf(2 to A2, 6 to A2, 8 to E2, 10 to G2, 14 to A2))
        next = next.hookLine(pattern, mapOf(2 to A3, 6 to C4, 8 to E4, 10 to C4, 14 to A3))
        next = next.note(pattern, 7, 12, CLAP, pitch = Track.DRUM_PITCH, volume = 0x58)
        return next.note(pattern, 5, 14, RIM, pitch = Track.DRUM_PITCH, volume = 0x40)
    }

    private fun Project.verseB(pattern: Int): Project {
        var next = groove(pattern, hatVolume = 0x48)
        next = next.bass(pattern, mapOf(2 to A2, 6 to C3, 8 to E2, 10 to G2, 14 to A2))
        next = next.hookLine(pattern, mapOf(2 to C4, 6 to E4, 8 to G4, 10 to E4, 14 to C4))
        next = next.note(pattern, 7, 4, CLAP, volume = 0x50)
        next = next.note(pattern, 7, 12, CLAP, volume = 0x60)
        next = next.note(pattern, 5, 6, RIM, volume = 0x38)
        return next.note(pattern, 5, 14, RIM, volume = 0x38)
    }

    private fun Project.lift(pattern: Int): Project {
        var next = groove(pattern)
        for (row in 1 until 16 step 2) {
            next = next.note(pattern, 2, row, HAT, volume = 0x28)
        }
        next = next.bass(pattern, mapOf(2 to A2, 6 to A2, 10 to C3, 14 to E3))
        next = next.hookLine(pattern, mapOf(2 to A3, 6 to C4, 10 to E4, 14 to G4))
        next = next.note(pattern, 4, 12, TOM, pitch = E3, volume = 0x70)
        next = next.note(pattern, 4, 13, TOM, pitch = G2, volume = 0x74)
        next = next.note(pattern, 4, 14, TOM, pitch = A2, volume = 0x78)
        next = next.note(pattern, 4, 15, TOM, pitch = C3, volume = 0x7C)
        return next.note(pattern, 7, 14, CYMBAL, volume = 0x50)
    }

    private fun Project.hook(pattern: Int, crash: Boolean): Project {
        var next = this
        for (row in listOf(0, 4, 8, 12)) {
            next = next.note(pattern, 0, row, KICK)
            val snareVolume = if (row == 4 || row == 12) 0x70 else 0x30
            next = next.note(pattern, 1, row, SNARE, volume = snareVolume)
        }
        for (row in 0 until 16) {
            val vol = if (row % 2 == 0) 0x34 else 0x58
            next = next.note(pattern, 2, row, HAT, volume = vol)
        }
        next = next.note(pattern, 7, 4, CLAP, volume = 0x68)
        next = next.note(pattern, 7, 12, CLAP, volume = 0x68)
        next = next.bass(pattern, mapOf(0 to A2, 3 to A2, 6 to E2, 8 to A2, 11 to G2, 14 to E2))
        next = next.hookLine(pattern, mapOf(0 to A3, 3 to C4, 6 to E4, 8 to A3, 11 to G4, 14 to E4))
        if (crash) {
            next = next.note(pattern, 7, 0, CYMBAL, volume = 0x70)
            next = next.note(pattern, 7, 8, CYMBAL, volume = 0x48)
        }
        return next
    }

    private fun Project.breakDown(pattern: Int): Project {
        var next = this
        for (row in 0 until 16 step 2) {
            next = next.note(pattern, 2, row, HAT, volume = 0x30)
        }
        for (row in listOf(2, 6, 10, 14)) {
            next = next.note(pattern, 5, row, RIM, volume = 0x48)
        }
        next = next.bass(pattern, mapOf(0 to A2, 8 to E2))
        next = next.hookLine(
            pattern,
            mapOf(0 to E4, 2 to D4, 4 to C4, 6 to A3, 8 to C4, 10 to D4, 12 to E4, 14 to A3),
        )
        next = next.note(pattern, 4, 12, TOM, pitch = C3, volume = 0x40)
        return next.note(pattern, 4, 14, TOM, pitch = A2, volume = 0x50)
    }

    private fun Project.drop(pattern: Int): Project {
        var next = this
        for (row in 0 until 16 step 2) {
            next = next.note(pattern, 0, row, KICK, volume = if (row % 4 == 0) 0x70 else 0x48)
        }
        next = next.note(pattern, 1, 4, SNARE, volume = 0x74)
        next = next.note(pattern, 1, 12, SNARE, volume = 0x74)
        for (row in 0 until 16) {
            next = next.note(pattern, 2, row, HAT, volume = if (row % 2 == 0) 0x40 else 0x62)
        }
        next = next.note(pattern, 7, 0, CYMBAL, volume = 0x78)
        next = next.note(pattern, 7, 4, CLAP, volume = 0x6C)
        next = next.note(pattern, 7, 12, CLAP, volume = 0x6C)
        next = next.bass(pattern, mapOf(0 to A2, 2 to A2, 4 to E2, 6 to E2, 8 to A2, 10 to G2, 12 to E2, 14 to A2))
        return next.hookLine(pattern, mapOf(0 to A3, 4 to C4, 6 to E4, 8 to G4, 12 to E4, 14 to A3))
    }

    private fun Project.outro(pattern: Int): Project {
        var next = this
        next = next.note(pattern, 0, 0, KICK, volume = 0x58)
        next = next.note(pattern, 0, 8, KICK, volume = 0x40)
        for (row in 0 until 12 step 2) {
            next = next.note(pattern, 2, row, HAT, volume = 0x38 - row)
        }
        next = next.bass(pattern, mapOf(2 to A2, 6 to E2, 10 to A2))
        next = next.hookLine(pattern, mapOf(2 to E4, 6 to C4, 10 to A3, 14 to E4))
        return next.note(pattern, 7, 0, CYMBAL, volume = 0x40)
    }

    private fun Project.groove(pattern: Int, hatVolume: Int = 0x50): Project {
        var next = this
        for (row in listOf(0, 4, 8, 12)) {
            next = next.note(pattern, 0, row, KICK)
        }
        for (row in listOf(4, 12)) {
            next = next.note(pattern, 1, row, SNARE)
        }
        for (row in 0 until 16 step 2) {
            val volume = if (row % 4 == 0) hatVolume else hatVolume - 16
            next = next.note(pattern, 2, row, HAT, volume = volume)
        }
        return next
    }

    private fun Project.bass(pattern: Int, notes: Map<Int, Int>): Project {
        var next = this
        notes.forEach { (row, pitch) ->
            next = next.note(pattern, 4, row, TOM, pitch = pitch, volume = 0x6A)
        }
        return next
    }

    private fun Project.hookLine(pattern: Int, notes: Map<Int, Int>): Project {
        var next = this
        notes.forEach { (row, pitch) ->
            next = next.note(pattern, 6, row, BELL, pitch = pitch, volume = 0x5A)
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

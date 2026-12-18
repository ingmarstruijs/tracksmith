package app.tracksmith.domain

/**
 * Peak-time techno the workstation opens with. Sixteen steps is one bar.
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

    private const val E1 = 28
    private const val A1 = 33
    private const val C2 = 36
    private const val E2 = 40
    private const val A2 = 45
    private const val A3 = 57
    private const val C4 = 60
    private const val E4 = 64
    private const val G4 = 67

    fun project(): Project {
        val names = listOf("GROOVE", "BUILD", "DROP", "BREAK", "DROP 2", "OUTRO", "INTRO", "FILL")
        var project = Project(name = "Peak Time", bpm = 128)
        project = project.groove(0)
        project = project.build(1)
        project = project.drop(2, busy = false)
        project = project.breakDown(3)
        project = project.drop(4, busy = true)
        project = project.outro(5)
        project = project.intro(6)
        project = project.fill(7)
        return project.copy(
            patterns = project.patterns.mapIndexed { index, pattern ->
                pattern.copy(name = names[index])
            },
            chain = listOf(0, 0, 1, 2, 2, 2, 2, 3, 3, 4, 4, 7, 2, 5, 6, 5),
        ).normalized()
    }

    private fun Project.groove(pattern: Int): Project {
        var next = fourOnTheFloor(pattern)
        next = next.offbeatHats(pattern, open = 0x68)
        next = next.bass(pattern, mapOf(2 to A1, 3 to A1, 6 to A1, 7 to E1, 10 to A1, 11 to E2, 14 to A1, 15 to A2))
        next = next.stab(pattern, mapOf(2 to A3, 6 to C4, 10 to E4, 14 to A3))
        next = next.note(pattern, 5, 6, RIM, volume = 0x30)
        next = next.note(pattern, 5, 14, RIM, volume = 0x30)
        return next.note(pattern, 7, 12, CLAP, volume = 0x70)
    }

    private fun Project.build(pattern: Int): Project {
        var next = fourOnTheFloor(pattern)
        next = next.offbeatHats(pattern, open = 0x74)
        next = next.bass(pattern, mapOf(2 to A1, 6 to C2, 10 to E2, 14 to A2))
        next = next.stab(pattern, mapOf(2 to A3, 6 to C4, 10 to E4, 14 to G4))
        for (row in 12..15) {
            next = next.note(pattern, 1, row, SNARE, volume = 0x40 + (row - 12) * 12)
            next = next.note(pattern, 4, row, TOM, pitch = A2 + (row - 12) * 2, volume = 0x60)
        }
        return next.note(pattern, 7, 14, CYMBAL, volume = 0x58)
    }

    private fun Project.drop(pattern: Int, busy: Boolean): Project {
        var next = this
        for (row in listOf(0, 4, 8, 12)) {
            next = next.note(pattern, 0, row, KICK, volume = 0x7F)
        }
        next = next.note(pattern, 1, 4, SNARE, volume = 0x78)
        next = next.note(pattern, 1, 12, SNARE, volume = 0x78)
        next = next.note(pattern, 7, 4, CLAP, volume = 0x74)
        next = next.note(pattern, 7, 12, CLAP, volume = 0x74)
        for (row in 0 until 16) {
            val open = row % 4 == 2
            val volume = when {
                open -> 0x72
                row % 2 == 0 -> 0x3A
                else -> 0x24
            }
            next = next.note(pattern, 2, row, HAT, volume = volume)
        }
        val bass = if (busy) {
            mapOf(0 to A1, 2 to A1, 3 to E1, 4 to A1, 6 to A1, 7 to E2, 8 to A1, 10 to C2, 11 to E2, 12 to A1, 14 to A1, 15 to A2)
        } else {
            mapOf(0 to A1, 2 to A1, 4 to E1, 6 to A1, 8 to A1, 10 to E2, 12 to A1, 14 to A2)
        }
        next = next.bass(pattern, bass)
        next = next.stab(pattern, mapOf(2 to E4, 6 to C4, 10 to A3, 14 to E4))
        next = next.note(pattern, 7, 0, CYMBAL, volume = 0x62)
        if (busy) {
            next = next.note(pattern, 5, 3, RIM, volume = 0x38)
            next = next.note(pattern, 5, 11, RIM, volume = 0x38)
        }
        return next
    }

    private fun Project.breakDown(pattern: Int): Project {
        var next = this
        for (row in 0 until 16) {
            val volume = if (row % 2 == 0) 0x34 else 0x1C
            next = next.note(pattern, 2, row, HAT, volume = volume)
        }
        next = next.note(pattern, 0, 12, KICK, volume = 0x70)
        next = next.note(pattern, 0, 14, KICK, volume = 0x48)
        next = next.bass(pattern, mapOf(0 to A1, 8 to E1, 14 to A1))
        next = next.stab(pattern, mapOf(0 to E4, 2 to C4, 4 to A3, 8 to C4, 10 to E4, 14 to A3))
        for (row in listOf(2, 6, 10)) {
            next = next.note(pattern, 5, row, RIM, volume = 0x40)
        }
        return next.note(pattern, 7, 0, CYMBAL, volume = 0x30)
    }

    private fun Project.outro(pattern: Int): Project {
        var next = this
        next = next.note(pattern, 0, 0, KICK, volume = 0x68)
        next = next.note(pattern, 0, 8, KICK, volume = 0x40)
        for (row in 0 until 12 step 2) {
            next = next.note(pattern, 2, row, HAT, volume = 0x40 - row)
        }
        next = next.bass(pattern, mapOf(2 to A1, 6 to E1, 10 to A1))
        return next.stab(pattern, mapOf(2 to E4, 6 to C4, 10 to A3))
    }

    private fun Project.intro(pattern: Int): Project {
        var next = this
        next = next.note(pattern, 0, 0, KICK, volume = 0x48)
        next = next.note(pattern, 0, 8, KICK, volume = 0x48)
        for (row in 0 until 16 step 2) {
            next = next.note(pattern, 2, row, HAT, volume = if (row % 4 == 2) 0x58 else 0x30)
        }
        next = next.note(pattern, 5, 6, RIM, volume = 0x28)
        next = next.note(pattern, 5, 14, RIM, volume = 0x28)
        return next.stab(pattern, mapOf(10 to A3, 14 to E4))
    }

    private fun Project.fill(pattern: Int): Project {
        var next = fourOnTheFloor(pattern)
        next = next.offbeatHats(pattern, open = 0x70)
        next = next.bass(pattern, mapOf(2 to A1, 6 to A1, 10 to E2))
        for (row in 12..15) {
            next = next.note(pattern, 4, row, TOM, pitch = E2 + (row - 12) * 3, volume = 0x74)
            next = next.note(pattern, 1, row, SNARE, volume = 0x50 + (row - 12) * 8)
        }
        return next.note(pattern, 7, 15, CYMBAL, volume = 0x70)
    }

    private fun Project.fourOnTheFloor(pattern: Int): Project {
        var next = this
        for (row in listOf(0, 4, 8, 12)) {
            next = next.note(pattern, 0, row, KICK)
            next = next.note(pattern, 2, row, HAT, volume = 0x48)
        }
        next = next.note(pattern, 1, 4, SNARE)
        return next.note(pattern, 1, 12, SNARE)
    }

    private fun Project.offbeatHats(pattern: Int, open: Int): Project {
        var next = this
        for (row in listOf(2, 6, 10, 14)) {
            next = next.note(pattern, 2, row, HAT, volume = open)
        }
        for (row in 1 until 16 step 2) {
            next = next.note(pattern, 2, row, HAT, volume = 0x26)
        }
        return next
    }

    private fun Project.bass(pattern: Int, notes: Map<Int, Int>): Project {
        var next = this
        notes.forEach { (row, pitch) ->
            next = next.note(pattern, 4, row, TOM, pitch = pitch, volume = 0x72)
        }
        return next
    }

    private fun Project.stab(pattern: Int, notes: Map<Int, Int>): Project {
        var next = this
        notes.forEach { (row, pitch) ->
            next = next.note(pattern, 6, row, BELL, pitch = pitch, volume = 0x58)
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

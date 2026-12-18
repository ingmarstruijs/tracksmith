package app.tracksmith.domain

/**
 * Hard techno the workstation opens with. Sixteen steps is one bar.
 * The eight pads are CC0 one-shots: a distorted kick, clap, hats, sub rumble, rim, tom and ride.
 * Play walks [Project.chain] from the pattern on screen.
 */
internal object DemoSong {
    private const val KICK = 1
    private const val CLAP = 2
    private const val HAT = 3
    private const val OPEN = 4
    private const val RUMBLE = 5
    private const val RIM = 6
    private const val STAB = 7
    private const val RIDE = 8

    private const val E1 = 28
    private const val G1 = 31
    private const val A1 = 33
    private const val C2 = 36
    private const val E2 = 40
    private const val F3 = 53
    private const val A3 = 57
    private const val C4 = 60
    private const val D4 = 62
    private const val E4 = 64

    fun project(): Project {
        val names = listOf("GROOVE", "BUILD", "DROP", "BREAK", "DROP 2", "OUTRO", "INTRO", "FILL")
        var project = Project(name = "Hard Peak", bpm = 148)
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
            slotSamples = kit(),
        ).normalized()
    }

    private fun kit(): List<SlotSample> = listOf(
        SlotSample(0, "dist kick", "bundled:kick.wav", cutoff = 108, root = Track.DRUM_PITCH, level = 127, decay = 42),
        SlotSample(1, "dist clap", "bundled:clap.wav", cutoff = 120, root = Track.DRUM_PITCH, level = 112, decay = 64),
        SlotSample(2, "dist hat", "bundled:hat.wav", cutoff = 127, root = Track.DRUM_PITCH, level = 96, decay = 28),
        SlotSample(3, "open hat", "bundled:open.wav", cutoff = 114, root = Track.DRUM_PITCH, level = 100, decay = 78),
        SlotSample(4, "sub rumble", "bundled:rumble.wav", cutoff = 64, root = 36, level = 86, decay = 58),
        SlotSample(5, "rim", "bundled:rim.wav", cutoff = 118, root = Track.DRUM_PITCH, level = 72, decay = 36),
        SlotSample(6, "tom stab", "bundled:stab.wav", cutoff = 96, root = Track.DRUM_PITCH, level = 88, decay = 52),
        SlotSample(7, "ride", "bundled:ride.wav", cutoff = 100, root = Track.DRUM_PITCH, level = 70, decay = 96),
    )

    private fun Project.groove(pattern: Int): Project {
        var next = deck(pattern, open = true, rumble = true, ride = false)
        next = next.stab(pattern, mapOf(2 to F3, 10 to C4))
        return next.note(pattern, 5, 7, RIM, volume = 0x34)
    }

    private fun Project.build(pattern: Int): Project {
        var next = deck(pattern, open = true, rumble = true, ride = false)
        next = next.stab(pattern, mapOf(2 to F3, 6 to A3, 10 to C4, 14 to E4))
        for (row in 12..15) {
            next = next.note(pattern, 1, row, CLAP, volume = 0x40 + (row - 12) * 16)
            next = next.note(pattern, 6, row, STAB, pitch = E2 + (row - 12) * 3, volume = 0x68)
        }
        return next.note(pattern, 7, 14, RIDE, volume = 0x5A)
    }

    private fun Project.drop(pattern: Int, busy: Boolean): Project {
        var next = deck(pattern, open = true, rumble = true, ride = true)
        next = next.stab(pattern, mapOf(2 to E4, 6 to C4, 10 to A3, 14 to E4))
        next = next.note(pattern, 5, 6, RIM, volume = 0x40)
        if (busy) {
            next = next.note(pattern, 5, 3, RIM, volume = 0x38)
            next = next.note(pattern, 5, 11, RIM, volume = 0x48)
            next = next.note(pattern, 6, 7, STAB, pitch = D4, volume = 0x60)
            next = next.note(pattern, 6, 15, STAB, pitch = E4, volume = 0x70)
        }
        return next
    }

    private fun Project.breakDown(pattern: Int): Project {
        var next = this
        for (row in 0 until 16) {
            val volume = if (row % 2 == 0) 0x38 else 0x20
            next = next.note(pattern, 2, row, HAT, volume = volume)
            if (row % 4 == 2) next = next.note(pattern, 3, row, OPEN, volume = 0x48)
        }
        next = next.note(pattern, 0, 12, KICK, volume = 0x78)
        next = next.note(pattern, 0, 14, KICK, volume = 0x50)
        next = next.rumble(pattern)
        next = next.stab(pattern, mapOf(0 to E4, 2 to C4, 4 to A3, 8 to C4, 10 to E4, 14 to A3))
        return next.note(pattern, 7, 0, RIDE, volume = 0x34)
    }

    private fun Project.outro(pattern: Int): Project {
        var next = this
        next = next.note(pattern, 0, 0, KICK, volume = 0x70)
        next = next.note(pattern, 0, 8, KICK, volume = 0x40)
        for (row in 0 until 12 step 2) {
            next = next.note(pattern, 2, row, HAT, volume = 0x44 - row)
        }
        next = next.note(pattern, 3, 2, OPEN, volume = 0x40)
        next = next.note(pattern, 3, 10, OPEN, volume = 0x30)
        return next.stab(pattern, mapOf(2 to E4, 10 to A3))
    }

    private fun Project.intro(pattern: Int): Project {
        var next = this
        next = next.note(pattern, 0, 0, KICK, volume = 0x6A)
        next = next.note(pattern, 0, 8, KICK, volume = 0x6A)
        for (row in 0 until 16 step 2) {
            next = next.note(pattern, 2, row, HAT, volume = if (row % 4 == 2) 0x5C else 0x30)
        }
        next = next.note(pattern, 3, 6, OPEN, volume = 0x44)
        next = next.note(pattern, 3, 14, OPEN, volume = 0x44)
        return next.note(pattern, 5, 14, RIM, volume = 0x28)
    }

    private fun Project.fill(pattern: Int): Project {
        var next = deck(pattern, open = true, rumble = true, ride = false)
        for (row in 12..15) {
            next = next.note(pattern, 1, row, CLAP, volume = 0x50 + (row - 12) * 12)
            next = next.note(pattern, 6, row, STAB, pitch = E2 + (row - 12) * 3, volume = 0x74)
        }
        return next.note(pattern, 7, 15, RIDE, volume = 0x68)
    }

    private fun Project.deck(pattern: Int, open: Boolean, rumble: Boolean, ride: Boolean): Project {
        var next = this
        for (row in 0 until 16) {
            if (row % 4 == 0) next = next.note(pattern, 0, row, KICK, volume = 0x7F)
            val hat = if (row % 2 == 0) 0x5A else 0x2A
            next = next.note(pattern, 2, row, HAT, volume = hat)
            if (open && row % 4 == 2) next = next.note(pattern, 7, row, OPEN, volume = 0x66)
            if (row % 8 == 4) next = next.note(pattern, 1, row, CLAP, volume = 0x76)
        }
        if (rumble) next = next.rumble(pattern)
        if (ride) next = next.note(pattern, 7, 0, RIDE, volume = 0x58)
        return next
    }

    private fun Project.rumble(pattern: Int): Project {
        val line = mapOf(
            1 to A1, 2 to A1, 3 to E1,
            5 to A1, 6 to G1, 7 to E1,
            9 to A1, 10 to C2, 11 to E1,
            13 to A1, 14 to A1, 15 to E2,
        )
        var next = this
        line.forEach { (row, pitch) ->
            next = next.note(pattern, 4, row, RUMBLE, pitch = pitch, volume = 0x5C)
        }
        return next
    }

    private fun Project.stab(pattern: Int, notes: Map<Int, Int>): Project {
        var next = this
        notes.forEach { (row, pitch) ->
            next = next.note(pattern, 6, row, STAB, pitch = pitch, volume = 0x62)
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

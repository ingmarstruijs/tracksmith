package app.tracksmith.sequencer

import app.tracksmith.domain.Cell
import app.tracksmith.domain.CellFormat
import app.tracksmith.domain.PadMode
import app.tracksmith.domain.Project
import app.tracksmith.domain.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorkstationTest {
    @Test
    fun demoPlaybackLightsKickAndHat() = runWs(Project.demo()) { ws ->
        ws.play()
        ws.onClockTick()
        val state = ws.state.value
        assertEquals(0, state.playheadRow)
        assertEquals(setOf(0, 2), state.litPads)
    }

    @Test
    fun muteFollowsTheColumnNotTheInstrumentAcrossPatterns() {
        val note = Cell(pitch = 48, instrument = 3, volume = 100)
        val song = Project().normalized()
            .withCell(0, 0, 0, note)
            .withCell(0, 1, 1, note)
            .withCell(1, 0, 0, note)
            .withCell(1, 0, 1, note)
        runWs(song) { ws ->
            ws.toggleColumnMute(0)
            ws.play()
            ws.onClockTick()
            assertTrue(ws.state.value.litPads.isEmpty())
            ws.onClockTick()
            assertEquals(setOf(2), ws.state.value.litPads)

            ws.stop()
            ws.requestPattern(1)
            ws.play()
            ws.onClockTick()
            assertTrue(ws.state.value.litPads.isEmpty())
            ws.toggleColumnMute(0)
            ws.onClockTick()
            assertEquals(setOf(2), ws.state.value.litPads)
            assertEquals(song.patterns, ws.state.value.project.patterns)
        }
    }

    @Test
    fun muteLeavesLiveInputAvailableAndResetsWhenChangingSongs() = runWs { ws ->
        ws.toggleColumnMute(0)
        ws.toggleRecord()
        ws.hitPad(0, 111)
        assertEquals(1, cell(ws, 0, 0).instrument)
        assertTrue(0 in ws.state.value.litPads)

        ws.newSong()
        assertEquals(setOf(0), ws.state.value.mutedColumns)
        ws.newSong()
        assertTrue(ws.state.value.mutedColumns.isEmpty())
        ws.toggleColumnMute(2)
        ws.replaceProject(Project.demo())
        assertTrue(ws.state.value.mutedColumns.isEmpty())
    }

    @Test
    fun demoSongMovesToTheNextSection() = runWs(Project.demo()) { ws ->
        val song = ws.state.value.project
        assertEquals("Hard Peak", song.name)
        assertEquals(148, song.bpm)
        assertEquals("GROOVE", song.patterns[0].name)
        assertEquals(16, song.chain.size)
        assertEquals(53, song.patterns[0].channels[6].cells[2].pitch)
        assertEquals("dist kick", song.slotSamples.first { it.slot == 0 }.name)
        ws.play()
        repeat(33) { ws.onClockTick() }
        assertEquals(2, ws.state.value.chainStep)
        assertEquals(1, ws.state.value.project.activePattern)
        assertEquals("BUILD", song.patterns[1].name)
    }

    @Test
    fun oneArrangementBarCanLoop() = runWs(Project.demo()) { ws ->
        ws.loopBar(1)
        assertEquals(1, ws.state.value.loopStep)
        assertEquals(1, ws.state.value.chainStep)
        ws.play()
        repeat(33) { ws.onClockTick() }
        assertEquals(1, ws.state.value.chainStep)
        assertEquals(0, ws.state.value.project.activePattern)
        ws.loopBar(1)
        assertEquals(-1, ws.state.value.loopStep)
        repeat(16) { ws.onClockTick() }
        assertEquals(2, ws.state.value.chainStep)
        assertEquals(1, ws.state.value.project.activePattern)

        ws.loopBar(3)
        ws.moveBar(3, 5)
        assertEquals(5, ws.state.value.loopStep)
        ws.removeBar(5)
        assertEquals(-1, ws.state.value.loopStep)
    }

    @Test
    fun patternTrigLeavesTheSongChain() = runWs(Project.demo()) { ws ->
        ws.play()
        ws.onClockTick()
        ws.requestPattern(3)
        ws.onClockTick()
        assertEquals(3, ws.state.value.project.activePattern)
        repeat(20) { ws.onClockTick() }
        assertEquals(3, ws.state.value.project.activePattern)
    }

    @Test
    fun fifthTickLightsKickSnareAndHat() = runWs(Project.demo()) { ws ->
        ws.play()
        repeat(5) { ws.onClockTick() }
        assertEquals(4, ws.state.value.playheadRow)
        assertEquals(setOf(0, 1, 2), ws.state.value.litPads)
    }

    @Test
    fun padHitDoesNotWriteUntilRecord() = runWs { ws ->
        ws.hitPad(0, 100)
        assertEquals(Cell(), cell(ws, 0, 0))
        assertTrue(0 in ws.state.value.litPads)
    }

    @Test
    fun stepRecordWritesAndAdvances() = runWs { ws ->
        ws.toggleRecord()
        ws.hitPad(0, 0x64)
        assertEquals("C-4 01 64 000", CellFormat.format(cell(ws, 0, 0)))
        assertEquals(1, ws.state.value.cursorRow)
        ws.hitPad(1, 0x40)
        assertEquals("C-4 02 40 000", CellFormat.format(cell(ws, 1, 1)))
        assertEquals(2, ws.state.value.cursorRow)
    }

    @Test
    fun stepRecordWrapsThePattern() = runWs { ws ->
        ws.toggleRecord()
        ws.setCursor(0, 15)
        ws.hitPad(0, 100)
        assertEquals(0, ws.state.value.cursorRow)
    }

    @Test
    fun liveRecordWritesThePlayhead() = runWs { ws ->
        ws.toggleRecord()
        ws.play()
        ws.onClockTick()
        ws.hitPad(3, 100)
        assertEquals(4, cell(ws, 3, 0).instrument)
        assertEquals(0, ws.state.value.cursorRow)
    }

    @Test
    fun sixteenLevelsWritesAChromaticNote() = runWs { ws ->
        ws.setPadMode(PadMode.SIXTEEN_LEVELS)
        ws.setLevelSlot(2)
        ws.setCursor(4, 0)
        ws.toggleRecord()
        ws.hitPad(3, 0x64)
        assertEquals("D#4 03 64 000", CellFormat.format(cell(ws, 4, 0)))
        assertEquals(1, ws.state.value.cursorRow)
    }

    @Test
    fun patternTrigWhileStoppedSwitchesNow() = runWs { ws ->
        ws.setPadMode(PadMode.PATTERN_TRIG)
        ws.hitPad(3, 100)
        assertEquals(3, ws.state.value.project.activePattern)
        assertNull(ws.state.value.pendingPattern)
    }

    @Test
    fun patternTrigWhilePlayingWaitsForTheNextRow() = runWs { ws ->
        val marked = ws.state.value.project.withCell(
            patternIndex = 1,
            channel = 4,
            row = 1,
            cell = Cell(pitch = Track.DRUM_PITCH, instrument = 5, volume = 0x64, effect = 0),
        )
        ws.replaceProject(marked)
        ws.setPadMode(PadMode.PATTERN_TRIG)
        ws.play()
        ws.onClockTick()
        ws.hitPad(1, 100)
        assertEquals(1, ws.state.value.pendingPattern)
        assertEquals(0, ws.state.value.project.activePattern)
        ws.onClockTick()
        assertEquals(1, ws.state.value.project.activePattern)
        assertNull(ws.state.value.pendingPattern)
        assertEquals(1, ws.state.value.playheadRow)
        assertTrue(4 in ws.state.value.litPads)
    }

    @Test
    fun micSampleArmsASlot() = runWs { ws ->
        ws.setPadMode(PadMode.MIC_SAMPLE)
        ws.hitPad(5, 80)
        assertEquals(5, ws.state.value.armedMicSlot)
        assertEquals(Cell(), cell(ws, 5, 0))
    }

    @Test
    fun patternLengthKeepsExistingNotes() = runWs(Project.demo()) { ws ->
        ws.setPatternLength(32)
        assertEquals(32, cellCount(ws))
        assertEquals("C-4 01 7F 000", CellFormat.format(cell(ws, 0, 0)))
        ws.setPatternLength(16)
        assertEquals(16, cellCount(ws))
        assertEquals("C-4 01 7F 000", CellFormat.format(cell(ws, 0, 0)))
    }

    @Test
    fun newSongClearsOnTheSecondPress() = runWs(Project.demo()) { ws ->
        ws.newSong()
        assertEquals("Hard Peak", ws.state.value.project.name)
        ws.newSong()
        assertEquals("Untitled", ws.state.value.project.name)
        assertTrue(ws.state.value.project.chain.isEmpty())
    }

    @Test
    fun renameSongChangesTheTitleOnly() = runWs(Project.demo()) { ws ->
        ws.renameSong("  Night Bus  ")
        assertEquals("Night Bus", ws.state.value.project.name)
        assertEquals(148, ws.state.value.project.bpm)
        assertEquals("GROOVE", ws.state.value.project.patterns[0].name)
        ws.renameSong("   ")
        assertEquals("Night Bus", ws.state.value.project.name)
    }

    @Test
    fun rhythmWritesDownbeatsAndOffbeats() = runWs { ws ->
        ws.pullRhythm()
        assertEquals(1, cell(ws, 0, 0).instrument)
        assertEquals(1, cell(ws, 0, 2).instrument)
        assertNull(cell(ws, 0, 1).pitch)
    }

    @Test
    fun clearRowAndDuplicate() = runWs { ws ->
        ws.toggleRecord()
        ws.enterPitch(60)
        ws.setCursor(0, 0)
        ws.duplicateSelection()
        assertEquals(60, cell(ws, 0, 1).pitch)
        ws.clearRow()
        assertNull(cell(ws, 0, 0).pitch)
    }

    @Test
    fun arrangementsKeepEarlierOrders() = runWs(Project.demo()) { ws ->
        assertEquals(1, ws.state.value.project.arrangements.size)
        assertEquals("Main", ws.state.value.project.arrangements[0].name)
        ws.addBar(2)
        assertEquals(17, ws.state.value.project.chain.size)
        ws.newArrangement()
        assertEquals(2, ws.state.value.project.arrangements.size)
        assertEquals(0, ws.state.value.project.chain.size)
        ws.selectArrangement(0)
        assertEquals(17, ws.state.value.project.chain.size)
        val before = ws.state.value.project.chain.toList()
        ws.moveBar(0, 2)
        assertEquals(before[0], ws.state.value.project.chain[2])
        assertEquals(before[1], ws.state.value.project.chain[0])
        ws.duplicateBar(2)
        assertEquals(ws.state.value.project.chain[2], ws.state.value.project.chain[3])
        val size = ws.state.value.project.chain.size
        ws.removeBar(3)
        assertEquals(size - 1, ws.state.value.project.chain.size)
        ws.newArrangement()
        ws.addBar(1)
        ws.requestPlay()
        assertEquals(false, ws.state.value.chooseArrangement)
        assertEquals(true, ws.state.value.playing)
        assertEquals(2, ws.state.value.project.arrangement)
    }

    @Test
    fun deleteArrangementKeepsTheLastOne() = runWs(Project.demo()) { ws ->
        assertEquals(16, ws.state.value.project.chain.size)
        ws.newArrangement()
        ws.addBar(3)
        assertEquals(1, ws.state.value.project.chain.size)
        ws.deleteArrangement()
        assertEquals(1, ws.state.value.project.arrangements.size)
        assertEquals("Main", ws.state.value.project.arrangements[0].name)
        assertEquals(16, ws.state.value.project.chain.size)
        ws.deleteArrangement()
        assertEquals(1, ws.state.value.project.arrangements.size)
        assertEquals("The song keeps this arrangement.", ws.state.value.status)
    }

    @Test
    fun dragSelectionCoversTheBlock() = runWs { ws ->
        ws.selectBlock(1, 2, 3, 5)
        val state = ws.state.value
        assertTrue(state.covers(1, 2))
        assertTrue(state.covers(3, 5))
        assertTrue(state.covers(2, 4))
        assertTrue(!state.covers(0, 2))
    }

    @Test
    fun selectionContinuesThePhraseAndWritesAMelody() = runWs { ws ->
        ws.toggleRecord()
        ws.hitPad(0, 0x64)
        ws.setCursor(0, 0)
        ws.selectBlock(0, 0, 0, 3)
        val offer = ws.state.value.selectionOffer()
        assertEquals(0, offer?.rowStart)
        assertEquals(3, offer?.rowEnd)
        assertEquals(1, offer?.melodyChannel)
        ws.continueSelection()
        assertEquals("C-4 01 64 000", CellFormat.format(cell(ws, 0, 4)))
        assertEquals("C-4 01 64 000", CellFormat.format(cell(ws, 0, 8)))
        assertEquals("C-4 01 64 000", CellFormat.format(cell(ws, 0, 12)))
        assertEquals(Cell(), cell(ws, 0, 5))
        ws.melodyBeside()
        assertEquals(Track.DRUM_PITCH + 12, cell(ws, 1, 0).pitch)
        assertEquals(2, cell(ws, 1, 0).instrument)
        assertEquals(0x58, cell(ws, 1, 0).volume)
        assertEquals(Cell(), cell(ws, 1, 1))
        assertEquals(Track.DRUM_PITCH + 15, cell(ws, 1, 4).pitch)
        ws.undo()
        assertEquals(Cell(), cell(ws, 1, 0))
        assertEquals("C-4 01 64 000", CellFormat.format(cell(ws, 0, 4)))
    }

    @Test
    fun melodySkipsTheSelectedLanes() = runWs { ws ->
        ws.selectBlock(0, 0, 1, 3)
        assertEquals(2, ws.state.value.selectionOffer()?.melodyChannel)
        ws.selectBlock(0, 0, 7, 2)
        assertEquals(-1, ws.state.value.selectionOffer()?.melodyChannel)
        ws.melodyBeside()
        assertEquals("Every lane is in the selection.", ws.state.value.status)
    }

    @Test
    fun recordSaysItWritesTheGrid() = runWs { ws ->
        ws.toggleRecord()
        assertEquals(true, ws.state.value.recording)
        assertEquals("REC on. Pad hits and keys go into the grid.", ws.state.value.status)
    }

    @Test
    fun micPageShowsWhetherAMicrophoneIsOpen() {
        val clock = MeterClock()
        val ws = Workstation(Project().normalized(), clock)
        try {
            ws.setPadMode(PadMode.MIC_SAMPLE)
            val deadline = System.currentTimeMillis() + 1000
            while (!ws.state.value.micOpen && System.currentTimeMillis() < deadline) Thread.sleep(20)
            assertEquals(true, clock.listening)
            assertEquals("USB Mic", ws.state.value.micName)
            assertEquals(0.42f, ws.state.value.micLevel)
            ws.setPadMode(PadMode.DRUM_KIT)
            val end = System.currentTimeMillis() + 1000
            while (ws.state.value.micOpen && System.currentTimeMillis() < end) Thread.sleep(20)
            assertEquals(false, clock.listening)
            assertEquals(false, ws.state.value.micOpen)
            assertEquals(0f, ws.state.value.micLevel)
        } finally {
            ws.close()
        }
    }

    @Test
    fun forgeStaysOffThePadUntilKept() = runWs { ws ->
        val before = ws.state.value.project.slotSamples
        ws.forge("tight kick")
        val preview = ws.state.value.forgeOffer ?: error("forge made no preview")
        assertEquals(0, preview.slot)
        assertEquals(0, preview.take)
        assertEquals(before, ws.state.value.project.slotSamples)
        ws.hearForge()
        ws.anotherForge()
        assertEquals(1, ws.state.value.forgeOffer?.take)
        ws.nudgeForge(tune = 2, decay = 12, tone = 1)
        val tuned = ws.state.value.forgeOffer
        assertEquals(2, tuned?.tune)
        assertEquals(12, tuned?.decay)
        assertEquals(1, tuned?.tone)
        assertEquals(before, ws.state.value.project.slotSamples)
        ws.discardForge()
        assertNull(ws.state.value.forgeOffer)
        ws.forge("open hat")
        ws.keepForge()
        assertNull(ws.state.value.forgeOffer)
        assertTrue(ws.state.value.project.slotSamples.any { it.slot == 0 })
    }

    @Test
    fun headerAdjustsOnePadsLevelAndTune() = runWs { ws ->
        ws.setCursor(2, 4)
        ws.nudgePadLevel(0, -10)
        ws.nudgePadTune(0, -3)
        val kick = ws.state.value.project.slotSamples.first { it.slot == 0 }
        assertEquals(117, kick.level)
        assertEquals(Track.DRUM_PITCH - 3, kick.root)
        ws.nudgePadLevel(0, -200)
        ws.nudgePadTune(0, 80)
        val clamped = ws.state.value.project.slotSamples.first { it.slot == 0 }
        assertEquals(0, clamped.level)
        assertEquals(Track.DRUM_PITCH + 24, clamped.root)
        assertEquals(2, ws.state.value.cursorChannel)
        assertEquals(4, ws.state.value.cursorRow)
        ws.setTune(64)
        assertEquals(Track.DRUM_PITCH, ws.state.value.project.slotSamples.first { it.slot == 2 }.root)
    }

    @Test
    fun knobsPublishLevelSwingDelayAndDrive() = runWs { ws ->
        ws.setLevel(40)
        ws.setSwing(18)
        ws.setDelay(0)
        ws.setDrive(22)
        val state = ws.state.value
        assertEquals(40, state.project.slotSamples.find { it.slot == 0 }?.level)
        assertEquals(18, state.swing)
        assertEquals(0, state.delay)
        assertEquals(22, state.drive)
        assertEquals(127, state.master)
        ws.setMaster(80)
        assertEquals(80, ws.state.value.master)
        ws.setMaster(0)
        assertEquals(0, ws.state.value.master)
    }

    @Test
    fun keyboardWritesTheCursorCell() = runWs { ws ->
        ws.enterPitch(49)
        assertNull(cell(ws, 0, 0).pitch)
        assertEquals(0, ws.state.value.cursorRow)
        ws.toggleRecord()
        ws.enterPitch(49)
        assertEquals(49, cell(ws, 0, 0).pitch)
        assertEquals(1, cell(ws, 0, 0).instrument)
        assertEquals(1, ws.state.value.cursorRow)
        ws.clearCell()
        assertEquals(Cell(), cell(ws, 0, 1))
    }
}

private class MeterClock : SequencerClock {
    var listening: Boolean = false
    override fun start(bpm: Int, onTick: () -> Unit) = Unit
    override fun stop() = Unit
    override fun setBpm(bpm: Int) = Unit
    override fun listenMic(enabled: Boolean) {
        listening = enabled
    }
    override fun micMeter(): MicMeter {
        return if (listening) MicMeter(true, "USB Mic", 0.42f) else MicMeter(false, "No microphone", 0f)
    }
}

private class ManualClock : SequencerClock {
    override fun start(bpm: Int, onTick: () -> Unit) = Unit
    override fun stop() = Unit
    override fun setBpm(bpm: Int) = Unit
}

private fun runWs(project: Project = Project(), block: (Workstation) -> Unit) {
    val workstation = Workstation(project.normalized(), ManualClock())
    try {
        block(workstation)
    } finally {
        workstation.close()
    }
}

private fun cell(workstation: Workstation, channel: Int, row: Int): Cell {
    val project = workstation.state.value.project
    return project.patterns[project.activePattern].channels[channel].cells[row]
}

private fun cellCount(workstation: Workstation): Int {
    val project = workstation.state.value.project
    return project.patterns[project.activePattern].channels[0].cells.size
}

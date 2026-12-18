package app.tracksmith.ui

import app.tracksmith.domain.Cell
import app.tracksmith.domain.Project
import app.tracksmith.domain.Track
import app.tracksmith.sequencer.Workstation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AcceleratorTest {
    @Test
    fun parsesBenchCommands() {
        assertEquals(AcceleratorCommand.Play, parseAccelerator(" play "))
        assertEquals(AcceleratorCommand.Bpm(140), parseAccelerator("bpm 140"))
        assertEquals(AcceleratorCommand.Length(64), parseAccelerator("len 64"))
        assertEquals(AcceleratorCommand.Pattern(1), parseAccelerator("ptn 2"))
        assertEquals(AcceleratorCommand.HitPad(0), parseAccelerator("pad 1"))
        assertEquals(AcceleratorCommand.Theme(ChassisLook.Signal), parseAccelerator("theme signal"))
        assertEquals(AcceleratorCommand.Page(PhonePage.Song), parseAccelerator("page song"))
        assertEquals(AcceleratorCommand.Lyric("walk the line"), parseAccelerator("lyric walk the line"))
        assertEquals(AcceleratorCommand.Learn("pad:2"), parseAccelerator("learn pad 3"))
        assertEquals(AcceleratorCommand.ClearRow, parseAccelerator("clear row"))
        assertEquals(AcceleratorCommand.Duplicate, parseAccelerator("duplicate"))
        assertNull(parseAccelerator("nope"))
        assertNull(parseAccelerator("ptn 9"))
        assertNull(parseAccelerator(""))
    }

    @Test
    fun humanizeRewritesTheDemoKick() {
        val ws = Workstation(Project.demo())
        var look = ChassisLook.Amber
        val effects = AcceleratorEffects(
            setLook = { look = it },
            setTouch = {},
            setPage = {},
            save = {},
            open = {},
            carry = {},
            catch = {},
            wav = {},
        )
        assertTrue(applyAccelerator("theme signal", ws, effects))
        assertEquals(ChassisLook.Signal, look)
        assertTrue(applyAccelerator("humanize", ws, effects))
        val cell = ws.state.value.project.patterns[0].channels[0].cells[0]
        assertEquals(Cell(Track.DRUM_PITCH, 1, 121, 0xD00), cell)
        assertTrue(ws.state.value.status.contains("Local model is not loaded"))
        ws.close()
    }
}

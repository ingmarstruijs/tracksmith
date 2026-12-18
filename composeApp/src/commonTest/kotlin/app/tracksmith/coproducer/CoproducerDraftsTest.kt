package app.tracksmith.coproducer

import app.tracksmith.domain.Project
import app.tracksmith.domain.Track
import app.tracksmith.persist.BenchCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CoproducerDraftsTest {
    @Test
    fun extendCopiesThePatternAndAddsAHat() {
        val copied = CoproducerDrafts.extend(Project.demo())
        assertEquals(Track.DRUM_PITCH, copied.project.patterns[1].channels[0].cells[0].pitch)
        assertTrue(copied.detail.contains("02"))
        val ghosts = CoproducerDrafts.extend(Project())
        assertEquals(3, ghosts.project.patterns[1].channels[2].cells[12].instrument)
    }

    @Test
    fun lyricWritesSyllablesAndSkipsBlankText() {
        val blank = CoproducerDrafts.lyric(Project(), channel = 0, startRow = 0, text = "...")
        assertTrue(!blank.changed)
        assertEquals(3, CoproducerDrafts.syllables("walk the line").size)
        val draft = CoproducerDrafts.lyric(Project(), channel = 0, startRow = 0, text = "walk the line")
        assertTrue(draft.changed)
        assertNotNull(draft.project.patterns[0].channels[0].cells[0].pitch)
        assertNull(draft.project.patterns[0].channels[0].cells[3].pitch)
    }

    @Test
    fun benchCodeIsStableAndChangesWithTheScore() {
        assertEquals("811C9DC5", BenchCode.ofText(""))
        val first = BenchCode.of(Project.demo())
        val again = BenchCode.of(Project.demo())
        assertEquals(first, again)
        val quieter = Project.demo().withCell(0, 0, 0, app.tracksmith.domain.Cell())
        assertNotEquals(first, BenchCode.of(quieter))
    }
}

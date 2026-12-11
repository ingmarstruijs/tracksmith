package app.tracksmith.persist

import app.tracksmith.domain.CellFormat
import app.tracksmith.domain.DrumVoice
import app.tracksmith.domain.Project
import app.tracksmith.domain.Track
import kotlin.test.Test
import kotlin.test.assertEquals

class ProjectCodecTest {
    @Test
    fun demoRoundTripKeepsTheGrid() {
        val demo = Project.demo()
        val loaded = ProjectCodec.decode(ProjectCodec.encode(demo))
        assertEquals(demo, loaded)
        val kick = loaded.patterns[0].channels[0].cells[0]
        assertEquals("C-4 01 64 000", CellFormat.format(kick))
    }

    @Test
    fun normalizeRepairsABrokenProject() {
        val fixed = Project(
            bpm = 10,
            patternLength = 7,
            patterns = emptyList(),
            kit = emptyList(),
            activePattern = 9,
        ).normalized()
        assertEquals(40, fixed.bpm)
        assertEquals(16, fixed.patternLength)
        assertEquals(Track.PATTERNS, fixed.patterns.size)
        assertEquals(Track.PADS, fixed.kit.size)
        assertEquals(DrumVoice.KICK, fixed.kit.first())
        assertEquals(7, fixed.activePattern)
        assertEquals(16, fixed.patterns[0].channels[0].cells.size)
    }
}

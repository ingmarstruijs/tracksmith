package app.tracksmith.vocal

import app.tracksmith.audio.VoiceEngine
import app.tracksmith.domain.Project
import app.tracksmith.domain.Track
import app.tracksmith.sequencer.Workstation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VocalAccompanimentTest {
    @Test
    fun sineBecomesAMelodyAndNewPadSounds() {
        val plan = VocalAccompaniment.plan(VocalAccompaniment.sine(220.0, 1.0), Project.demo(), vocalSlot = 0)
        assertTrue(plan.voiced)
        assertEquals(57, plan.rootMidi)
        assertEquals(3, plan.melodyChannel)
        assertEquals(16, plan.noteCount)
        assertEquals(57, plan.cells.first { it.channel == 3 }.cell.pitch)
        assertEquals(setOf("tone", "kick", "hat", "vox"), plan.shots.map { it.name }.toSet())
        assertTrue(plan.shots.all { it.slot != 0 })
        assertTrue(plan.detail.contains("Local model is not loaded"))
    }

    @Test
    fun silenceWritesNothing() {
        val plan = VocalAccompaniment.plan(FloatArray(48_000), Project.demo(), 0)
        assertTrue(!plan.voiced)
        assertEquals(0, plan.cells.size)
    }

    @Test
    fun workstationLoadsTheVocalThenUndoRestoresTheGrid() {
        val engine = VoiceEngine()
        val workstation = Workstation(Project.demo(), engine = engine)
        workstation.accompanyVocal()
        assertTrue(workstation.state.value.status.contains("Load or record"))
        engine.load(0, VocalAccompaniment.sine(220.0, 1.0), Track.DRUM_PITCH, 127)
        workstation.accompanyVocal()
        val melody = workstation.state.value.project.patterns[0].channels[3].cells[0]
        assertEquals(57, melody.pitch)
        assertTrue(workstation.state.value.project.slotSamples.any { it.name == "kick" })
        workstation.undo()
        assertNull(workstation.state.value.project.patterns[0].channels[3].cells[0].pitch)
        assertTrue(workstation.state.value.project.slotSamples.none { it.name == "kick" })
        workstation.close()
    }
}

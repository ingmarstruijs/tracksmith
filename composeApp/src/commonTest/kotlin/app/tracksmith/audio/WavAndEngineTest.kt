package app.tracksmith.audio

import app.tracksmith.persist.ProjectCodec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WavAndEngineTest {
    @Test
    fun pcmWavRoundTrips() {
        val source = FloatArray(32) { index -> if (index % 2 == 0) 0.5f else -0.25f }
        val decoded = WavPcm.decode(WavPcm.encode(source))
        assertNotNull(decoded)
        assertEquals(source.size, decoded.size)
        source.indices.forEach { index ->
            assertTrue(abs(decoded[index] - source[index]) < 0.02f)
        }
    }

    @Test
    fun sampleReplacesThe808() {
        val engine = VoiceEngine()
        val pcm = FloatArray(400) { 0.8f }
        engine.load(0, pcm, 48, 127)
        engine.noteOn(0, 100, 48)
        val rendered = FloatArray(200)
        engine.render(rendered, 0, rendered.size)
        assertTrue(rendered.sumOf { abs(it.toDouble()) } > 20.0)
    }

    @Test
    fun masterVolumeScalesTheOutput() {
        val engine = VoiceEngine()
        val pcm = FloatArray(400) { 0.8f }
        engine.load(0, pcm, 48, 127)
        engine.noteOn(0, 100, 48)
        val full = FloatArray(200)
        engine.render(full, 0, full.size)
        engine.setMaster(0)
        engine.noteOn(0, 100, 48)
        val silent = FloatArray(200)
        engine.render(silent, 0, silent.size)
        assertTrue(full.sumOf { abs(it.toDouble()) } > 20.0)
        assertTrue(silent.sumOf { abs(it.toDouble()) } < 0.01)
    }

    @Test
    fun spectrumRisesAroundTheTone() {
        val meter = SpectrumMeter()
        repeat(256) { index ->
            meter.push(sin(2.0 * PI * 1_000.0 * index / 48_000.0).toFloat())
        }
        val bands = meter.peek()
        val loudest = bands.indices.maxBy { bands[it] }
        assertEquals(5, loudest)
        assertTrue(bands[loudest] > 0.2f)
    }

    @Test
    fun soundzFloorOpensWithItsKit() {
        val text = checkNotNull(
            WavAndEngineTest::class.java.classLoader.getResourceAsStream("soundz-floor.tsm"),
        ).use { it.readBytes().decodeToString() }
        val project = ProjectCodec.decode(text)
        assertEquals("Soundz Floor", project.name)
        assertEquals(186, project.bpm)
        assertEquals(8, project.slotSamples.size)
        project.slotSamples.forEach { slot ->
            val pcm = WavPcm.decode(checkNotNull(DemoKit.wav(slot.path!!.removePrefix("bundled:"))))
            assertNotNull(pcm)
            assertTrue(pcm.isNotEmpty())
        }
        assertEquals(48, project.patterns[0].channels[0].cells[0].pitch)
        assertEquals(1, project.patterns[0].channels[0].cells[0].instrument)
    }

    @Test
    fun genreSongsOpenWithTheirKits() {
        listOf(
            "night-floor.tsm" to "Night Floor",
            "block-step.tsm" to "Block Step",
            "razor-break.tsm" to "Razor Break",
            "one-drop.tsm" to "One Drop",
        ).forEach { (file, name) ->
            val text = checkNotNull(
                WavAndEngineTest::class.java.classLoader.getResourceAsStream(file),
            ).use { it.readBytes().decodeToString() }
            val project = ProjectCodec.decode(text)
            assertEquals(name, project.name)
            assertEquals(8, project.slotSamples.size)
            assertEquals(8, project.patterns.size)
            assertTrue(project.arrangements[0].bars.size >= 6)
            project.slotSamples.forEach { slot ->
                val pcm = WavPcm.decode(checkNotNull(DemoKit.wav(slot.path!!.removePrefix("bundled:"))))
                assertNotNull(pcm)
                assertTrue(pcm.size > 100)
            }
            val kick = project.patterns[0].channels[0].cells.first { it.instrument == 1 }
            assertEquals(48, kick.pitch)
        }
    }
}

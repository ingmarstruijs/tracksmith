package app.tracksmith.audio

import kotlin.math.abs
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
}

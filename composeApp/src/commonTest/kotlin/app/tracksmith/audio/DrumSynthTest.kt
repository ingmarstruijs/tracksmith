package app.tracksmith.audio

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DrumSynthTest {
    @Test
    fun bundledKickIsARealHit() {
        val pcm = WavPcm.decode(DemoKit.wav("kick.wav")!!)
        assertTrue(pcm != null && pcm.size > 1_000)
        assertTrue(pcm!!.maxOf { abs(it) } > 0.4f)
    }

    @Test
    fun micLevelRisesThenFalls() {
        val up = risingLevel(0.1f, floatArrayOf(0.2f, -0.5f), 2)
        assertEquals(0.5f, up)
        assertEquals(0.5f * 0.85f, risingLevel(0.5f, floatArrayOf(0.1f), 1))
    }

    @Test
    fun kickHasEnergyThenDecays() {
        val synth = DrumSynth()
        val silent = FloatArray(64)
        synth.render(silent, 0, silent.size)
        assertEquals(0f, silent.sumOf { abs(it.toDouble()) }.toFloat())

        synth.noteOn(0, 100)
        val attack = FloatArray(2_000)
        synth.render(attack, 0, attack.size)
        assertTrue(attack.sumOf { abs(it.toDouble()) } > 10.0)

        val tail = FloatArray(48_000)
        synth.render(tail, 0, tail.size)
        val end = tail.copyOfRange(tail.size - 64, tail.size)
        assertTrue(end.sumOf { abs(it.toDouble()) } < 1.0)
    }

    @Test
    fun rowAt120BpmIs6000Samples() {
        assertEquals(6_000, samplesPerRow(120))
        assertEquals(6_000, swungSamples(120, 0, 0))
        val downbeat = swungSamples(120, 127, 0)
        val offbeat = swungSamples(120, 127, 1)
        assertTrue(downbeat > offbeat)
        assertEquals(12_000, downbeat + offbeat)
    }

    @Test
    fun forgeRendersAKickOnThisMachine() {
        val kick = SampleForge.render("tight kick")
        assertEquals(0, SampleForge.spec("tight kick").voice)
        assertEquals(2, SampleForge.spec("open hat").voice)
        assertTrue(kick.pcm.sumOf { abs(it.toDouble()) } > 1.0)
    }
}

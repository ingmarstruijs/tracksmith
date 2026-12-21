package app.tracksmith.audio

import app.tracksmith.domain.Project
import app.tracksmith.persist.ProjectCodec
import app.tracksmith.sequencer.SequencerClock
import app.tracksmith.sequencer.Workstation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
    fun stoppingATrackerColumnSilencesItsVoiceButNotOtherOwnersOfThePad() {
        for (loadedSample in listOf(false, true)) {
            val engine = VoiceEngine()
            if (loadedSample) engine.load(0, FloatArray(1024) { 0.8f }, 48, 127)
            val buffer = FloatArray(64)
            fun plays(): Boolean {
                engine.render(buffer, 0, buffer.size)
                return buffer.any { abs(it) > 0.001f }
            }

            engine.noteOn(0, 100, 48, trackerChannel = 3)
            assertTrue(plays())
            engine.stopTrackerChannel(3)
            assertFalse(plays())

            engine.noteOn(0, 100, 48, trackerChannel = 3)
            engine.noteOn(0, 100, 48, trackerChannel = 4)
            engine.stopTrackerChannel(3)
            assertTrue(plays())

            engine.noteOn(0, 100, 48)
            engine.stopTrackerChannel(4)
            assertTrue(plays())
        }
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

    @Test
    fun redlineSignalLoadsItsSamplesAndPlaysTheArrangement() {
        val text = checkNotNull(
            WavAndEngineTest::class.java.classLoader.getResourceAsStream("redline-signal.tsm"),
        ).use { it.readBytes().decodeToString() }
        val project = ProjectCodec.decode(text)
        assertEquals("Redline Signal", project.name)
        assertEquals(228, project.bpm)
        assertEquals(56, project.chain.size)
        assertEquals(8, project.slotSamples.size)

        var tick: (() -> Unit)? = null
        val clock = object : SequencerClock {
            override fun start(bpm: Int, onTick: () -> Unit) {
                assertEquals(228, bpm)
                tick = onTick
            }
            override fun stop() { tick = null }
            override fun setBpm(bpm: Int) = Unit
        }
        val engine = VoiceEngine()
        val workstation = Workstation(Project(), clock, engine)
        try {
            workstation.replaceProject(project)
            for (slot in project.slotSamples) {
                val pcm = assertNotNull(engine.peek(slot.slot), slot.name)
                assertTrue(pcm.any { abs(it) > 0.05f }, slot.name)
            }
            for ((slot, clip) in listOf(6 to "houston", 7 to "eagle")) {
                assertEquals("bundled:redline/$clip.wav", project.slotSamples[slot].path)
                assertTrue(checkNotNull(engine.peek(slot)).size > 48_000, clip)
            }

            workstation.requestPlay()
            val onTick = assertNotNull(tick)
            val played = mutableSetOf<Int>()
            val pcm = FloatArray(48_000 * 60 / (project.bpm * 4))
            for ((bar, pattern) in project.chain.withIndex()) {
                repeat(project.patternLength) { row ->
                    onTick()
                    val state = workstation.state.value
                    assertEquals(bar, state.chainStep)
                    assertEquals(pattern, state.project.activePattern)
                    assertEquals(row, state.playheadRow)
                    played += state.litPads
                    engine.render(pcm, 0, pcm.size)
                    if (state.litPads.isNotEmpty()) assertTrue(pcm.any { abs(it) > 0.003f })
                }
            }
            assertEquals((0..7).toSet(), played)
            onTick()
            assertEquals(0, workstation.state.value.chainStep)
        } finally {
            workstation.close()
        }
    }

    @Test
    fun darknessProtocolLoadsItsSamplesAndPlaysTheArrangement() {
        val text = checkNotNull(
            WavAndEngineTest::class.java.classLoader.getResourceAsStream("darkness-protocol.tsm"),
        ).use { it.readBytes().decodeToString() }
        val project = ProjectCodec.decode(text)
        assertEquals("Darkness Protocol", project.name)
        assertEquals(140, project.bpm)
        assertEquals(32, project.patternLength)
        assertEquals(28, project.chain.size)
        assertEquals(8, project.slotSamples.size)

        var tick: (() -> Unit)? = null
        val clock = object : SequencerClock {
            override fun start(bpm: Int, onTick: () -> Unit) {
                assertEquals(140, bpm)
                tick = onTick
            }
            override fun stop() { tick = null }
            override fun setBpm(bpm: Int) = Unit
        }
        val engine = VoiceEngine()
        val workstation = Workstation(Project(), clock, engine)
        try {
            workstation.replaceProject(project)
            for (slot in project.slotSamples) {
                val pcm = assertNotNull(engine.peek(slot.slot), slot.name)
                assertTrue(pcm.any { abs(it) > 0.05f }, slot.name)
            }
            for ((slot, clip) in listOf(6 to "vocal-darkness", 7 to "vocal-adlib")) {
                assertEquals("bundled:techno/$clip.wav", project.slotSamples[slot].path)
                assertTrue(checkNotNull(engine.peek(slot)).size > 96_000, clip)
            }

            workstation.requestPlay()
            val onTick = assertNotNull(tick)
            val played = mutableSetOf<Int>()
            val pcm = FloatArray(48_000 * 60 / (project.bpm * 4))
            for ((bar, pattern) in project.chain.withIndex()) {
                repeat(project.patternLength) { row ->
                    onTick()
                    val state = workstation.state.value
                    assertEquals(bar, state.chainStep)
                    assertEquals(pattern, state.project.activePattern)
                    assertEquals(row, state.playheadRow)
                    played += state.litPads
                    engine.render(pcm, 0, pcm.size)
                    if (state.litPads.isNotEmpty()) assertTrue(pcm.any { abs(it) > 0.01f })
                }
            }
            assertEquals((0..7).toSet(), played)
            onTick()
            assertEquals(0, workstation.state.value.chainStep)
        } finally {
            workstation.close()
        }
    }

    @Test
    fun riotFaintBootsWithItsKitAndPlaysTheArrangement() {
        val text = checkNotNull(
            WavAndEngineTest::class.java.classLoader.getResourceAsStream("riot-faint.tsm"),
        ).use { it.readBytes().decodeToString() }
        val project = ProjectCodec.decode(text)
        assertEquals(Project.demo(), project)
        assertEquals("Riot Faint", project.name)
        assertEquals(200, project.bpm)
        assertEquals(16, project.chain.size)
        assertEquals(8, project.slotSamples.size)

        var tick: (() -> Unit)? = null
        val clock = object : SequencerClock {
            override fun start(bpm: Int, onTick: () -> Unit) {
                assertEquals(200, bpm)
                tick = onTick
            }
            override fun stop() { tick = null }
            override fun setBpm(bpm: Int) = Unit
        }
        val engine = VoiceEngine()
        val workstation = Workstation(Project(), clock, engine)
        try {
            workstation.replaceProject(project)
            for (slot in project.slotSamples) {
                val pcm = assertNotNull(engine.peek(slot.slot), slot.name)
                assertTrue(pcm.any { abs(it) > 0.05f }, slot.name)
            }
            for ((slot, clip) in listOf(5 to "vocal-hey", 6 to "vocal-riot", 7 to "vocal-nofuture")) {
                assertEquals("bundled:terror/$clip.wav", project.slotSamples[slot].path)
                assertTrue(checkNotNull(engine.peek(slot)).size > 24_000, clip)
            }

            workstation.requestPlay()
            val onTick = assertNotNull(tick)
            val played = mutableSetOf<Int>()
            val pcm = FloatArray(48_000 * 60 / (project.bpm * 4))
            for ((bar, pattern) in project.chain.withIndex()) {
                repeat(project.patternLength) { row ->
                    onTick()
                    val state = workstation.state.value
                    assertEquals(bar, state.chainStep)
                    assertEquals(pattern, state.project.activePattern)
                    assertEquals(row, state.playheadRow)
                    played += state.litPads
                    engine.render(pcm, 0, pcm.size)
                    if (state.litPads.isNotEmpty()) assertTrue(pcm.any { abs(it) > 0.003f })
                }
            }
            assertEquals((0..7).toSet(), played)
            onTick()
            assertEquals(0, workstation.state.value.chainStep)
        } finally {
            workstation.close()
        }
    }

    @Test
    fun cutoffAudiblyDampensHighFrequencies() {
        val tone = FloatArray(2_400) { i -> sin(2.0 * PI * 4_000.0 * i / 48_000.0).toFloat() * 0.8f }
        fun energyAt(cutoff: Int): Double {
            val engine = VoiceEngine()
            engine.load(0, tone, 48, cutoff)
            engine.noteOn(0, 127, 48)
            val rendered = FloatArray(tone.size)
            engine.render(rendered, 0, rendered.size)
            return rendered.drop(200).sumOf { abs(it.toDouble()) }
        }
        val open = energyAt(127)
        val mid = energyAt(48)
        val dark = energyAt(16)
        assertTrue(mid < open * 0.35, "Expected mid cutoff ($mid) to attenuate 4 kHz well below open ($open)")
        assertTrue(dark < open * 0.08, "Expected dark cutoff ($dark) to heavily attenuate 4 kHz below open ($open)")
    }

    @Test
    fun bundledProjectsOpenCleanWithZeroDrive() {
        val text = checkNotNull(
            WavAndEngineTest::class.java.classLoader.getResourceAsStream("block-step.tsm"),
        ).use { it.readBytes().decodeToString() }
        val project = ProjectCodec.decode(text)
        val clock = object : SequencerClock {
            override fun start(bpm: Int, onTick: () -> Unit) = Unit
            override fun stop() = Unit
            override fun setBpm(bpm: Int) = Unit
        }
        val workstation = Workstation(Project(), clock, VoiceEngine())
        try {
            workstation.replaceProject(project)
            assertEquals(0, workstation.state.value.drive)
        } finally {
            workstation.close()
        }
    }
}

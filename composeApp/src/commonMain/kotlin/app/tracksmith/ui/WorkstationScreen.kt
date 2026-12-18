package app.tracksmith.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import app.tracksmith.audio.AudioSequencerClock
import app.tracksmith.audio.VoiceEngine
import app.tracksmith.audio.openPcmOutput
import app.tracksmith.domain.CellFormat
import app.tracksmith.midi.UniversalMidiManager
import app.tracksmith.midi.openMidiPort
import app.tracksmith.midi.platformProfileStore
import app.tracksmith.persist.ProjectStore
import app.tracksmith.sequencer.Workstation
import app.tracksmith.sequencer.WorkstationState
import app.tracksmith.domain.Project

@Composable
fun TracksmithApp(store: ProjectStore) {
    val workstation = remember {
        val engine = VoiceEngine()
        val clock = AudioSequencerClock(engine, openPcmOutput())
        lateinit var station: Workstation
        val midi = UniversalMidiManager(
            port = openMidiPort(),
            store = platformProfileStore(),
            onPad = { pad, velocity -> station.hitPad(pad, velocity) },
            onNote = { pitch, velocity -> station.enterPitch(pitch, velocity) },
            onTransport = { target ->
                when (target) {
                    "play" -> station.togglePlay()
                    "stop" -> station.stop()
                    "rec" -> station.toggleRecord()
                }
            },
            onCutoff = { value -> station.setCutoff(value) },
            onStatus = { text -> station.setStatus(text) },
            onLearned = { target -> station.learned(target) },
        )
        station = Workstation(Project.demo(), clock, engine, midi)
        midi.start()
        station
    }
    DisposableEffect(workstation) {
        onDispose { workstation.close() }
    }
    ChassisTheme {
        WorkstationScreen(workstation, store)
    }
}

@Composable
fun WorkstationScreen(workstation: Workstation, store: ProjectStore) {
    val state by workstation.state.collectAsState()
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        TransportBar(state, workstation, store)
        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth >= 980.dp) {
                Row(Modifier.fillMaxSize()) {
                    TrackerGrid(
                        state = state,
                        workstation = workstation,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    PadBank(
                        state = state,
                        workstation = workstation,
                        modifier = Modifier.width(320.dp).fillMaxHeight(),
                    )
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    TrackerGrid(
                        state = state,
                        workstation = workstation,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    PadBank(
                        state = state,
                        workstation = workstation,
                        modifier = Modifier.fillMaxWidth().height(340.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            statusLine(state),
            color = Chassis.muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
        )
    }
}

private fun statusLine(state: WorkstationState): String {
    val cell = state.project.patterns[state.project.activePattern]
        .channels[state.cursorChannel]
        .cells[state.cursorRow]
    val channel = (state.cursorChannel + 1).toString().padStart(2, '0')
    val row = state.cursorRow.toString(16).uppercase().padStart(2, '0')
    return "CH $channel  RW $row   ${CellFormat.format(cell)}    ${state.status}"
}

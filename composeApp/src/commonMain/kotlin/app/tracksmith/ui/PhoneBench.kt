package app.tracksmith.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tracksmith.sequencer.Workstation
import app.tracksmith.sequencer.WorkstationState

@Composable
fun PhoneBench(
    state: WorkstationState,
    workstation: Workstation,
    doors: ProjectDoors,
    page: PhonePage,
    look: ChassisLook,
    onPage: (PhonePage) -> Unit,
    onLook: (ChassisLook) -> Unit,
    onPalette: () -> Unit,
    onHelp: () -> Unit,
    onSettings: () -> Unit,
    onBench: () -> Unit,
    bench: Boolean,
    effects: AcceleratorEffects,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                state.project.benchLabel(),
                color = Chassis.text,
                fontFamily = ChassisType.ui,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("LOCAL", color = Chassis.local, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Text(
                state.midiDevice,
                color = Chassis.local,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp).widthIn(max = 96.dp),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ChassisKey(
                label = "BENCH",
                active = bench,
                onClick = onBench,
                modifier = Modifier.weight(1f),
                hint = "Slides the bench over the page, on the pad under the cursor.",
            )
            ChassisKey(
                label = "SET",
                active = false,
                onClick = onSettings,
                modifier = Modifier.weight(1f),
                hint = "Theme, key size, and a blank song.",
            )
            ChassisKey(
                label = "HELP",
                active = false,
                onClick = onHelp,
                modifier = Modifier.weight(1f),
                hint = "Opens the manual.",
            )
            ChassisKey(
                label = "GO",
                active = false,
                onClick = onPalette,
                modifier = Modifier.weight(1f),
                hint = "Opens the command line.",
            )
        }
        TransportCluster(state, workstation, showPlay = true, showPatterns = false, showStop = false)
        Column(Modifier.weight(1f).padding(top = 8.dp).fillMaxWidth()) {
            when (page) {
                PhonePage.Pads -> PadBank(
                    state = state,
                    workstation = workstation,
                    onCoproducer = onPalette,
                    onVocal = { applyAccelerator("vocal", workstation, effects) },
                    modifier = Modifier.fillMaxSize(),
                )
                PhonePage.Grid -> Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ChassisKey(
                            label = "GROOVE",
                            active = false,
                            onClick = { applyAccelerator("humanize", workstation, effects) },
                            hint = "Pushes and pulls the velocities of this pattern.",
                        )
                    }
                    Box(Modifier.weight(1f).padding(top = 8.dp).fillMaxWidth()) {
                        TrackerGrid(state, workstation, Modifier.fillMaxSize())
                        SelectionProposal(
                            state,
                            workstation,
                            Modifier.align(Alignment.BottomCenter).padding(8.dp),
                        )
                    }
                }
                PhonePage.Song -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SongStrip(state, workstation, onSave = doors.save)
                    TransportCluster(state, workstation, showPlay = false, showPatterns = true)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PhonePage.entries.forEach { item ->
                ChassisKey(
                    label = item.name.uppercase(),
                    active = page == item,
                    onClick = { onPage(item) },
                    modifier = Modifier.weight(1f),
                    hint = when (item) {
                        PhonePage.Pads -> "The eight pads and the microphone."
                        PhonePage.Grid -> "The pattern grid."
                        PhonePage.Song -> "The arrangement and the pattern slots."
                    },
                )
            }
        }
        Text(
            statusLine(state),
            color = Chassis.muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

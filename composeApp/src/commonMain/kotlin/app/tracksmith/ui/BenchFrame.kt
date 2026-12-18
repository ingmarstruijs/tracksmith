package app.tracksmith.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
fun BenchFrame(
    state: WorkstationState,
    workstation: Workstation,
    doors: ProjectDoors,
    form: FormFactor,
    look: ChassisLook,
    touch: Boolean,
    onLook: (ChassisLook) -> Unit,
    onTouch: (Boolean) -> Unit,
    onPalette: () -> Unit,
    onHelp: () -> Unit,
    effects: AcceleratorEffects,
) {
    Column(
        Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "TRACKSMITH",
                color = Chassis.amber,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                letterSpacing = 2.sp,
            )
            Text("LOCAL", color = Chassis.local, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Text(state.midiDevice, color = Chassis.local, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Text(
                state.project.benchLabel(),
                color = Chassis.text,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
            )
            Spacer(Modifier.weight(1f))
            ThemeKeys(look, onLook)
            if (form == FormFactor.Desktop) {
                ChassisKey(label = if (touch) "TOUCH" else "KEYS", active = touch, onClick = { onTouch(!touch) })
            }
            ChassisKey(label = "HELP", active = false, onClick = onHelp)
            ChassisKey(label = "GO", active = false, onClick = onPalette)
        }
        TransportCluster(state, workstation, showPlay = true, showPatterns = true)
        SongStrip(state, workstation)
        Row(Modifier.weight(1f).fillMaxWidth()) {
            TrackerGrid(
                state = state,
                workstation = workstation,
                modifier = Modifier.weight(1.5f).fillMaxHeight(),
            )
            Spacer(Modifier.width(12.dp))
            PadBank(
                state = state,
                workstation = workstation,
                onCoproducer = onPalette,
                onVocal = { applyAccelerator("vocal", workstation, effects) },
                modifier = Modifier
                    .weight(1f)
                    .widthIn(min = 300.dp, max = 520.dp)
                    .fillMaxHeight(),
            )
        }
        ToolDock(state, workstation, doors, showTransportExtras = true, onPalette = onPalette, onHelp = onHelp)
        Text(
            "F1 manual    Ctrl+K commands    Space plays",
            color = Chassis.muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
        )
        Text(
            statusLine(state),
            color = Chassis.muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
        )
    }
}

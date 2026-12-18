package app.tracksmith.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    onSettings: () -> Unit,
    onBench: () -> Unit,
    effects: AcceleratorEffects,
) {
    val stage = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxSize().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(
                    "TRACKSMITH",
                    color = Chassis.amber,
                    fontFamily = ChassisType.ui,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 2.4.sp,
                )
                Text(
                    state.project.benchLabel(),
                    color = Chassis.text,
                    fontFamily = ChassisType.ui,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 26.sp,
                )
            }
            Spacer(Modifier.weight(1f))
            StatusPill("LOCAL", Chassis.local)
            StatusPill(state.midiDevice, Chassis.local)
            ChassisKey(label = "BENCH", active = false, onClick = onBench)
            ChassisKey(label = "SETTINGS", active = false, onClick = onSettings)
            ChassisKey(label = "GO", active = false, onClick = onPalette)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(stage)
                .background(Chassis.panel)
                .border(1.dp, Chassis.line, stage)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TransportCluster(state, workstation, showPlay = true, showPatterns = true)
            SongStrip(state, workstation, onSave = doors.save)
        }
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            TrackerGrid(
                state = state,
                workstation = workstation,
                modifier = Modifier.weight(1.6f).fillMaxHeight(),
            )
            PadBank(
                state = state,
                workstation = workstation,
                onCoproducer = onPalette,
                onVocal = { applyAccelerator("vocal", workstation, effects) },
                modifier = Modifier
                    .weight(1f)
                    .widthIn(min = 320.dp, max = 540.dp)
                    .fillMaxHeight(),
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                statusLine(state),
                color = Chassis.text,
                fontFamily = ChassisType.cell,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                "F1 manual   Ctrl+K   Shift+arrows   Ctrl+C V D",
                color = Chassis.muted,
                fontFamily = ChassisType.ui,
                fontSize = 12.sp,
            )
            ChassisKey(label = "HELP", active = false, onClick = onHelp)
        }
    }
}

@Composable
private fun StatusPill(label: String, color: androidx.compose.ui.graphics.Color) {
    val shape = RoundedCornerShape(999.dp)
    Text(
        label,
        color = color,
        fontFamily = ChassisType.ui,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        modifier = Modifier
            .clip(shape)
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.4f), shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

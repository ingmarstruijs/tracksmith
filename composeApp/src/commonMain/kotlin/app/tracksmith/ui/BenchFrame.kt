package app.tracksmith.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.text.style.TextOverflow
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

@OptIn(ExperimentalLayoutApi::class)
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
    bench: Boolean,
    onDismissBench: () -> Unit,
) {
    val stage = RoundedCornerShape(18.dp)
    val compact = form == FormFactor.Tablet
    val outer = if (compact) 10.dp else 18.dp
    Column(
        Modifier.fillMaxSize().padding(outer),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp),
    ) {
        if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FileMenu(doors)
                    SongTitle(
                        name = state.project.name,
                        onRename = workstation::renameSong,
                        fontSize = 20.sp,
                        fieldHeight = 36.dp,
                        modifier = Modifier.weight(1f),
                    )
                }
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    TransportKeys(state, workstation, showPlay = true, showPatterns = true)
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill("LOCAL", Chassis.local)
                    StatusPill(state.midiDevice, Chassis.local)
                    HeaderKeys(bench, onBench, onSettings, onPalette)
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FileMenu(doors)
                    SongTitle(
                        name = state.project.name,
                        onRename = workstation::renameSong,
                        fontSize = 26.sp,
                        fieldHeight = 44.dp,
                        modifier = Modifier.widthIn(max = 280.dp),
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TransportKeys(state, workstation, showPlay = true, showPatterns = true)
                }
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                ) {
                    StatusPill("LOCAL", Chassis.local)
                    StatusPill(state.midiDevice, Chassis.local)
                    HeaderKeys(bench, onBench, onSettings, onPalette)
                }
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(stage)
                .background(Chassis.panel)
                .border(1.dp, Chassis.line, stage)
                .padding(if (compact) 10.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ArrangementDeck(state, workstation)
            KnobStrip(state)
        }
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp),
        ) {
            TrackerGrid(
                state = state,
                workstation = workstation,
                modifier = Modifier.weight(1.6f).fillMaxHeight(),
            )
            AnimatedVisibility(
                visible = bench,
                enter = expandHorizontally(tween(220), expandFrom = Alignment.End) + fadeIn(tween(180)),
                exit = shrinkHorizontally(tween(180), shrinkTowards = Alignment.End) + fadeOut(tween(120)),
            ) {
                BenchPanel(
                    state = state,
                    workstation = workstation,
                    doors = doors,
                    onPalette = onPalette,
                    onHelp = onHelp,
                    onDismiss = onDismissBench,
                    docked = true,
                    modifier = Modifier.width(if (compact) 280.dp else 400.dp).fillMaxHeight(),
                )
            }
            PadBank(
                state = state,
                workstation = workstation,
                showTarget = bench,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(min = if (compact) 180.dp else 280.dp, max = 540.dp)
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
            if (state.selectionOffer() != null) {
                SelectionProposal(state, workstation, compact = true)
            } else if (!compact) {
                Text(
                    "F1 manual   Ctrl+K   Shift+arrows   Ctrl+C V D",
                    color = Chassis.muted,
                    fontFamily = ChassisType.ui,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            ChassisKey(label = "HELP", active = false, onClick = onHelp, hint = "Opens the manual.")
        }
    }
}

@Composable
private fun HeaderKeys(
    bench: Boolean,
    onBench: () -> Unit,
    onSettings: () -> Unit,
    onPalette: () -> Unit,
) {
    ChassisKey(
        label = "BENCH",
        active = bench,
        onClick = onBench,
        hint = "Slides the bench in beside the pads, on the pad under the cursor.",
    )
    ChassisKey(
        label = "SETTINGS",
        active = false,
        onClick = onSettings,
        hint = "Theme and key size.",
    )
    ChassisKey(label = "GO", active = false, onClick = onPalette, hint = "Opens the command line.")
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

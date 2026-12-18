package app.tracksmith.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tracksmith.domain.CellFormat
import app.tracksmith.domain.Track
import app.tracksmith.domain.TrackerKeys
import app.tracksmith.sequencer.Workstation
import app.tracksmith.sequencer.WorkstationState

private val CellWidth = 112.dp

@Composable
fun TrackerGrid(
    state: WorkstationState,
    workstation: Workstation,
    modifier: Modifier = Modifier,
) {
    val vertical = rememberScrollState()
    val horizontal = rememberScrollState()
    val focusRequester = remember { FocusRequester() }
    val bring = remember { BringIntoViewRequester() }
    var takeInitialFocus by remember { mutableStateOf(true) }
    val pattern = state.project.patterns[state.project.activePattern]
    val rowHeight = LocalChassisMetrics.current.rowHeight
    LaunchedEffect(state.playheadRow, state.playing) {
        if (state.playing && state.playheadRow != null) bring.bringIntoView()
    }
    Column(
        modifier
            .fillMaxHeight()
            .background(Chassis.panel)
            .border(1.dp, Chassis.line)
            .padding(8.dp)
            .focusRequester(focusRequester)
            .focusable()
            .onGloballyPositioned {
                if (takeInitialFocus) {
                    takeInitialFocus = false
                    focusRequester.requestFocus()
                }
            }
            .onKeyEvent { event -> handleKey(event, state, workstation) }
            .horizontalScroll(horizontal)
            .verticalScroll(vertical),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "RW",
                Modifier.width(36.dp),
                color = Chassis.muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
            )
            state.project.kit.forEachIndexed { index, voice ->
                Column(Modifier.width(CellWidth)) {
                    Text(
                        "%02d".format(index + 1),
                        color = Chassis.amber,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    )
                    Text(
                        voice.short,
                        color = padAccent(index),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                    )
                }
            }
        }
        pattern.channels.first().cells.indices.forEach { row ->
            val playhead = state.playheadRow == row
            Row(
                Modifier
                    .height(rowHeight)
                    .background(if (playhead) Chassis.playhead else Color.Transparent)
                    .then(if (playhead) Modifier.bringIntoViewRequester(bring) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    row.toString(16).uppercase().padStart(2, '0'),
                    Modifier.width(36.dp),
                    color = if (playhead) Chassis.amber else Chassis.muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                )
                repeat(Track.CHANNELS) { channel ->
                    val cell = pattern.channels[channel].cells[row]
                    val selected = state.cursorChannel == channel && state.cursorRow == row
                    Box(
                        Modifier
                            .width(CellWidth)
                            .fillMaxSize()
                            .padding(horizontal = 1.dp)
                            .border(1.dp, if (selected) Chassis.amber else Color.Transparent)
                            .clickable {
                                focusRequester.requestFocus()
                                workstation.setCursor(channel, row)
                            }
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            CellFormat.format(cell),
                            color = when {
                                selected -> Chassis.amber
                                cell.pitch == null -> Chassis.muted
                                else -> Chassis.text
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private fun handleKey(
    event: KeyEvent,
    state: WorkstationState,
    workstation: Workstation,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    if (event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return false
    when (event.key) {
        Key.DirectionLeft -> workstation.moveCursor(-1, 0)
        Key.DirectionRight -> workstation.moveCursor(1, 0)
        Key.DirectionUp -> workstation.moveCursor(0, -1)
        Key.DirectionDown -> workstation.moveCursor(0, 1)
        Key.MoveHome -> workstation.jumpToRow(0)
        Key.MoveEnd -> workstation.jumpToRow(state.project.patternLength - 1)
        Key.Delete, Key.Backspace -> workstation.clearCell()
        Key.Spacebar -> workstation.togglePlay()
        Key.LeftBracket -> workstation.nudgeOctave(-1)
        Key.RightBracket -> workstation.nudgeOctave(1)
        else -> {
            val char = event.key.toTrackerChar() ?: return false
            val pitch = TrackerKeys.pitch(char, state.octave) ?: return false
            workstation.enterPitch(pitch)
        }
    }
    return true
}

private fun Key.toTrackerChar(): Char? = when (this) {
    Key.Z -> 'z'
    Key.S -> 's'
    Key.X -> 'x'
    Key.D -> 'd'
    Key.C -> 'c'
    Key.V -> 'v'
    Key.G -> 'g'
    Key.B -> 'b'
    Key.H -> 'h'
    Key.N -> 'n'
    Key.J -> 'j'
    Key.M -> 'm'
    Key.Q -> 'q'
    Key.Two -> '2'
    Key.W -> 'w'
    Key.Three -> '3'
    Key.E -> 'e'
    Key.R -> 'r'
    Key.Five -> '5'
    Key.T -> 't'
    Key.Six -> '6'
    Key.Y -> 'y'
    Key.Seven -> '7'
    Key.U -> 'u'
    else -> null
}

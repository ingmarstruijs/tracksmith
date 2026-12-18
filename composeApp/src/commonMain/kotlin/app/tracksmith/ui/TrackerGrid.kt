package app.tracksmith.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tracksmith.domain.CellFormat
import app.tracksmith.domain.Track
import app.tracksmith.domain.TrackerKeys
import app.tracksmith.sequencer.Workstation
import app.tracksmith.sequencer.WorkstationState

private val RowLabel = 40.dp

@Composable
fun TrackerGrid(
    state: WorkstationState,
    workstation: Workstation,
    modifier: Modifier = Modifier,
) {
    val vertical = rememberScrollState()
    val headerScroll = rememberScrollState()
    val bodyScroll = rememberScrollState()
    AlignScroll(headerScroll, bodyScroll)
    val focusRequester = remember { FocusRequester() }
    val bring = remember { BringIntoViewRequester() }
    var takeInitialFocus by remember { mutableStateOf(true) }
    val pattern = state.project.patterns[state.project.activePattern]
    val touch = LocalTouch.current
    val stepHeight = if (touch) 40.dp else 32.dp
    val headerHeight = stepHeight * 4 + if (touch) 64.dp else 52.dp
    val minRow = LocalChassisMetrics.current.rowHeight
    val rows = pattern.channels.first().cells.size.coerceAtLeast(1)
    LaunchedEffect(state.playheadRow, state.playing) {
        if (state.playing && state.playheadRow != null) bring.bringIntoView()
    }
    val stage = RoundedCornerShape(18.dp)
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .clip(stage)
            .background(Chassis.panel)
            .border(1.dp, Chassis.line, stage),
    ) {
        val stretchedRow = (maxHeight - headerHeight - 36.dp) / rows
        val rowHeight = if (stretchedRow > minRow) stretchedRow else minRow
        val stretchedCell = (maxWidth - RowLabel - 16.dp) / Track.CHANNELS
        val cellWidth = maxOf(stretchedCell, if (touch) 168.dp else 136.dp)
        val cellFont = if (rowHeight > 32.dp) 13.sp else 12.sp
        Column(
            Modifier
                .fillMaxSize()
                .padding(8.dp)
                .focusRequester(focusRequester)
                .focusable()
                .onGloballyPositioned {
                    if (takeInitialFocus) {
                        takeInitialFocus = false
                        focusRequester.requestFocus()
                    }
                }
                .onKeyEvent { event -> handleKey(event, state, workstation) },
        ) {
            Row(
                Modifier
                    .height(headerHeight)
                    .wheelScrollHorizontally(headerScroll)
                    .horizontalScroll(headerScroll),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "RW",
                    Modifier.width(RowLabel),
                    color = Chassis.muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                )
                state.project.kit.forEachIndexed { index, voice ->
                    TrackHead(
                        state,
                        workstation,
                        index,
                        voice.short,
                        rows,
                        Modifier.width(cellWidth).fillMaxHeight(),
                    )
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .wheelScrollHorizontally(bodyScroll, fromVerticalWheel = false)
                    .horizontalScroll(bodyScroll)
                    .verticalScroll(vertical)
                    .pointerInput(cellWidth, rowHeight, rows) {
                        val label = RowLabel.toPx()
                        val cell = cellWidth.toPx()
                        val rowPx = rowHeight.toPx()
                        val slop = 4.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            focusRequester.requestFocus()
                            val start = gridHit(down.position, 0f, label, cell, rowPx, rows) ?: return@awaitEachGesture
                            applyGridHit(workstation, start, rows, extend = false)
                            drag(down.id) { change ->
                                val delta = change.position - down.position
                                if (abs(delta.x) + abs(delta.y) < slop) return@drag
                                val hit = gridHit(change.position, 0f, label, cell, rowPx, rows) ?: return@drag
                                applyGridDrag(workstation, start, hit, rows)
                                change.consume()
                            }
                        }
                    },
            ) {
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
                        Modifier.width(RowLabel),
                        color = if (playhead) Chassis.amber else Chassis.muted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = cellFont,
                    )
                    repeat(Track.CHANNELS) { channel ->
                        val cell = pattern.channels[channel].cells[row]
                        val selected = state.covers(channel, row)
                        val muted = channel in state.mutedColumns
                        val cellShape = RoundedCornerShape(6.dp)
                        Box(
                            Modifier
                                .width(cellWidth)
                                .fillMaxSize()
                                .padding(horizontal = 2.dp, vertical = 1.dp)
                                .clip(cellShape)
                                .background(
                                    when {
                                        selected -> Chassis.amber.copy(alpha = 0.18f)
                                        playhead -> Color.Transparent
                                        else -> Chassis.cell
                                    },
                                )
                                .border(
                                    1.dp,
                                    if (selected) Chassis.amber else Chassis.line.copy(alpha = 0.45f),
                                    cellShape,
                                )
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                CellFormat.format(cell),
                                color = when {
                                    selected -> Chassis.amber
                                    cell.pitch == null -> Chassis.muted.copy(alpha = 0.55f)
                                    muted -> Chassis.muted
                                    else -> Chassis.text
                                },
                                fontFamily = FontFamily.Monospace,
                                fontSize = cellFont,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            }
            ArrangementScrollbar(
                bodyScroll,
                Modifier.padding(top = 6.dp),
                description = "Track scrollbar",
            )
        }
    }
}

@Composable
private fun AlignScroll(first: androidx.compose.foundation.ScrollState, second: androidx.compose.foundation.ScrollState) {
    LaunchedEffect(first, second) {
        snapshotFlow { first.value }.collect { value ->
            if (second.value != value) second.scrollTo(value)
        }
    }
    LaunchedEffect(first, second) {
        snapshotFlow { second.value }.collect { value ->
            if (first.value != value) first.scrollTo(value)
        }
    }
}

@Composable
private fun TrackHead(
    state: WorkstationState,
    workstation: Workstation,
    index: Int,
    short: String,
    rows: Int,
    modifier: Modifier,
) {
    val sample = state.project.slotSamples.find { it.slot == index }
    val sampleName = sample?.name ?: "808"
    val tune = (sample?.root ?: Track.DRUM_PITCH) - Track.DRUM_PITCH
    val tuneLabel = if (tune > 0) "+$tune" else tune.toString()
    val cutoff = sample?.cutoff ?: 127
    val level = sample?.level ?: 127
    val decay = sample?.decay ?: 127
    val accent = padAccent(index)
    val here = index == state.cursorChannel
    val muted = index in state.mutedColumns
    val shape = RoundedCornerShape(6.dp)
    val number = "%02d".format(index + 1)
    val touch = LocalTouch.current
    val muteSize = if (touch) 44.dp else 36.dp
    val pick = { workstation.setCursor(index, state.cursorRow) }
    Column(
        modifier
            .padding(end = 4.dp)
            .clip(shape)
            .background(if (here) accent.copy(alpha = 0.16f) else Color.Transparent)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(accent.copy(alpha = if (muted) 0.4f else 1f)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChassisTip(
                "Pad $number, $sampleName. Cutoff, level, tune and decay edit this column. K1–K4 on an MPK Mini follow the cursor.",
                Modifier.weight(1f).alpha(if (muted) 0.65f else 1f),
            ) {
                Column(
                    Modifier.clickable {
                        workstation.selectBlock(index, 0, index, rows - 1)
                    },
                ) {
                    Text(
                        "$number $short",
                        color = if (here) Chassis.text else accent,
                        fontFamily = ChassisType.ui,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        sampleName,
                        color = Chassis.text,
                        fontFamily = ChassisType.ui,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            ChassisTip(
                if (muted) "Unmute column $number ($short)." else "Mute column $number ($short).",
            ) {
                Box(
                    Modifier
                        .size(muteSize)
                        .toggleable(value = muted, role = Role.Switch, onValueChange = { workstation.toggleColumnMute(index) })
                        .semantics { contentDescription = "Mute column $number ($short)" },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(if (touch) 32.dp else 28.dp)
                            .clip(shape)
                            .background(if (muted) Chassis.amber.copy(alpha = 0.22f) else Chassis.panelRaised)
                            .border(1.dp, if (muted) Chassis.amber else Chassis.line, shape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "M",
                            color = if (muted) Chassis.amber else Chassis.muted,
                            fontFamily = ChassisType.ui,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
        Column(Modifier.alpha(if (muted) 0.65f else 1f)) {
            HeaderStepper(
                mark = "CUT",
                name = "Cutoff",
                value = cutoff.toString(),
                hint = "Cutoff of pad $number. 1 is dark, 127 is open. − and + move by 4. Drag the number for one step.",
                onChange = { delta ->
                    pick()
                    workstation.nudgePadCutoff(index, delta)
                },
                buttonStep = 4,
            )
            HeaderStepper(
                mark = "LVL",
                name = "Level",
                value = level.toString(),
                hint = "Level of pad $number, from 0 to 127. − and + move by 4. Drag the number for one step.",
                onChange = { delta ->
                    pick()
                    workstation.nudgePadLevel(index, delta)
                },
                buttonStep = 4,
            )
            HeaderStepper(
                mark = "TUN",
                name = "Tune",
                value = tuneLabel,
                hint = "Tune of pad $number, in semitones. −24 is lowest, +24 is highest.",
                onChange = { delta ->
                    pick()
                    workstation.nudgePadTune(index, delta)
                },
                buttonStep = 1,
            )
            HeaderStepper(
                mark = "DEC",
                name = "Decay",
                value = decay.toString(),
                hint = "Decay of pad $number. 1 is a click, 127 rings out. − and + move by 4.",
                onChange = { delta ->
                    pick()
                    workstation.nudgePadDecay(index, delta)
                },
                buttonStep = 4,
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun HeaderStepper(
    mark: String,
    name: String,
    value: String,
    hint: String,
    buttonStep: Int,
    onChange: (Int) -> Unit,
) {
    val touch = LocalTouch.current
    val change = rememberUpdatedState(onChange)
    ChassisTip(hint, Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(if (touch) 40.dp else 32.dp)
                .onPointerEvent(PointerEventType.Scroll) { event ->
                    val delta = event.changes.firstOrNull()?.scrollDelta ?: return@onPointerEvent
                    if (delta.y == 0f) return@onPointerEvent
                    change.value(if (delta.y > 0f) -buttonStep else buttonStep)
                    event.changes.forEach { it.consume() }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                mark,
                color = Chassis.muted,
                fontFamily = ChassisType.ui,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                maxLines = 1,
                modifier = Modifier.width(26.dp),
            )
            HeaderNudge("−", "$name down") { change.value(-buttonStep) }
            Text(
                value,
                color = Chassis.amber,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "$name $value" }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            var moved = 0f
                            var sent = 0
                            while (true) {
                                val event = awaitPointerEvent()
                                val drag = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!drag.pressed) break
                                drag.consume()
                                moved += drag.position.y - drag.previousPosition.y
                                val steps = (moved / -6f).toInt()
                                if (steps != sent) {
                                    change.value(steps - sent)
                                    sent = steps
                                }
                            }
                        }
                    },
            )
            HeaderNudge("+", "$name up") { change.value(buttonStep) }
        }
    }
}

@Composable
private fun HeaderNudge(symbol: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .width(if (LocalTouch.current) 36.dp else 28.dp)
            .fillMaxHeight()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            symbol,
            color = Chassis.amber,
            fontFamily = ChassisType.ui,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

private sealed interface GridHit {
    data class Cell(val channel: Int, val row: Int) : GridHit
    data class Lane(val row: Int) : GridHit
    data class Column(val channel: Int) : GridHit
}

private fun gridHit(
    position: Offset,
    header: Float,
    label: Float,
    cell: Float,
    row: Float,
    rows: Int,
): GridHit? {
    if (cell <= 0f || row <= 0f) return null
    if (position.y < header) {
        if (position.x < label) return null
        val channel = ((position.x - label) / cell).toInt()
        if (channel !in 0 until Track.CHANNELS) return null
        return GridHit.Column(channel)
    }
    val index = ((position.y - header) / row).toInt()
    if (index !in 0 until rows) return null
    if (position.x < label) return GridHit.Lane(index)
    val channel = ((position.x - label) / cell).toInt()
    if (channel !in 0 until Track.CHANNELS) return null
    return GridHit.Cell(channel, index)
}

private fun applyGridHit(workstation: Workstation, hit: GridHit, rows: Int, extend: Boolean) {
    when (hit) {
        is GridHit.Cell -> if (extend) {
            workstation.selectBlock(hit.channel, hit.row, hit.channel, hit.row)
        } else {
            workstation.setCursor(hit.channel, hit.row)
        }
        is GridHit.Lane -> workstation.selectBlock(0, hit.row, Track.CHANNELS - 1, hit.row)
        is GridHit.Column -> workstation.selectBlock(hit.channel, 0, hit.channel, rows - 1)
    }
}

private fun applyGridDrag(workstation: Workstation, start: GridHit, hit: GridHit, rows: Int) {
    when (start) {
        is GridHit.Lane -> {
            val end = when (hit) {
                is GridHit.Lane -> hit.row
                is GridHit.Cell -> hit.row
                is GridHit.Column -> start.row
            }
            val from = minOf(start.row, end)
            val to = maxOf(start.row, end)
            workstation.selectBlock(0, from, Track.CHANNELS - 1, to)
        }
        is GridHit.Column -> {
            val end = when (hit) {
                is GridHit.Column -> hit.channel
                is GridHit.Cell -> hit.channel
                is GridHit.Lane -> start.channel
            }
            workstation.selectBlock(minOf(start.channel, end), 0, maxOf(start.channel, end), rows - 1)
        }
        is GridHit.Cell -> {
            val channel = when (hit) {
                is GridHit.Cell -> hit.channel
                is GridHit.Column -> hit.channel
                is GridHit.Lane -> start.channel
            }
            val row = when (hit) {
                is GridHit.Cell -> hit.row
                is GridHit.Lane -> hit.row
                is GridHit.Column -> start.row
            }
            workstation.selectBlock(start.channel, start.row, channel, row)
        }
    }
}

private fun handleKey(
    event: KeyEvent,
    state: WorkstationState,
    workstation: Workstation,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val command = event.isCtrlPressed || event.isMetaPressed
    if (command && !event.isAltPressed) {
        when (event.key) {
            Key.C -> workstation.copySelection()
            Key.V -> workstation.pasteSelection()
            Key.D -> workstation.duplicateSelection()
            Key.Backspace -> if (event.isShiftPressed) workstation.clearColumn() else workstation.clearRow()
            else -> return false
        }
        return true
    }
    if (event.isAltPressed) return false
    val extend = event.isShiftPressed
    when (event.key) {
        Key.DirectionLeft -> workstation.moveCursor(-1, 0, extend)
        Key.DirectionRight -> workstation.moveCursor(1, 0, extend)
        Key.DirectionUp -> workstation.moveCursor(0, -1, extend)
        Key.DirectionDown -> workstation.moveCursor(0, 1, extend)
        Key.MoveHome -> workstation.jumpToRow(0)
        Key.MoveEnd -> workstation.jumpToRow(state.project.patternLength - 1)
        Key.Delete, Key.Backspace -> if (state.selecting) workstation.clearSelection() else workstation.clearCell()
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

package app.tracksmith.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class HelpTopic(val title: String, val body: String)

private val topics = listOf(
    HelpTopic(
        "Play",
        "Play (▶), Stop (■) and Record (●) sit beside BPM and LEN. Play starts the selected arrangement at its first bar; press it again to jump back to bar 1. Stop halts. Record writes pad hits and keyboard notes into the grid; otherwise those keys only play. Record does not open the microphone. Edit the active arrangement name to rename it, or use the arrow next to it to choose another. The bars sit on their own row. Each bar shows its slot, such as 01 GROOVE, and a line that fills while that bar is playing. The row keeps the playing bar in view. ↻ repeats that one bar until you press it again. Roll the mouse wheel, drag the scrollbar, or click its track to jump. Drag a bar onto another to move it; the row scrolls when the pointer reaches either end. + copies it, × removes it. ADD appends the slot on screen. NEW creates an arrangement. DELETE asks, then removes the one on screen; the song keeps the last one. FILE holds New, Open, Save and Save As. New asks once, then replaces the song with an empty one at 128.",
    ),
    HelpTopic(
        "Grid",
        "The column headers stay in place while the grid scrolls down. Each header is that pad: its number, short name, sample, cutoff, level, tune and decay. − and + change that column, and dragging the number moves one step. M mutes the column across all patterns without changing the song file. You can still play the pads, edit and record. The cursor column is marked. K1–K4 on an MPK Mini follow that column. Drag the header row sideways, or the scrollbar under the grid, when the window cannot show every column. Click a cell. Drag across cells, down a row number, or along a column name to select. A selection offers CONTINUE, which repeats that block down the same lanes, and MELODY, which writes a fitting line on the next free lane. Shift+arrows also selects. Ctrl+C copies, Ctrl+V pastes, Ctrl+D duplicates the block below. Ctrl+Backspace clears the row. Ctrl+Shift+Backspace clears the column. Delete clears the cell or the selection. zsxdcvgbhnjm play the lower octave, q2w3er5t6y7u the upper. They write into the grid only while REC is on. [ and ] change octave.",
    ),
    HelpTopic(
        "Pads",
        "The top row matches the top row of an MPK Mini. DRUM is the kit. LEVELS is one sound at eight pitches. TRIG jumps to a slot. MIC opens the microphone, names it, and shows its level on the bar. No name means no microphone is attached. Tap a pad to record, tap it again to keep the take. A short press plays. Hold a pad to read it. Right-click learns MIDI. Drop a wav onto a pad.",
    ),
    HelpTopic(
        "GO",
        "Ctrl+K or Cmd+K, or the GO key. In TOUCH mode that opens the on-screen keyboard. POINTER keeps the machine keyboard. Commands: bpm 120, len 64, ptn 2, pad 1, humanize, extend, lyric walk the line, vocal, undo, carry, catch, theme signal, touch on, page song.",
    ),
    HelpTopic(
        "Vocal",
        "BENCH slides in between the grid and the pads and outlines the pad it writes to. That pad is the column under the cursor, or the LEVELS pad. FORGE renders a take you can hear, retune, brighten, or replace before KEEP. Put a wav on a pad with WAV, a drop, or MIC. Stop. VOCAL reads the pitch and writes a melody on the first empty channel. Empty pads get a tone, a kick, a hat, and a chop of the take. RHYTHM then repeats the current pad on the downbeats and offbeats. ASK opens groove, extend, and lyric. Those are drafts: the local model is not loaded.",
    ),
    HelpTopic(
        "Files",
        "FILE, at the left of the song name, is New, Open, Save and Save As. Ctrl+N, Ctrl+O, Ctrl+S and Ctrl+Shift+S do the same. The .tsm stays on this machine. CARRY hands that file to the system so you can move it to a tablet or phone. CATCH opens a .tsm that arrived. Both sides show the same bench code. TRACKSMITH does not upload the project.",
    ),
    HelpTopic(
        "MPK Mini",
        "The header names the MIDI input. BANK A plays the eight pads. BANK B jumps to slots 01–08. The keys play notes, and write them while REC is on. SONG, SLOT, MASTER and SPECTRUM share one strip; scroll it sideways on a narrow screen. SLOT shows 05–08 above 01–04, like the MPK Mini. MASTER sets the output level; SPECTRUM shows the output frequencies. K1 cutoff, K2 level, K3 tune and K4 decay follow the selected column, and the same controls sit on every column header. K5 tempo, K6 swing, K7 delay and K8 drive follow the song. Hover a knob to read the scale. BPM and OCT still move the Mini 3, from 60 to 240 and octave 0 to 7. MIDI cycles the input. SYNC writes the pad notes and the knob names.",
    ),
    HelpTopic(
        "Look",
        "Amber and Signal share every control. The song name in the heading renames the song. Enter keeps it. Rest on a key, or hold it on a touchscreen, and the tip appears after a short pause. TOUCH enlarges keys, including + and × on arrangement bars, and opens the on-screen keyboard for the song name, BPM, names, FORGE, lyrics and GO. POINTER types with the machine keyboard, also on a narrow window. A window narrower than 720 stays on one page: Pads, Grid, or Song. F1 opens this manual. Escape closes it.",
    ),
)

@Composable
fun HelpPanel(onDismiss: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            Modifier
                .align(Alignment.Center)
                .padding(24.dp)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Chassis.panel)
                .border(1.dp, Chassis.line, RoundedCornerShape(20.dp))
                .clickable {}
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(
                "Manual",
                color = Chassis.text,
                fontFamily = ChassisType.ui,
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
            )
            Text(
                "Offline workstation. F1 opens this. Escape closes it.",
                color = Chassis.muted,
                fontFamily = ChassisType.ui,
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
            )
            topics.forEach { topic ->
                Text(
                    topic.title,
                    color = Chassis.text,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Text(
                    topic.body,
                    color = Chassis.muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

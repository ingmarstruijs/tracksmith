package app.tracksmith.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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

@Composable
fun SettingsPanel(
    look: ChassisLook,
    touch: Boolean,
    onLook: (ChassisLook) -> Unit,
    onTouch: (Boolean) -> Unit,
    onNewSong: () -> Unit,
    onDismiss: () -> Unit,
) {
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
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Chassis.panel)
                .border(1.dp, Chassis.line, RoundedCornerShape(20.dp))
                .clickable {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Settings",
                color = Chassis.text,
                fontFamily = ChassisType.ui,
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
            )
            Text(
                "Look, key size, and a blank song. Escape closes this.",
                color = Chassis.muted,
                fontFamily = ChassisType.ui,
                fontSize = 14.sp,
            )
            Text("THEME", color = Chassis.text, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeKeys(look, onLook)
            }
            Text(
                "Amber and Signal use the same controls.",
                color = Chassis.muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
            )
            Text("KEYS", color = Chassis.text, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            ChassisKey(
                label = if (touch) "TOUCH" else "POINTER",
                active = touch,
                onClick = { onTouch(!touch) },
                hint = "Touch enlarges the keys and opens the on-screen keyboard.",
            )
            Text(
                "TOUCH opens the on-screen keyboard. POINTER uses the machine keyboard.",
                color = Chassis.muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
            )
            Text("SONG", color = Chassis.text, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            ChassisKey(
                label = "NEW SONG",
                active = false,
                onClick = onNewSong,
                hint = "Press twice. The second press replaces this song with an empty one at 128 BPM.",
            )
            Text(
                "NEW SONG twice replaces the loaded song with an empty one at 128. SLOT is a pattern. SONG is the order of those slots, one bar each.",
                color = Chassis.muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
            )
        }
    }
}

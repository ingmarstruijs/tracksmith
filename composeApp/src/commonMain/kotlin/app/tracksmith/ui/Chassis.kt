package app.tracksmith.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.Text

object Chassis {
    val void = Color(0xFF0B0C0E)
    val panel = Color(0xFF161513)
    val panelRaised = Color(0xFF221F1B)
    val line = Color(0xFF3A342C)
    val amber = Color(0xFFFFB000)
    val amberDim = Color(0xFF8A5A00)
    val rec = Color(0xFFE23B2F)
    val text = Color(0xFFE7E1D6)
    val muted = Color(0xFF8E877C)
    val rubber = Color(0xFF2C2824)
    val cell = Color(0xFF100F0D)
    val playhead = Color(0x33FFB000)
}

@Composable
fun ChassisTheme(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Chassis.void), content = content)
}

@Composable
fun ChassisKey(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = Chassis.amber,
) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier
            .height(36.dp)
            .widthIn(min = 36.dp)
            .clip(shape)
            .background(if (active) activeColor.copy(alpha = 0.18f) else Chassis.panelRaised)
            .border(1.dp, if (active) activeColor else Chassis.line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (active) activeColor else Chassis.text,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

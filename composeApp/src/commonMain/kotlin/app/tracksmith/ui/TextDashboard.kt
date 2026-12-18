package app.tracksmith.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class TextSession(
    val title: String,
    val value: String,
    val digits: Boolean = false,
    val maxLength: Int? = null,
    val doneLabel: String = "DONE",
    val suggestions: (String) -> List<String> = { emptyList() },
    val pickRuns: Boolean = false,
    val onChange: (String) -> Unit = {},
    val onDone: (String) -> Unit = {},
    val onCancel: () -> Unit = {},
)

val LocalTextDashboard = staticCompositionLocalOf<((TextSession) -> Unit)?> { null }

@Composable
fun TouchField(
    value: String,
    onValueChange: (String) -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    digits: Boolean = false,
    maxLength: Int? = null,
    doneLabel: String = "DONE",
    textStyle: TextStyle = TextStyle(color = Chassis.text, fontFamily = ChassisType.ui, fontSize = 14.sp),
    suggestions: (String) -> List<String> = { emptyList() },
    pickRuns: Boolean = false,
    commitOnBlur: Boolean = false,
    plain: Boolean = false,
    fieldHeight: Dp? = null,
    onDone: (String) -> Unit = {},
    onCancel: () -> Unit = {},
) {
    val touch = LocalTouch.current
    val open = LocalTextDashboard.current
    val metrics = LocalChassisMetrics.current
    val shape = RoundedCornerShape(if (plain) 8.dp else 10.dp)
    val height = fieldHeight ?: metrics.keyHeight
    if (!touch || open == null) {
        var armed by remember { mutableStateOf(false) }
        var focused by remember { mutableStateOf(false) }
        BasicTextField(
            value = value,
            onValueChange = { next ->
                onValueChange(limitText(next, digits, maxLength))
            },
            modifier = modifier
                .height(height)
                .clip(shape)
                .background(if (plain) Color.Transparent else Chassis.panelRaised)
                .border(
                    1.dp,
                    when {
                        focused -> Chassis.amber
                        plain -> Color.Transparent
                        else -> Chassis.line
                    },
                    shape,
                )
                .onFocusChanged { focus ->
                    focused = focus.isFocused
                    if (!commitOnBlur) return@onFocusChanged
                    if (focus.isFocused) {
                        armed = true
                    } else if (armed) {
                        armed = false
                        onDone(value)
                    }
                }
                .padding(horizontal = if (plain) 4.dp else 12.dp),
            textStyle = textStyle,
            singleLine = true,
            cursorBrush = SolidColor(Chassis.amber),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone(value) }),
            decorationBox = { inner ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            placeholder,
                            color = Chassis.muted,
                            fontFamily = textStyle.fontFamily,
                            fontSize = textStyle.fontSize,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
        return
    }
    Row(
        modifier
            .height(height)
            .clip(shape)
            .background(if (plain) Color.Transparent else Chassis.panelRaised)
            .border(1.dp, if (plain) Chassis.amber.copy(alpha = 0.45f) else Chassis.amber.copy(alpha = 0.7f), shape)
            .clickable {
                open(
                    TextSession(
                        title = title,
                        value = value,
                        digits = digits,
                        maxLength = maxLength,
                        doneLabel = doneLabel,
                        suggestions = suggestions,
                        pickRuns = pickRuns,
                        onChange = onValueChange,
                        onDone = onDone,
                        onCancel = onCancel,
                    ),
                )
            }
            .padding(horizontal = if (plain) 4.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            value.ifEmpty { placeholder },
            color = if (value.isEmpty()) Chassis.muted else textStyle.color,
            fontFamily = textStyle.fontFamily ?: ChassisType.ui,
            fontWeight = textStyle.fontWeight ?: FontWeight.Medium,
            fontSize = textStyle.fontSize,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!plain) {
            Text(
                if (digits) "123" else "ABC",
                color = Chassis.amber,
                fontFamily = ChassisType.ui,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
            )
        }
    }
}

private fun limitText(value: String, digits: Boolean, maxLength: Int?): String {
    val filtered = if (digits) value.filter { it.isDigit() } else value
    return if (maxLength == null) filtered else filtered.take(maxLength)
}

@Composable
fun TextDashboard(
    session: TextSession,
    onValue: (String) -> Unit,
    onDone: (String) -> Unit,
    onCancel: () -> Unit,
    onPick: (String) -> Unit,
) {
    var draft by remember(session.title) { mutableStateOf(session.value) }
    var shift by remember(session.title) { mutableStateOf(false) }
    var symbols by remember(session.title) { mutableStateOf(false) }
    val shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    fun push(key: String) {
        val edit = applyTouchKey(draft, key, shift, session.digits, session.maxLength)
        shift = edit.shift
        if (edit.value != draft) {
            draft = edit.value
            onValue(edit.value)
        }
    }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onCancel),
    ) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight * 0.72f)
                    .clip(shape)
                    .background(Chassis.panel)
                    .border(1.dp, Chassis.line, shape)
                    .clickable {}
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChassisMark(session.title, Chassis.amber)
                    Text(
                        draft.ifEmpty { "…" },
                        color = if (draft.isEmpty()) Chassis.muted else Chassis.text,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 22.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    )
                    Text(
                        "CLOSE",
                        color = Chassis.muted,
                        fontFamily = ChassisType.ui,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        modifier = Modifier.clickable(onClick = onCancel).padding(8.dp),
                    )
                }
                val ideas = session.suggestions(draft)
                if (ideas.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ideas.forEach { idea ->
                            Text(
                                idea,
                                color = Chassis.text,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .border(1.dp, Chassis.line, RoundedCornerShape(999.dp))
                                    .clickable {
                                        if (session.pickRuns) {
                                            onPick(idea)
                                        } else {
                                            draft = idea
                                            onPick(idea)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                if (session.digits) {
                    DigitPad(onKey = ::push)
                } else if (symbols) {
                    KeyRow("1234567890", shift = false, onKey = ::push)
                    KeyRow("-/:.,'?!", shift = false, onKey = ::push)
                    KeyRow("()#+=_", shift = false, onKey = ::push)
                } else {
                    KeyRow("1234567890", shift = false, onKey = ::push)
                    KeyRow("qwertyuiop", shift, onKey = ::push)
                    KeyRow("asdfghjkl", shift, onKey = ::push)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DashKey("SHIFT", Modifier.weight(1.5f), active = shift, hint = "The next letter is uppercase.") { push("SHIFT") }
                        "zxcvbnm".forEach { ch ->
                            DashKey(
                                if (shift) ch.uppercaseChar().toString() else ch.toString(),
                                Modifier.weight(1f),
                            ) { push(ch.toString()) }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!session.digits) {
                        DashKey(
                            if (symbols) "ABC" else "SYM",
                            Modifier.weight(1.2f),
                            hint = if (symbols) "Back to letters." else "Numbers and punctuation.",
                        ) { symbols = !symbols }
                        DashKey("SPACE", Modifier.weight(3f), hint = "Inserts a space.") { push("SPACE") }
                        DashKey("DEL", Modifier.weight(1.2f), hint = "Deletes the last character.") { push("DEL") }
                    }
                    DashKey(
                        session.doneLabel,
                        Modifier.weight(1.4f),
                        active = true,
                        hint = "Keeps this text.",
                    ) { onDone(draft) }
                }
            }
    }
}

@Composable
private fun DigitPad(onKey: (String) -> Unit) {
    listOf("123", "456", "789").forEach { row ->
        KeyRow(row, shift = false, onKey = onKey)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DashKey("DEL", Modifier.weight(1f), hint = "Deletes the last character.") { onKey("DEL") }
        DashKey("0", Modifier.weight(1f)) { onKey("0") }
    }
}

@Composable
private fun KeyRow(keys: String, shift: Boolean, onKey: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        keys.forEach { ch ->
            DashKey(
                if (shift) ch.uppercaseChar().toString() else ch.toString(),
                Modifier.weight(1f),
            ) { onKey(ch.toString()) }
        }
    }
}

@Composable
private fun DashKey(
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    hint: String = "",
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    ChassisTip(hint.ifBlank { "Types $label." }, modifier.height(46.dp)) {
    Box(
        Modifier
            .fillMaxSize()
            .clip(shape)
            .background(if (active) Chassis.amber.copy(alpha = 0.22f) else Chassis.panelRaised)
            .border(1.dp, if (active) Chassis.amber else Chassis.line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (active) Chassis.amber else Chassis.text,
            fontFamily = ChassisType.ui,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
    }
}

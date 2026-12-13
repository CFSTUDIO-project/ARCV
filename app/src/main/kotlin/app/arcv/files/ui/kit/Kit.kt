package app.arcv.files.ui.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.arcv.files.ui.icons.ArcvIcons
import app.arcv.files.ui.theme.Arcv
import app.arcv.files.ui.theme.T
import kotlinx.coroutines.delay

fun Modifier.pressable(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val a by animateFloatAsState(if (pressed) 1f else 0f, tween(90), label = "press")
    val tint = Arcv.colors.text
    this
        .drawBehind { if (a > 0.01f) drawRect(tint.copy(alpha = 0.09f * a)) }
        .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
}

@Composable
fun Ico(icon: ImageVector, tint: Color = Arcv.colors.text, size: Dp = 22.dp, modifier: Modifier = Modifier) {
    Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = modifier.size(size))
}

@Composable
fun IconBtn(icon: ImageVector, desc: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color = Arcv.colors.text, size: Dp = 40.dp, active: Boolean = false) {
    val c = Arcv.colors
    Box(
        modifier.size(size).clip(CircleShape).background(if (active) c.selection else Color.Transparent)
            .pressable(enabled, onClick).semantics { contentDescription = desc; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) { Ico(icon, if (enabled) (if (active) c.accent else tint) else c.disabled, 22.dp) }
}

enum class BtnKind { Primary, Secondary, Danger, Ghost }

@Composable
fun Btn(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: BtnKind = BtnKind.Secondary, enabled: Boolean = true, icon: ImageVector? = null) {
    val c = Arcv.colors
    val bg = when (kind) { BtnKind.Primary -> c.accent; BtnKind.Danger -> c.error.copy(alpha = 0.16f); BtnKind.Secondary -> c.elevated; BtnKind.Ghost -> Color.Transparent }
    val fg = when (kind) { BtnKind.Primary -> c.onAccent; BtnKind.Danger -> c.error; else -> c.text }
    Row(
        modifier.heightIn(min = 42.dp).clip(RoundedCornerShape(12.dp)).background(if (enabled) bg else c.elevated.copy(alpha = 0.5f))
            .pressable(enabled, onClick).padding(horizontal = 16.dp).semantics { role = Role.Button },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) { Ico(icon, if (enabled) fg else c.disabled, 18.dp); Spacer(Modifier.width(8.dp)) }
        Text(text, color = if (enabled) fg else c.disabled, style = T.name, maxLines = 1)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, dot: Color? = null) {
    val c = Arcv.colors; val m = Arcv.motion
    val bg by animateColorAsState(if (selected) c.selection else c.elevated.copy(alpha = 0.55f), m.tw(140), label = "chipbg")
    val bd by animateColorAsState(if (selected) c.accent else Color.Transparent, m.tw(140), label = "chipbd")
    Row(
        modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(bg).border(1.dp, bd, RoundedCornerShape(17.dp))
            .pressable(true, onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) { Box(Modifier.size(9.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(7.dp)) }
        if (icon != null) { Ico(icon, if (selected) c.accent else c.textDim, 16.dp); Spacer(Modifier.width(6.dp)) }
        Text(text, color = if (selected) c.text else c.textDim, style = T.body, maxLines = 1)
    }
}

/** Finder-style segmented control with a sliding thumb. */
@Composable
fun Seg(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, icons: List<ImageVector>? = null) {
    val c = Arcv.colors; val m = Arcv.motion
    BoxWithConstraints(modifier.height(38.dp).clip(RoundedCornerShape(11.dp)).background(c.elevated.copy(alpha = 0.7f)).padding(3.dp)) {
        val w = maxWidth / labels.size
        val x by animateDpAsState(w * selected, m.sp(), label = "segx")
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().clip(RoundedCornerShape(9.dp)).background(c.surface))
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, l ->
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(9.dp)).pressable(true) { onSelect(i) }, contentAlignment = Alignment.Center) {
                    val col = if (i == selected) c.text else c.textDim
                    if (icons != null) Ico(icons[i], col, 18.dp) else Text(l, color = col, style = T.body, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = Arcv.colors; val m = Arcv.motion
    val x by animateDpAsState(if (checked) 20.dp else 2.dp, m.sp(), label = "tx")
    val bg by animateColorAsState(if (checked) c.accent else c.elevated, m.tw(160), label = "tbg")
    Box(
        Modifier.size(width = 46.dp, height = 28.dp).clip(RoundedCornerShape(14.dp)).background(bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onChange(!checked) }
            .semantics { role = Role.Switch; stateDescription = if (checked) "On" else "Off" },
    ) { Box(Modifier.offset(x = x, y = 2.dp).size(24.dp).clip(CircleShape).background(if (checked) c.onAccent else c.text)) }
}

@Composable
fun ProgressBar(fraction: Float?, modifier: Modifier = Modifier, color: Color = Arcv.colors.accent, height: Dp = 6.dp) {
    val c = Arcv.colors; val m = Arcv.motion
    Box(modifier.height(height).clip(RoundedCornerShape(height / 2)).background(c.elevated)) {
        if (fraction != null) {
            val f by animateFloatAsState(fraction.coerceIn(0f, 1f), m.tw(220, LinearEasing), label = "pb")
            Box(Modifier.fillMaxHeight().fillMaxWidth(f).clip(RoundedCornerShape(height / 2)).background(color))
        } else {
            val t = rememberInfiniteTransition(label = "ind")
            val x = t.animateFloat(-0.4f, 1f, infiniteRepeatable(tween(if (m.on) 1100 else 2200, easing = LinearEasing)), label = "indx")
            // x is read while drawing, so the bar moves without recomposing anything.
            Box(Modifier.fillMaxSize().drawBehind {
                drawRoundRect(color, Offset(size.width * x.value, 0f), Size(size.width * 0.4f, size.height), CornerRadius(size.height / 2))
            })
        }
    }
}

@Composable
fun Skeleton(modifier: Modifier = Modifier) {
    val c = Arcv.colors; val m = Arcv.motion
    val t = rememberInfiniteTransition(label = "sk")
    val a by t.animateFloat(0.35f, 0.75f, infiniteRepeatable(tween(if (m.on) 900 else 1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "ska")
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(c.elevated.copy(alpha = a)))
}

@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    val c = Arcv.colors
    Column(modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(c.surface), contentAlignment = Alignment.Center) { Ico(icon, c.textDim, 32.dp) }
        Spacer(Modifier.height(18.dp))
        Text(title, color = c.text, style = T.title, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(text, color = c.textDim, style = T.body, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(20.dp)); Btn(action, onAction, kind = BtnKind.Primary) }
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "", singleLine: Boolean = true, password: Boolean = false, error: Boolean = false, keyboard: KeyboardType = KeyboardType.Text, onDone: (() -> Unit)? = null, leading: ImageVector? = null, focus: Boolean = false) {
    val c = Arcv.colors
    var show by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    if (focus) LaunchedEffect(Unit) { delay(80); try { fr.requestFocus() } catch (e: Exception) { } }
    Row(
        modifier.heightIn(min = 46.dp).clip(RoundedCornerShape(12.dp)).background(c.bg.copy(alpha = if (c.dark) 0.6f else 1f))
            .border(1.dp, if (error) c.error else c.border, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { Ico(leading, c.textDim, 18.dp); Spacer(Modifier.width(8.dp)) }
        Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
            if (value.isEmpty()) Text(placeholder, color = c.disabled, style = T.body)
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = singleLine, textStyle = T.body.copy(color = c.text),
                cursorBrush = SolidColor(c.accent),
                visualTransformation = if (password && !show) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard, imeAction = if (onDone != null) ImeAction.Done else ImeAction.Default),
                keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
                modifier = Modifier.fillMaxWidth().focusRequester(fr),
            )
        }
        if (password) IconBtn(if (show) ArcvIcons.EyeOff else ArcvIcons.Eye, if (show) "Hide password" else "Show password", { show = !show }, size = 34.dp, tint = c.textDim)
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), color = Arcv.colors.textDim, style = T.label, modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp))
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = Arcv.colors
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(c.surface).border(1.dp, c.border.copy(alpha = 0.6f), RoundedCornerShape(16.dp)), content = content)
}

@Composable
fun Divider(modifier: Modifier = Modifier) { Box(modifier.fillMaxWidth().height(1.dp).background(Arcv.colors.border.copy(alpha = 0.6f))) }

@Composable
fun rememberHaptic(): () -> Unit {
    val h = LocalHapticFeedback.current
    val on = Arcv.settings.haptics
    return { if (on) h.performHapticFeedback(HapticFeedbackType.LongPress) }
}

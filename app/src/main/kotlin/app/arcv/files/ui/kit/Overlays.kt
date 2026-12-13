package app.arcv.files.ui.kit

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.arcv.files.ui.theme.Arcv
import app.arcv.files.ui.theme.T
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Shared enter/exit choreography: content stays composed until the exit animation has finished, then [onDismiss] runs. */
@Composable
private fun rememberCloser(onDismiss: () -> Unit): Pair<Boolean, () -> Unit> {
    val m = Arcv.motion
    var shown by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { shown = true }
    val close: () -> Unit = {
        if (shown) {
            shown = false
            scope.launch { delay(m.ms(180).toLong()); onDismiss() }
        }
    }
    return shown to close
}

@Composable
fun ArcvModal(onDismiss: () -> Unit, modifier: Modifier = Modifier, dismissible: Boolean = true, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    val c = Arcv.colors; val m = Arcv.motion
    val (shown, close) = rememberCloser(onDismiss)
    val scrim by animateFloatAsState(if (shown) 1f else 0f, m.tw(180), label = "scrim")
    BackHandler(enabled = true) { if (dismissible) close() }
    Box(
        // The fading scrim is read while drawing so it does not recompose the dialog on every frame.
        Modifier.fillMaxSize().drawBehind { drawRect(c.scrim.copy(alpha = c.scrim.alpha * scrim)) }.imePadding()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { if (dismissible) close() },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = shown,
            enter = fadeIn(m.tw(180)) + scaleIn(m.tw(220), initialScale = 0.94f),
            exit = fadeOut(m.tw(140)) + scaleOut(m.tw(160), targetScale = 0.97f),
        ) {
            Column(
                modifier.padding(horizontal = 20.dp).widthIn(max = 460.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.surface)
                    .border(1.dp, c.border, RoundedCornerShape(24.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                    .padding(20.dp),
            ) { content(close) }
        }
    }
}

@Composable
fun ArcvSheet(onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    val c = Arcv.colors; val m = Arcv.motion
    val (shown, close) = rememberCloser(onDismiss)
    val scrim by animateFloatAsState(if (shown) 1f else 0f, m.tw(200), label = "scrim")
    BackHandler(enabled = true) { close() }
    Box(
        Modifier.fillMaxSize().drawBehind { drawRect(c.scrim.copy(alpha = c.scrim.alpha * scrim)) }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = shown,
            enter = slideInVertically(m.tw(280)) { it } + fadeIn(m.tw(160)),
            exit = slideOutVertically(m.tw(200)) { it } + fadeOut(m.tw(160)),
        ) {
            Column(
                modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(c.surface)
                    .border(1.dp, c.border, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                    .imePadding().navigationBarsPadding().padding(bottom = 12.dp),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp, bottom = 6.dp).size(width = 38.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(c.border))
                content(close)
            }
        }
    }
}

data class MenuEntry(val label: String, val icon: ImageVector? = null, val danger: Boolean = false, val enabled: Boolean = true, val divider: Boolean = false, val action: () -> Unit = {})

/** Context menu that is measured first and then clamped inside the window, so it never clips at a screen edge. */
@Composable
fun ArcvMenu(anchor: Offset, entries: List<MenuEntry>, onDismiss: () -> Unit) {
    val c = Arcv.colors; val m = Arcv.motion
    val (shown, close) = rememberCloser(onDismiss)
    var box by remember { mutableStateOf(IntSize.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val margin = with(density) { 10.dp.roundToPx() }
    BackHandler(enabled = true) { close() }
    Box(
        Modifier.fillMaxSize().onSizeChanged { box = it }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() },
    ) {
        val ready = size != IntSize.Zero && box != IntSize.Zero
        var x = anchor.x.toInt()
        var y = anchor.y.toInt()
        if (ready) {
            x = x.coerceIn(margin, (box.width - size.width - margin).coerceAtLeast(margin))
            if (y + size.height + margin > box.height) y = (anchor.y.toInt() - size.height).coerceAtLeast(margin)
            y = y.coerceIn(margin, (box.height - size.height - margin).coerceAtLeast(margin))
        }
        AnimatedVisibility(
            visible = shown && ready,
            enter = fadeIn(m.tw(120)) + scaleIn(m.tw(160), initialScale = 0.9f, transformOrigin = TransformOrigin(0f, 0f)),
            exit = fadeOut(m.tw(100)),
            modifier = Modifier.offset { IntOffset(x, y) },
        ) {
            MenuCard(entries, close)
        }
        // invisible measuring pass: laid out but never drawn
        if (!ready) Box(Modifier.alpha(0f).onSizeChanged { size = it }) { MenuCard(entries) { } }
        else Box(Modifier.size(0.dp).onSizeChanged { })
    }
}

@Composable
private fun MenuCard(entries: List<MenuEntry>, close: () -> Unit) {
    val c = Arcv.colors
    Column(
        Modifier.widthIn(min = 200.dp, max = 280.dp).width(IntrinsicSize.Max).shadow(18.dp, RoundedCornerShape(16.dp), ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(16.dp)).background(c.elevated).border(1.dp, c.border, RoundedCornerShape(16.dp)).padding(vertical = 6.dp),
    ) {
        for (e in entries) {
            if (e.divider) Box(Modifier.padding(vertical = 4.dp, horizontal = 12.dp).fillMaxWidth().height(1.dp).background(c.border))
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).pressable(e.enabled) { close(); e.action() }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val col = if (!e.enabled) c.disabled else if (e.danger) c.error else c.text
                if (e.icon != null) { Ico(e.icon, if (e.enabled) (if (e.danger) c.error else c.textDim) else c.disabled, 19.dp); Spacer(Modifier.width(12.dp)) }
                Text(e.label, color = col, style = T.body, maxLines = 1)
            }
        }
    }
}

data class Toast(val text: String, val action: String? = null, val onAction: (() -> Unit)? = null, val id: Long = System.nanoTime())

@Composable
fun ToastHost(toast: Toast?, onExpire: (Toast) -> Unit, modifier: Modifier = Modifier) {
    val c = Arcv.colors; val m = Arcv.motion
    var last by remember { mutableStateOf<Toast?>(null) }
    if (toast != null) last = toast
    LaunchedEffect(toast?.id) {
        if (toast != null) { delay(if (toast.action != null) 6000 else 3200); onExpire(toast) }
    }
    AnimatedVisibility(
        visible = toast != null,
        enter = slideInVertically(m.tw(260)) { it / 2 } + fadeIn(m.tw(200)),
        exit = slideOutVertically(m.tw(200)) { it / 2 } + fadeOut(m.tw(160)),
        modifier = modifier,
    ) {
        val t = last
        if (t != null) {
            Row(
                Modifier.padding(horizontal = 16.dp).widthIn(max = 520.dp).shadow(14.dp, RoundedCornerShape(16.dp), ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(RoundedCornerShape(16.dp)).background(c.elevated).border(1.dp, c.border, RoundedCornerShape(16.dp)).padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t.text, color = c.text, style = T.body, maxLines = 3, modifier = Modifier.weight(1f, fill = false).padding(vertical = 8.dp))
                if (t.action != null) {
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).pressable(true) { t.onAction?.invoke(); onExpire(t) }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(t.action, color = c.accent, style = T.name)
                    }
                }
            }
        }
    }
}

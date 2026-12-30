package dev.facet.keyboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.facet.keyboard.domain.*
import dev.facet.keyboard.ime.KeyboardViewModel

@Composable
fun KeyboardScreen(viewModel: KeyboardViewModel) {
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    val stored by viewModel.theme.collectAsStateWithLifecycle()
    val theme = stored.resolved()
    val state = viewModel.state.collectAsStateWithLifecycle()
    val shift = remember { derivedStateOf { state.value.shift } }
    val layerId = remember { derivedStateOf { state.value.layerId } }
    val onAction = remember(viewModel) { viewModel::onAction }
    val view = LocalView.current
    val feedback = remember(view) { Feedback(view) }
    val rollover = remember { Rollover() }
    val preview = remember { mutableStateOf<Preview?>(null) }
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val suggestions = viewModel.suggestions.collectAsStateWithLifecycle()
    val tracker = remember(viewModel) { GlideTracker(viewModel::glide) }
    tracker.enabled = prefs.glide
    val origin = remember { mutableStateOf(Offset.Zero) }
    val panel = remember { derivedStateOf { state.value.panel } }
    val layer = layout.layers.firstOrNull { it.id == layerId.value } ?: layout.layers.first()

    KeyboardBackground(theme.background, Modifier.fillMaxWidth()) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 3.dp)
        .onGloballyPositioned { origin.value = it.positionInRoot() }
        .drawWithContent {
            drawContent()
            val points = tracker.trail.takeLast(40)
            points.zipWithNext { a, b ->
                drawLine(Color(theme.key.hint), a - origin.value, b - origin.value, 5.dp.toPx(), StrokeCap.Round)
            }
        }) {
        val height = layer.rows.fold(0f) { sum, row -> sum + theme.keyHeightDp * row.heightWeight }.dp
        val cap: @Composable (Key, Modifier) -> Unit = { item, modifier ->
            KeyCap(item, theme, { shift.value }, onAction, feedback, rollover, preview, modifier, tracker)
        }
        PreviewStrip(preview, theme) {
            SuggestionStrip(suggestions, theme, viewModel::pick) { Toolbar(viewModel, theme, panel.value) }
        }
        OneHandedFrame(prefs.oneHanded, height, theme, viewModel) {
            when (panel.value) {
                PanelId.EMOJI -> EmojiPanel(viewModel, prefs.recentEmoji, theme, height, cap)
                PanelId.CLIPBOARD -> ClipboardPanel(viewModel, theme, height, cap)
                PanelId.LAYOUTS -> LayoutPanel(viewModel, layout.id, theme, height, cap)
                else -> layer.rows.forEach { row ->
                    Row(Modifier.fillMaxWidth().height((theme.keyHeightDp * row.heightWeight).dp)) {
                        if (prefs.split) {
                            val (left, right) = remember(row) { splitRow(row.keys) }
                            left.forEach { key(it.id) { cap(it, Modifier.weight(it.width)) } }
                            Spacer(Modifier.weight(row.keys.map { it.width }.sum() * 0.3f))
                            right.forEach { key(it.id) { cap(it, Modifier.weight(it.width)) } }
                        } else {
                            row.keys.forEach { key(it.id) { cap(it, Modifier.weight(it.width)) } }
                        }
                    }
                }
            }
        }
    }
    }
}

/** In-keyboard preview for flicks and long-press choices; needs no extra windows. */
@Composable
private fun PreviewStrip(preview: State<Preview?>, theme: KeyboardTheme, idle: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(40.dp), Arrangement.Center, Alignment.CenterVertically) {
        val active = preview.value
        if (active == null) idle() else active.let { current ->
            current.labels.forEachIndexed { index, label ->
                val fill = if (index == current.selected) theme.key.borderColor else theme.key.fill
                Text(label, Modifier.padding(horizontal = 2.dp)
                    .background(Color(fill), RoundedCornerShape(8.dp))
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                    color = Color(theme.key.label), fontSize = 20.sp)
            }
        }
    }
}

/** Shows words while there are any; ⋯ swaps back to the tools. Only this reads the suggestions. */
@Composable
private fun RowScope.SuggestionStrip(
    words: State<List<String>>, theme: KeyboardTheme, onPick: (String) -> Unit, tools: @Composable () -> Unit,
) {
    var showTools by remember { mutableStateOf(false) }
    val list = words.value
    if (list.isEmpty() || showTools) {
        if (list.isNotEmpty()) Text("‹", Modifier.semantics { contentDescription = "Back to suggestions" }.clickable { showTools = false }.padding(10.dp), Color(theme.key.label))
        tools()
    } else {
        Text("⋯", Modifier.semantics { contentDescription = "Show tools" }.clickable { showTools = true }.padding(10.dp), Color(theme.key.label))
        list.forEach { word ->
            Text(word, Modifier.weight(1f).clickable { onPick(word) }.padding(8.dp),
                color = Color(theme.key.label), textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

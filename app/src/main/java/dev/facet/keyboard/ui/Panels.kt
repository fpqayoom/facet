package dev.facet.keyboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.facet.keyboard.domain.*
import dev.facet.keyboard.ime.KeyboardViewModel

private typealias Cap = @Composable (Key, Modifier) -> Unit

@Composable
private fun Tool(label: String, description: String, theme: KeyboardTheme, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clickable(onClick = onClick).semantics { contentDescription = description }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        Alignment.Center,
    ) { Text(label, color = Color(theme.key.label), fontSize = 18.sp) }
}

@Composable
fun Toolbar(viewModel: KeyboardViewModel, theme: KeyboardTheme, panel: PanelId) {
    fun toggle(target: PanelId) =
        viewModel.onAction(KeyAction.Panel(if (panel == target) PanelId.LETTERS else target))
    Row {
        Tool("😀", "Emoji", theme) { toggle(PanelId.EMOJI) }
        Tool("📋", "Clipboard history", theme) { toggle(PanelId.CLIPBOARD) }
        Tool("⌨", "Choose layout", theme) { toggle(PanelId.LAYOUTS) }
        Tool("◧", "One-handed mode", theme) {
            viewModel.update { it.copy(oneHanded = if (it.oneHanded == OneHanded.OFF) OneHanded.RIGHT else OneHanded.OFF) }
        }
        Tool("◫", "Split keyboard", theme) { viewModel.update { it.copy(split = !it.split) } }
    }
}

@Composable
fun OneHandedFrame(
    mode: OneHanded, height: Dp, theme: KeyboardTheme, viewModel: KeyboardViewModel,
    content: @Composable ColumnScope.() -> Unit,
) {
    val rail: @Composable () -> Unit = {
        Column(Modifier.height(height), Arrangement.Center) {
            val other = if (mode == OneHanded.LEFT) OneHanded.RIGHT else OneHanded.LEFT
            Tool(if (mode == OneHanded.LEFT) "›" else "‹", "Switch side", theme) {
                viewModel.update { it.copy(oneHanded = other) }
            }
            Tool("⤢", "Full width", theme) { viewModel.update { it.copy(oneHanded = OneHanded.OFF) } }
        }
    }
    Row(Modifier.fillMaxWidth()) {
        if (mode == OneHanded.RIGHT) rail()
        Column(Modifier.weight(1f), content = content)
        if (mode == OneHanded.LEFT) rail()
    }
}

private val emojiGroups = listOf(
    "😀" to "😀 😃 😄 😁 😆 😅 🤣 😂 🙂 🙃 😉 😊 😇 🥰 😍 🤩 😘 😋 😜 🤪 🤗 🤭 🤔 🤐 😐 😏 😒 🙄 😬 😌 😔 😴 😷 🤒 🥵 🥶 🥳 😎 🤓 😕 😮 😳 🥺 😢 😭 😱 😤 😡",
    "👍" to "👍 👎 👌 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ ✋ 🤚 🖐️ 👋 👏 🙌 👐 🤲 🤝 🙏 ✍️ 💪 👀 🧠 🫶 🫡 🤷 🤦 🙋",
    "❤️" to "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 ✨ ⭐ 🌟 🔥 💯 ✅ ❌ ❓ ❗ 🎉 🎊 🎂 🎁 🏆 💡",
    "🐶" to "🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🐔 🐧 🐦 🦆 🦉 🐺 🐴 🦄 🐝 🦋 🐢 🐍 🐙 🐠 🐬 🐳 🌸",
    "🍔" to "🍏 🍎 🍌 🍉 🍇 🍓 🍒 🍑 🥭 🍍 🥑 🍅 🌽 🥕 🍞 🧀 🍳 🍗 🍔 🍟 🍕 🌮 🌯 🍜 🍣 🍦 🍩 🍪 🍫 ☕ 🍵 🥤",
).map { (icon, all) -> icon to all.split(' ') }

@Composable
fun EmojiPanel(viewModel: KeyboardViewModel, recent: List<String>, theme: KeyboardTheme, height: Dp, cap: Cap) {
    var tab by remember { mutableIntStateOf(if (recent.isEmpty()) 1 else 0) }
    // Recents are frozen while the panel is open so cells don't move under the finger.
    val frozen = remember { recent }
    Column(Modifier.height(height)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            (listOf("🕘") + emojiGroups.map { it.first }).forEachIndexed { index, icon ->
                Tool(icon, "Emoji category ${index + 1}", theme,
                    if (tab == index) Modifier.background(Color(theme.key.fill), RoundedCornerShape(8.dp)) else Modifier) { tab = index }
            }
        }
        key(tab) {
            LazyVerticalGrid(GridCells.Adaptive(44.dp), Modifier.weight(1f)) {
                items(if (tab == 0) frozen else emojiGroups[tab - 1].second) { emoji ->
                    Box(Modifier.height(44.dp).clickable { viewModel.insertEmoji(emoji) }, Alignment.Center) {
                        Text(emoji, fontSize = 26.sp)
                    }
                }
            }
        }
        PanelBar(theme, cap)
    }
}

@Composable
fun ClipboardPanel(viewModel: KeyboardViewModel, theme: KeyboardTheme, height: Dp, cap: Cap) {
    val clips by viewModel.clips.collectAsStateWithLifecycle()
    Column(Modifier.height(height)) {
        LazyColumn(Modifier.weight(1f)) {
            if (clips.isEmpty()) item {
                Text("Copied text appears here. Unpinned items expire after an hour.",
                    Modifier.padding(16.dp), color = Color(theme.key.hint))
            }
            items(clips, key = { it.id }) { clip ->
                Row(
                    Modifier.fillMaxWidth().padding(3.dp).background(Color(theme.key.fill), RoundedCornerShape(10.dp)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(clip.text, Modifier.weight(1f).clickable { viewModel.insert(clip.text) }.padding(12.dp),
                        color = Color(theme.key.label), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Tool(if (clip.pinned) "★" else "☆", "Pin", theme) { viewModel.togglePin(clip.id) }
                    Tool("✕", "Delete", theme) { viewModel.deleteClip(clip.id) }
                }
            }
        }
        PanelBar(theme, cap)
    }
}

@Composable
fun LayoutPanel(viewModel: KeyboardViewModel, activeId: String, theme: KeyboardTheme, height: Dp, cap: Cap) {
    val layouts by viewModel.allLayouts.collectAsStateWithLifecycle()
    val pinned by viewModel.appOverride.collectAsStateWithLifecycle()
    Column(Modifier.height(height)) {
        LazyColumn(Modifier.weight(1f)) {
            items(layouts, key = { it.id }) { layout ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((if (layout.id == activeId) "✓ " else "") + layout.name,
                        Modifier.weight(1f).padding(start = 12.dp), color = Color(theme.key.label))
                    Tool("Everywhere", "Use ${layout.name} everywhere", theme) { viewModel.useEverywhere(layout.id) }
                    Tool(if (pinned == layout.id) "★ This app" else "☆ This app", "Toggle for this app", theme) {
                        viewModel.useForApp(layout.id.takeIf { it != pinned })
                    }
                }
            }
        }
        PanelBar(theme, cap)
    }
}

@Composable
private fun PanelBar(theme: KeyboardTheme, cap: Cap) {
    Row(Modifier.fillMaxWidth().height(theme.keyHeightDp.dp)) {
        cap(Key("panel-abc", KeySlot(KeyAction.Panel(PanelId.LETTERS), "ABC"), 2f), Modifier.weight(2f))
        cap(Key("space", KeySlot(KeyAction.Text(" "), "space")), Modifier.weight(5f))
        cap(Key("backspace", KeySlot(KeyAction.Edit(EditCommand.BACKSPACE), "⌫"), repeatable = true), Modifier.weight(2f))
    }
}

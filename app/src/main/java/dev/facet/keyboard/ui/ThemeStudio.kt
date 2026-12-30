@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.facet.keyboard.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.facet.keyboard.domain.*

private val tabs = listOf("Themes", "Colors", "Keys", "Background", "Share")
private val swatches = listOf(0xFF12141B, 0xFF262A36, 0xFFFFFFFF, 0xFF9D8CFF, 0xFF5EEAD4, 0xFFFF6B8A, 0xFFFFB454, 0xFF4C8DFF)

@Composable
fun ThemeStudio(viewModel: ThemeStudioViewModel, onBack: () -> Unit) {
    val theme by viewModel.draft.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }

    val preview: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onBack) { Text("Back") }
                Text("Theme Studio", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Button(viewModel::applyTheme) { Text("Apply") }
            }
            LivePreview(theme.resolved())
            Text(message, style = MaterialTheme.typography.bodySmall)
        }
    }
    val controls: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            PrimaryScrollableTabRow(tab, edgePadding = 0.dp) {
                tabs.forEachIndexed { i, label -> Tab(tab == i, { tab = i }, text = { Text(label) }) }
            }
            val scroll = remember(tab) { ScrollState(0) }
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
                when (tab) {
                    0 -> Library(viewModel, theme)
                    1 -> Colors(viewModel, theme)
                    2 -> Keys(viewModel, theme)
                    3 -> Backgrounds(viewModel, theme)
                    else -> Share(viewModel, theme)
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp)) {
        val compactHeight = maxHeight * 0.55f
        if (maxWidth >= 720.dp) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.weight(1f)) { preview() }
            controls(Modifier.weight(1f).fillMaxHeight())
        } else Column {
            Box(Modifier.heightIn(max = compactHeight).verticalScroll(rememberScrollState())) { preview() }
            controls(Modifier.weight(1f))
        }
    }
}

/** The real key composable and reducer, typing into a sample line. */
@Composable
private fun LivePreview(theme: KeyboardTheme) {
    var state by remember { mutableStateOf(KeyboardState()) }
    var sample by remember { mutableStateOf("") }
    var lastShift by remember { mutableLongStateOf(0L) }
    val view = LocalView.current
    val feedback = remember(view) { Feedback(view) }
    val rollover = remember { Rollover() }
    val popup = remember { mutableStateOf<Preview?>(null) }
    val onAction: (KeyAction) -> Unit = remember {
        { action ->
            val now = android.os.SystemClock.uptimeMillis()
            val (next, effects) = reduce(state, action, now, lastShift)
            if (action == KeyAction.Edit(EditCommand.SHIFT)) lastShift = now
            state = next
            effects.forEach {
                if (it is Effect.Commit) sample = (sample + it.text).takeLast(80)
                if (it == Effect.Run(EditCommand.BACKSPACE)) sample = sample.dropLast(1)
            }
        }
    }
    val layers = DefaultLayouts.qwerty.layers
    val layer = layers.firstOrNull { it.id == state.layerId } ?: layers.first()
    Text(popup.value?.let { it.labels[it.selected] } ?: sample.ifEmpty { "Try the keys" }, maxLines = 1)
    KeyboardBackground(theme.background, Modifier.fillMaxWidth()) {
        Column(Modifier.padding(3.dp)) {
            layer.rows.forEach { row ->
                Row(Modifier.fillMaxWidth().height((theme.keyHeightDp * row.heightWeight).dp)) {
                    row.keys.forEach { item ->
                        key(item.id) {
                            KeyCap(item, theme, { state.shift }, onAction, feedback, rollover, popup,
                                Modifier.weight(item.width))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Library(viewModel: ThemeStudioViewModel, theme: KeyboardTheme) {
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    (ThemePresets.all + saved).forEach { item ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(theme.id == item.id, { viewModel.edit { item } }, { Text(item.name) })
            Spacer(Modifier.weight(1f))
            if (item.id.startsWith("user-")) TextButton({ viewModel.delete(item.id) }) { Text("Delete") }
        }
    }
    OutlinedTextField(theme.name, { name -> viewModel.edit { it.copy(name = name.take(40)) } },
        Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
    FilledTonalButton(viewModel::saveCopy) { Text("Save as my theme") }
}

@Composable
private fun <T> Choices(options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) -> FilterChip(value == selected, { onPick(value) }, { Text(label) }) }
    }
}

@Composable
private fun Amount(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Text("$label: ${(value * 10).toInt() / 10f}")
    Slider(value, onChange, valueRange = range)
}

@Composable
private fun ColorControl(current: Long, onPick: (Long) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        swatches.forEach { color ->
            Box(Modifier.size(40.dp).background(Color(color), CircleShape)
                .border(if (color == current) 3.dp else 1.dp, MaterialTheme.colorScheme.primary, CircleShape)
                .semantics { contentDescription = "Color ${color.toString(16)}" }
                .clickable { onPick(color) })
        }
    }
    val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(current.toInt(), it) }
    fun set(index: Int, value: Float) {
        hsv[index] = value
        onPick(android.graphics.Color.HSVToColor((current shr 24).toInt(), hsv).toLong() and 0xFFFFFFFFL)
    }
    Amount("Hue", hsv[0], 0f..359f) { set(0, it) }
    Amount("Saturation", hsv[1], 0f..1f) { set(1, it) }
    Amount("Brightness", hsv[2], 0f..1f) { set(2, it) }
}

@Composable
private fun Colors(viewModel: ThemeStudioViewModel, theme: KeyboardTheme) {
    var target by remember { mutableIntStateOf(0) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Material You colors", Modifier.weight(1f))
        Switch(theme.dynamicColor, { on -> viewModel.edit { it.copy(dynamicColor = on) } })
    }
    Choices(listOf("Key", "Key gradient", "Label", "Hint", "Border").mapIndexed { i, s -> i to s }, target) { target = it }
    val key = theme.key
    val current = listOf(key.fill, key.fillEnd ?: key.fill, key.label, key.hint, key.borderColor)[target]
    ColorControl(current) { color ->
        viewModel.edit {
            val k = it.key
            it.copy(dynamicColor = false, key = when (target) {
                0 -> k.copy(fill = color)
                1 -> k.copy(fillEnd = color)
                2 -> k.copy(label = color)
                3 -> k.copy(hint = color)
                else -> k.copy(borderColor = color)
            })
        }
    }
    if (key.fillEnd != null) TextButton({ viewModel.edit { it.copy(key = it.key.copy(fillEnd = null)) } }) {
        Text("Remove key gradient")
    }
}

@Composable
private fun Keys(viewModel: ThemeStudioViewModel, theme: KeyboardTheme) {
    fun style(change: (KeyStyle) -> KeyStyle) = viewModel.edit { it.copy(key = change(it.key)) }
    Choices(KeyShape.entries.map { it to it.name.lowercase() }, theme.key.shape) { s -> style { it.copy(shape = s) } }
    Amount("Corner size", theme.key.cornerRadiusDp, 0f..28f) { v -> style { it.copy(cornerRadiusDp = v) } }
    Amount("Border", theme.key.borderWidthDp, 0f..4f) { v -> style { it.copy(borderWidthDp = v) } }
    Amount("Key height", theme.keyHeightDp, 40f..72f) { v -> viewModel.edit { it.copy(keyHeightDp = v) } }
    Amount("Key gap", theme.keyGapDp, 0f..12f) { v -> viewModel.edit { it.copy(keyGapDp = v) } }
    Amount("Label size", theme.labelSizeSp, 12f..30f) { v -> viewModel.edit { it.copy(labelSizeSp = v) } }
    Choices(listOf("system", "serif", "mono", "cursive").map { it to it }, theme.fontFamily) { font ->
        viewModel.edit { it.copy(fontFamily = font) }
    }
}

@Composable
private fun Backgrounds(viewModel: ThemeStudioViewModel, theme: KeyboardTheme) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.pickBackground(context.applicationContext, it) }
    }
    fun set(background: Background) = viewModel.edit { it.copy(dynamicColor = false, background = background) }
    val background = theme.background
    FilledTonalButton({ picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
        Text("Choose photo")
    }
    when (background) {
        is Background.Image -> {
            Amount("Dim", background.dim, 0f..0.9f) { viewModel.edit { t -> t.copy(background = background.copy(dim = it)) } }
            TextButton({ set(Background.Solid(0xFF12141B)) }) { Text("Remove photo") }
        }
        is Background.Solid -> {
            ColorControl(background.color) { set(Background.Solid(it)) }
            TextButton({ set(Background.Gradient(listOf(background.color, 0xFF4C8DFF))) }) { Text("Make gradient") }
        }
        is Background.Gradient -> {
            Text("Start color")
            ColorControl(background.colors.first()) { set(background.copy(colors = listOf(it) + background.colors.drop(1))) }
            Text("End color")
            ColorControl(background.colors.last()) { set(background.copy(colors = background.colors.dropLast(1) + it)) }
            Amount("Angle", background.angleDeg, 0f..360f) { set(background.copy(angleDeg = it)) }
            TextButton({ set(Background.Solid(background.colors.first())) }) { Text("Use solid color") }
        }
    }
}

@Composable
private fun Share(viewModel: ThemeStudioViewModel, theme: KeyboardTheme) {
    val context = LocalContext.current.applicationContext
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { viewModel.export(context, it) }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.import(context, it) }
    }
    Button({ export.launch("${theme.name}.facet.json") }) { Text("Export theme") }
    OutlinedButton({ import.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }) {
        Text("Import theme")
    }
}

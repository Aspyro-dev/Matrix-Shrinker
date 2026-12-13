package dev.aspyro.shrinker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal val Round = RoundedCornerShape(24.dp)
internal val Bold = FontWeight.SemiBold

@Composable
@Suppress("ModifierParameter")
internal fun Copy(text: String, size: Int = 14, color: Color = Subtle, weight: FontWeight = FontWeight.Normal,
                  modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) {
    Text(text, modifier, color = color, fontSize = size.sp, fontWeight = weight,
        lineHeight = (size + if (size >= 19) 5 else 4).sp, overflow = TextOverflow.Ellipsis, maxLines = lines)
}

@Composable
internal fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(Round).background(Surface).border(1.dp, Border, Round)
        .padding(horizontal = 18.dp, vertical = 16.dp), content = content)
}

@Composable
internal fun Action(text: String, glyph: Glyph, modifier: Modifier = Modifier, primary: Boolean = true,
                    enabled: Boolean = true, onClick: () -> Unit) {
    val fg = if (!enabled) Subtle else if (primary) Ink else TextColor
    Row(modifier.heightIn(min = 52.dp).clip(CircleShape).background(if (primary && enabled) Mint else Tile)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(glyph, fg)
        Copy(text, 16, fg, Bold)
    }
}

@Composable
internal fun Link(label: String, glyph: Glyph? = null, color: Color = Mint, onClick: () -> Unit) {
    Row(Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 44.dp).padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (glyph != null) Icon(glyph, color, 16)
        Copy(label, 14, color, Bold)
    }
}

@Composable
internal fun Choices(values: List<String>, index: Int, subtitles: List<String>? = null, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        values.forEachIndexed { i, label ->
            val selected = i == index
            val shape = RoundedCornerShape(15.dp)
            Column(Modifier.weight(1f).clip(shape).background(if (selected) Color(0xFF1F3E35) else Tile)
                .then(if (selected) Modifier.border(1.dp, Mint, shape) else Modifier)
                .selectable(selected, role = Role.RadioButton) { onPick(i) }
                .heightIn(min = 48.dp).padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                val color = if (selected) Mint else TextColor
                Copy(label, if (subtitles == null) 13 else 17, color, Bold)
                subtitles?.let { Copy(it[i], 12, if (selected) Mint else Subtle) }
            }
        }
    }
}

@Composable
internal fun Sheet(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.safeDrawingPadding().imePadding().widthIn(max = 480.dp).padding(14.dp)
            .clip(Round).background(Surface).border(1.dp, Border, Round)
            .verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Copy(title, 21, TextColor, Bold, Modifier.weight(1f))
                Link("Close", color = Subtle, onClick = close)
            }
            content()
        }
    }
}

@Composable
internal fun Amount(label: String, value: String, change: (String) -> Unit) {
    OutlinedTextField(value, { if (it.length <= 9) change(it) }, label = { Text(label) },
        suffix = { Text("MB") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
}

@Composable
internal fun SizePanel(model: Studio) {
    val opts = model.options
    var custom by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    val presets = listOf(3 * MB, 5 * MB, DEFAULT_TARGET)
    val selected = presets.indexOf(opts.target)
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Copy("Size limit", 18, TextColor, Bold, Modifier.weight(1f))
            Link(if (selected < 0) "${mb(opts.target, 3)} MB" else "Custom", Glyph.PENCIL) { custom = true }
        }
        Spacer(Modifier.height(6.dp))
        Choices(listOf("3 MB", "5 MB", "7.5 MB"), selected, listOf("Small", "Balanced", "High")) {
            model.change(opts.copy(target = presets[it]))
        }
        HorizontalDivider(Modifier.padding(top = 18.dp, bottom = 10.dp), color = Border)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { settings = true }
            .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Glyph.SLIDERS, Subtle)
            Column(Modifier.weight(1f)) {
                Copy("Video & audio", 15, TextColor, Bold)
                val resolution = if (opts.maxEdge == 0) "Auto resolution" else "${opts.maxEdge}p"
                val fps = if (opts.fps == 0) "" else " · ${opts.fps} fps"
                val audio = if (opts.audio == Audio.MUTE) "Muted" else "${opts.audio.label} audio"
                Copy("$resolution$fps · $audio", 13)
            }
            Icon(Glyph.ARROW, Subtle, 16)
        }
    }
    if (custom) Sheet("Custom limit", { custom = false }) {
        var input by remember { mutableStateOf(mb(opts.target, 3)) }
        val value = parseMb(input)
        Amount("Maximum file size", input) { input = it }
        Copy("Choose 0.1–9.9 MB. Leave extra room if your chat app re-encodes videos.")
        Action("Apply limit", Glyph.CHECK, Modifier.fillMaxWidth(), enabled = value != null && value in 100_000..9_900_000) {
            model.change(opts.copy(target = value!!))
            custom = false
        }
    }
    if (settings) Sheet("Video & audio", { settings = false }) {
        var draft by remember { mutableStateOf(opts) }
        val edges = listOf(0, 360, 540, 720, 1080)
        val frames = listOf(0, 15, 24, 30)
        Copy("Resolution", 15, TextColor, Bold)
        Choices(listOf("Auto", "360p", "540p", "720p", "1080p"), edges.indexOf(draft.maxEdge)) {
            draft = draft.copy(maxEdge = edges[it])
        }
        Copy("Frame rate", 15, TextColor, Bold)
        Choices(listOf("Auto", "15 fps", "24 fps", "30 fps"), frames.indexOf(draft.fps)) {
            draft = draft.copy(fps = frames[it])
        }
        Copy("Audio", 15, TextColor, Bold)
        Choices(Audio.entries.map { it.label }, draft.audio.ordinal) { draft = draft.copy(audio = Audio.entries[it]) }
        Copy("Auto adapts to clip length and size. Speech uses 48 kbps, music uses 128 kbps. Mute gives all available space to video.")
        Copy("MP4  ·  H.264  ·  AAC", 13, Mint, Bold)
        Action("Apply settings", Glyph.CHECK, Modifier.fillMaxWidth()) { model.change(draft); settings = false }
        TextButton(onClick = { draft = Options(target = opts.target) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Reset to auto")
        }
    }
}

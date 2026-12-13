package dev.aspyro.shrinker

import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val colors = darkColorScheme(primary = Mint, onPrimary = Ink, background = Ink,
    surface = Surface, onSurface = TextColor, onSurfaceVariant = Subtle, outline = Subtle,
    secondary = Blue, secondaryContainer = Tile, primaryContainer = Tile)

@Composable
internal fun Shrinker(studio: Studio, pick: () -> Unit, share: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(studio.entries, studio.showUsage) {
        while (true) {
            now = System.currentTimeMillis()
            delay(10_000)
        }
    }
    val limits = budget(studio.entries, now)
    val source = studio.source
    val output = studio.output
    val progress = studio.progress
    val usage = studio.showUsage
    val back: () -> Unit = {
        when {
            progress != null -> if (progress.label != "Saving copy") studio.cancel()
            usage -> studio.showUsage = false
            output != null -> studio.output = null
            else -> studio.clear()
        }
    }
    BackHandler(enabled = usage || source != null || progress != null, onBack = back)
    MaterialTheme(colorScheme = colors) {
        Box(Modifier.fillMaxSize().background(Ink).safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 540.dp).fillMaxSize().padding(horizontal = 18.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 70.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    if (usage || source != null) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(Surface)
                            .clickable(role = Role.Button, onClick = back).semantics { contentDescription = "Back" },
                            contentAlignment = Alignment.Center) { Icon(Glyph.BACK) }
                    } else {
                        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Mint),
                            contentAlignment = Alignment.Center) { Icon(Glyph.BRAND, Ink, 25) }
                    }
                    val title = when {
                        usage -> "Data usage"
                        output != null -> "Ready to share"
                        source != null -> "Prepare video"
                        else -> "Matrix Shrinker"
                    }
                    Copy(title, 22, TextColor, FontWeight.Bold, Modifier.weight(1f))
                    if (!usage) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(Surface)
                            .clickable(role = Role.Button) { studio.showUsage = true }
                            .semantics { contentDescription = "Data usage" }, contentAlignment = Alignment.Center) {
                            Icon(Glyph.CHART, Mint, 19)
                        }
                    }
                }
                when {
                    usage -> UsageScreen(studio, limits, now)
                    output != null && source != null -> Result(studio, output, source, limits, share)
                    else -> key(source) { Editor(studio, source, limits, pick) }
                }
            }
        }
        progress?.let { Working(it, studio::cancel) }
        studio.error?.let { problem ->
            AlertDialog(onDismissRequest = { studio.error = null }, title = { Text("Couldn’t finish") },
                text = { Text(problem) }, confirmButton = { TextButton({ studio.error = null }) { Text("OK") } })
        }
        if (studio.showConfirmation && studio.pending > 0) {
            Sheet("Did you send it?", { studio.confirm(false) }) {
                Copy("Log ${mb(studio.pending, 3)} MB plus 0.125 MB for a thumbnail if the upload succeeded on Matrix.")
                Action("Yes, log send", Glyph.CHECK, Modifier.fillMaxWidth()) { studio.confirm(true) }
                Action("Skip", Glyph.CLOSE, Modifier.fillMaxWidth(), false) { studio.confirm(false) }
            }
        }
    }
}

@Composable
private fun Choose(pick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(238.dp).clip(Round).background(Color(0xFF112327))
        .border(1.dp, Color(0xFF274749), Round).clickable(role = Role.Button, onClick = pick)) {
        Panorama(Modifier.fillMaxWidth().height(175.dp))
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Action("Choose a video", Glyph.PLUS, Modifier.widthIn(min = 202.dp), onClick = pick)
            Copy("Or share a clip from your gallery", 13, Color(0xFFB8CFCE))
        }
    }
}

@Composable
private fun Editor(model: Studio, clip: Clip?, limits: Budget, pick: () -> Unit) {
    val plan = clip?.let { plan(it.src, model.trim, model.options, limits) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (clip == null) Choose(pick) else {
                Poster(clip, model.trim.start)
                TrimPanel(model, clip, pick)
            }
            SizePanel(model)
            if (limits.cap(model.options.target) < model.options.target) {
                Copy("Available for one clip · ${mb(limits.cap(model.options.target), 3)} MB after thumbnail allowance",
                    14, Peach, Bold)
            }
            Summary(limits) { model.showUsage = true }
            Row(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Glyph.LOCK, Subtle, 14)
                Copy("Processed on this device", 12)
            }
        }
        if (plan != null) {
            Column(Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val detail = when {
                    plan.problem != null -> plan.problem
                    plan.copy -> "Already fits · Keeps the original file and metadata"
                    else -> "${plan.edge}p · ~${plan.fps} fps · ${plan.videoRate / 1000} kbps · " +
                        if (plan.audioRate > 0) "AAC ${plan.audioRate / 1000}k" else "Muted"
                }
                Copy(detail, 13, if (plan.problem != null) Peach else Subtle)
                Action(if (plan.copy) "Use original" else "Shrink to ≤ ${mb(plan.cap, 3)} MB",
                    Glyph.BRAND, Modifier.fillMaxWidth(), enabled = plan.problem == null, onClick = model::prepare)
            }
        }
    }
}

@Composable
private fun Poster(clip: Clip, start: Long = 0) {
    var play by remember(clip) { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().height(190.dp).clip(Round).background(Color.Black)
        .clickable(role = Role.Button) { play = true }.semantics { contentDescription = "Preview video" }) {
        clip.poster?.let {
            Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent,
            .54f to Color.Transparent, 1f to Color.Black.copy(.90f))))
        Box(Modifier.align(Alignment.Center).size(50.dp).clip(CircleShape).background(Color.Black.copy(.54f))
            .border(1.dp, Color.White.copy(.65f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(Glyph.PLAY, Color.White, 22)
        }
        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            Copy(clip.name, 14, Color.White, Bold, lines = 1)
            val s = clip.src
            Copy("${s.width} × ${s.height}  ·  ${clock(s.duration)}  ·  ${mb(s.bytes)} MB", 13, Color.White.copy(.85f))
        }
    }
    if (play) Sheet("Preview", { play = false }) {
        var video by remember { mutableStateOf<VideoView?>(null) }
        AndroidView(factory = { context ->
            VideoView(context).also { view ->
                video = view
                view.setMediaController(MediaController(context))
                view.setVideoPath(clip.file.path)
                view.setOnPreparedListener {
                    if (start > 0) view.seekTo(start.toInt())
                    view.start()
                }
            }
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 420.dp))
        DisposableEffect(clip) { onDispose { video?.stopPlayback() } }
    }
}

@Composable
private fun TrimPanel(model: Studio, clip: Clip, pick: () -> Unit) {
    var edit by remember { mutableStateOf(false) }
    val trim = model.trim
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Link("Trim  ${clock(trim.start)} – ${clock(trim.end)}", Glyph.CUT) { edit = true }
        Link("Change", Glyph.SWAP, Subtle, pick)
    }
    if (edit) Sheet("Trim video", { edit = false }) {
        var selection by remember { mutableStateOf(trim.start.toFloat()..trim.end.toFloat()) }
        val duration = clip.src.duration
        val range = Trim(selection.start.toLong(), selection.endInclusive.toLong().coerceAtMost(duration))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Copy(clock(range.start), 18, Mint, Bold)
            Copy("${clock(range.duration)} selected", 14)
            Copy(clock(range.end), 18, Mint, Bold)
        }
        RangeSlider(value = selection, onValueChange = { selection = it }, valueRange = 0f..duration.toFloat())
        Action("Use selection", Glyph.CHECK, Modifier.fillMaxWidth(), enabled = range.duration >= minOf(1000L, duration)) {
            model.trim = range
            edit = false
        }
        Link("Use full video") { model.trim = Trim(0, duration); edit = false }
    }
}

@Composable
private fun Result(model: Studio, output: Clip, original: Clip, limits: Budget, share: () -> Unit) {
    val bytes = output.src.bytes
    val allowed = bytes <= limits.cap(model.options.target)
    val savings = ((1.0 - bytes.toDouble() / original.src.bytes) * 100).roundToInt()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Poster(output)
        Panel {
            Copy("${mb(bytes, 3)} MB", 34, Mint, Bold)
            Copy(if (savings > 0) "$savings% smaller · ${mb(original.src.bytes)} MB original" else "Within your file size limit")
            HorizontalDivider(Modifier.padding(vertical = 14.dp), color = Border)
            Copy(if (allowed) "MP4 verified · ${mb(bytes + THUMBNAIL, 3)} MB estimated usage"
                else "This file exceeds your remaining data. Update usage or lower the file size.", 14,
                if (allowed) TextColor else Peach, Bold)
            Spacer(Modifier.height(6.dp))
            Copy("If your client offers a file or original quality option, use it to avoid another conversion.", 13)
        }
        Action("Share video", Glyph.SHARE, Modifier.fillMaxWidth(), enabled = allowed, onClick = share)
        Action(if (model.saved) "Saved to Movies" else "Save to gallery",
            if (model.saved) Glyph.CHECK else Glyph.DOWNLOAD, Modifier.fillMaxWidth(), false, !model.saved, model::save)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Link("Edit again", Glyph.PENCIL) { model.output = null }
            Link("New video", Glyph.PLUS) { model.clear() }
        }
        Summary(limits) { model.showUsage = true }
    }
}

@Composable
private fun Working(state: Progress, cancel: () -> Unit) {
    val view = LocalView.current
    DisposableEffect(view) {
        val old = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = old }
    }
    val canCancel = state.label != "Saving copy"
    AlertDialog(onDismissRequest = {}, title = { Text(state.label) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val value = state.fraction
            if (value == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LinearProgressIndicator(progress = { value }, modifier = Modifier.fillMaxWidth())
            if (state.attempt > 0) Copy("Pass ${state.attempt} of up to $MAX_ATTEMPTS" +
                if (value != null) " · ${(value * 100).roundToInt()}%" else "", 14, Mint, Bold)
            Copy("Keep the app open until this finishes.")
        }
    }, confirmButton = { if (canCancel) TextButton(onClick = cancel) { Text("Cancel") } })
}

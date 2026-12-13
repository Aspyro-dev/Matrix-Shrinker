package dev.aspyro.shrinker

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun stamp(ms: Long): String = SimpleDateFormat("dd.MM.yyyy · HH:mm", Locale.ROOT).format(Date(ms))

@Composable
private fun Meter(title: String, remaining: Long, limit: Long, tint: Color, modifier: Modifier) {
    val color = if (remaining < FILE_LIMIT) Peach else tint
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Copy(title, 13)
        Row(verticalAlignment = Alignment.Bottom) {
            Copy(mb(remaining), 21, TextColor, Bold)
            Copy(" MB", 14, Subtle, Bold, Modifier.padding(bottom = 2.dp))
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Border)) {
            Box(Modifier.fillMaxWidth(remaining.toFloat() / limit).fillMaxHeight().clip(CircleShape).background(color))
        }
    }
}

@Composable
internal fun Summary(b: Budget, open: (() -> Unit)? = null) {
    val clickable = if (open == null) Modifier else Modifier.clip(Round).clickable(role = Role.Button, onClick = open)
    Panel(clickable) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Copy("Estimated data left", 16, TextColor, Bold, Modifier.weight(1f))
            Copy("matrix.org Free", 12, Subtle)
            if (open != null) {
                Spacer(Modifier.width(6.dp))
                Icon(Glyph.ARROW, Subtle, 14)
            }
        }
        Spacer(Modifier.height(15.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Meter("24 hours", b.dailyLeft, DAILY_LIMIT, Mint, Modifier.weight(1f))
            Meter("28 days", b.periodLeft, PERIOD_LIMIT, Blue, Modifier.weight(1f))
        }
    }
}

@Composable
internal fun UsageScreen(model: Studio, b: Budget, now: Long) {
    val context = LocalContext.current
    var edit by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Usage?>(null) }
    val current = model.entries.filter { it.at > now - PERIOD }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(15.dp),
        contentPadding = PaddingValues(bottom = 28.dp)) {
        item { Summary(b) }
        item {
            Panel {
                Copy("Matrix.org Free", 18, TextColor, Bold)
                Spacer(Modifier.height(9.dp))
                Copy("10 MB per attachment, 100 MB over 24 hours and 500 MB over 28 days. Both windows roll forward continuously.")
                Spacer(Modifier.height(10.dp))
                Copy("This local estimate includes confirmed sends plus 0.125 MB per thumbnail. Link previews, other uploads and client changes can affect the real totals.")
                b.nextChange?.let { Copy("Next change · ${stamp(it)}", 13, Blue, Bold, Modifier.padding(top = 12.dp)) }
                Spacer(Modifier.height(16.dp))
                Action("Enter account usage", Glyph.PENCIL, Modifier.fillMaxWidth()) { edit = true }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Link("Open Matrix plan", Glyph.OUT) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW,
                                "https://account.matrix.org/account?action=org.matrix.plan_management".toUri()))
                        }.onFailure { model.error = "Open account.matrix.org in a browser and select Plan." }
                    }
                }
            }
        }
        item { Copy("Local history", 19, TextColor, Bold) }
        if (current.isEmpty()) item {
            Copy("No usage recorded yet. Enter your Matrix totals or confirm a send to start tracking.")
        }
        items(current) { event ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Copy(if (event.reading) "Account reading" else "Video + thumbnail", 15, TextColor, Bold)
                    Copy(stamp(event.at), 12)
                    if (event.reading) Copy("${mb(event.daily, 3)} MB / 24 h  ·  ${mb(event.period, 3)} MB / 28 days", 13, Blue)
                    else Copy("${mb(event.period, 3)} MB", 13, Mint)
                }
                Link("Remove", color = Subtle) { removing = event }
            }
            HorizontalDivider(Modifier.padding(top = 12.dp), color = Border)
        }
    }
    if (edit) Sheet("Account usage", { edit = false }) {
        var hours by remember { mutableStateOf("") }
        var days by remember { mutableStateOf("") }
        val daily = parseMb(hours)
        val period = parseMb(days)
        val valid = daily != null && period != null && daily <= period && period <= 10000 * MB
        Copy("Enter the amounts already used from your Matrix Plan page, including any sends logged here.")
        Amount("Used in 24 hours", hours) { hours = it }
        Amount("Used in 28 days", days) { days = it }
        if (daily != null && period != null && daily > period) Copy("28-day usage must include the last 24 hours.", color = Peach)
        Copy("This replaces local history. Without exact upload times each total stays in the estimate for a full window from now. Refresh it anytime.")
        Action("Replace local totals", Glyph.CHECK, Modifier.fillMaxWidth(), enabled = valid) {
            model.replaceUsage(daily!!, period!!)
            edit = false
        }
    }
    removing?.let { event ->
        Sheet("Remove entry?", { removing = null }) {
            Copy("This only corrects your local estimate. It won’t change your Matrix account.")
            Action("Remove entry", Glyph.CLOSE, Modifier.fillMaxWidth()) { model.remove(event); removing = null }
        }
    }
}

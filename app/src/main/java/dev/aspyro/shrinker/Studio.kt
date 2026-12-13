package dev.aspyro.shrinker

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

class Studio(private val app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("studio", 0)
    private val inputs = File(app.cacheDir, "imports").apply { mkdirs() }
    private val outputs = File(app.cacheDir, "exports").apply { mkdirs() }
    private var job: Job? = null

    var options by mutableStateOf(Options(
        target = prefs.getLong("size", DEFAULT_TARGET),
        audio = Audio.entries.getOrNull(prefs.getInt("audio", 0)) ?: Audio.AUTO,
        maxEdge = prefs.getInt("edge", 0), fps = prefs.getInt("fps", 0)
    ))
        private set
    var entries by mutableStateOf(readUsage())
        private set
    var source by mutableStateOf<Clip?>(null)
        internal set
    var output by mutableStateOf<Clip?>(null)
        internal set
    var trim by mutableStateOf(Trim(0, 0))
    var progress by mutableStateOf<Progress?>(null)
        internal set
    var error by mutableStateOf<String?>(null)
    var saved by mutableStateOf(false)
        private set
    var pending by mutableStateOf(prefs.getLong("pending", 0L))
        private set
    var showUsage by mutableStateOf(false)
    var showConfirmation by mutableStateOf(pending > 0)

    init {
        val cutoff = System.currentTimeMillis() - DAY
        listOf(inputs, outputs).forEach { dir ->
            dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
        }
        record(entries)
    }

    private fun readUsage(): List<Usage> {
        val rows = JSONArray(prefs.getString("entries", "[]"))
        return List(rows.length()) { i ->
            val row = rows.getJSONArray(i)
            Usage(row.getLong(0), row.getLong(1), row.getLong(2), row.getBoolean(3))
        }.filter { it.at > System.currentTimeMillis() - PERIOD }
    }

    private fun record(items: List<Usage>) {
        entries = items.filter { it.at > System.currentTimeMillis() - PERIOD }
        val rows = JSONArray()
        entries.forEach { rows.put(JSONArray().put(it.at).put(it.daily).put(it.period).put(it.reading)) }
        prefs.edit { putString("entries", rows.toString()).putLong("pending", pending) }
    }

    fun replaceUsage(day: Long, period: Long) {
        require(day in 0..period && period <= 10000 * MB)
        record(if (period > 0) listOf(Usage(System.currentTimeMillis(), day, period, true)) else emptyList())
    }

    fun remove(item: Usage) = record(entries - item)

    fun beginShare(): Boolean {
        val clip = output ?: return false
        val size = clip.file.length()
        if (size != clip.src.bytes || size !in 1..budget(entries, System.currentTimeMillis()).cap(options.target)) {
            error = "This file is missing or exceeds your available data. Prepare a new copy."
            return false
        }
        pending = size
        prefs.edit { putLong("pending", size) }
        return true
    }

    fun confirm(sent: Boolean) {
        val size = pending
        pending = 0
        showConfirmation = false
        record(if (sent && size > 0) listOf(Usage(System.currentTimeMillis(), size + THUMBNAIL)) + entries else entries)
    }

    fun change(value: Options) {
        options = value
        prefs.edit {
            putLong("size", value.target)
            putInt("audio", value.audio.ordinal)
            putInt("edge", value.maxEdge)
            putInt("fps", value.fps)
        }
    }

    fun open(uri: Uri) {
        if (progress != null) return
        showUsage = false
        work("Reading video", "Can’t read this clip. Try picking it directly from your gallery.") {
            inputs.mkdirs()
            val file = File.createTempFile("clip-", ".video", inputs)
            try {
                val clip = withContext(Dispatchers.IO) { importClip(app, uri, file) }
                source?.file?.delete()
                source = clip
                trim = Trim(0, clip.src.duration)
                output = null
                saved = false
            } finally {
                if (source?.file != file) file.delete()
            }
        }
    }

    fun prepare() {
        val clip = source ?: return
        val limits = budget(entries, System.currentTimeMillis())
        val range = trim
        val opts = options
        work("Preparing video", "Encoding failed. Try a shorter clip, a lower resolution or muted audio.") {
            outputs.mkdirs()
            val file = File(outputs, "Matrix-${UUID.randomUUID().toString().take(12)}.mp4")
            output = exportClip(app, clip, range, opts, limits, file) { progress = it }
            saved = false
        }
    }

    fun save() {
        val file = output?.file ?: return
        work("Saving copy", "Couldn’t save to Movies. Check available storage.") {
            withContext(Dispatchers.IO) { saveToMovies(app, file) }
            saved = true
        }
    }

    private fun work(label: String, failure: String, block: suspend () -> Unit) {
        if (progress != null) return
        error = null
        progress = Progress(label)
        job = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = (e as? UserError)?.message ?: failure
            } finally {
                progress = null
            }
        }
    }

    fun cancel() { job?.cancel() }

    fun clear() {
        output = null
        source?.file?.delete()
        source = null
        saved = false
    }

    override fun onCleared() {
        cancel()
        clear()
    }
}

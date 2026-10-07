package com.textedit.app

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.textedit.app.data.DEFAULT_FONT_SIZE
import com.textedit.app.data.Settings
import com.textedit.app.data.SettingsRepository
import com.textedit.app.editor.CodeEditText
import com.textedit.app.editor.EditorConfig
import com.textedit.app.editor.syntax.Languages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

class EditorTab(val id: Long, val editor: CodeEditText) {
    var uri by mutableStateOf<Uri?>(null)
    var name by mutableStateOf("")
    var location by mutableStateOf<String?>(null)
    var dirty by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var lineEnding = "\n"
    var editCount = 0L

    val isPristine get() = uri == null && !dirty && editor.length() == 0
}

class SearchState {
    var visible by mutableStateOf(false)
    var replaceVisible by mutableStateOf(false)
    var query by mutableStateOf("")
    var replacement by mutableStateOf("")
    var caseSensitive by mutableStateOf(false)
    var regex by mutableStateOf(false)
    var wholeWord by mutableStateOf(false)
    var matchCount by mutableIntStateOf(0)
    var current by mutableIntStateOf(-1)
    var invalid by mutableStateOf(false)

    /** Bumped to ask the search field to take focus (and select its text). */
    var focusRequests by mutableIntStateOf(0)

    internal var ranges = IntArray(0)
}

class Workspace(
    private val activity: ComponentActivity,
    private val settingsRepo: SettingsRepository,
    initialSettings: Settings,
) {
    val tabs = mutableStateListOf<EditorTab>()
    var activeIndex by mutableIntStateOf(0)
        private set
    val active: EditorTab get() = tabs[activeIndex.coerceIn(0, tabs.lastIndex)]

    var settings: Settings = initialSettings
    private var editorConfig: EditorConfig? = null

    val search = SearchState()
    var showSettings by mutableStateOf(false)
    var showGoToLine by mutableStateOf(false)
    var closeRequest by mutableStateOf<EditorTab?>(null)
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    lateinit var launchOpen: () -> Unit
    lateinit var launchSaveAs: (suggestedName: String) -> Unit
    lateinit var launchFontImport: () -> Unit

    /** Bumped when a font was imported so pickers re-read the font list. */
    var fontsChanged by mutableIntStateOf(0)

    private var pendingSaveAs: EditorTab? = null
    private var afterSaveAs: (() -> Unit)? = null
    private var nextId = 1L
    private var searchJob: Job? = null
    private var suppressSearchRefresh = false
    private val scope get() = activity.lifecycleScope
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // -------------------------------------------------------------------------------------
    // Tabs

    fun newTab(activate: Boolean = true): EditorTab {
        val editor = CodeEditText(activity)
        val tab = EditorTab(nextId++, editor)
        tab.name = untitledName()
        editor.onUserEdit = {
            if (Languages.forFileName(tab.name) == null) detectLanguage(tab)
            tab.editCount++
            tab.dirty = true
            if (search.visible && tab === active) scheduleSearchRefresh()
        }
        editor.onZoom = { zoom(it) }
        editorConfig?.let(editor::configure)
        val index = if (tabs.isEmpty()) 0 else activeIndex + 1
        tabs.add(index, tab)
        if (activate) activate(index)
        return tab
    }

    private fun untitledName(): String {
        val used = tabs.map { it.name }.toSet()
        var n = 1
        while ("Untitled Document $n" in used) n++
        return "Untitled Document $n"
    }

    fun activate(index: Int) {
        if (index !in tabs.indices) return
        val previous = tabs.getOrNull(activeIndex)
        if (previous != null && index != activeIndex) previous.editor.clearSearchHighlights()
        activeIndex = index
        if (search.visible) runSearch(fromCaret = true, scroll = false)
    }

    fun cycleTab(delta: Int) {
        if (tabs.size > 1) activate((activeIndex + delta).mod(tabs.size))
    }

    fun requestClose(tab: EditorTab = active) {
        if (tab.dirty) closeRequest = tab else removeTab(tab)
    }

    fun confirmClose(save: Boolean) {
        val tab = closeRequest ?: return
        closeRequest = null
        if (save) save(tab) { removeTab(tab) } else removeTab(tab)
    }

    private fun removeTab(tab: EditorTab) {
        val index = tabs.indexOf(tab)
        if (index < 0) return
        tabs.removeAt(index)
        if (tabs.isEmpty()) {
            activeIndex = 0
            newTab()
            return
        }
        activeIndex = when {
            index < activeIndex -> activeIndex - 1
            else -> activeIndex.coerceAtMost(tabs.lastIndex)
        }
        if (search.visible) runSearch(fromCaret = true, scroll = false)
    }

    /** File name first, then the `#!` line; cheap enough to run on every edit. */
    private fun detectLanguage(tab: EditorTab) {
        tab.editor.language = Languages.detect(tab.name, tab.editor.text)
    }

    fun applyConfig(config: EditorConfig) {
        if (config == editorConfig) return
        editorConfig = config
        tabs.forEach { it.editor.configure(config) }
        if (search.visible) applySearchHighlights()
    }

    // -------------------------------------------------------------------------------------
    // Files

    fun openUri(uri: Uri, persist: Boolean) {
        tabs.indexOfFirst { it.uri == uri }.takeIf { it >= 0 }?.let {
            activate(it)
            return
        }
        if (persist) takePermission(uri)
        val tab = if (active.isPristine) active else newTab()
        load(tab, uri)
    }

    fun handleIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW && intent?.action != Intent.ACTION_EDIT) return
        val uri = intent.data ?: return
        openUri(uri, persist = true)
    }

    private fun takePermission(uri: Uri) {
        val resolver = activity.contentResolver
        runCatching {
            resolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }.recoverCatching {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private class Loaded(val text: String, val lineEnding: String, val name: String, val location: String?)

    private fun load(tab: EditorTab, uri: Uri, onFailure: (() -> Unit)? = null) {
        tab.loading = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { read(uri) } }
            tab.loading = false
            result.onSuccess { loaded ->
                tab.uri = uri
                tab.name = loaded.name
                tab.location = loaded.location
                tab.lineEnding = loaded.lineEnding
                tab.editor.setDocument(loaded.text)
                detectLanguage(tab)
                tab.dirty = false
                if (search.visible && tab === active) runSearch(fromCaret = true, scroll = false)
            }.onFailure {
                messages.tryEmit("Could not open file: ${it.message ?: it.javaClass.simpleName}")
                onFailure?.invoke()
            }
        }
    }

    private fun read(uri: Uri): Loaded {
        val bytes = activity.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("the file could not be read")
        val head = bytes.size.coerceAtMost(8192)
        for (i in 0 until head) if (bytes[i] == 0.toByte()) error("this looks like a binary file")
        var text = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            String(bytes, Charsets.ISO_8859_1)
        }
        if (text.startsWith('﻿')) text = text.substring(1)
        val lineEnding = if (text.contains("\r\n")) "\r\n" else "\n"
        if (lineEnding != "\n") text = text.replace("\r\n", "\n")
        return Loaded(text, lineEnding, displayName(uri), locationOf(uri))
    }

    private fun displayName(uri: Uri): String {
        runCatching {
            activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.let { return it }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Document"
    }

    /** A human readable folder for files on shared storage ("Documents/notes"), when it can be derived. */
    private fun locationOf(uri: Uri): String? = runCatching {
        if (!DocumentsContract.isDocumentUri(activity, uri)) return null
        val id = DocumentsContract.getDocumentId(uri)
        when (uri.authority) {
            "com.android.externalstorage.documents" -> {
                val volume = id.substringBefore(':')
                val folder = id.substringAfter(':', "").substringBeforeLast('/', "")
                val root = if (volume == "primary") "Internal storage" else volume
                if (folder.isEmpty()) root else "$root/$folder"
            }
            "com.android.providers.downloads.documents" -> "Downloads"
            else -> null
        }
    }.getOrNull()

    fun save(tab: EditorTab = active, then: (() -> Unit)? = null) {
        val uri = tab.uri ?: return saveAs(tab, then)
        val savedAt = tab.editCount
        var text = tab.editor.text.toString()
        if (tab.lineEnding != "\n") text = text.replace("\n", tab.lineEnding)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = activity.contentResolver
                    val out = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
                        ?: resolver.openOutputStream(uri, "w")
                        ?: error("the file could not be opened for writing")
                    out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
            }
            result.onSuccess {
                if (tab.editCount == savedAt) tab.dirty = false
                then?.invoke()
            }.onFailure {
                if (it is SecurityException) {
                    messages.tryEmit("No permission to write “${tab.name}”. Choose where to save it.")
                    saveAs(tab, then)
                } else {
                    messages.tryEmit("Could not save: ${it.message ?: it.javaClass.simpleName}")
                }
            }
        }
    }

    fun saveAs(tab: EditorTab = active, then: (() -> Unit)? = null) {
        pendingSaveAs = tab
        afterSaveAs = then
        val suggested = if (tab.uri == null && !tab.name.contains('.')) "${tab.name}.txt" else tab.name
        launchSaveAs(suggested)
    }

    fun onSaveAsResult(uri: Uri?) {
        val tab = pendingSaveAs ?: return
        val then = afterSaveAs
        pendingSaveAs = null
        afterSaveAs = null
        if (uri == null || tab !in tabs) return
        takePermission(uri)
        tab.uri = uri
        tab.name = displayName(uri)
        tab.location = locationOf(uri)
        detectLanguage(tab)
        save(tab, then)
    }

    fun print() {
        val tab = active
        Printing.print(activity, tab.name, tab.editor.text.toString(), settings)
    }

    // -------------------------------------------------------------------------------------
    // View options

    fun zoom(direction: Int) {
        val size = settings.fontSize
        val next = when {
            direction == 0 -> DEFAULT_FONT_SIZE
            direction > 0 -> size + 1f
            else -> size - 1f
        }
        settingsRepo.setFontSize(next)
    }

    fun toggleWrap() = settingsRepo.setWrapLines(!settings.wrapLines)

    // -------------------------------------------------------------------------------------
    // Search

    fun openSearch(replace: Boolean) {
        val editor = active.editor
        val s = minOf(editor.selectionStart, editor.selectionEnd)
        val e = maxOf(editor.selectionStart, editor.selectionEnd)
        if (s in 0 until e && e - s < 200) {
            val selected = editor.text.substring(s, e)
            if ('\n' !in selected) search.query = if (search.regex) Pattern.quote(selected) else selected
        }
        search.visible = true
        if (replace) search.replaceVisible = true
        search.focusRequests++
        runSearch(fromCaret = true, scroll = true, anchor = s)
    }

    fun closeSearch() {
        if (!search.visible) return
        search.visible = false
        active.editor.clearSearchHighlights()
        active.editor.requestFocus()
    }

    private fun buildPattern(): Pattern? {
        val q = search.query
        if (q.isEmpty()) return null
        var source = if (search.regex) q else Pattern.quote(q)
        if (search.wholeWord) source = "\\b(?:$source)\\b"
        var flags = Pattern.MULTILINE
        if (!search.caseSensitive) flags = flags or Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
        return try {
            Pattern.compile(source, flags).also { search.invalid = false }
        } catch (_: PatternSyntaxException) {
            search.invalid = true
            null
        }
    }

    /** Recomputes matches; the current match becomes the first one at or after [anchor]. */
    fun runSearch(fromCaret: Boolean, scroll: Boolean, anchor: Int = minOf(active.editor.selectionStart, active.editor.selectionEnd)) {
        val editor = active.editor
        val pattern = buildPattern()
        if (pattern == null) {
            search.ranges = IntArray(0)
            search.matchCount = 0
            search.current = -1
            editor.clearSearchHighlights()
            return
        }
        val ranges = ArrayList<Int>()
        val m = pattern.matcher(editor.text)
        var count = 0
        try {
            while (m.find() && count < MAX_MATCHES) {
                if (m.end() == m.start()) continue
                ranges += m.start()
                ranges += m.end()
                count++
            }
        } catch (_: StackOverflowError) {
            search.invalid = true
        }
        search.ranges = ranges.toIntArray()
        search.matchCount = count
        search.current = when {
            count == 0 -> -1
            !fromCaret -> search.current.coerceIn(0, count - 1)
            else -> (0 until count).firstOrNull { search.ranges[it * 2] >= anchor } ?: 0
        }
        applySearchHighlights()
        if (scroll) revealCurrentMatch()
    }

    private fun scheduleSearchRefresh() {
        if (suppressSearchRefresh) return
        searchJob?.cancel()
        searchJob = scope.launch {
            delay(250)
            runSearch(fromCaret = false, scroll = false)
        }
    }

    private fun applySearchHighlights() {
        active.editor.setSearchHighlights(search.ranges, search.matchCount, search.current)
    }

    private fun revealCurrentMatch() {
        val i = search.current
        if (i < 0) return
        val editor = active.editor
        val start = search.ranges[i * 2]
        val end = search.ranges[i * 2 + 1]
        if (end > editor.length()) return
        editor.setSelection(start, end)
        editor.revealRange(start, end)
    }

    fun findNext(forward: Boolean) {
        if (!search.visible) {
            openSearch(replace = false)
            if (search.query.isEmpty()) return
        }
        if (search.matchCount == 0) runSearch(fromCaret = true, scroll = false)
        if (search.matchCount == 0) return
        search.current = (search.current + if (forward) 1 else -1).mod(search.matchCount)
        applySearchHighlights()
        revealCurrentMatch()
    }

    private fun replacementFor(pattern: Pattern, matched: String): String =
        if (search.regex) pattern.matcher(matched).replaceFirst(search.replacement) else search.replacement

    fun replaceCurrent() {
        val pattern = buildPattern() ?: return
        val i = search.current
        if (i < 0 || i >= search.matchCount) return
        val editor = active.editor
        val start = search.ranges[i * 2]
        val end = search.ranges[i * 2 + 1]
        if (end > editor.length()) return
        val replacement = try {
            replacementFor(pattern, editor.text.substring(start, end))
        } catch (e: Exception) {
            messages.tryEmit("Invalid replacement: ${e.message}")
            return
        }
        suppressSearchRefresh = true
        editor.programmaticEdit { editor.text.replace(start, end, replacement) }
        suppressSearchRefresh = false
        runSearch(fromCaret = true, scroll = true, anchor = start + replacement.length)
    }

    fun replaceAll() {
        val pattern = buildPattern() ?: return
        runSearch(fromCaret = false, scroll = false)
        val count = search.matchCount
        if (count == 0) return
        val editor = active.editor
        val text = editor.text
        suppressSearchRefresh = true
        editor.beginBatchEdit()
        try {
            for (i in count - 1 downTo 0) {
                val start = search.ranges[i * 2]
                val end = search.ranges[i * 2 + 1]
                val replacement = replacementFor(pattern, text.substring(start, end))
                editor.programmaticEdit { text.replace(start, end, replacement) }
            }
        } catch (e: Exception) {
            messages.tryEmit("Invalid replacement: ${e.message}")
        } finally {
            editor.endBatchEdit()
            suppressSearchRefresh = false
        }
        runSearch(fromCaret = true, scroll = false)
        messages.tryEmit(if (count == 1) "Replaced 1 occurrence" else "Replaced $count occurrences")
    }

    // -------------------------------------------------------------------------------------
    // Keyboard shortcuts

    fun handleKey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val ctrl = event.isCtrlPressed
        val shift = event.isShiftPressed
        val alt = event.isAltPressed
        val code = event.keyCode
        // Symbols are matched by the character they produce so non-US layouts work too.
        val char = event.getUnicodeChar(event.metaState and KeyEvent.META_SHIFT_MASK).toChar()

        if (code == KeyEvent.KEYCODE_ESCAPE) {
            return when {
                closeRequest != null || showGoToLine -> false
                showSettings -> { showSettings = false; true }
                search.visible -> { closeSearch(); true }
                else -> false
            }
        }
        if (showSettings) {
            if (ctrl && char == ',') { showSettings = false; return true }
            return false
        }
        if (closeRequest != null || showGoToLine) return false

        if (ctrl && !alt) {
            when (code) {
                KeyEvent.KEYCODE_N, KeyEvent.KEYCODE_T -> { newTab(); return true }
                KeyEvent.KEYCODE_O -> { launchOpen(); return true }
                KeyEvent.KEYCODE_S -> { if (shift) saveAs() else save(); return true }
                KeyEvent.KEYCODE_W -> { requestClose(); return true }
                KeyEvent.KEYCODE_TAB -> { cycleTab(if (shift) -1 else 1); return true }
                KeyEvent.KEYCODE_PAGE_DOWN -> { cycleTab(1); return true }
                KeyEvent.KEYCODE_PAGE_UP -> { cycleTab(-1); return true }
                KeyEvent.KEYCODE_F -> { openSearch(replace = false); return true }
                KeyEvent.KEYCODE_H -> { openSearch(replace = true); return true }
                KeyEvent.KEYCODE_G -> { findNext(forward = !shift); return true }
                KeyEvent.KEYCODE_P -> { print(); return true }
                KeyEvent.KEYCODE_I, KeyEvent.KEYCODE_L -> { showGoToLine = true; return true }
                KeyEvent.KEYCODE_NUMPAD_ADD -> { zoom(1); return true }
                KeyEvent.KEYCODE_RIGHT_BRACKET -> { active.editor.indentLines(); return true }
                KeyEvent.KEYCODE_LEFT_BRACKET -> { active.editor.outdentLines(); return true }
                KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> { zoom(-1); return true }
            }
            when (char) {
                '+', '=' -> { zoom(1); return true }
                '-', '_' -> { zoom(-1); return true }
                '0' -> { zoom(0); return true }
                ',' -> { showSettings = true; return true }
                ']' -> { active.editor.indentLines(); return true }
                '[' -> { active.editor.outdentLines(); return true }
            }
        }
        if (alt && !ctrl) {
            if (code == KeyEvent.KEYCODE_W) { toggleWrap(); return true }
            if (code in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9) {
                val index = code - KeyEvent.KEYCODE_1
                if (index < tabs.size) activate(index)
                return true
            }
        }
        if (code == KeyEvent.KEYCODE_F3 && !ctrl && !alt) {
            findNext(forward = !shift)
            return true
        }
        return false
    }

    // -------------------------------------------------------------------------------------
    // Session: open tabs and unsaved changes survive the process being killed.

    private val sessionDir get() = File(activity.filesDir, "session")

    fun saveSession() {
        val entries = tabs.map { tab ->
            Triple(tab, tab.id, if (tab.dirty) tab.editor.text.toString() else null)
        }
        val json = JSONObject().put("active", activeIndex).put(
            "tabs",
            JSONArray().apply {
                entries.forEach { (tab, id, draft) ->
                    put(
                        JSONObject()
                            .put("uri", tab.uri?.toString())
                            .put("name", tab.name)
                            .put("lineEnding", tab.lineEnding)
                            .put("draft", if (draft != null) "draft_$id.txt" else null),
                    )
                }
            },
        )
        val dir = sessionDir
        ioScope.launch {
            runCatching {
                dir.mkdirs()
                val keep = mutableSetOf("session.json")
                entries.forEach { (_, id, draft) ->
                    if (draft != null) {
                        File(dir, "draft_$id.txt").writeText(draft)
                        keep += "draft_$id.txt"
                    }
                }
                File(dir, "session.json.tmp").apply { writeText(json.toString()) }
                    .renameTo(File(dir, "session.json"))
                dir.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
            }
        }
    }

    /** Recreates the tabs of the last session; returns false when there was none. */
    fun restoreSession(): Boolean {
        val json = runCatching { JSONObject(File(sessionDir, "session.json").readText()) }.getOrNull() ?: return false
        val list = json.optJSONArray("tabs") ?: return false
        for (i in 0 until list.length()) {
            val entry = list.getJSONObject(i)
            val uri = entry.optString("uri").takeIf { it.isNotEmpty() && it != "null" }?.let(Uri::parse)
            val draft = entry.optString("draft").takeIf { it.isNotEmpty() && it != "null" }
                ?.let { File(sessionDir, it) }?.takeIf { it.exists() }
            if (uri == null && draft == null) continue
            val tab = newTab(activate = false)
            tabs.remove(tab)
            tabs.add(tab)
            tab.name = entry.optString("name", tab.name)
            tab.lineEnding = entry.optString("lineEnding", "\n")
            tab.uri = uri
            if (draft != null) {
                tab.loading = true
                scope.launch {
                    val text = withContext(Dispatchers.IO) { runCatching { draft.readText() }.getOrDefault("") }
                    tab.editor.setDocument(text)
                    detectLanguage(tab)
                    tab.loading = false
                    tab.dirty = true
                    if (uri != null) tab.location = withContext(Dispatchers.IO) { locationOf(uri) }
                }
            } else if (uri != null) {
                load(tab, uri, onFailure = { removeTab(tab) })
            }
        }
        if (tabs.isEmpty()) return false
        activeIndex = json.optInt("active", 0).coerceIn(0, tabs.lastIndex)
        return true
    }

    companion object {
        private const val MAX_MATCHES = 10_000
    }
}

package com.textedit.app.editor

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.SuggestionSpan
import android.text.style.TabStopSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import com.textedit.app.editor.syntax.Language
import com.textedit.app.editor.syntax.SyntaxPalette
import com.textedit.app.editor.syntax.Tokens
import java.util.concurrent.Executors
import kotlin.math.roundToInt

data class EditorColors(
    val text: Int,
    val gutterText: Int,
    val gutterActiveText: Int,
    val currentLine: Int,
    val selection: Int,
    val cursor: Int,
    val searchMatch: Int,
    val searchCurrent: Int,
    val scrollbar: Int,
    val syntax: SyntaxPalette,
)

data class EditorConfig(
    val typeface: Typeface,
    val textSizeSp: Float,
    val showLineNumbers: Boolean,
    val highlightCurrentLine: Boolean,
    val spellCheck: Boolean,
    val wrap: Boolean,
    val autoIndent: Boolean,
    val autoClose: Boolean,
    val indentWithTabs: Boolean,
    val tabWidth: Int,
    val syntaxHighlighting: Boolean,
    val colors: EditorColors,
)

private class SyntaxSpan(color: Int) : ForegroundColorSpan(color)
private class SearchSpan(color: Int) : BackgroundColorSpan(color)
private class TabStop(private val px: Int) : TabStopSpan {
    override fun getTabStop() = px
}

/**
 * The text area: a plain [EditText] (so spell checking, IMEs, mouse selection, drag and drop and
 * Ctrl+Z/Ctrl+Shift+Z undo all come from the platform) plus a line-number gutter, current-line
 * highlight, tab handling, auto-indent and syntax colouring.
 */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
class CodeEditText(context: Context) : EditText(context) {

    /** Called for every change to the text that did not come from [setDocument]. */
    var onUserEdit: (() -> Unit)? = null

    /** Ctrl + mouse wheel: +1 to zoom in, -1 to zoom out. */
    var onZoom: ((Int) -> Unit)? = null

    var language: Language? = null
        set(value) {
            if (field === value) return
            field = value
            tokens = null
            clearSyntaxSpans()
            scheduleHighlight(0)
        }

    private var initialized = false
    private var config: EditorConfig? = null
    private var loading = false
    internal val isLoadingDocument get() = loading
    private val autoCloser = AutoCloser(this)

    private var textVersion = 0
    private var tokens: Tokens? = null
    private var tokensVersion = -1
    private var appliedFrom = -1
    private var appliedTo = -1

    private val gutterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.RIGHT }
    private val currentLinePaint = Paint()
    private var gutterWidth = 0
    private var gutterDigits = 0

    // Number of '\n' before nlCacheOffset; lets line numbers avoid rescanning the whole text.
    private var nlCacheOffset = 0
    private var nlCacheCount = 0

    private val highlightRunnable = Runnable { runHighlight() }
    private val applySpansRunnable = Runnable { applyVisibleSpans() }

    init {
        background = null
        gravity = Gravity.TOP or Gravity.START
        isSaveEnabled = false // the text can be megabytes; saving it in the view state would crash
        includeFontPadding = false
        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        inputType = inputTypeFor(spellCheck = false)
        isVerticalScrollBarEnabled = true
        isHorizontalScrollBarEnabled = true
        isScrollbarFadingEnabled = true
        scrollBarSize = dp(6)
        setLineSpacing(0f, 1.15f)
        filters = arrayOf(InputFilter { source, start, end, dest, dstart, _ -> autoIndent(source, start, end, dest, dstart) })
        addTextChangedListener(autoCloser)
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
                if (start < nlCacheOffset) {
                    nlCacheOffset = 0
                    nlCacheCount = 0
                }
            }

            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(s: Editable) {
                textVersion++
                updateGutter(force = false)
                scheduleHighlight(HIGHLIGHT_DELAY_MS)
                if (!loading) onUserEdit?.invoke()
            }
        })
        initialized = true
    }

    /**
     * Selection bounds in text order. `selectionStart` is the selection's anchor, so a selection
     * made backwards (dragging upwards with the mouse or a touch handle) has start > end.
     */
    private val selMin get() = minOf(selectionStart, selectionEnd).coerceAtLeast(0)
    private val selMax get() = maxOf(selectionStart, selectionEnd).coerceAtLeast(0)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()

    private fun inputTypeFor(spellCheck: Boolean): Int {
        var type = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        if (!spellCheck) type = type or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        return type
    }

    // ---------------------------------------------------------------------------------------
    // Configuration

    fun configure(c: EditorConfig) {
        val old = config
        config = c

        autoCloser.enabled = c.autoClose
        if (old?.spellCheck != c.spellCheck) {
            inputType = inputTypeFor(c.spellCheck)
            if (!c.spellCheck) {
                text.getSpans(0, text.length, SuggestionSpan::class.java).forEach(text::removeSpan)
            }
            context.getSystemService(InputMethodManager::class.java)?.restartInput(this)
        }
        // setInputType() resets horizontal scrolling, so this always follows it.
        if (old == null || old.wrap != c.wrap || old.spellCheck != c.spellCheck) {
            setHorizontallyScrolling(!c.wrap)
            if (c.wrap) scrollTo(0, scrollY)
        }

        var metricsChanged = false
        if (old?.typeface != c.typeface) {
            typeface = c.typeface
            gutterPaint.typeface = c.typeface
            metricsChanged = true
        }
        if (old?.textSizeSp != c.textSizeSp) {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, c.textSizeSp)
            metricsChanged = true
        }
        gutterPaint.textSize = textSize

        if (old?.colors != c.colors) applyColors(c.colors)

        if (metricsChanged || old?.tabWidth != c.tabWidth) {
            addTabStops(text)
            forceRelayout()
        }

        if (old == null || old.syntaxHighlighting != c.syntaxHighlighting || old.colors.syntax !== c.colors.syntax) {
            appliedFrom = -1
            if (c.syntaxHighlighting && tokens == null) scheduleHighlight(0) else applyVisibleSpans()
        }

        updateGutter(force = true)
        invalidate()
    }

    private fun applyColors(colors: EditorColors) {
        setTextColor(colors.text)
        highlightColor = colors.selection
        currentLinePaint.color = colors.currentLine
        setTextCursorDrawable(GradientDrawable().apply {
            setColor(colors.cursor)
            setSize(dp(2), 0)
        })
        textSelectHandle?.mutate()?.let { it.setTint(colors.cursor); setTextSelectHandle(it) }
        textSelectHandleLeft?.mutate()?.let { it.setTint(colors.cursor); setTextSelectHandleLeft(it) }
        textSelectHandleRight?.mutate()?.let { it.setTint(colors.cursor); setTextSelectHandleRight(it) }
        val thumb = { GradientDrawable().apply { cornerRadius = dp(3).toFloat(); setColor(colors.scrollbar) } }
        verticalScrollbarThumbDrawable = thumb()
        horizontalScrollbarThumbDrawable = thumb()
        text.getSpans(0, text.length, SearchSpan::class.java).forEach(text::removeSpan)
    }

    /** Layout only picks up changed tab stops when it is rebuilt from scratch. */
    private fun forceRelayout() {
        val add = lineSpacingExtra
        val mult = lineSpacingMultiplier
        setLineSpacing(add + 0.01f, mult)
        setLineSpacing(add, mult)
    }

    private fun addTabStops(text: Spannable) {
        text.getSpans(0, text.length, TabStop::class.java).forEach(text::removeSpan)
        val c = config ?: return
        val width = paint.measureText(" ") * c.tabWidth
        if (width <= 0f) return
        for (i in 1..TAB_STOPS) {
            text.setSpan(TabStop((width * i).roundToInt()), 0, text.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
        }
    }

    // ---------------------------------------------------------------------------------------
    // Document

    /** Replaces the whole text without it counting as an edit. */
    fun setDocument(content: CharSequence) {
        loading = true
        try {
            val sb = SpannableStringBuilder(content)
            addTabStops(sb)
            setText(sb)
        } finally {
            loading = false
        }
        nlCacheOffset = 0
        nlCacheCount = 0
        tokens = null
        scheduleHighlight(0)
        setSelection(0)
        scrollTo(0, 0)
    }

    override fun onTextContextMenuItem(id: Int): Boolean {
        // Pasting with formatting would bring foreign spans (and our own colours) along.
        if (id == android.R.id.paste) return programmaticEdit { super.onTextContextMenuItem(android.R.id.pasteAsPlainText) }
        // Undo/redo must not trigger auto-closing for the characters they restore.
        return programmaticEdit { super.onTextContextMenuItem(id) }
    }

    /** Edits made in [block] (replace, paste, undo…) are not treated as typing. */
    fun <T> programmaticEdit(block: () -> T): T = autoCloser.withoutAutoClose(block)

    /** Ctrl+]: indents every line touched by the selection, keeping the selection. */
    fun indentLines() {
        val s = selMin
        val e = selMax
        val starts = selectedLineStarts()
        val unit = indentUnit(0)
        programmaticEdit { starts.forEach { text.insert(it, unit) } }
        // A selection starting at a line start keeps covering the whole line.
        val newStart = if (s != e && s == starts.last()) s else s + unit.length
        setSelection(newStart, e + unit.length * starts.size)
    }

    /** Ctrl+[: removes one level of indentation from every line touched by the selection. */
    fun outdentLines() = programmaticEdit { unindent() }

    // ---------------------------------------------------------------------------------------
    // Indentation

    private fun indentUnit(column: Int): String {
        val c = config ?: return "\t"
        return if (c.indentWithTabs) "\t" else " ".repeat(c.tabWidth - column % c.tabWidth)
    }

    private fun lineStartOf(offset: Int): Int =
        if (offset <= 0) 0 else TextUtils.lastIndexOf(text, '\n', offset - 1) + 1

    private fun lineEndOf(offset: Int): Int =
        TextUtils.indexOf(text, '\n', offset).let { if (it < 0) text.length else it }

    private fun columnOf(offset: Int): Int {
        val tabWidth = config?.tabWidth ?: 4
        var col = 0
        for (i in lineStartOf(offset) until offset) {
            col = if (text[i] == '\t') (col / tabWidth + 1) * tabWidth else col + 1
        }
        return col
    }

    /** Line starts covered by the selection, last line first. */
    private fun selectedLineStarts(): List<Int> {
        val s = selMin
        var e = selMax
        if (e > s && text[e - 1] == '\n') e--
        val starts = ArrayList<Int>()
        var line = lineStartOf(e)
        val first = lineStartOf(s)
        while (true) {
            starts += line
            if (line <= first) break
            line = lineStartOf(line - 1)
        }
        return starts
    }

    private fun indent() {
        val s = selMin
        val e = selMax
        if (s == e) {
            programmaticEdit { text.replace(s, e, indentUnit(columnOf(s))) }
            return
        }
        val starts = selectedLineStarts()
        val first = starts.last()
        var added = 0
        for (start in starts) {
            val unit = indentUnit(0)
            text.insert(start, unit)
            added += unit.length
        }
        setSelection(first, (e + added).coerceAtMost(text.length))
    }

    private fun unindent() {
        val tabWidth = config?.tabWidth ?: 4
        val s0 = selMin
        val e0 = selMax
        // Removed ranges in original offsets; lines are processed last-first so earlier offsets stay valid.
        val removed = ArrayList<Pair<Int, Int>>()
        for (start in selectedLineStarts()) {
            var n = 0
            if (start < text.length && text[start] == '\t') {
                n = 1
            } else {
                while (n < tabWidth && start + n < text.length && text[start + n] == ' ') n++
            }
            if (n > 0) {
                text.delete(start, start + n)
                removed += start to n
            }
        }
        // The platform's own selection tracking collapses when its start point is deleted,
        // so map the old selection through the deletions explicitly.
        fun map(offset: Int): Int {
            var result = offset
            for ((start, n) in removed) {
                result -= when {
                    offset >= start + n -> n
                    offset > start -> offset - start
                    else -> 0
                }
            }
            return result.coerceIn(0, text.length)
        }
        setSelection(map(s0), map(e0))
    }

    /**
     * Swaps the lines touched by the selection with the line above ([up]) or below, keeping the
     * selection on the moved text. Done as a single replace so it is one undo step.
     */
    fun moveLines(up: Boolean) {
        val s = selMin
        val e = selMax
        val blockStart = lineStartOf(s)
        val lastChar = if (e > s && text[e - 1] == '\n') e - 1 else e
        val blockEnd = lineEndOf(lastChar).coerceAtLeast(blockStart)
        val block = text.substring(blockStart, blockEnd)
        if (up) {
            if (blockStart == 0) return
            val prevStart = lineStartOf(blockStart - 1)
            val prev = text.substring(prevStart, blockStart - 1)
            programmaticEdit { text.replace(prevStart, blockEnd, "$block\n$prev") }
            val shift = blockStart - prevStart
            setSelection(s - shift, e - shift)
        } else {
            if (blockEnd >= text.length) return
            val nextEnd = lineEndOf(blockEnd + 1)
            val next = text.substring(blockEnd + 1, nextEnd)
            programmaticEdit { text.replace(blockStart, nextEnd, "$next\n$block") }
            val shift = nextEnd - blockEnd
            setSelection(s + shift, e + shift)
        }
        bringPointIntoView(if (up) selMin else selMax)
    }

    /** InputFilter: a typed newline carries over the current line's indentation. */
    private fun autoIndent(source: CharSequence, start: Int, end: Int, dest: Spanned, dstart: Int): CharSequence? {
        val c = config ?: return null
        if (!c.autoIndent || loading || autoCloser.isSuspended || end - start != 1 || source[start] != '\n') return null
        val lineStart = if (dstart <= 0) 0 else TextUtils.lastIndexOf(dest, '\n', dstart - 1) + 1
        var i = lineStart
        while (i < dstart && (dest[i] == ' ' || dest[i] == '\t')) i++
        val indent = StringBuilder("\n").append(dest, lineStart, i)

        var j = dstart - 1
        while (j >= i && (dest[j] == ' ' || dest[j] == '\t')) j--
        val triggers = language?.indentTriggers ?: "{[("
        if (j >= i && dest[j] in triggers) indent.append(indentUnit(columnOf(i)))
        return if (indent.length == 1) null else indent
    }

    // ---------------------------------------------------------------------------------------
    // Input

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val plain = !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
        if (event.isAltPressed && !event.isCtrlPressed && !event.isMetaPressed &&
            (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN)
        ) {
            moveLines(up = keyCode == KeyEvent.KEYCODE_DPAD_UP)
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_TAB && plain) {
            if (event.isShiftPressed) unindent() else indent()
            return true
        }
        val handled = super.onKeyDown(keyCode, event)
        // Arrow keys at the edge of the text would otherwise move focus to the toolbar.
        if (!handled && keyCode in NAVIGATION_KEYS) return true
        return handled
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_SCROLL && event.metaState and KeyEvent.META_CTRL_ON != 0) {
            val v = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
            if (v != 0f) {
                onZoom?.invoke(if (v > 0) 1 else -1)
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        if (initialized) invalidate()
    }

    // ---------------------------------------------------------------------------------------
    // Search highlights

    /** [ranges] holds `start, end` pairs; [current] is the index of the focused match or -1. */
    fun setSearchHighlights(ranges: IntArray, count: Int, current: Int) {
        val c = config ?: return
        text.getSpans(0, text.length, SearchSpan::class.java).forEach(text::removeSpan)
        for (i in 0 until count) {
            val s = ranges[i * 2]
            val e = ranges[i * 2 + 1]
            if (e > text.length) break
            val color = if (i == current) c.colors.searchCurrent else c.colors.searchMatch
            text.setSpan(SearchSpan(color), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    fun clearSearchHighlights() {
        text.getSpans(0, text.length, SearchSpan::class.java).forEach(text::removeSpan)
    }

    // ---------------------------------------------------------------------------------------
    // Syntax highlighting

    private fun scheduleHighlight(delay: Long) {
        removeCallbacks(highlightRunnable)
        postDelayed(highlightRunnable, delay)
    }

    private fun runHighlight() {
        val lang = language
        val c = config
        if (lang == null || c == null || !c.syntaxHighlighting || length() > MAX_HIGHLIGHT_CHARS) {
            tokens = null
            clearSyntaxSpans()
            return
        }
        val snapshot = text.toString()
        val version = textVersion
        highlightExecutor.execute {
            val result = runCatching { lang.tokenize(snapshot) }.getOrNull()
            post {
                if (version == textVersion && language === lang) {
                    tokens = result
                    tokensVersion = version
                    appliedFrom = -1
                    applyVisibleSpans()
                }
            }
        }
    }

    private fun clearSyntaxSpans() {
        if (!initialized) return
        text.getSpans(0, text.length, SyntaxSpan::class.java).forEach(text::removeSpan)
        appliedFrom = -1
        appliedTo = -1
    }

    /**
     * Colouring is computed for the whole text but only applied as spans around the visible
     * window, so huge files do not pay for thousands of spans they never show.
     */
    private fun applyVisibleSpans() {
        val c = config ?: return
        val layout = layout ?: return
        val t = tokens
        if (t == null || !c.syntaxHighlighting) {
            clearSyntaxSpans()
            return
        }
        if (tokensVersion != textVersion) return
        val firstLine = layout.getLineForVertical(scrollY)
        val lastLine = layout.getLineForVertical(scrollY + height)
        val visStart = layout.getLineStart(firstLine)
        val visEnd = layout.getLineEnd(lastLine)
        if (appliedFrom in 0..visStart && visEnd <= appliedTo) return

        val margin = maxOf(visEnd - visStart, 4000) * 2
        val from = (visStart - margin).coerceAtLeast(0)
        val to = (visEnd + margin).coerceAtMost(text.length)
        clearSyntaxSpans()
        val palette = c.colors.syntax
        var i = t.firstEndingAfter(from)
        while (i < t.size && t.start(i) < to) {
            val s = t.start(i)
            val e = t.end(i)
            if (e <= text.length) {
                text.setSpan(SyntaxSpan(palette[t.type(i)]), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            i++
        }
        appliedFrom = from
        appliedTo = to
    }

    override fun onScrollChanged(horiz: Int, vert: Int, oldHoriz: Int, oldVert: Int) {
        super.onScrollChanged(horiz, vert, oldHoriz, oldVert)
        if (!initialized || vert == oldVert) return
        removeCallbacks(applySpansRunnable)
        postOnAnimation(applySpansRunnable)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (changed) applyVisibleSpans()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        appliedFrom = -1
        post(applySpansRunnable)
    }

    // ---------------------------------------------------------------------------------------
    // Gutter and current line

    private fun updateGutter(force: Boolean) {
        val c = config ?: return
        val lines = layout?.lineCount ?: 1
        val digits = maxOf(2, lines.toString().length)
        if (!force && digits == gutterDigits) return
        gutterDigits = digits
        gutterWidth = if (c.showLineNumbers) (gutterPaint.measureText("0") * digits).roundToInt() + dp(28) else 0
        val start = if (c.showLineNumbers) gutterWidth else dp(16)
        if (paddingLeft != start || paddingTop != dp(8)) setPadding(start, dp(8), dp(16), dp(24))
    }

    private fun newlinesBefore(offset: Int): Int {
        val t = text
        if (offset < nlCacheOffset / 2) {
            nlCacheOffset = 0
            nlCacheCount = 0
        }
        var n = nlCacheCount
        if (offset >= nlCacheOffset) {
            for (i in nlCacheOffset until offset) if (t[i] == '\n') n++
        } else {
            for (i in offset until nlCacheOffset) if (t[i] == '\n') n--
        }
        nlCacheOffset = offset
        nlCacheCount = n
        return n
    }

    override fun onDraw(canvas: Canvas) {
        val c = config
        val layout = layout
        if (c == null || layout == null) {
            super.onDraw(canvas)
            return
        }
        val top = extendedPaddingTop
        val sel = selectionStart
        val hasCaretOnly = sel >= 0 && sel == selectionEnd
        var activeFirst = -1
        var activeLast = -1
        if (hasCaretOnly) {
            activeFirst = layout.getLineForOffset(lineStartOf(sel))
            activeLast = layout.getLineForOffset(lineEndOf(sel))
        }

        if (c.highlightCurrentLine && hasCaretOnly) {
            canvas.drawRect(
                scrollX.toFloat(),
                (top + layout.getLineTop(activeFirst)).toFloat(),
                (scrollX + width).toFloat(),
                (top + layout.getLineBottom(activeLast)).toFloat(),
                currentLinePaint,
            )
        }

        super.onDraw(canvas)

        if (c.showLineNumbers) {
            val first = layout.getLineForVertical((scrollY - top).coerceAtLeast(0))
            val last = layout.getLineForVertical(scrollY + height - top)
            val x = (scrollX + gutterWidth - dp(14)).toFloat()
            var number = newlinesBefore(layout.getLineStart(first)) + 1
            for (line in first..last) {
                val start = layout.getLineStart(line)
                val logicalStart = start == 0 || text[start - 1] == '\n'
                if (line > first && logicalStart) number++
                if (!logicalStart) continue
                gutterPaint.color = if (line in activeFirst..activeLast) c.colors.gutterActiveText else c.colors.gutterText
                canvas.drawText(number.toString(), x, (top + layout.getLineBaseline(line)).toFloat(), gutterPaint)
            }
        }
    }

    // ---------------------------------------------------------------------------------------

    /** Pixels at the bottom of the view covered by a floating panel; [revealRange] keeps text above it. */
    var obscuredBottom = 0

    /** Scrolls so that `start..end` is visible and not hidden behind [obscuredBottom]. */
    fun revealRange(start: Int, end: Int) {
        val layout = layout ?: return
        val line = layout.getLineForOffset(start)
        val margin = layout.getLineBottom(line) - layout.getLineTop(line)
        val visibleHeight = height - totalPaddingTop - maxOf(totalPaddingBottom, obscuredBottom)
        val maxY = (layout.height + totalPaddingTop + totalPaddingBottom - height).coerceAtLeast(0)
        var y = scrollY
        val top = layout.getLineTop(line)
        val bottom = layout.getLineBottom(layout.getLineForOffset(end))
        if (top < y) y = top - margin
        else if (bottom > y + visibleHeight) y = bottom - visibleHeight + margin
        y = y.coerceIn(0, maxY)

        var x = scrollX
        val visibleWidth = width - totalPaddingLeft - totalPaddingRight
        val left = layout.getPrimaryHorizontal(start).toInt()
        val right = layout.getPrimaryHorizontal(end).toInt()
        if (left < x || right > x + visibleWidth) x = (left - visibleWidth / 3).coerceAtLeast(0)
        scrollTo(x, y)
    }

    /** 1-based line and column of the caret. */
    fun caretPosition(): Pair<Int, Int> {
        val s = selectionStart.coerceAtLeast(0)
        return newlinesBefore(s) + 1 to columnOf(s) + 1
    }

    fun goToLine(line: Int) {
        var offset = 0
        var current = 1
        while (current < line) {
            val nl = TextUtils.indexOf(text, '\n', offset)
            if (nl < 0) break
            offset = nl + 1
            current++
        }
        setSelection(offset)
        bringPointIntoView(offset)
    }

    companion object {
        private const val HIGHLIGHT_DELAY_MS = 150L
        private const val MAX_HIGHLIGHT_CHARS = 3_000_000
        private const val TAB_STOPS = 40
        private val NAVIGATION_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_PAGE_DOWN,
            KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.KEYCODE_MOVE_END,
        )

        // Regexes over long unterminated strings recurse deeply, so the worker gets a big stack.
        private val highlightExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(null, r, "syntax-highlighter", 32L * 1024 * 1024).apply { isDaemon = true }
        }
    }
}

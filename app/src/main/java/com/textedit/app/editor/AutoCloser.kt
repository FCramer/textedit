package com.textedit.app.editor

import android.text.Editable
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import com.textedit.app.editor.syntax.Html
import com.textedit.app.editor.syntax.Latex
import com.textedit.app.editor.syntax.Markdown
import com.textedit.app.editor.syntax.Xml

/** Marks a closing character the editor inserted, so typing it again steps over it. */
private class AutoClosed

/**
 * Auto-closing of brackets, quotes and markup tags.
 *
 * Works on text changes rather than key events: with a physical keyboard, IMEs such as Gboard
 * commit typed characters through the input connection instead of passing key events on. The
 * follow-up edit is posted so it runs after the IME has placed the caret.
 */
internal class AutoCloser(private val editor: CodeEditText) : TextWatcher {
    var enabled = false

    private var suspended = 0
    private var replacedText: String? = null
    private var pairDeletedAt = -1

    /** Runs [block] without auto-closing reacting to the edits it makes. */
    fun <T> withoutAutoClose(block: () -> T): T {
        suspended++
        try {
            return block()
        } finally {
            suspended--
        }
    }

    /** True while the editor itself is editing; such edits must not be auto-indented either. */
    val isSuspended get() = suspended > 0

    private val active get() = enabled && suspended == 0 && !editor.isLoadingDocument

    override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
        replacedText = null
        pairDeletedAt = -1
        if (!active) return
        if (count > 0 && after == 1) replacedText = s.subSequence(start, start + count).toString()
        if (count == 1 && after == 0 && start + 1 < s.length) {
            val closer = PAIRS[s[start]]
            if (closer != null && s[start + 1] == closer && isAutoClosed(s as Spanned, start + 1)) pairDeletedAt = start
        }
    }

    override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
        if (!active) return
        if (pairDeletedAt >= 0 && before == 1 && count == 0) {
            val at = pairDeletedAt
            editor.post { deleteEmptyPairCloser(at) }
            return
        }
        if (count >= 1 && s[start] == '\n' && (start + 1 until start + count).all { s[it] == ' ' || s[it] == '\t' }) {
            // Enter (plus auto-indent) between "{" and "}" puts the closer on its own line.
            editor.post { onNewline(start, count) }
        } else if (count == 1) {
            val typed = s[start]
            val wrapped = replacedText
            editor.post { onTyped(typed, start, wrapped) }
        }
    }

    override fun afterTextChanged(s: Editable) = Unit

    private fun isAutoClosed(text: Spanned, index: Int) =
        text.getSpans(index, index + 1, AutoClosed::class.java).any { text.getSpanStart(it) == index }

    private fun markAutoClosed(text: Editable, index: Int) =
        text.setSpan(AutoClosed(), index, index + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

    private fun caretAt(offset: Int) = editor.selectionStart == offset && editor.selectionEnd == offset

    private fun deleteEmptyPairCloser(at: Int) {
        val text = editor.text
        if (at < text.length && text[at] in CLOSERS && isAutoClosed(text, at) && caretAt(at)) {
            withoutAutoClose { text.delete(at, at + 1) }
        }
    }

    private fun onTyped(c: Char, pos: Int, wrapped: String?) {
        val text = editor.text
        if (pos >= text.length || text[pos] != c || !caretAt(pos + 1)) return

        // Typing a closer (or closing quote) right before one we inserted steps over it.
        if ((c in CLOSERS || c in QUOTES) && pos + 1 < text.length && text[pos + 1] == c && isAutoClosed(text, pos + 1)) {
            withoutAutoClose { text.delete(pos + 1, pos + 2) }
            return
        }

        if (c == '>') {
            closeTag(pos)
            return
        }

        val closer = PAIRS[c] ?: return
        if (!wrapped.isNullOrEmpty()) {
            withoutAutoClose {
                text.insert(pos + 1, wrapped + closer)
                markAutoClosed(text, pos + 1 + wrapped.length)
            }
            editor.setSelection(pos + 1, pos + 1 + wrapped.length)
            return
        }
        if (!shouldPair(text, pos, c)) return
        withoutAutoClose {
            text.insert(pos + 1, closer.toString())
            markAutoClosed(text, pos + 1)
        }
        editor.setSelection(pos + 1)
    }

    private fun shouldPair(text: CharSequence, pos: Int, c: Char): Boolean {
        val next = if (pos + 1 < text.length) text[pos + 1] else '\n'
        val nextOk = next.isWhitespace() || next in CLOSERS || next in ",;:."
        if (c !in QUOTES) return nextOk
        // Quotes: only in code, and not as an apostrophe ("don't") or a closing quote.
        val language = editor.language ?: return false
        if (c != '"' && (language === Markdown || language === Latex)) return false
        val prev = if (pos > 0) text[pos - 1] else ' '
        return nextOk && !prev.isLetterOrDigit() && prev != c && prev != '\\'
    }

    private fun closeTag(pos: Int) {
        val language = editor.language
        if (language !== Html && language !== Xml) return
        val text = editor.text
        val open = TextUtils.lastIndexOf(text, '<', pos - 1)
        if (open < 0) return
        val tag = text.substring(open, pos + 1)
        if (tag.endsWith("/>")) return
        val name = TAG.matchEntire(tag)?.groupValues?.get(1) ?: return
        if (language === Html && name.lowercase() in VOID_ELEMENTS) return
        val closing = "</$name>"
        if (text.length >= pos + 1 + closing.length && text.substring(pos + 1, pos + 1 + closing.length) == closing) return
        withoutAutoClose { text.insert(pos + 1, closing) }
        editor.setSelection(pos + 1)
    }

    private fun onNewline(start: Int, count: Int) {
        val text = editor.text
        val caret = start + count
        if (start == 0 || caret >= text.length || !caretAt(caret)) return
        val opener = text[start - 1]
        val closer = PAIRS[opener] ?: return
        if (opener in QUOTES || text[caret] != closer) return
        val lineStart = TextUtils.lastIndexOf(text, '\n', start - 1) + 1
        var i = lineStart
        while (i < start && (text[i] == ' ' || text[i] == '\t')) i++
        val baseIndent = text.substring(lineStart, i)
        withoutAutoClose { text.insert(caret, "\n" + baseIndent) }
        editor.setSelection(caret)
    }

    companion object {
        private val PAIRS = mapOf('(' to ')', '[' to ']', '{' to '}', '"' to '"', '\'' to '\'', '`' to '`')
        private const val CLOSERS = ")]}"
        private const val QUOTES = "\"'`"
        private val TAG = Regex("<([A-Za-z][\\w:.-]*)(?:\\s[^<>]*)?>")
        private val VOID_ELEMENTS = setOf(
            "area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param",
            "source", "track", "wbr",
        )
    }
}

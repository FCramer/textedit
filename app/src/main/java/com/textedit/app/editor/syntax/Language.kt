package com.textedit.app.editor.syntax

import java.util.regex.Matcher
import java.util.regex.Pattern

enum class TokenType {
    Keyword, String, Comment, Number, Constant, Function, Type, Property, Tag, Attribute, Decorator,
}

/** Tokens packed as `[start, end, type.ordinal]` triples, sorted by start. */
class Tokens(val data: IntArray, val size: Int) {
    fun start(i: Int) = data[i * 3]
    fun end(i: Int) = data[i * 3 + 1]
    fun type(i: Int) = TokenType.entries[data[i * 3 + 2]]

    /** Index of the first token that ends after [offset]. */
    fun firstEndingAfter(offset: Int): Int {
        var lo = 0
        var hi = size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (end(mid) <= offset) lo = mid + 1 else hi = mid
        }
        return lo
    }
}

class TokenSink {
    private var data = IntArray(3 * 256)
    private var size = 0

    fun add(start: Int, end: Int, type: TokenType) {
        if (end <= start) return
        if (size * 3 + 3 > data.size) data = data.copyOf(data.size * 2)
        data[size * 3] = start
        data[size * 3 + 1] = end
        data[size * 3 + 2] = type.ordinal
        size++
    }

    fun build() = Tokens(data, size)
}

interface Language {
    val name: String

    /** Characters that, when they end a line, make the next line indent one level deeper. */
    val indentTriggers: String get() = "{[("

    fun tokenize(text: CharSequence, sink: TokenSink, from: Int = 0, to: Int = text.length)

    fun tokenize(text: CharSequence): Tokens = TokenSink().also { tokenize(text, it) }.build()
}

class Rule(val pattern: String, val type: TokenType?)

/**
 * Scans the text with one alternation of all [rules]; the first rule that matches at a position
 * wins, so comments and strings listed first swallow keywords inside them.
 */
open class RegexLanguage(
    override val name: String,
    private val rules: List<Rule>,
    flags: Int = 0,
) : Language {
    private val groupIndex = IntArray(rules.size)
    private val pattern: Pattern

    init {
        var group = 1
        rules.forEachIndexed { i, r ->
            groupIndex[i] = group
            group += 1 + Pattern.compile(r.pattern).matcher("").groupCount()
        }
        pattern = Pattern.compile(rules.joinToString("|") { "(${it.pattern})" }, flags or Pattern.MULTILINE)
    }

    protected open fun newState(): Any? = null

    /** Lets a language adjust a token's type from context; returning null leaves it uncoloured. */
    protected open fun classify(rule: Int, type: TokenType?, text: CharSequence, m: Matcher, state: Any?): TokenType? = type

    override fun tokenize(text: CharSequence, sink: TokenSink, from: Int, to: Int) {
        val m = pattern.matcher(text)
        m.region(from, to)
        m.useTransparentBounds(true)
        val state = newState()
        while (m.find()) {
            if (m.end() == m.start()) {
                if (m.end() >= to) break
                m.region(m.end() + 1, to)
                continue
            }
            for (i in rules.indices) {
                if (m.start(groupIndex[i]) != -1) {
                    classify(i, rules[i].type, text, m, state)?.let { sink.add(m.start(), m.end(), it) }
                    break
                }
            }
        }
    }
}

internal fun words(vararg w: String) = "\\b(?:${w.joinToString("|")})\\b"

package com.textedit.app.editor.syntax

import java.util.regex.Matcher

private const val DQ_STRING = "\"(?:[^\"\\\\\\n]++|\\\\.)*+\"?"
private const val SQ_STRING = "'(?:[^'\\\\\\n]++|\\\\.)*+'?"
private const val C_NUMBER = "\\b(?:0[xX][0-9a-fA-F_]+|0[bB][01_]+|0[oO][0-7_]+|\\d[\\d_]*(?:\\.[\\d_]*)?(?:[eE][+-]?\\d+)?)n?\\b|\\B\\.\\d+\\b"

object Json : RegexLanguage(
    "JSON",
    listOf(
        Rule("//[^\\n]*", TokenType.Comment),
        Rule("/\\*[\\s\\S]*?(?:\\*/|\\z)", TokenType.Comment),
        Rule("$DQ_STRING(?=\\s*:)", TokenType.Property),
        Rule(DQ_STRING, TokenType.String),
        Rule("-?\\b\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?\\b", TokenType.Number),
        Rule(words("true", "false", "null"), TokenType.Constant),
    ),
)

object Python : RegexLanguage(
    "Python",
    listOf(
        Rule("#[^\\n]*", TokenType.Comment),
        Rule("\\b[rRbBuUfF]{0,2}(?:\"\"\"[\\s\\S]*?(?:\"\"\"|\\z)|'''[\\s\\S]*?(?:'''|\\z))", TokenType.String),
        Rule("\\b[rRbBuUfF]{0,2}(?:$DQ_STRING|$SQ_STRING)", TokenType.String),
        Rule("(?:\"\"\"[\\s\\S]*?(?:\"\"\"|\\z)|'''[\\s\\S]*?(?:'''|\\z))", TokenType.String),
        Rule("$DQ_STRING|$SQ_STRING", TokenType.String),
        Rule("^\\s*@[\\w.]+", TokenType.Decorator),
        Rule("(?<=\\bdef\\s{1,20})[A-Za-z_]\\w*", TokenType.Function),
        Rule("(?<=\\bclass\\s{1,20})[A-Za-z_]\\w*", TokenType.Type),
        Rule(
            words(
                "and", "as", "assert", "async", "await", "break", "case", "class", "continue", "def", "del",
                "elif", "else", "except", "finally", "for", "from", "global", "if", "import", "in", "is",
                "lambda", "match", "nonlocal", "not", "or", "pass", "raise", "return", "try", "type",
                "while", "with", "yield",
            ),
            TokenType.Keyword,
        ),
        Rule(words("True", "False", "None", "self", "cls", "NotImplemented", "Ellipsis", "__\\w+__"), TokenType.Constant),
        Rule(
            words(
                "bool", "bytes", "bytearray", "complex", "dict", "float", "frozenset", "int", "list",
                "object", "set", "str", "tuple", "Exception", "\\w+Error",
            ),
            TokenType.Type,
        ),
        Rule(C_NUMBER + "|\\b\\d+[jJ]\\b", TokenType.Number),
        Rule("[A-Za-z_]\\w*(?=\\s*\\()", TokenType.Function),
    ),
) {
    override val indentTriggers = "{[(:"
}

object JavaScript : RegexLanguage(
    "JavaScript",
    listOf(
        Rule("//[^\\n]*", TokenType.Comment),
        Rule("/\\*[\\s\\S]*?(?:\\*/|\\z)", TokenType.Comment),
        Rule("`(?:[^`\\\\]++|\\\\[\\s\\S])*+`?", TokenType.String),
        Rule("$DQ_STRING|$SQ_STRING", TokenType.String),
        Rule("(?<=\\b(?:class|extends|implements|new|interface|enum|type)\\s{1,20})[A-Za-z_$][\\w$]*", TokenType.Type),
        Rule(
            words(
                "abstract", "as", "async", "await", "break", "case", "catch", "class", "const", "continue",
                "debugger", "declare", "default", "delete", "do", "else", "enum", "export", "extends",
                "finally", "for", "from", "function", "get", "if", "implements", "import", "in",
                "instanceof", "interface", "keyof", "let", "namespace", "new", "of", "private",
                "protected", "public", "readonly", "return", "satisfies", "set", "static", "super",
                "switch", "throw", "try", "type", "typeof", "var", "void", "while", "with", "yield",
            ),
            TokenType.Keyword,
        ),
        Rule(words("true", "false", "null", "undefined", "NaN", "Infinity", "this"), TokenType.Constant),
        Rule(words("string", "number", "boolean", "any", "unknown", "never", "object", "symbol", "bigint"), TokenType.Type),
        Rule(C_NUMBER, TokenType.Number),
        Rule("@[A-Za-z_]\\w*", TokenType.Decorator),
        Rule("[A-Za-z_$][\\w$]*(?=\\s*\\()", TokenType.Function),
        Rule("\\b[A-Z][\\w$]*\\b", TokenType.Type),
    ),
)

object Css : RegexLanguage(
    "CSS",
    listOf(
        Rule("/\\*[\\s\\S]*?(?:\\*/|\\z)", TokenType.Comment),
        Rule("$DQ_STRING|$SQ_STRING", TokenType.String),
        Rule("@[\\w-]+", TokenType.Keyword),
        Rule("\\{", null),
        Rule("\\}", null),
        Rule("!important\\b", TokenType.Keyword),
        Rule("#[\\w-]+|\\.[A-Za-z_-][\\w-]*", TokenType.Type),
        Rule("::?[\\w-]+(?=[^;{}]*\\{)", TokenType.Decorator),
        Rule("-?(?:\\d+\\.?\\d*|\\.\\d+)(?:%|[a-zA-Z]+)?", TokenType.Number),
        Rule("-?[A-Za-z_][\\w-]*(?=\\()", TokenType.Function),
        Rule("-?[A-Za-z_][\\w-]*", TokenType.Property),
    ),
) {
    private class Depth(var value: Int = 0)

    override fun newState(): Any = Depth()

    override fun classify(rule: Int, type: TokenType?, text: CharSequence, m: Matcher, state: Any?): TokenType? {
        val depth = state as Depth
        return when (rule) {
            3 -> { depth.value++; null }
            4 -> { depth.value = maxOf(0, depth.value - 1); null }
            // Inside a block "#abc" is a colour, outside it is an id selector.
            6 -> if (depth.value > 0 && text[m.start()] == '#') TokenType.Number else type
            10 -> {
                // Outside blocks identifiers are element selectors; inside, a name followed by
                // ':' is a property and anything else is a value keyword.
                if (depth.value == 0 || insideSelector(text, m.end())) {
                    TokenType.Tag
                } else {
                    var i = m.end()
                    while (i < text.length && (text[i] == ' ' || text[i] == '\t')) i++
                    if (i < text.length && text[i] == ':') TokenType.Property else TokenType.Constant
                }
            }
            else -> type
        }
    }

    /** Nested rules (SCSS, CSS nesting): a name followed by `{` before `;` or `}` is a selector. */
    private fun insideSelector(text: CharSequence, from: Int): Boolean {
        var i = from
        val limit = minOf(text.length, from + 200)
        while (i < limit) {
            when (text[i]) {
                '{' -> return true
                ';', '}', ':' -> {
                    if (text[i] != ':') return false
                    // "a:hover {" is a selector, "color: red;" is not.
                    var j = i + 1
                    while (j < limit && text[j] != ';' && text[j] != '}' && text[j] != '{') j++
                    return j < limit && text[j] == '{'
                }
            }
            i++
        }
        return false
    }
}

object Html : RegexLanguage(
    "HTML",
    listOf(
        Rule("<!--[\\s\\S]*?(?:-->|\\z)", TokenType.Comment),
        Rule("<!\\[CDATA\\[[\\s\\S]*?(?:]]>|\\z)", TokenType.String),
        Rule("<[!?][^>]*>?", TokenType.Keyword),
        Rule("</?[A-Za-z][\\w:.-]*", TokenType.Tag),
        Rule("/?>", TokenType.Tag),
        Rule("\"[^\"]*\"?|'[^']*'?", TokenType.String),
        Rule("[A-Za-z_:@][\\w:.-]*", TokenType.Attribute),
        Rule("&(?:#\\d+|#x[0-9a-fA-F]+|\\w+);", TokenType.Constant),
    ),
) {
    private class TagState(var inTag: Boolean = false)

    override fun newState(): Any = TagState()

    override fun classify(rule: Int, type: TokenType?, text: CharSequence, m: Matcher, state: Any?): TokenType? {
        val s = state as TagState
        return when (rule) {
            3 -> { s.inTag = true; type }
            4 -> if (s.inTag) { s.inTag = false; type } else null
            5, 6 -> if (s.inTag) type else null
            else -> type
        }
    }

    /** Colours `<script>` and `<style>` bodies with the JavaScript and CSS rules. */
    override fun tokenize(text: CharSequence, sink: TokenSink, from: Int, to: Int) {
        val embedded = Regex("<(script|style)\\b[^>]*>", RegexOption.IGNORE_CASE)
        var pos = from
        while (pos < to) {
            val open = embedded.find(text.subSequence(0, to), pos)
            if (open == null) {
                super.tokenize(text, sink, pos, to)
                return
            }
            val bodyStart = open.range.last + 1
            super.tokenize(text, sink, pos, bodyStart)
            val tag = open.groupValues[1].lowercase()
            val close = Regex("</$tag\\s*>", RegexOption.IGNORE_CASE).find(text.subSequence(0, to), bodyStart)
            val bodyEnd = close?.range?.first ?: to
            (if (tag == "script") JavaScript else Css).tokenize(text, sink, bodyStart, bodyEnd)
            pos = bodyEnd
        }
    }
}

object Languages {
    val all: List<Language> = listOf(Css, Html, JavaScript, Json, Python)

    fun forFileName(name: String?): Language? {
        val ext = name?.substringAfterLast('.', "")?.lowercase() ?: return null
        return when (ext) {
            "json", "jsonc", "json5", "geojson", "webmanifest" -> Json
            "py", "pyw", "pyi" -> Python
            "js", "mjs", "cjs", "jsx", "ts", "mts", "cts", "tsx" -> JavaScript
            "html", "htm", "xhtml", "xml", "svg", "vue", "plist" -> Html
            "css", "scss", "less" -> Css
            else -> null
        }
    }
}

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

/** Tags, attributes, comments and entities; shared by HTML and XML. */
open class Markup(name: String) : RegexLanguage(
    name,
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

}

object Xml : Markup("XML")

object Html : Markup("HTML") {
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

private const val C_FAMILY_NUMBER =
    "\\b(?:0[xX][0-9a-fA-F']+|0[bB][01']+|\\d[\\d']*(?:\\.[\\d']*)?(?:[eE][+-]?\\d+)?)[uUlLfFdD]*\\b|\\B\\.\\d+(?:[eE][+-]?\\d+)?[fFdD]?\\b"

object Java : RegexLanguage(
    "Java",
    listOf(
        Rule("//[^\\n]*", TokenType.Comment),
        Rule("/\\*[\\s\\S]*?(?:\\*/|\\z)", TokenType.Comment),
        Rule("\"\"\"[\\s\\S]*?(?:\"\"\"|\\z)", TokenType.String),
        Rule("$DQ_STRING|$SQ_STRING", TokenType.String),
        Rule("@[A-Za-z_][\\w.]*", TokenType.Decorator),
        Rule("(?<=\\b(?:class|interface|enum|record|extends|implements|new|throws)\\s{1,20})[A-Za-z_$][\\w$]*", TokenType.Type),
        Rule(
            words(
                "abstract", "assert", "break", "case", "catch", "class", "const", "continue", "default",
                "do", "else", "enum", "exports", "extends", "final", "finally", "for", "goto", "if",
                "implements", "import", "instanceof", "interface", "module", "native", "new", "non-sealed",
                "package", "permits", "private", "protected", "public", "record", "requires", "return",
                "sealed", "static", "strictfp", "super", "switch", "synchronized", "throw", "throws",
                "transient", "try", "var", "volatile", "when", "while", "yield",
            ),
            TokenType.Keyword,
        ),
        Rule(words("true", "false", "null", "this"), TokenType.Constant),
        Rule(words("boolean", "byte", "char", "double", "float", "int", "long", "short", "void"), TokenType.Type),
        Rule(C_FAMILY_NUMBER, TokenType.Number),
        Rule("\\b[A-Z][A-Z0-9_]{2,}\\b", TokenType.Constant),
        Rule("[A-Za-z_$][\\w$]*(?=\\s*\\()", TokenType.Function),
        Rule("\\b[A-Z][\\w$]*\\b", TokenType.Type),
    ),
)

object CFamily : RegexLanguage(
    "C/C++",
    listOf(
        Rule("//[^\\n]*", TokenType.Comment),
        Rule("/\\*[\\s\\S]*?(?:\\*/|\\z)", TokenType.Comment),
        Rule("(?<=#\\s{0,8}include\\s{0,8})<[^>\\n]*>?", TokenType.String),
        Rule("\\b(?:u8|[uUL])?R\"(?<rawDelim>[^(\\s]{0,16})\\([\\s\\S]*?(?:\\)\\k<rawDelim>\"|\\z)", TokenType.String),
        Rule("\\b(?:u8|[uUL])?(?:$DQ_STRING|$SQ_STRING)", TokenType.String),
        Rule("$DQ_STRING|$SQ_STRING", TokenType.String),
        Rule("^\\s*#\\s*[A-Za-z_]\\w*", TokenType.Decorator),
        Rule("(?<=\\b(?:class|struct|union|enum|typename|namespace)\\s{1,20})[A-Za-z_]\\w*", TokenType.Type),
        Rule(
            words(
                "alignas", "alignof", "asm", "auto", "break", "case", "catch", "class", "co_await",
                "co_return", "co_yield", "concept", "const", "consteval", "constexpr", "constinit",
                "const_cast", "continue", "decltype", "default", "delete", "do", "dynamic_cast", "else",
                "enum", "explicit", "export", "extern", "final", "for", "friend", "goto", "if", "inline",
                "mutable", "namespace", "new", "noexcept", "operator", "override", "private", "protected",
                "public", "register", "reinterpret_cast", "requires", "restrict", "return", "sizeof",
                "static", "static_assert", "static_cast", "struct", "switch", "template", "thread_local",
                "throw", "try", "typedef", "typeid", "typename", "union", "using", "virtual", "volatile",
                "while", "_Atomic", "_Generic", "_Noreturn", "_Static_assert", "_Thread_local",
            ),
            TokenType.Keyword,
        ),
        Rule(words("true", "false", "nullptr", "NULL", "this", "stdin", "stdout", "stderr"), TokenType.Constant),
        Rule(
            words(
                "bool", "char", "char8_t", "char16_t", "char32_t", "double", "float", "int", "long",
                "short", "signed", "unsigned", "void", "wchar_t", "_Bool", "_Complex", "size_t",
                "ssize_t", "ptrdiff_t", "[a-z][a-z0-9_]*_t", "FILE", "std",
            ),
            TokenType.Type,
        ),
        Rule(C_FAMILY_NUMBER, TokenType.Number),
        Rule("\\b[A-Z][A-Z0-9_]{2,}\\b", TokenType.Constant),
        Rule("[A-Za-z_]\\w*(?=\\s*\\()", TokenType.Function),
    ),
)

object Bash : RegexLanguage(
    "Bash",
    listOf(
        Rule("(?<![\\w$#{}\\\\])#[^\\n]*", TokenType.Comment),
        Rule("\\$'(?:[^'\\\\]++|\\\\[\\s\\S])*+'?", TokenType.String),
        Rule("\"(?:[^\"\\\\]++|\\\\[\\s\\S])*+\"?", TokenType.String),
        Rule("'[^']*+'?", TokenType.String),
        Rule("\\$(?:\\{[^}\\n]*\\}?|[A-Za-z_]\\w*|[0-9@*#?$!-])", TokenType.Property),
        Rule("(?<=^|[\\s;&|(])(?:function\\s+)?[A-Za-z_][\\w.-]*(?=\\s*\\(\\s*\\))", TokenType.Function),
        Rule(
            "(?<![\\w.-])(?:if|then|else|elif|fi|case|esac|for|select|while|until|do|done|in|function|time|coproc)(?![\\w.-])",
            TokenType.Keyword,
        ),
        Rule(
            "(?<![\\w.-])(?:alias|bg|bind|break|builtin|caller|cd|command|compgen|complete|continue|declare|" +
                "dirs|disown|echo|enable|eval|exec|exit|export|false|fc|fg|getopts|hash|help|history|jobs|kill|" +
                "let|local|logout|mapfile|popd|printf|pushd|pwd|read|readarray|readonly|return|set|shift|shopt|" +
                "source|suspend|test|times|trap|true|type|typeset|ulimit|umask|unalias|unset|wait)(?![\\w.-])",
            TokenType.Function,
        ),
        Rule("(?<=\\s)--?[A-Za-z][\\w-]*", TokenType.Attribute),
        Rule("(?<![\\w.-])\\d+(?![\\w.-])", TokenType.Number),
    ),
)

object Markdown : RegexLanguage(
    "Markdown",
    listOf(
        Rule("<!--[\\s\\S]*?(?:-->|\\z)", TokenType.Comment),
        Rule("^ {0,3}#{1,6}(?:[ \\t][^\\n]*)?$", TokenType.Keyword),
        Rule("^[^\\n]+\\n {0,3}(?:=+|-+)[ \\t]*$", TokenType.Keyword),
        Rule("^ {0,3}>[^\\n]*", TokenType.Comment),
        Rule("^ {0,3}(?:(?:-[ \\t]*){3,}|(?:\\*[ \\t]*){3,}|(?:_[ \\t]*){3,})$", TokenType.Comment),
        Rule("^[ \\t]*(?:[-*+]|\\d{1,9}[.)])(?=[ \\t])(?:[ \\t]+\\[[ xX]\\])?", TokenType.Tag),
        Rule("``[^\\n]+?``|`[^`\\n]+`", TokenType.String),
        Rule("!?\\[[^\\]\\n]*\\](?:\\([^)\\n]*\\)|\\[[^\\]\\n]*\\])", TokenType.Function),
        Rule("^ {0,3}\\[[^\\]\\n]+\\]:[^\\n]*", TokenType.Function),
        Rule("<(?:https?|mailto|ftp):[^>\\s]+>|\\bhttps?://[^\\s<>)\\]]+", TokenType.Function),
        Rule("\\*\\*(?=\\S)[^\\n]*?\\S\\*\\*|__(?=\\S)[^\\n]*?\\S__", TokenType.Type),
        Rule("(?<![*\\w])\\*(?=[^*\\s])[^*\\n]*?[^*\\s]?\\*(?![*\\w])|(?<![_\\w])_(?=[^_\\s])[^_\\n]*?_(?![_\\w])", TokenType.Constant),
        Rule("~~(?=\\S)[^\\n]*?~~", TokenType.Comment),
        Rule("&(?:#\\d+|#x[0-9a-fA-F]+|\\w+);", TokenType.Constant),
    ),
) {
    private val fenceOpen = Regex("^ {0,3}(`{3,}|~{3,})[ \\t]*([^\\s`]*)[^\\n]*$", RegexOption.MULTILINE)

    /** Fenced code blocks are coloured with the language named after the fence, when it is known. */
    override fun tokenize(text: CharSequence, sink: TokenSink, from: Int, to: Int) {
        val region = text.subSequence(0, to)
        var pos = from
        while (pos < to) {
            val open = fenceOpen.find(region, pos)
            if (open == null) {
                super.tokenize(text, sink, pos, to)
                return
            }
            super.tokenize(text, sink, pos, open.range.first)
            sink.add(open.range.first, open.range.last + 1, TokenType.Comment)
            val fence = open.groupValues[1]
            val bodyStart = (open.range.last + 2).coerceAtMost(to)
            val close = Regex("^ {0,3}${Regex.escape(fence)}${fence[0]}*[ \\t]*$", RegexOption.MULTILINE).find(region, bodyStart)
            val bodyEnd = close?.range?.first ?: to
            val language = Languages.forFenceInfo(open.groupValues[2])
            if (language != null && language !== this) {
                language.tokenize(text, sink, bodyStart, bodyEnd)
            } else {
                sink.add(bodyStart, bodyEnd, TokenType.String)
            }
            if (close == null) return
            sink.add(close.range.first, close.range.last + 1, TokenType.Comment)
            pos = close.range.last + 1
        }
    }
}

object Latex : RegexLanguage(
    "LaTeX",
    listOf(
        Rule("(?<!\\\\)%[^\\n]*", TokenType.Comment),
        Rule("\\$\\$[\\s\\S]*?(?:\\$\\$|\\z)", TokenType.String),
        Rule("\\\\\\[[\\s\\S]*?(?:\\\\\\]|\\z)", TokenType.String),
        Rule("\\\\\\([\\s\\S]*?(?:\\\\\\)|\\z)", TokenType.String),
        Rule("\\$(?:[^$\\\\\\n]++|\\\\.)+\\$", TokenType.String),
        Rule("\\\\(?:begin|end)\\b", TokenType.Keyword),
        Rule("(?<=\\\\(?:begin|end)\\s{0,8}\\{)[^}\\n]+", TokenType.Type),
        Rule(
            "\\\\(?:part|chapter|section|subsection|subsubsection|paragraph|subparagraph|" +
                "documentclass|usepackage|RequirePackage|newcommand|renewcommand|providecommand|" +
                "newenvironment|renewenvironment|def|let|input|include|includeonly|title|author|date|" +
                "maketitle|tableofcontents|item|caption|label|ref|eqref|pageref|cite|footnote|" +
                "if\\w*|else|fi|newif)\\b\\*?",
            TokenType.Keyword,
        ),
        Rule("\\\\[A-Za-z@]+\\*?", TokenType.Function),
        Rule("\\\\[^A-Za-z@\\s]", TokenType.Constant),
        Rule("(?<=\\\\[A-Za-z@]{1,40}\\*?)\\[[^\\]\\[\\n{}]*\\]", TokenType.Attribute),
        Rule("[&~]", TokenType.Constant),
        Rule("\\b\\d+(?:\\.\\d+)?(?:pt|em|ex|cm|mm|in|bp|pc|sp|mu|\\\\\\w+)?\\b", TokenType.Number),
    ),
)

object Languages {
    val all: List<Language> = listOf(Bash, CFamily, Css, Html, Java, JavaScript, Json, Latex, Markdown, Python, Xml)

    private val bashFileNames = setOf(
        ".bashrc", ".bash_profile", ".bash_login", ".bash_logout", ".bash_aliases", ".profile",
        ".zshrc", ".zshenv", ".zprofile", ".zlogin", "PKGBUILD", "APKBUILD",
    )

    private val fenceAliases = mapOf(
        "python" to "py", "python3" to "py", "javascript" to "js", "node" to "js", "typescript" to "ts",
        "shell" to "sh", "bash" to "sh", "zsh" to "sh", "console" to "sh", "shellsession" to "sh",
        "c++" to "cpp", "markdown" to "md", "latex" to "tex",
    )

    fun forFileName(name: String?): Language? {
        if (name == null) return null
        if (name in bashFileNames) return Bash
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "json", "jsonc", "json5", "geojson", "webmanifest" -> Json
            "py", "pyw", "pyi" -> Python
            "js", "mjs", "cjs", "jsx", "ts", "mts", "cts", "tsx" -> JavaScript
            "html", "htm", "xhtml", "vue" -> Html
            "xml", "svg", "plist", "xsd", "xsl", "xslt", "rss", "atom", "kml", "gpx", "csproj", "iml", "pom", "xaml", "fxml" -> Xml
            "css", "scss", "less" -> Css
            "md", "markdown", "mdown", "mkd", "mdx" -> Markdown
            "sh", "bash", "zsh", "ksh", "ebuild", "bashrc", "zshrc" -> Bash
            "java" -> Java
            "tex", "latex", "ltx", "sty", "cls", "dtx", "ins", "bbx", "cbx" -> Latex
            "c", "h", "cpp", "cc", "cxx", "c++", "hpp", "hh", "hxx", "h++", "ipp", "inl", "ino", "cu", "cuh", "m", "mm" -> CFamily
            else -> null
        }
    }

    /** Picks a language from the file name, falling back to the script's `#!` line. */
    fun detect(name: String?, text: CharSequence): Language? = forFileName(name) ?: forShebang(text)

    /**
     * The language named by a shebang such as `#!/bin/bash`, `#!/usr/bin/env python3` or
     * `#!/usr/bin/env -S node --flag`.
     */
    fun forShebang(text: CharSequence): Language? {
        if (text.length < 3 || text[0] != '#' || text[1] != '!') return null
        var end = 2
        while (end < text.length && end < 256 && text[end] != '\n') end++
        val parts = text.subSequence(2, end).trim().split(Regex("\\s+"))
        var interpreter = parts.firstOrNull()?.substringAfterLast('/') ?: return null
        if (interpreter == "env") {
            interpreter = parts.drop(1).firstOrNull { !it.startsWith("-") && '=' !in it } ?: return null
        }
        return when {
            interpreter in setOf("sh", "bash", "zsh", "ksh", "mksh", "dash", "ash", "busybox") -> Bash
            interpreter.startsWith("python") || interpreter == "pypy" || interpreter == "pypy3" -> Python
            interpreter in setOf("node", "nodejs", "deno", "bun", "ts-node", "tsx") -> JavaScript
            else -> null
        }
    }

    /** The language for a Markdown fence info string such as "python" or "c++". */
    fun forFenceInfo(info: String): Language? {
        val key = info.lowercase().removePrefix("{").removePrefix(".").removeSuffix("}")
        if (key.isEmpty()) return null
        return forFileName("x." + (fenceAliases[key] ?: key))
    }
}

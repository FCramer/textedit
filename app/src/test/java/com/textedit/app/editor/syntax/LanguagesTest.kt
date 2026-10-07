package com.textedit.app.editor.syntax

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class LanguagesTest {
    /** Maps each coloured snippet to its token type, e.g. "def" -> Keyword. */
    private fun colours(language: Language, text: String): Map<String, TokenType> {
        val tokens = language.tokenize(text)
        return (0 until tokens.size).associate { text.substring(tokens.start(it), tokens.end(it)) to tokens.type(it) }
    }

    private fun assertToken(map: Map<String, TokenType>, snippet: String, type: TokenType) =
        assertEquals("colour of `$snippet` in $map", type, map[snippet])

    @Test
    fun bash() {
        val c = colours(
            Bash,
            """
            #!/bin/bash
            greet() {
              local name="${'$'}{1:-world}"  # default
              if [ -n "${'$'}name" ]; then echo 'hi' --verbose; fi
              echo ${'$'}# ${'$'}HOME 42
            }
            """.trimIndent(),
        )
        assertToken(c, "#!/bin/bash", TokenType.Comment)
        assertToken(c, "greet", TokenType.Function)
        assertToken(c, "local", TokenType.Function)
        assertToken(c, "\"\${1:-world}\"", TokenType.String)
        assertToken(c, "# default", TokenType.Comment)
        assertToken(c, "if", TokenType.Keyword)
        assertToken(c, "'hi'", TokenType.String)
        assertToken(c, "--verbose", TokenType.Attribute)
        assertToken(c, "$#", TokenType.Property)
        assertToken(c, "\$HOME", TokenType.Property)
        assertToken(c, "42", TokenType.Number)
    }

    @Test
    fun java() {
        val c = colours(
            Java,
            """
            @Override
            public final class Foo extends Bar {
                static final int MAX_SIZE = 0x1F; // limit
                String s = "a\"b"; char ch = 'x';
                void run() { System.out.println(null); }
            }
            """.trimIndent(),
        )
        assertToken(c, "@Override", TokenType.Decorator)
        assertToken(c, "public", TokenType.Keyword)
        assertToken(c, "Foo", TokenType.Type)
        assertToken(c, "Bar", TokenType.Type)
        assertToken(c, "int", TokenType.Type)
        assertToken(c, "MAX_SIZE", TokenType.Constant)
        assertToken(c, "0x1F", TokenType.Number)
        assertToken(c, "// limit", TokenType.Comment)
        assertToken(c, "\"a\\\"b\"", TokenType.String)
        assertToken(c, "'x'", TokenType.String)
        assertToken(c, "println", TokenType.Function)
        assertToken(c, "null", TokenType.Constant)
    }

    @Test
    fun cFamily() {
        val c = colours(
            CFamily,
            """
            #include <stdio.h>
            #define BUF_LEN 64
            /* block */
            template <typename T> struct Box { T value; };
            int main(void) { uint32_t n = 10u; auto s = R"x(raw "text")x"; printf("%d\n", n); return nullptr == 0; }
            """.trimIndent(),
        )
        assertToken(c, "#include", TokenType.Decorator)
        assertToken(c, "<stdio.h>", TokenType.String)
        assertToken(c, "BUF_LEN", TokenType.Constant)
        assertToken(c, "/* block */", TokenType.Comment)
        assertToken(c, "template", TokenType.Keyword)
        assertToken(c, "Box", TokenType.Type)
        assertToken(c, "uint32_t", TokenType.Type)
        assertToken(c, "10u", TokenType.Number)
        assertToken(c, "R\"x(raw \"text\")x\"", TokenType.String)
        assertToken(c, "printf", TokenType.Function)
        assertToken(c, "nullptr", TokenType.Constant)
    }

    @Test
    fun xml() {
        val c = colours(Xml, """<?xml version="1.0"?><!-- c --><root a="1">x &amp; y</root>""")
        assertToken(c, "<?xml version=\"1.0\"?>", TokenType.Keyword)
        assertToken(c, "<!-- c -->", TokenType.Comment)
        assertToken(c, "<root", TokenType.Tag)
        assertToken(c, "a", TokenType.Attribute)
        assertToken(c, "\"1\"", TokenType.String)
        assertToken(c, "&amp;", TokenType.Constant)
        assertToken(c, "</root", TokenType.Tag)
    }

    @Test
    fun markdown() {
        val text = """
            # Title

            Some **bold**, *italic* and `code` with a [link](https://x.org).

            - [x] done
            > quote

            ```python
            def f(): return None
            ```
        """.trimIndent()
        val c = colours(Markdown, text)
        assertToken(c, "# Title", TokenType.Keyword)
        assertToken(c, "**bold**", TokenType.Type)
        assertToken(c, "*italic*", TokenType.Constant)
        assertToken(c, "`code`", TokenType.String)
        assertToken(c, "[link](https://x.org)", TokenType.Function)
        assertToken(c, "- [x]", TokenType.Tag)
        assertToken(c, "> quote", TokenType.Comment)
        assertToken(c, "```python", TokenType.Comment)
        assertToken(c, "def", TokenType.Keyword)
        assertToken(c, "None", TokenType.Constant)
    }

    @Test
    fun fileNames() {
        assertSame(Markdown, Languages.forFileName("README.md"))
        assertSame(Bash, Languages.forFileName("build.sh"))
        assertSame(Bash, Languages.forFileName(".bashrc"))
        assertSame(Xml, Languages.forFileName("AndroidManifest.xml"))
        assertSame(Html, Languages.forFileName("index.html"))
        assertSame(Java, Languages.forFileName("Main.java"))
        assertSame(CFamily, Languages.forFileName("main.c"))
        assertSame(CFamily, Languages.forFileName("widget.hpp"))
        assertSame(JavaScript, Languages.forFenceInfo("typescript"))
    }

    @Test
    fun latex() {
        val c = colours(
            Latex,
            """
            \documentclass[11pt]{article}
            \section*{Intro} % a comment
            Costs 5\% and ${'$'}a^2 + b^2${'$'} inline.
            \begin{equation}
              \frac{1}{2} \\
            \end{equation}
            \vspace{2em}
            """.trimIndent(),
        )
        assertToken(c, "\\documentclass", TokenType.Keyword)
        assertToken(c, "[11pt]", TokenType.Attribute)
        assertToken(c, "\\section*", TokenType.Keyword)
        assertToken(c, "% a comment", TokenType.Comment)
        assertToken(c, "\\%", TokenType.Constant)
        assertToken(c, "${'$'}a^2 + b^2${'$'}", TokenType.String)
        assertToken(c, "\\begin", TokenType.Keyword)
        assertToken(c, "equation", TokenType.Type)
        assertToken(c, "\\frac", TokenType.Function)
        assertToken(c, "\\\\", TokenType.Constant)
        assertToken(c, "2em", TokenType.Number)
        assertSame(Latex, Languages.forFileName("thesis.tex"))
        assertSame(Latex, Languages.forFenceInfo("latex"))
    }

    @Test
    fun shebangs() {
        assertSame(Bash, Languages.forShebang("#!/bin/bash\necho hi"))
        assertSame(Bash, Languages.forShebang("#!/bin/sh"))
        assertSame(Bash, Languages.forShebang("#! /usr/bin/env zsh\n"))
        assertSame(Bash, Languages.forShebang("#!/usr/bin/env -S bash -euo pipefail\n"))
        assertSame(Python, Languages.forShebang("#!/usr/bin/env python3\nprint(1)"))
        assertSame(Python, Languages.forShebang("#!/usr/bin/python3.12"))
        assertSame(JavaScript, Languages.forShebang("#!/usr/bin/env node"))
        assertSame(null, Languages.forShebang("#!/usr/bin/env perl"))
        assertSame(null, Languages.forShebang("# just a comment\n#!/bin/bash"))
        assertSame(null, Languages.forShebang(""))
    }

    @Test
    fun fileNameWinsOverShebang() {
        assertSame(Bash, Languages.detect("deploy", "#!/bin/bash\n"))
        assertSame(Python, Languages.detect("tool.py", "#!/bin/bash\n"))
        assertSame(null, Languages.detect("Untitled Document 1", "hello"))
    }

    @Test
    fun hugeUnterminatedStringsDoNotOverflow() {
        val text = "\"" + "a\\\"".repeat(200_000)
        for (language in Languages.all) language.tokenize(text)
    }
}

package com.textedit.app.editor.syntax

/** Syntax colours in the spirit of Atom's One Light / One Dark. */
class SyntaxPalette(private val colors: IntArray) {
    operator fun get(type: TokenType) = colors[type.ordinal]

    companion object {
        private fun of(vararg pairs: Pair<TokenType, Long>): SyntaxPalette {
            val arr = IntArray(TokenType.entries.size)
            pairs.forEach { (t, c) -> arr[t.ordinal] = c.toInt() }
            return SyntaxPalette(arr)
        }

        val Light = of(
            TokenType.Keyword to 0xFFA626A4,
            TokenType.String to 0xFF50A14F,
            TokenType.Comment to 0xFF8E9099,
            TokenType.Number to 0xFF986801,
            TokenType.Constant to 0xFF0184BC,
            TokenType.Function to 0xFF4078F2,
            TokenType.Type to 0xFFC18401,
            TokenType.Property to 0xFFE45649,
            TokenType.Tag to 0xFFE45649,
            TokenType.Attribute to 0xFF986801,
            TokenType.Decorator to 0xFF4078F2,
        )

        val Dark = of(
            TokenType.Keyword to 0xFFC678DD,
            TokenType.String to 0xFF98C379,
            TokenType.Comment to 0xFF7F848E,
            TokenType.Number to 0xFFD19A66,
            TokenType.Constant to 0xFF56B6C2,
            TokenType.Function to 0xFF61AFEF,
            TokenType.Type to 0xFFE5C07B,
            TokenType.Property to 0xFFE06C75,
            TokenType.Tag to 0xFFE06C75,
            TokenType.Attribute to 0xFFD19A66,
            TokenType.Decorator to 0xFF61AFEF,
        )
    }
}

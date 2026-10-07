package com.textedit.app.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

enum class ThemeMode { System, Light, Dark }

enum class IndentStyle { Spaces, Tabs }

const val DEFAULT_FONT_SIZE = 14f
const val MIN_FONT_SIZE = 6f
const val MAX_FONT_SIZE = 72f

data class Settings(
    val theme: ThemeMode = ThemeMode.System,
    val dynamicColor: Boolean = true,
    val useCustomFont: Boolean = false,
    /** A system family name ("monospace", "serif", …) or "file:<name>" for an imported font. */
    val customFont: String = Fonts.DEFAULT,
    val fontSize: Float = DEFAULT_FONT_SIZE,
    val showLineNumbers: Boolean = true,
    val highlightCurrentLine: Boolean = true,
    val spellCheck: Boolean = false,
    val wrapLines: Boolean = true,
    val autoIndent: Boolean = true,
    val autoClose: Boolean = true,
    val indentStyle: IndentStyle = IndentStyle.Spaces,
    val tabWidth: Int = 4,
    val syntaxHighlighting: Boolean = true,
)

private val Context.dataStore by preferencesDataStore("settings")

class SettingsRepository(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val useCustomFont = booleanPreferencesKey("use_custom_font")
        val customFont = stringPreferencesKey("custom_font")
        val fontSize = floatPreferencesKey("font_size")
        val showLineNumbers = booleanPreferencesKey("show_line_numbers")
        val highlightCurrentLine = booleanPreferencesKey("highlight_current_line")
        val spellCheck = booleanPreferencesKey("spell_check")
        val wrapLines = booleanPreferencesKey("wrap_lines")
        val autoIndent = booleanPreferencesKey("auto_indent")
        val autoClose = booleanPreferencesKey("auto_close")
        val indentStyle = stringPreferencesKey("indent_style")
        val tabWidth = intPreferencesKey("tab_width")
        val syntaxHighlighting = booleanPreferencesKey("syntax_highlighting")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { it.toSettings() }

    private fun Preferences.toSettings(): Settings {
        val d = Settings()
        return Settings(
            theme = this[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: d.theme,
            dynamicColor = this[Keys.dynamicColor] ?: d.dynamicColor,
            useCustomFont = this[Keys.useCustomFont] ?: d.useCustomFont,
            customFont = this[Keys.customFont] ?: d.customFont,
            fontSize = this[Keys.fontSize] ?: d.fontSize,
            showLineNumbers = this[Keys.showLineNumbers] ?: d.showLineNumbers,
            highlightCurrentLine = this[Keys.highlightCurrentLine] ?: d.highlightCurrentLine,
            spellCheck = this[Keys.spellCheck] ?: d.spellCheck,
            wrapLines = this[Keys.wrapLines] ?: d.wrapLines,
            autoIndent = this[Keys.autoIndent] ?: d.autoIndent,
            autoClose = this[Keys.autoClose] ?: d.autoClose,
            indentStyle = this[Keys.indentStyle]?.let { runCatching { IndentStyle.valueOf(it) }.getOrNull() } ?: d.indentStyle,
            tabWidth = this[Keys.tabWidth] ?: d.tabWidth,
            syntaxHighlighting = this[Keys.syntaxHighlighting] ?: d.syntaxHighlighting,
        )
    }

    private fun edit(block: (MutablePreferences) -> Unit) {
        scope.launch { context.dataStore.edit(block) }
    }

    fun setTheme(v: ThemeMode) = edit { it[Keys.theme] = v.name }
    fun setDynamicColor(v: Boolean) = edit { it[Keys.dynamicColor] = v }
    fun setUseCustomFont(v: Boolean) = edit { it[Keys.useCustomFont] = v }
    fun setCustomFont(v: String) = edit { it[Keys.customFont] = v }
    fun setFontSize(v: Float) = edit { it[Keys.fontSize] = v.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE) }
    fun setShowLineNumbers(v: Boolean) = edit { it[Keys.showLineNumbers] = v }
    fun setHighlightCurrentLine(v: Boolean) = edit { it[Keys.highlightCurrentLine] = v }
    fun setSpellCheck(v: Boolean) = edit { it[Keys.spellCheck] = v }
    fun setWrapLines(v: Boolean) = edit { it[Keys.wrapLines] = v }
    fun setAutoIndent(v: Boolean) = edit { it[Keys.autoIndent] = v }
    fun setAutoClose(v: Boolean) = edit { it[Keys.autoClose] = v }
    fun setIndentStyle(v: IndentStyle) = edit { it[Keys.indentStyle] = v.name }
    fun setTabWidth(v: Int) = edit { it[Keys.tabWidth] = v }
    fun setSyntaxHighlighting(v: Boolean) = edit { it[Keys.syntaxHighlighting] = v }
}

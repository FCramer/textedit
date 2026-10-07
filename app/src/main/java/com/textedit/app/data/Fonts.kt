package com.textedit.app.data

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import com.textedit.app.R
import java.io.File

/** A font the editor can use: one of the system families or a file the user imported. */
data class FontChoice(val id: String, val label: String)

object Fonts {
    /** Bundled default: GNOME's monospace font. Some vendors map the system "monospace" to a proportional font. */
    const val DEFAULT = "adwaita-mono"

    val systemFamilies = listOf(
        FontChoice(DEFAULT, "Adwaita Mono"),
        FontChoice("monospace", "System Monospace"),
        FontChoice("serif-monospace", "Serif Monospace"),
        FontChoice("sans-serif", "Sans Serif"),
        FontChoice("sans-serif-condensed", "Sans Serif Condensed"),
        FontChoice("serif", "Serif"),
        FontChoice("casual", "Casual"),
    )

    private fun fontDir(context: Context) = File(context.filesDir, "fonts").apply { mkdirs() }

    fun imported(context: Context): List<FontChoice> =
        fontDir(context).listFiles().orEmpty()
            .sortedBy { it.name.lowercase() }
            .map { FontChoice("file:${it.name}", it.nameWithoutExtension) }

    fun label(context: Context, id: String): String =
        (systemFamilies + imported(context)).firstOrNull { it.id == id }?.label ?: id

    fun typeface(context: Context, id: String): Typeface {
        if (id == DEFAULT) return context.resources.getFont(R.font.adwaita_mono)
        if (id.startsWith("file:")) {
            val file = File(fontDir(context), id.removePrefix("file:"))
            return runCatching { Typeface.Builder(file).build() }.getOrNull() ?: context.resources.getFont(R.font.adwaita_mono)
        }
        return Typeface.create(id, Typeface.NORMAL)
    }

    /** Copies a font file into app storage. Returns its id, or null if it is not a usable font. */
    fun import(context: Context, uri: Uri, displayName: String): String? {
        val safeName = displayName.replace(Regex("[^A-Za-z0-9._ -]"), "_").ifBlank { "font.ttf" }
        val target = File(fontDir(context), safeName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { input.copyTo(it) }
        } ?: return null
        val ok = runCatching { Typeface.Builder(target).build() }.getOrNull() != null
        if (!ok) {
            target.delete()
            return null
        }
        return "file:$safeName"
    }
}

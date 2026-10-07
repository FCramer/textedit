package com.textedit.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.KeyEvent
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.textedit.app.data.Fonts
import com.textedit.app.ui.App
import com.textedit.app.ui.theme.TextEditTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/** CreateDocument whose MIME type follows the suggested file name, so providers keep the extension. */
private class CreateTextDocument : ActivityResultContracts.CreateDocument("text/plain") {
    override fun createIntent(context: Context, input: String): Intent {
        val ext = input.substringAfterLast('.', "").lowercase()
        val mime = when {
            ext.isEmpty() || ext == "txt" -> "text/plain"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
        return super.createIntent(context, input).setType(mime)
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var workspace: Workspace

    private val openLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) workspace.openUri(uri, persist = true)
    }

    private val saveAsLauncher = registerForActivityResult(CreateTextDocument()) { uri ->
        workspace.onSaveAsResult(uri)
    }

    private val fontLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val id = withContext(Dispatchers.IO) {
                val name = runCatching {
                    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    }
                }.getOrNull() ?: "font.ttf"
                runCatching { Fonts.import(this@MainActivity, uri, name) }.getOrNull()
            }
            if (id == null) {
                workspace.messages.tryEmit("That file is not a font this device can use")
            } else {
                settingsRepo.setCustomFont(id)
                settingsRepo.setUseCustomFont(true)
                workspace.fontsChanged++
            }
        }
    }

    private val settingsRepo get() = (application as TextEditApp).settings

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val initial = runBlocking { settingsRepo.settings.first() }
        workspace = Workspace(this, settingsRepo, initial)
        workspace.launchOpen = { openLauncher.launch(arrayOf("*/*")) }
        workspace.launchSaveAs = { saveAsLauncher.launch(it) }
        workspace.launchFontImport = {
            fontLauncher.launch(
                arrayOf(
                    "font/*", "application/x-font-ttf", "application/x-font-otf", "application/font-sfnt",
                    "application/vnd.ms-opentype", "application/octet-stream",
                ),
            )
        }
        if (!workspace.restoreSession()) workspace.newTab()
        if (savedInstanceState == null) workspace.handleIntent(intent)

        setContent {
            val settings by settingsRepo.settings.collectAsStateWithLifecycle(initial)
            SideEffect { workspace.settings = settings }
            TextEditTheme(settings) {
                App(workspace, settings, settingsRepo)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        workspace.handleIntent(intent)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        workspace.handleKey(event) || super.dispatchKeyEvent(event)

    override fun onStop() {
        super.onStop()
        workspace.saveSession()
    }
}

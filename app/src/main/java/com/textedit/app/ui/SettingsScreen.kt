package com.textedit.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Brightness4
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Highlight
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material.icons.outlined.SpaceBar
import androidx.compose.material.icons.outlined.Spellcheck
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.textedit.app.Workspace
import com.textedit.app.data.Fonts
import com.textedit.app.data.IndentStyle
import com.textedit.app.data.Settings
import com.textedit.app.data.SettingsRepository
import com.textedit.app.data.ThemeMode

@Composable
fun SettingsScreen(workspace: Workspace, settings: Settings, repo: SettingsRepository, onBack: () -> Unit) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var fontDialog by remember { mutableStateOf(false) }
    var shortcutsDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val fontLabel = remember(settings.customFont, workspace.fontsChanged) { Fonts.label(context, settings.customFont) }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Preferences") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            ) {
                item { SectionHeader("Appearance") }
                item {
                    Group {
                        val count = 3
                        SegmentedListItem(
                            shapes = ListItemDefaults.segmentedShapes(0, count),
                            colors = groupColors(),
                            leadingContent = { Icon(Icons.Outlined.Brightness4, contentDescription = null) },
                            trailingContent = {
                                ConnectedChoice(
                                    options = listOf(
                                        Choice(ThemeMode.System, "System", Icons.Outlined.SettingsBrightness),
                                        Choice(ThemeMode.Light, "Light", Icons.Outlined.LightMode),
                                        Choice(ThemeMode.Dark, "Dark", Icons.Outlined.DarkMode),
                                    ),
                                    selected = settings.theme,
                                    onSelect = repo::setTheme,
                                )
                            },
                        ) { Text("Theme") }
                        SwitchItem(
                            index = 1, count = count,
                            icon = Icons.Outlined.Palette,
                            title = "Wallpaper colors",
                            summary = "Use the dynamic Material You palette",
                            checked = settings.dynamicColor,
                            onChange = repo::setDynamicColor,
                        )
                        SegmentedListItem(
                            shapes = ListItemDefaults.segmentedShapes(2, count),
                            colors = groupColors(),
                            leadingContent = { Icon(Icons.Outlined.FormatSize, contentDescription = null) },
                            supportingContent = { Text("Ctrl+Plus, Ctrl+Minus, Ctrl+0 to reset") },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    FilledTonalIconButton(onClick = { workspace.zoom(-1) }) {
                                        Icon(Icons.Outlined.Remove, contentDescription = "Smaller")
                                    }
                                    Text(
                                        "${settings.fontSize.toInt()} pt",
                                        Modifier.widthIn(min = 56.dp).padding(horizontal = 8.dp),
                                        style = MaterialTheme.typography.titleMedium,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    )
                                    FilledTonalIconButton(onClick = { workspace.zoom(1) }) {
                                        Icon(Icons.Outlined.Add, contentDescription = "Larger")
                                    }
                                }
                            },
                        ) { Text("Font size") }
                    }
                }

                item { SectionHeader("Font") }
                item {
                    Group {
                        SwitchItem(
                            index = 0, count = 2,
                            icon = Icons.Outlined.TextFields,
                            title = "Use custom font",
                            summary = "Otherwise Adwaita Mono is used",
                            checked = settings.useCustomFont,
                            onChange = repo::setUseCustomFont,
                        )
                        SegmentedListItem(
                            onClick = { fontDialog = true },
                            shapes = ListItemDefaults.segmentedShapes(1, 2),
                            colors = groupColors(),
                            enabled = settings.useCustomFont,
                            leadingContent = { Icon(Icons.Outlined.FontDownload, contentDescription = null) },
                            supportingContent = { Text(fontLabel) },
                        ) { Text("Editor font") }
                    }
                }

                item { SectionHeader("Editor") }
                item {
                    Group {
                        val count = 5
                        SwitchItem(0, count, Icons.Outlined.FormatListNumbered, "Show line numbers", null, settings.showLineNumbers, repo::setShowLineNumbers)
                        SwitchItem(1, count, Icons.Outlined.Highlight, "Highlight current line", null, settings.highlightCurrentLine, repo::setHighlightCurrentLine)
                        SwitchItem(2, count, Icons.Outlined.Spellcheck, "Check spelling", "Underline misspelled words", settings.spellCheck, repo::setSpellCheck)
                        SwitchItem(3, count, Icons.AutoMirrored.Outlined.WrapText, "Wrap lines", "Alt+W", settings.wrapLines, repo::setWrapLines)
                        SwitchItem(4, count, Icons.Outlined.Code, "Syntax highlighting", "Bash, C/C++, CSS, HTML, Java, JavaScript, JSON, LaTeX, Markdown, Python, XML", settings.syntaxHighlighting, repo::setSyntaxHighlighting)
                    }
                }

                item { SectionHeader("Indentation") }
                item {
                    Group {
                        val count = 4
                        SwitchItem(0, count, Icons.AutoMirrored.Outlined.FormatIndentIncrease, "Auto-indent", "New lines keep the indentation of the previous one", settings.autoIndent, repo::setAutoIndent)
                        SwitchItem(1, count, Icons.Outlined.DataObject, "Auto-close brackets and tags", "Insert the matching ) ] } \" and </tag> as you type", settings.autoClose, repo::setAutoClose)
                        SegmentedListItem(
                            shapes = ListItemDefaults.segmentedShapes(2, count),
                            colors = groupColors(),
                            leadingContent = { Icon(Icons.Outlined.SpaceBar, contentDescription = null) },
                            trailingContent = {
                                ConnectedChoice(
                                    options = listOf(
                                        Choice(IndentStyle.Spaces, "Spaces"),
                                        Choice(IndentStyle.Tabs, "Tabs"),
                                    ),
                                    selected = settings.indentStyle,
                                    onSelect = repo::setIndentStyle,
                                )
                            },
                        ) { Text("Indent with") }
                        SegmentedListItem(
                            shapes = ListItemDefaults.segmentedShapes(3, count),
                            colors = groupColors(),
                            leadingContent = { Spacer(Modifier.size(24.dp)) },
                            trailingContent = {
                                ConnectedChoice(
                                    options = listOf(2, 4, 8).map { Choice(it, it.toString()) },
                                    selected = settings.tabWidth,
                                    onSelect = repo::setTabWidth,
                                )
                            },
                        ) { Text("Tab width") }
                    }
                }

                item { SectionHeader("Help") }
                item {
                    Group {
                        SegmentedListItem(
                            onClick = { shortcutsDialog = true },
                            shapes = ListItemDefaults.segmentedShapes(0, 1),
                            colors = groupColors(),
                            leadingContent = { Icon(Icons.Outlined.Keyboard, contentDescription = null) },
                        ) { Text("Keyboard shortcuts") }
                    }
                }
            }
        }
    }

    if (fontDialog) {
        FontDialog(
            workspace = workspace,
            selected = settings.customFont,
            onSelect = {
                repo.setCustomFont(it)
                fontDialog = false
            },
            onDismiss = { fontDialog = false },
        )
    }
    if (shortcutsDialog) ShortcutsDialog(onDismiss = { shortcutsDialog = false })
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun groupColors() = ListItemDefaults.segmentedColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
)

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) { content() }
}

@Composable
private fun SwitchItem(
    index: Int,
    count: Int,
    icon: ImageVector,
    title: String,
    summary: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    SegmentedListItem(
        onClick = { onChange(!checked) },
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = groupColors(),
        leadingContent = { Icon(icon, contentDescription = null) },
        supportingContent = summary?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    ) { Text(title) }
}

private data class Choice<T>(val value: T, val label: String, val icon: ImageVector? = null)

@Composable
private fun <T> ConnectedChoice(options: List<Choice<T>>, selected: T, onSelect: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { index, option ->
            ToggleButton(
                checked = option.value == selected,
                onCheckedChange = { onSelect(option.value) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) {
                option.icon?.let {
                    Icon(it, contentDescription = null, Modifier.size(ToggleButtonDefaults.IconSize))
                    Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
                }
                Text(option.label)
            }
        }
    }
}

@Composable
private fun FontDialog(workspace: Workspace, selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val fonts = remember(workspace.fontsChanged) { Fonts.systemFamilies + Fonts.imported(context) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editor font") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(fonts, key = { it.id }) { font ->
                    val family = remember(font.id) { FontFamily(Fonts.typeface(context, font.id)) }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(font.id) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = font.id == selected, onClick = { onSelect(font.id) })
                        Column(Modifier.padding(start = 8.dp)) {
                            Text(font.label, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "The quick brown fox { 0O 1lI }",
                                fontFamily = family,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = {
            TextButton(onClick = { workspace.launchFontImport() }) { Text("Import font file…") }
        },
    )
}

private val shortcuts = listOf(
    "Files" to listOf(
        "Ctrl+O" to "Open a file",
        "Ctrl+S" to "Save",
        "Shift+Ctrl+S" to "Save as",
        "Ctrl+P" to "Print",
    ),
    "Tabs" to listOf(
        "Ctrl+T / Ctrl+N" to "New tab",
        "Ctrl+W" to "Close tab",
        "Ctrl+Tab / Ctrl+Page Down" to "Next tab",
        "Shift+Ctrl+Tab / Ctrl+Page Up" to "Previous tab",
        "Alt+1…9" to "Switch to tab",
    ),
    "Editing" to listOf(
        "Ctrl+Z / Shift+Ctrl+Z" to "Undo / redo",
        "Tab / Shift+Tab" to "Indent / unindent",
        "Ctrl+] / Ctrl+[" to "Indent / outdent selected lines",
        "Alt+Up / Alt+Down" to "Move line(s) up / down",
        "Ctrl+I" to "Go to line",
    ),
    "Find" to listOf(
        "Ctrl+F" to "Find",
        "Ctrl+H" to "Find and replace",
        "Ctrl+G / F3" to "Next match",
        "Shift+Ctrl+G / Shift+F3" to "Previous match",
        "Esc" to "Close search",
    ),
    "View" to listOf(
        "Ctrl++ / Ctrl+−" to "Zoom in / out",
        "Ctrl+0" to "Reset zoom",
        "Ctrl+scroll" to "Zoom",
        "Alt+W" to "Wrap lines",
        "Ctrl+," to "Preferences",
    ),
)

@Composable
private fun ShortcutsDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Keyboard shortcuts") },
        text = {
            LazyColumn(Modifier.heightIn(max = 480.dp)) {
                shortcuts.forEach { (section, entries) ->
                    item {
                        Text(
                            section,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                        )
                    }
                    items(entries) { (keys, action) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(action, Modifier.weight(1f))
                            Text(keys, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Monospace)
                        }
                    }
                    item { HorizontalDivider(Modifier.padding(top = 8.dp)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

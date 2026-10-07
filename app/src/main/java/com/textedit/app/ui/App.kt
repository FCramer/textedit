package com.textedit.app.ui

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SaveAs
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CheckableDropdownMenuItem
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.textedit.app.EditorTab
import com.textedit.app.Workspace
import com.textedit.app.data.DEFAULT_FONT_SIZE
import com.textedit.app.data.Fonts
import com.textedit.app.data.IndentStyle
import com.textedit.app.data.Settings
import com.textedit.app.data.SettingsRepository
import com.textedit.app.editor.EditorColors
import com.textedit.app.editor.EditorConfig
import com.textedit.app.editor.syntax.SyntaxPalette
import kotlin.math.roundToInt

@Composable
fun App(workspace: Workspace, settings: Settings, repo: SettingsRepository) {
    val config = rememberEditorConfig(settings)
    SideEffect { workspace.applyConfig(config) }

    AnimatedContent(
        targetState = workspace.showSettings,
        transitionSpec = {
            if (targetState) {
                (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut()
            } else {
                fadeIn() togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
            }
        },
        label = "screen",
    ) { showSettings ->
        if (showSettings) {
            BackHandler { workspace.showSettings = false }
            SettingsScreen(workspace, settings, repo, onBack = { workspace.showSettings = false })
        } else {
            EditorScreen(workspace, settings)
        }
    }
}

@Composable
private fun rememberEditorConfig(settings: Settings): EditorConfig {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val dark = cs.surface.luminance() < 0.5f
    val typeface = remember(settings.useCustomFont, settings.customFont) {
        Fonts.typeface(context, if (settings.useCustomFont) settings.customFont else Fonts.DEFAULT)
    }
    val colors = remember(cs, dark) {
        EditorColors(
            text = cs.onSurface.toArgb(),
            gutterText = cs.onSurfaceVariant.copy(alpha = 0.6f).toArgb(),
            gutterActiveText = cs.onSurface.toArgb(),
            currentLine = cs.surfaceContainerHigh.toArgb(),
            selection = cs.primary.copy(alpha = 0.3f).toArgb(),
            cursor = cs.primary.toArgb(),
            searchMatch = cs.tertiaryContainer.toArgb(),
            searchCurrent = cs.tertiary.copy(alpha = 0.55f).toArgb(),
            scrollbar = cs.onSurfaceVariant.copy(alpha = 0.45f).toArgb(),
            syntax = if (dark) SyntaxPalette.Dark else SyntaxPalette.Light,
        )
    }
    return EditorConfig(
        typeface = typeface,
        textSizeSp = settings.fontSize,
        showLineNumbers = settings.showLineNumbers,
        highlightCurrentLine = settings.highlightCurrentLine,
        spellCheck = settings.spellCheck,
        wrap = settings.wrapLines,
        autoIndent = settings.autoIndent,
        indentWithTabs = settings.indentStyle == IndentStyle.Tabs,
        tabWidth = settings.tabWidth,
        syntaxHighlighting = settings.syntaxHighlighting,
        colors = colors,
    )
}

@Composable
private fun EditorScreen(workspace: Workspace, settings: Settings) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { workspace.messages.collect { snackbar.showSnackbar(it) } }
    val tab = workspace.active

    Scaffold(
        topBar = {
            Column {
                EditorTopBar(workspace, settings)
                AnimatedVisibility(
                    visible = workspace.tabs.size > 1,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    TabStrip(workspace)
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            AnimatedVisibility(
                visible = workspace.search.visible,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                SearchBar(workspace)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                EditorHost(workspace, tab, Modifier.fillMaxSize())
                if (tab.loading) LoadingIndicator(Modifier.align(Alignment.Center))
            }
        }
    }

    workspace.closeRequest?.let { CloseDialog(workspace, it) }
    if (workspace.showGoToLine) GoToLineDialog(workspace)
}

@Composable
private fun EditorHost(workspace: Workspace, tab: EditorTab, modifier: Modifier) {
    AndroidView(
        factory = { FrameLayout(it) },
        modifier = modifier,
        update = { frame ->
            val editor = tab.editor
            if (editor.parent !== frame) {
                (editor.parent as? ViewGroup)?.removeView(editor)
                frame.removeAllViews()
                frame.addView(editor, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                if (!workspace.search.visible) editor.post { editor.requestFocus() }
            }
        },
    )
}

@Composable
private fun Tip(text: String, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(text) } },
        state = rememberTooltipState(),
        content = content,
    )
}

@Composable
private fun EditorTopBar(workspace: Workspace, settings: Settings) {
    val tab = workspace.active
    var menuOpen by remember { mutableStateOf(false) }
    CenterAlignedTopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        navigationIcon = {
            Row(
                Modifier.padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Tip("Open a file (Ctrl+O)") {
                    FilledTonalButton(onClick = { workspace.launchOpen() }) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open")
                    }
                }
                Tip("New tab (Ctrl+T)") {
                    IconButton(onClick = { workspace.newTab() }) {
                        Icon(Icons.Outlined.Add, contentDescription = "New tab")
                    }
                }
            }
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = (if (tab.dirty) "• " else "") + tab.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = tab.location ?: if (tab.uri == null) "Draft" else null
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        actions = {
            Box {
                Tip("Main menu") {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "Main menu")
                    }
                }
                MainMenu(
                    expanded = menuOpen,
                    onDismiss = { menuOpen = false },
                    workspace = workspace,
                    settings = settings,
                )
            }
        },
    )
}

@Composable
private fun Shortcut(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun MainMenu(expanded: Boolean, onDismiss: () -> Unit, workspace: Workspace, settings: Settings) {
    fun run(action: () -> Unit): () -> Unit = {
        onDismiss()
        action()
    }

    @Composable
    fun Item(label: String, icon: ImageVector, shortcut: String?, index: Int, count: Int, onClick: () -> Unit) {
        DropdownMenuItem(
            onClick = run(onClick),
            text = { Text(label) },
            shape = MenuDefaults.itemShape(index, count).shape,
            leadingIcon = { Icon(icon, contentDescription = null) },
            trailingContent = shortcut?.let { { Shortcut(it) } },
        )
    }

    val groups = 4
    DropdownMenuPopup(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, groups)) {
            val percent = (settings.fontSize / DEFAULT_FONT_SIZE * 100).roundToInt()
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp).widthIn(min = 240.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FilledTonalIconButton(onClick = { workspace.zoom(-1) }) {
                    Icon(Icons.Outlined.Remove, contentDescription = "Zoom out (Ctrl+−)")
                }
                TextButton(onClick = { workspace.zoom(0) }) {
                    Text("$percent%", style = MaterialTheme.typography.titleMedium)
                }
                FilledTonalIconButton(onClick = { workspace.zoom(1) }) {
                    Icon(Icons.Outlined.Add, contentDescription = "Zoom in (Ctrl++)")
                }
            }
        }
        Spacer(Modifier.height(MenuDefaults.GroupSpacing))
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(1, groups)) {
            Item("Save", Icons.Outlined.Save, "Ctrl+S", 0, 2) { workspace.save() }
            Item("Save As…", Icons.Outlined.SaveAs, "Shift+Ctrl+S", 1, 2) { workspace.saveAs() }
        }
        Spacer(Modifier.height(MenuDefaults.GroupSpacing))
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(2, groups)) {
            Item("Find/Replace…", Icons.Outlined.FindReplace, "Ctrl+F", 0, 3) { workspace.openSearch(replace = true) }
            Item("Print…", Icons.Outlined.Print, "Ctrl+P", 1, 3) { workspace.print() }
            CheckableDropdownMenuItem(
                checked = settings.wrapLines,
                onCheckedChange = { workspace.toggleWrap() },
                text = { Text("Wrap Lines") },
                shapes = MenuDefaults.itemShape(2, 3),
                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.WrapText, contentDescription = null) },
                trailingContent = { Shortcut("Alt+W") },
            )
        }
        Spacer(Modifier.height(MenuDefaults.GroupSpacing))
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(3, groups)) {
            Item("Preferences", Icons.Outlined.Settings, "Ctrl+,", 0, 1) { workspace.showSettings = true }
        }
    }
}

@Composable
private fun TabStrip(workspace: Workspace) {
    val container = MaterialTheme.colorScheme.surfaceContainer
    val tabs: @Composable () -> Unit = {
        workspace.tabs.forEachIndexed { index, tab ->
            EditorTabItem(
                tab = tab,
                selected = index == workspace.activeIndex,
                onClick = { workspace.activate(index) },
                onClose = { workspace.requestClose(tab) },
            )
        }
    }
    if (workspace.tabs.size <= 5) {
        SecondaryTabRow(selectedTabIndex = workspace.activeIndex, containerColor = container, tabs = tabs)
    } else {
        SecondaryScrollableTabRow(
            selectedTabIndex = workspace.activeIndex,
            containerColor = container,
            edgePadding = 8.dp,
            tabs = tabs,
        )
    }
}

@Composable
private fun EditorTabItem(tab: EditorTab, selected: Boolean, onClick: () -> Unit, onClose: () -> Unit) {
    Tab(
        selected = selected,
        onClick = onClick,
        modifier = Modifier
            .height(48.dp)
            .pointerInput(Unit) {
                // Middle click closes a tab, as on the desktop.
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press && event.buttons.isTertiaryPressed) onClose()
                    }
                }
            },
        selectedContentColor = MaterialTheme.colorScheme.onSurface,
        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 4.dp).widthIn(max = 260.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                (if (tab.dirty) "• " else "") + tab.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f, fill = false),
            )
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.Close, contentDescription = "Close tab", Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SearchField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onEnter: (shift: Boolean) -> Unit,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.onPreviewKeyEvent {
            if (it.type == KeyEventType.KeyDown && (it.key == Key.Enter || it.key == Key.NumPadEnter)) {
                onEnter(it.isShiftPressed)
                true
            } else {
                false
            }
        },
        placeholder = { Text(placeholder) },
        singleLine = true,
        isError = isError,
        leadingIcon = leading,
        trailingIcon = trailing,
        shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onSearch = { onEnter(false) }),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        ),
    )
}

@Composable
private fun SearchBar(workspace: Workspace) {
    val search = workspace.search
    var query by remember { mutableStateOf(TextFieldValue(search.query)) }
    var replacement by remember { mutableStateOf(TextFieldValue(search.replacement)) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(search.focusRequests) {
        query = TextFieldValue(search.query, TextRange(0, search.query.length))
        focus.requestFocus()
    }

    fun rerun() = workspace.runSearch(fromCaret = true, scroll = true)

    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchField(
                    value = query,
                    onValueChange = {
                        query = it
                        if (it.text != search.query) {
                            search.query = it.text
                            rerun()
                        }
                    },
                    placeholder = "Find",
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    isError = search.invalid || (search.query.isNotEmpty() && search.matchCount == 0),
                    leading = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailing = {
                        if (search.query.isNotEmpty()) {
                            Text(
                                when {
                                    search.invalid -> "Invalid pattern"
                                    search.matchCount == 0 -> "No results"
                                    else -> "${search.current + 1} of ${search.matchCount}"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(end = 16.dp),
                            )
                        }
                    },
                    onEnter = { shift -> workspace.findNext(forward = !shift) },
                )
                Tip("Previous match (Shift+Ctrl+G)") {
                    FilledTonalIconButton(onClick = { workspace.findNext(forward = false) }) {
                        Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Previous match")
                    }
                }
                Tip("Next match (Ctrl+G)") {
                    FilledTonalIconButton(onClick = { workspace.findNext(forward = true) }) {
                        Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Next match")
                    }
                }
                SearchOptions(workspace)
                Tip("Replace (Ctrl+H)") {
                    IconToggleButton(
                        checked = search.replaceVisible,
                        onCheckedChange = { search.replaceVisible = it },
                    ) {
                        Icon(Icons.Outlined.FindReplace, contentDescription = "Toggle replace")
                    }
                }
                Tip("Close (Esc)") {
                    IconButton(onClick = { workspace.closeSearch() }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close search")
                    }
                }
            }
            AnimatedVisibility(search.replaceVisible) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchField(
                        value = replacement,
                        onValueChange = {
                            replacement = it
                            search.replacement = it.text
                        },
                        placeholder = "Replace",
                        modifier = Modifier.weight(1f),
                        leading = { Icon(Icons.Outlined.FindReplace, contentDescription = null) },
                        onEnter = { workspace.replaceCurrent() },
                    )
                    FilledTonalButton(onClick = { workspace.replaceCurrent() }, enabled = search.matchCount > 0) {
                        Text("Replace")
                    }
                    FilledTonalButton(onClick = { workspace.replaceAll() }, enabled = search.matchCount > 0) {
                        Text("Replace All")
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchOptions(workspace: Workspace) {
    val search = workspace.search
    val options = listOf(
        Triple("Aa", "Match case") { search.caseSensitive } to { v: Boolean -> search.caseSensitive = v },
        Triple("\\b", "Match whole words") { search.wholeWord } to { v: Boolean -> search.wholeWord = v },
        Triple(".*", "Regular expression") { search.regex } to { v: Boolean -> search.regex = v },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { index, (info, set) ->
            val (label, description, get) = info
            Tip(description) {
                ToggleButton(
                    checked = get(),
                    onCheckedChange = {
                        set(it)
                        workspace.runSearch(fromCaret = true, scroll = true)
                    },
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                ) {
                    Text(label, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

@Composable
private fun CloseDialog(workspace: Workspace, tab: EditorTab) {
    AlertDialog(
        onDismissRequest = { workspace.closeRequest = null },
        title = { Text("Save changes?") },
        text = { Text("“${tab.name}” has unsaved changes. Changes which are not saved will be permanently lost.") },
        confirmButton = {
            TextButton(onClick = { workspace.confirmClose(save = true) }) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { workspace.closeRequest = null }) { Text("Cancel") }
                TextButton(onClick = { workspace.confirmClose(save = false) }) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
            }
        },
    )
}

@Composable
private fun GoToLineDialog(workspace: Workspace) {
    val editor = workspace.active.editor
    val (currentLine, _) = remember { editor.caretPosition() }
    var value by remember { mutableStateOf(TextFieldValue(currentLine.toString(), TextRange(0, currentLine.toString().length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun go() {
        value.text.toIntOrNull()?.let { editor.goToLine(it) }
        workspace.showGoToLine = false
        editor.requestFocus()
    }
    AlertDialog(
        onDismissRequest = { workspace.showGoToLine = false },
        title = { Text("Go to Line") },
        text = {
            SearchField(
                value = value,
                onValueChange = { value = it },
                placeholder = "Line number",
                modifier = Modifier.focusRequester(focus),
                onEnter = { go() },
            )
        },
        confirmButton = { TextButton(onClick = { go() }) { Text("Go") } },
        dismissButton = { TextButton(onClick = { workspace.showGoToLine = false }) { Text("Cancel") } },
    )
}


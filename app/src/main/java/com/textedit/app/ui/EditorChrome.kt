@file:OptIn(ExperimentalComposeUiApi::class)

package com.textedit.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.textedit.app.EditorTab
import com.textedit.app.Workspace

// ---------------------------------------------------------------------------------------------
// Tabs

private val TabGap = 4.dp
private val MinTabWidth = 180.dp

/** Tabs share the width equally; once they would get narrower than [MinTabWidth] the strip scrolls. */
@Composable
internal fun TabStrip(workspace: Workspace) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
    ) {
        val count = workspace.tabs.size
        val tabWidth = ((maxWidth - TabGap * (count - 1)) / count).coerceAtLeast(MinTabWidth)
        val viewport = maxWidth

        LaunchedEffect(workspace.activeIndex, tabWidth, count) {
            with(density) {
                val start = ((tabWidth + TabGap) * workspace.activeIndex).roundToPx()
                val end = start + tabWidth.roundToPx()
                when {
                    start < scroll.value -> scroll.animateScrollTo(start)
                    end > scroll.value + viewport.roundToPx() -> scroll.animateScrollTo(end - viewport.roundToPx())
                }
            }
        }

        Row(Modifier.horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(TabGap)) {
            workspace.tabs.forEachIndexed { index, tab ->
                EditorTabItem(
                    tab = tab,
                    selected = index == workspace.activeIndex,
                    onClick = { workspace.activate(index) },
                    onClose = { workspace.requestClose(tab) },
                    modifier = Modifier.width(tabWidth),
                )
            }
        }
    }
}

@Composable
private fun EditorTabItem(
    tab: EditorTab,
    selected: Boolean,
    onClick: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val background by animateColorAsState(
        when {
            selected -> cs.secondaryContainer
            hovered -> cs.surfaceContainerHighest
            else -> Color.Transparent
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "tab background",
    )
    val content = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant

    Box(
        modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(background)
            .pointerInput(onClose) {
                // Middle click closes a tab, as on the desktop.
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press && event.buttons.isTertiaryPressed) onClose()
                    }
                }
            }
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Tab, onClick = onClick),
    ) {
        Text(
            (if (tab.dirty) "• " else "") + tab.name,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 44.dp),
            color = content,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).size(32.dp),
        ) {
            Icon(Icons.Outlined.Close, contentDescription = "Close tab", Modifier.size(18.dp), tint = content)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Search

/** A 44dp pill text field; Material's TextField is too tall for a compact floating panel. */
@Composable
internal fun CompactField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    leading: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    onEnter: (shift: Boolean) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val outline = when {
        isError -> cs.error
        focused -> cs.primary
        else -> Color.Transparent
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .onInterceptKeyBeforeSoftKeyboard {
                // An open on-screen keyboard (or Gboard's physical-keyboard toolbar) would
                // otherwise swallow Back just to hide itself.
                if (onBack != null && (it.key == Key.Back || it.key == Key.Escape)) {
                    if (it.type == KeyEventType.KeyUp) onBack()
                    true
                } else {
                    false
                }
            }
            .onPreviewKeyEvent {
            if (it.type == KeyEventType.KeyDown && (it.key == Key.Enter || it.key == Key.NumPadEnter)) {
                onEnter(it.isShiftPressed)
                true
            } else {
                false
            }
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface),
        cursorBrush = SolidColor(cs.primary),
        interactionSource = interaction,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onSearch = { onEnter(false) }),
        decorationBox = { inner ->
            Row(
                Modifier
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(cs.surfaceContainerHighest)
                    .border(2.dp, outline, CircleShape)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leading != null) {
                    Icon(leading, contentDescription = null, Modifier.size(20.dp), tint = cs.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.text.isEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
                    }
                    inner()
                }
                trailing?.invoke()
            }
        },
    )
}

/** Floating find/replace card shown over the bottom-left corner of the editor. */
@Composable
internal fun SearchPanel(workspace: Workspace) {
    val search = workspace.search
    var query by remember { mutableStateOf(TextFieldValue(search.query)) }
    var replacement by remember { mutableStateOf(TextFieldValue(search.replacement)) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(search.focusRequests) {
        query = TextFieldValue(search.query, TextRange(0, search.query.length))
        focus.requestFocus()
    }

    Surface(
        modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CompactField(
                    value = query,
                    onValueChange = {
                        query = it
                        if (it.text != search.query) {
                            search.query = it.text
                            workspace.runSearch(fromCaret = true, scroll = true)
                        }
                    },
                    placeholder = "Find",
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    isError = search.invalid || (search.query.isNotEmpty() && search.matchCount == 0),
                    leading = Icons.Outlined.Search,
                    trailing = {
                        if (search.query.isNotEmpty()) {
                            Text(
                                when {
                                    search.invalid -> "Invalid"
                                    search.matchCount == 0 -> "0 of 0"
                                    else -> "${search.current + 1} of ${search.matchCount}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    },
                    onBack = { workspace.closeSearch() },
                    onEnter = { shift -> workspace.findNext(forward = !shift) },
                )
                Tip("Previous match (Shift+Ctrl+G)") {
                    IconButton(onClick = { workspace.findNext(forward = false) }) {
                        Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Previous match")
                    }
                }
                Tip("Next match (Ctrl+G)") {
                    IconButton(onClick = { workspace.findNext(forward = true) }) {
                        Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Next match")
                    }
                }
                Tip("Close (Esc)") {
                    IconButton(onClick = { workspace.closeSearch() }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close search")
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                SearchOptions(workspace)
                Spacer(Modifier.weight(1f))
                ToggleButton(
                    checked = search.replaceVisible,
                    onCheckedChange = { search.replaceVisible = it },
                    modifier = Modifier.heightIn(min = 36.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                ) {
                    Icon(Icons.Outlined.FindReplace, contentDescription = null, Modifier.size(ToggleButtonDefaults.IconSize))
                    Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
                    Text("Replace")
                }
            }

            AnimatedVisibility(search.replaceVisible) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompactField(
                        value = replacement,
                        onValueChange = {
                            replacement = it
                            search.replacement = it.text
                        },
                        placeholder = "Replace with",
                        modifier = Modifier.weight(1f),
                        onBack = { workspace.closeSearch() },
                        onEnter = { workspace.replaceCurrent() },
                    )
                    FilledTonalButton(
                        onClick = { workspace.replaceCurrent() },
                        enabled = search.matchCount > 0,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) { Text("Replace") }
                    FilledTonalButton(
                        onClick = { workspace.replaceAll() },
                        enabled = search.matchCount > 0,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) { Text("All") }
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
                    modifier = Modifier.heightIn(min = 36.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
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

package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.DzScriptEntity
import com.example.engine.AnsiParser
import com.example.engine.TerminalLineKind
import com.example.ui.DzStudioUiState
import com.example.ui.RunnerStatus
import com.example.ui.components.DzStatusPill
import com.example.ui.components.DzStudioBrandBadge
import com.example.ui.components.ScriptEditorDialog
import com.example.ui.theme.DzPalette
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun TerminalScreen(
    state: DzStudioUiState,
    onSelectScript: (DzScriptEntity) -> Unit,
    onUpdateActiveScript: (title: String, fileName: String, code: String) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRestart: () -> Unit,
    onClear: () -> Unit,
    onSubmitInput: (String) -> Unit,
    onImportFile: () -> Unit,
    onExportLog: () -> Unit,
    onToggleFloatingConsole: () -> Unit,
    onOpenVipPortal: () -> Unit,
    onRedeemVipKey: (String) -> Unit,
    onBuildPlainLog: () -> String,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val listState = rememberLazyListState()
    var commandText by remember { mutableStateOf("") }
    var showInlineEditor by remember { mutableStateOf(false) }
    var freeBannerDismissed by remember(state.cloud.freeVipPost?.id, state.cloud.freeVipPost?.freeKeyCode) {
        mutableStateOf(false)
    }

    val terminal = state.terminal
    val settings = state.settings
    val isRunning = terminal.status == RunnerStatus.RUNNING || terminal.status == RunnerStatus.AWAITING_INPUT

    LaunchedEffect(terminal.lines.size, settings.autoScrollTerminal) {
        if (settings.autoScrollTerminal && terminal.lines.isNotEmpty()) {
            listState.animateScrollToItem(terminal.lines.lastIndex)
        }
    }

    if (showInlineEditor) {
        ScriptEditorDialog(
            initialTitle = terminal.activeScriptTitle,
            initialFileName = terminal.activeScriptFileName,
            initialDescription = "Active workspace script",
            initialCode = terminal.activeScriptCode,
            isNew = false,
            onDismiss = { showInlineEditor = false },
            onSave = { title, fileName, _, code ->
                onUpdateActiveScript(title, fileName, code)
                showInlineEditor = false
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Studio Header Strip
        Surface(
            shape = MaterialTheme.shapes.large,
            color = DzPalette.GlassSurface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, DzPalette.HairlineBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    DzStudioBrandBadge()
                    Column {
                        Text(
                            text = state.effectiveHeaderTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = DzPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = state.effectiveHeaderSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val badgeLabel = when {
                        state.cloud.isAdmin -> "ADMIN"
                        state.isVipValid -> {
                            val rem = state.cloud.vipRemainingText
                            if (rem.isNotBlank()) "VIP · $rem" else "VIP"
                        }
                        else -> "FREE"
                    }
                    val badgeColor = when {
                        state.cloud.isAdmin -> MaterialTheme.colorScheme.tertiary
                        state.isVipValid -> DzPalette.SuccessGreen
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Surface(
                        shape = CircleShape,
                        color = badgeColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onOpenVipPortal)
                            .testTag("terminal_vip_badge")
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                    DzStatusPill(
                        status = terminal.status,
                        elapsedMs = terminal.elapsedMs
                    )
                    FilledTonalIconButton(
                        onClick = onToggleFloatingConsole,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("toggle_floating_console_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureInPictureAlt,
                            contentDescription = stringResource(R.string.cd_float_console),
                            tint = if (settings.floatingConsoleVisible) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                DzPalette.TextSecondary
                            }
                        )
                    }
                }
            }
        }

        if (state.isAccountBlocked) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = DzPalette.ErrorRose.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, DzPalette.ErrorRose.copy(alpha = 0.5f))
            ) {
                Text(
                    text = state.blockReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = DzPalette.ErrorRose,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("terminal_blocked_banner")
                )
            }
        } else if (state.cloud.appConfig.maintenanceNotice.isNotBlank()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = DzPalette.WarningAmber.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, DzPalette.WarningAmber.copy(alpha = 0.45f))
            ) {
                Text(
                    text = state.cloud.appConfig.maintenanceNotice,
                    style = MaterialTheme.typography.bodySmall,
                    color = DzPalette.WarningAmber,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        val freePost = state.cloud.freeVipPost
        if (freePost != null && !state.isVipValid && !state.isAccountBlocked && !freeBannerDismissed) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.11f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = freePost.title.ifBlank { "Free VIP Drop" },
                                style = MaterialTheme.typography.titleSmall,
                                color = DzPalette.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { freeBannerDismissed = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss free VIP banner",
                                tint = DzPalette.TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    if (freePost.body.isNotBlank()) {
                        Text(
                            text = freePost.body,
                            style = MaterialTheme.typography.bodySmall,
                            color = DzPalette.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (freePost.freeKeyCode.isNotBlank()) {
                            FilledTonalButton(
                                onClick = { onRedeemVipKey(freePost.freeKeyCode) },
                                enabled = !state.cloud.vipRedeemBusy,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("terminal_claim_free_vip_button")
                            ) {
                                Text("Redeem ${freePost.freeKeyCode}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        val chanUrl = freePost.channelUrl.ifBlank { state.cloud.appConfig.channelUrl }.trim()
                        if (chanUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = { runCatching { uriHandler.openUri(chanUrl) } },
                                border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Channel", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        val supUrl = freePost.supportUrl.ifBlank { state.cloud.appConfig.supportUrl }.trim()
                        if (supUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = { runCatching { uriHandler.openUri(supUrl) } },
                                border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("Support", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        // Active Script & Quick Selector Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 4.dp)
            ) {
                items(state.scripts, key = { it.id }) { script ->
                    val isSelected = script.id == terminal.activeScriptId ||
                        script.fileName == terminal.activeScriptFileName
                    Surface(
                        shape = CircleShape,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            DzPalette.SlateElevated
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                            else DzPalette.HairlineBorder
                        ),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onSelectScript(script) }
                            .testTag("script_chip_${script.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else DzPalette.TextMuted,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = script.fileName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else DzPalette.TextSecondary
                            )
                        }
                    }
                }
            }

            FilledTonalIconButton(
                onClick = { showInlineEditor = true },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("terminal_edit_script_button")
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit active script")
            }

            FilledTonalIconButton(
                onClick = onImportFile,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("terminal_import_file_button")
            ) {
                Icon(Icons.Rounded.FileOpen, contentDescription = stringResource(R.string.action_import_script))
            }
        }

        // ANSI Color Terminal Stage
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = MaterialTheme.shapes.large,
            color = DzPalette.TerminalCanvas,
            border = BorderStroke(
                width = 1.dp,
                color = if (terminal.status == RunnerStatus.AWAITING_INPUT) {
                    DzPalette.WarningAmber.copy(alpha = 0.7f)
                } else {
                    DzPalette.HairlineBorder
                }
            )
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Terminal Top Toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DzPalette.SlateElevated.copy(alpha = 0.85f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${terminal.activeScriptFileName} · ${terminal.lines.size} lines",
                            style = MaterialTheme.typography.labelSmall,
                            color = DzPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { clipboard.setText(AnnotatedString(onBuildPlainLog())) },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("copy_terminal_log_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.cd_copy_log),
                                tint = DzPalette.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onExportLog,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("export_terminal_log_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SaveAlt,
                                contentDescription = "Export terminal log",
                                tint = DzPalette.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onClear,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("clear_terminal_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = stringResource(R.string.cd_clear_terminal),
                                tint = DzPalette.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Output lines
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (terminal.lines.isEmpty()) {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Terminal,
                                contentDescription = null,
                                tint = DzPalette.TextMuted,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "Console cleared · Tap START or run a macro",
                                style = MaterialTheme.typography.bodySmall,
                                color = DzPalette.TextMuted
                            )
                        }
                    } else {
                        val hScroll = rememberScrollState()
                        val contentModifier = if (settings.terminalWordWrap) {
                            Modifier.fillMaxSize()
                        } else {
                            Modifier
                                .fillMaxSize()
                                .horizontalScroll(hScroll)
                        }
                        LazyColumn(
                            state = listState,
                            modifier = contentModifier,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            items(terminal.lines, key = { it.id }) { line ->
                                val defaultColor = when (line.kind) {
                                    TerminalLineKind.ERROR -> DzPalette.ErrorRose
                                    TerminalLineKind.WARNING -> DzPalette.WarningAmber
                                    TerminalLineKind.SUCCESS -> DzPalette.SuccessGreen
                                    TerminalLineKind.SYSTEM -> MaterialTheme.colorScheme.primary
                                    TerminalLineKind.INPUT -> MaterialTheme.colorScheme.tertiary
                                    TerminalLineKind.OUTPUT -> DzPalette.TextPrimary
                                }
                                val parsed = remember(line.rawText, defaultColor) {
                                    AnsiParser.parse(line.rawText, defaultColor)
                                }
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (settings.showTimestamps) {
                                        Text(
                                            text = line.timestamp,
                                            style = TextStyle(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = (settings.terminalFontSizeSp - 2f).sp,
                                                color = DzPalette.TextMuted
                                            )
                                        )
                                    }
                                    Text(
                                        text = parsed,
                                        style = TextStyle(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = settings.terminalFontSizeSp.sp,
                                            lineHeight = (settings.terminalFontSizeSp * 1.42f).sp
                                        ),
                                        softWrap = settings.terminalWordWrap
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Macros Strip
        AnimatedVisibility(visible = settings.showQuickMacros) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val macros = listOf(
                    settings.macro1Label to settings.macro1Command,
                    settings.macro2Label to settings.macro2Command,
                    "Modules" to "modules",
                    "Help" to "help",
                    "Clear" to "clear"
                )
                macros.forEach { (label, cmd) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DzPalette.GlassSurface,
                        border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSubmitInput(cmd) }
                            .testTag("macro_pill_${label.lowercase()}")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // Interactive Command / Stdin Dock
        val awaitingPrompt = terminal.pendingInputPrompt
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = DzPalette.SlateElevated,
            border = BorderStroke(
                width = 1.dp,
                color = if (awaitingPrompt != null) DzPalette.WarningAmber
                else DzPalette.HairlineBorder
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (awaitingPrompt != null) "stdin>" else ">>>",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = if (awaitingPrompt != null) DzPalette.WarningAmber
                        else MaterialTheme.colorScheme.primary
                    )
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (commandText.isEmpty()) {
                        Text(
                            text = awaitingPrompt ?: "Enter command or Python expression…",
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.sp,
                                color = DzPalette.TextMuted
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = commandText,
                        onValueChange = { commandText = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            color = DzPalette.TextPrimary
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (commandText.isNotBlank() || awaitingPrompt != null) {
                                    onSubmitInput(commandText)
                                    commandText = ""
                                }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("terminal_command_input")
                    )
                }
                IconButton(
                    onClick = {
                        if (commandText.isNotBlank() || awaitingPrompt != null) {
                            onSubmitInput(commandText)
                            commandText = ""
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("terminal_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.cd_send_command),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Primary START / STOP / RESTART Dock
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = if (isRunning) onStop else onStart,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRunning) DzPalette.ErrorRose else MaterialTheme.colorScheme.primary,
                    contentColor = if (isRunning) DzPalette.TextPrimary else DzPalette.ObsidianCanvas
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.4f)
                    .height(50.dp)
                    .testTag("terminal_start_stop_button")
            ) {
                Icon(
                    imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isRunning) stringResource(R.string.action_stop) else stringResource(R.string.action_start),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            FilledTonalButton(
                onClick = onRestart,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("terminal_restart_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_restart),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            OutlinedButton(
                onClick = onClear,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                modifier = Modifier
                    .height(50.dp)
                    .testTag("terminal_dock_clear_button")
            ) {
                Text(
                    text = stringResource(R.string.action_clear),
                    style = MaterialTheme.typography.labelLarge,
                    color = DzPalette.TextSecondary
                )
            }
        }
    }
}

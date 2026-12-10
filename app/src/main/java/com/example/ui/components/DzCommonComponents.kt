package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.engine.AnsiParser
import com.example.engine.TerminalLine
import com.example.ui.DzStudioViewModel
import com.example.ui.RunnerStatus
import com.example.ui.theme.DzPalette
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

@Composable
fun DzGlassCard(
    modifier: Modifier = Modifier,
    accentBorder: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val borderColor = if (accentBorder) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
    } else {
        DzPalette.HairlineBorder
    }
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = DzPalette.GlassSurface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun DzStatusPill(
    status: RunnerStatus,
    elapsedMs: Long,
    modifier: Modifier = Modifier
) {
    val pillColor by animateColorAsState(
        targetValue = when (status) {
            RunnerStatus.RUNNING -> MaterialTheme.colorScheme.secondary
            RunnerStatus.AWAITING_INPUT -> DzPalette.WarningAmber
            RunnerStatus.COMPLETED -> MaterialTheme.colorScheme.primary
            RunnerStatus.ERROR -> DzPalette.ErrorRose
            RunnerStatus.STOPPED -> DzPalette.WarningAmber
            RunnerStatus.IDLE -> DzPalette.TextMuted
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "statusColor"
    )

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = pillColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, pillColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(pillColor)
            )
            Text(
                text = if (status == RunnerStatus.RUNNING || elapsedMs > 0L) {
                    "${status.label} · ${DzStudioViewModel.formatDuration(elapsedMs)}"
                } else {
                    status.label
                },
                style = MaterialTheme.typography.labelSmall,
                color = pillColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun DzStudioBrandBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.secondary
                    )
                ),
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        Image(
            painter = painterResource(id = R.drawable.dz_icon_fg),
            contentDescription = stringResource(R.string.cd_dz_emblem),
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )
    }
}

@Composable
fun FloatingMiniConsoleOverlay(
    scriptName: String,
    status: RunnerStatus,
    lines: List<TerminalLine>,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onExpandToTerminal: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var offsetX by remember { mutableFloatStateOf(24f) }
    var offsetY by remember { mutableFloatStateOf(160f) }
    val pulseScale by animateFloatAsState(
        targetValue = if (status == RunnerStatus.RUNNING) 1.0f else 0.99f,
        label = "miniConsoleScale"
    )

    Surface(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .widthIn(min = 250.dp, max = 310.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX = (offsetX + dragAmount.x).coerceIn(-40f, 600f)
                    offsetY = (offsetY + dragAmount.y).coerceIn(40f, 1400f)
                }
            },
        shape = MaterialTheme.shapes.large,
        color = DzPalette.ObsidianCanvas.copy(alpha = 0.96f),
        border = BorderStroke(1.2.dp * pulseScale, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
        shadowElevation = 14.dp
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (status == RunnerStatus.RUNNING) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.primary
                            )
                    )
                    Text(
                        text = "DZ Float · $scriptName",
                        style = MaterialTheme.typography.labelLarge,
                        color = DzPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onExpandToTerminal,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("floating_expand_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = "Open Terminal",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("floating_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Floating Console",
                            tint = DzPalette.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(DzPalette.TerminalCanvas)
                    .border(1.dp, DzPalette.HairlineBorder, RoundedCornerShape(10.dp))
                    .padding(8.dp)
            ) {
                val tailLines = remember(lines) { lines.takeLast(8) }
                if (tailLines.isEmpty()) {
                    Text(
                        text = "Terminal idle...",
                        style = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp),
                        color = DzPalette.TextMuted
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        items(tailLines, key = { it.id }) { line ->
                            Text(
                                text = AnsiParser.parse(line.rawText),
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isRunning = status == RunnerStatus.RUNNING || status == RunnerStatus.AWAITING_INPUT
                Button(
                    onClick = if (isRunning) onStop else onStart,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("floating_toggle_run_button")
                ) {
                    Icon(
                        imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = if (isRunning) "STOP" else "RUN")
                }
            }
        }
    }
}

@Composable
fun ScriptEditorDialog(
    initialTitle: String,
    initialFileName: String,
    initialDescription: String,
    initialCode: String,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, fileName: String, description: String, code: String) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var fileName by remember { mutableStateOf(initialFileName) }
    var description by remember { mutableStateOf(initialDescription) }
    var code by remember { mutableStateOf(initialCode) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 24.dp),
            shape = MaterialTheme.shapes.large,
            color = DzPalette.SlateElevated,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isNew) "New DZ Script" else "Edit Script",
                        style = MaterialTheme.typography.titleLarge,
                        color = DzPalette.TextPrimary
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close editor")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Script Title") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_title_input")
                    )
                    OutlinedTextField(
                        value = fileName,
                        onValueChange = { fileName = it },
                        label = { Text("Filename") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_filename_input")
                    )
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Python Source Code") },
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    ),
                    minLines = 9,
                    maxLines = 14,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_code_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = { onSave(title, fileName, description, code) },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("editor_save_button")
                    ) {
                        Text("Save Script")
                    }
                }
            }
        }
    }
}

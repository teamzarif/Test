package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.crypto.DzLockFormat
import com.example.crypto.PasswordStrength
import com.example.ui.DzStudioUiState
import com.example.ui.VaultMode
import com.example.ui.components.DzGlassCard
import com.example.ui.theme.DzPalette
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VaultScreen(
    state: DzStudioUiState,
    onSetMode: (VaultMode) -> Unit,
    onSelectFormat: (DzLockFormat) -> Unit,
    onUpdateSource: (fileName: String, content: String) -> Unit,
    onUpdatePassword: (String) -> Unit,
    onPickFile: () -> Unit,
    onPullActiveScript: () -> Unit,
    onExecuteVault: () -> Unit,
    onClearWorkspace: () -> Unit,
    onExportOutput: (fileName: String, content: String) -> Unit,
    onLoadOutputToTerminal: () -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var showPassword by remember { mutableStateOf(false) }
    val vault = state.vault
    val dateFormat = remember { SimpleDateFormat("MMM dd · HH:mm", Locale.US) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero Vault Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .clip(MaterialTheme.shapes.large)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_dz_vault_banner),
                    contentDescription = stringResource(R.string.cd_vault_banner),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    DzPalette.ObsidianCanvas.copy(alpha = 0.92f),
                                    DzPalette.ObsidianCanvas.copy(alpha = 0.55f),
                                    DzPalette.ObsidianCanvas.copy(alpha = 0.85f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "AES-256-GCM · 200K PBKDF2-SHA256",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = "DZ Lock File Studio",
                        style = MaterialTheme.typography.headlineSmall,
                        color = DzPalette.TextPrimary
                    )
                    Text(
                        text = "Seal scripts into .dzlock or PYLOCK01 containers, or unlock verified vaults",
                        style = MaterialTheme.typography.bodySmall,
                        color = DzPalette.TextSecondary
                    )
                }
            }
        }

        // Mode Switch
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = vault.mode == VaultMode.ENCRYPT,
                    onClick = { onSetMode(VaultMode.ENCRYPT) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("vault_mode_encrypt")
                ) {
                    Text("Lock / Encrypt")
                }
                SegmentedButton(
                    selected = vault.mode == VaultMode.DECRYPT,
                    onClick = { onSetMode(VaultMode.DECRYPT) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("vault_mode_decrypt")
                ) {
                    Text("Unlock / Decrypt")
                }
            }
        }

        // Source Input Card
        item {
            DzGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "1 · Source Payload",
                        style = MaterialTheme.typography.titleMedium,
                        color = DzPalette.TextPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onPickFile,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("vault_pick_file_button")
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pick File")
                        }
                        if (vault.mode == VaultMode.ENCRYPT) {
                            OutlinedButton(
                                onClick = onPullActiveScript,
                                border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("vault_use_active_script_button")
                            ) {
                                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Active")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = vault.sourceFileName,
                    onValueChange = { onUpdateSource(it, vault.sourceContent) },
                    label = { Text("Filename") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_filename_input")
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = vault.sourceContent,
                    onValueChange = { onUpdateSource(vault.sourceFileName, it) },
                    label = {
                        Text(
                            if (vault.mode == VaultMode.ENCRYPT) "Plaintext Script or Data"
                            else "Locked Container (DZLOCK01 / PYLOCK01)"
                        )
                    },
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    ),
                    minLines = 4,
                    maxLines = 7,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_source_input")
                )

                vault.detectedFormat?.let { detected ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "Detected Format: $detected",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Format Picker (only in Encrypt mode)
        if (vault.mode == VaultMode.ENCRYPT) {
            item {
                DzGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "2 · Container Format",
                        style = MaterialTheme.typography.titleMedium,
                        color = DzPalette.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DzLockFormat.entries.forEach { fmt ->
                            val selected = vault.selectedFormat == fmt
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                } else {
                                    DzPalette.SlateElevated
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else DzPalette.HairlineBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { onSelectFormat(fmt) }
                                    .testTag("vault_format_${fmt.name.lowercase()}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = fmt.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) MaterialTheme.colorScheme.primary else DzPalette.TextPrimary
                                    )
                                    Text(
                                        text = fmt.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DzPalette.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Password & Execute Card
        item {
            DzGlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Text(
                    text = if (vault.mode == VaultMode.ENCRYPT) "3 · Seal with Passphrase" else "2 · Unlock Passphrase",
                    style = MaterialTheme.typography.titleMedium,
                    color = DzPalette.TextPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = vault.password,
                    onValueChange = onUpdatePassword,
                    label = { Text("Vault Passphrase") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                            onClick = { showPassword = !showPassword },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_password_input")
                )

                if (vault.mode == VaultMode.ENCRYPT && vault.password.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val strengthColor = when (vault.passwordStrength) {
                        PasswordStrength.EMPTY -> DzPalette.TextMuted
                        PasswordStrength.WEAK -> DzPalette.ErrorRose
                        PasswordStrength.FAIR -> DzPalette.WarningAmber
                        PasswordStrength.STRONG -> MaterialTheme.colorScheme.primary
                        PasswordStrength.SOVEREIGN -> DzPalette.SuccessGreen
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Key Entropy: ${vault.passwordStrength.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = strengthColor
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { vault.passwordStrength.score },
                        color = strengthColor,
                        trackColor = DzPalette.HairlineBorder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onExecuteVault,
                        enabled = !vault.isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = DzPalette.ObsidianCanvas
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("vault_execute_button")
                    ) {
                        if (vault.isBusy) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = DzPalette.ObsidianCanvas,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Processing…")
                        } else {
                            Icon(
                                imageVector = if (vault.mode == VaultMode.ENCRYPT) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (vault.mode == VaultMode.ENCRYPT) "Encrypt & Seal" else "Decrypt & Verify")
                        }
                    }

                    OutlinedButton(
                        onClick = onClearWorkspace,
                        border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("vault_clear_button")
                    ) {
                        Text("Clear")
                    }
                }

                vault.statusMessage?.let { msg ->
                    Spacer(modifier = Modifier.height(10.dp))
                    val bannerColor = if (vault.isError) DzPalette.ErrorRose else DzPalette.SuccessGreen
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = bannerColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (vault.isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = bannerColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = bannerColor
                            )
                        }
                    }
                }
            }
        }

        // Output Preview & Export Card
        item {
            AnimatedVisibility(visible = vault.outputText.isNotEmpty()) {
                DzGlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Output · ${vault.outputFileName}",
                                style = MaterialTheme.typography.titleMedium,
                                color = DzPalette.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${vault.outputText.toByteArray().size} bytes",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        IconButton(
                            onClick = { clipboard.setText(AnnotatedString(vault.outputText)) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("vault_copy_output_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy vault output")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DzPalette.TerminalCanvas,
                        border = BorderStroke(1.dp, DzPalette.HairlineBorder)
                    ) {
                        Text(
                            text = vault.outputText.take(650),
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = DzPalette.TextSecondary
                            ),
                            maxLines = 7,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onExportOutput(vault.outputFileName, vault.outputText) },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("vault_export_output_button")
                        ) {
                            Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save File")
                        }
                        if (vault.mode == VaultMode.DECRYPT) {
                            FilledTonalButton(
                                onClick = onLoadOutputToTerminal,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("vault_run_unlocked_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Run in Terminal")
                            }
                        }
                    }
                }
            }
        }

        // Vault History Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Vault Activity",
                    style = MaterialTheme.typography.titleMedium,
                    color = DzPalette.TextPrimary
                )
                if (state.vaultHistory.isNotEmpty()) {
                    IconButton(
                        onClick = onClearHistory,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("vault_clear_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Clear vault history",
                            tint = DzPalette.TextMuted
                        )
                    }
                }
            }
        }

        if (state.vaultHistory.isEmpty()) {
            item {
                DzGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No encryption or decryption activity recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DzPalette.TextMuted
                    )
                }
            }
        } else {
            items(state.vaultHistory, key = { it.id }) { entry ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = DzPalette.SlateElevated,
                    border = BorderStroke(1.dp, DzPalette.HairlineBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            val opColor = if (entry.operation == "SEALED") {
                                MaterialTheme.colorScheme.primary
                            } else {
                                DzPalette.SuccessGreen
                            }
                            Icon(
                                imageVector = if (entry.operation == "SEALED") Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = null,
                                tint = opColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = entry.fileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = DzPalette.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${entry.operation} · ${entry.format} · ${entry.sizeBytes} B",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DzPalette.TextSecondary
                                )
                            }
                        }
                        Text(
                            text = dateFormat.format(Date(entry.timestamp)),
                            style = MaterialTheme.typography.labelSmall,
                            color = DzPalette.TextMuted
                        )
                    }
                }
            }
        }
    }
}

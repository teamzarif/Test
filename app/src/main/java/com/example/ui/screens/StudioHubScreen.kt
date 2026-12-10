package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.firebase.GlobalAppConfigRecord
import com.example.firebase.TamperAlertRecord
import com.example.firebase.VipFreePostRecord
import com.example.firebase.VipKeyRecord
import com.example.firebase.VipTier
import com.example.ui.DzStudioUiState
import com.example.ui.components.DzGlassCard
import com.example.ui.components.DzStudioBrandBadge
import com.example.ui.theme.DzAccentPreset
import com.example.ui.theme.DzPalette
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StudioHubScreen(
    state: DzStudioUiState,
    onUpdateHeader: (String, String) -> Unit,
    onSelectAccent: (DzAccentPreset) -> Unit,
    onSetFontSize: (Float) -> Unit,
    onSetWordWrap: (Boolean) -> Unit,
    onSetAutoScroll: (Boolean) -> Unit,
    onSetAutoClear: (Boolean) -> Unit,
    onSetShowTimestamps: (Boolean) -> Unit,
    onSetShowMacros: (Boolean) -> Unit,
    onUpdateMacros: (String, String, String, String) -> Unit,
    onResetSettings: () -> Unit,
    onRedeemVipKey: (String) -> Unit,
    onCreateCloudVipKey: (label: String, tier: VipTier, prefix: String, durationHours: Long, maxUsers: Long, customCode: String?) -> Unit,
    onIncreaseVipKeySlots: (VipKeyRecord, Long) -> Unit,
    onToggleCloudVipKey: (VipKeyRecord) -> Unit,
    onDeleteCloudVipKey: (VipKeyRecord) -> Unit,
    onPublishCloudPost: (
        title: String,
        body: String,
        category: String,
        freeKeyCode: String,
        channelUrl: String,
        supportUrl: String,
        pinned: Boolean,
        isFreeVipBanner: Boolean,
    ) -> Unit,
    onDeleteCloudPost: (VipFreePostRecord) -> Unit,
    onSaveGlobalConfig: (GlobalAppConfigRecord) -> Unit,
    onResetGlobalConfig: () -> Unit,
    onSetUserBlocked: (uid: String, blocked: Boolean) -> Unit,
    onSetDeviceBlocked: (deviceId: String, blocked: Boolean, reason: String) -> Unit,
    onMarkTamperAlertRead: (TamperAlertRecord) -> Unit,
    onDeleteTamperAlert: (TamperAlertRecord) -> Unit,
    onUnlockAdminLockout: (deviceId: String) -> Unit,
    onVerifyAndSaveVercelConfig: (rawUrl: String, hmacSecret: String, adminPassport: String) -> Unit,
    onBuildApiV5Js: (hmacSecret: String, adminPassport: String) -> String,
    onBuildVercelJson: () -> String,
    onExportTextFile: (fileName: String, content: String) -> Unit,
    onRunIntegrityScan: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedAdminSubTab by remember { mutableIntStateOf(0) }
    val settings = state.settings
    val cloud = state.cloud
    val expiryFormatter = remember { SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.US) }

    val tabs = remember(cloud.isAdmin) {
        buildList {
            add("Studio" to Icons.Rounded.Palette)
            add("VIP & Feed" to Icons.Rounded.Key)
            if (cloud.isAdmin) {
                add("Admin" to Icons.Rounded.AdminPanelSettings)
            }
            add("Security" to Icons.Rounded.Security)
        }
    }
    val safeTabIndex = selectedTab.coerceIn(0, tabs.lastIndex)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Sovereign DZ Team Hero Banner + Account Status
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(178.dp)
                    .clip(MaterialTheme.shapes.large)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        MaterialTheme.shapes.large
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_dz_hero_banner),
                    contentDescription = stringResource(R.string.cd_hero_banner),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    DzPalette.ObsidianCanvas.copy(alpha = 0.45f),
                                    DzPalette.ObsidianCanvas.copy(alpha = 0.94f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                                    text = "${cloud.displayName} · ${if (cloud.isAdmin) "Admin" else if (state.isVipValid) "VIP" else "Member"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onSignOut,
                            border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("hub_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "Sign Out",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sign Out", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HubStatChip("Cloud Scripts", cloud.cloudScripts.size.toString(), Modifier.weight(1f))
                        HubStatChip("Vault Logs", cloud.cloudVaultLogs.size.toString(), Modifier.weight(1f))
                        HubStatChip("Posts", cloud.publicPosts.size.toString(), Modifier.weight(1f))
                    }
                }
            }
        }

        // Hub Sub-Tabs
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { index, (label, icon) ->
                    SegmentedButton(
                        selected = safeTabIndex == index,
                        onClick = { selectedTab = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                        icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("hub_tab_$index")
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        when (tabs[safeTabIndex].first) {
            "Studio" -> {
                item {
                    var titleInput by remember(settings.headerTitle) { mutableStateOf(settings.headerTitle) }
                    var subtitleInput by remember(settings.headerSubtitle) { mutableStateOf(settings.headerSubtitle) }

                    DzGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Studio Branding & Theme",
                            style = MaterialTheme.typography.titleMedium,
                            color = DzPalette.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = titleInput,
                                onValueChange = { titleInput = it },
                                label = { Text("Header Title") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("hub_title_input")
                            )
                            OutlinedTextField(
                                value = subtitleInput,
                                onValueChange = { subtitleInput = it },
                                label = { Text("Subtitle") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("hub_subtitle_input")
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { onUpdateHeader(titleInput, subtitleInput) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("hub_save_header_button")
                        ) {
                            Text("Apply Studio Title")
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Accent Palette",
                            style = MaterialTheme.typography.titleSmall,
                            color = DzPalette.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DzAccentPreset.entries.forEach { preset ->
                                val active = settings.accentPreset == preset
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = if (active) preset.primary.copy(alpha = 0.16f) else DzPalette.SlateElevated,
                                    border = BorderStroke(
                                        if (active) 1.5.dp else 1.dp,
                                        if (active) preset.primary else DzPalette.HairlineBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable { onSelectAccent(preset) }
                                        .testTag("accent_preset_${preset.name.lowercase()}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(preset.primary)
                                        )
                                        Text(
                                            text = preset.displayName.substringBefore(' '),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (active) preset.primary else DzPalette.TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    DzGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Terminal Preferences",
                            style = MaterialTheme.typography.titleMedium,
                            color = DzPalette.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Console Font Size",
                                style = MaterialTheme.typography.bodyMedium,
                                color = DzPalette.TextSecondary
                            )
                            Text(
                                text = "${settings.terminalFontSizeSp.toInt()} sp",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.terminalFontSizeSp,
                            onValueChange = onSetFontSize,
                            valueRange = 10f..20f,
                            steps = 9,
                            modifier = Modifier.testTag("hub_font_size_slider")
                        )

                        StudioSwitchRow(
                            title = "Word Wrap Output",
                            subtitle = "Wrap long terminal lines inside viewport",
                            checked = settings.terminalWordWrap,
                            onCheckedChange = onSetWordWrap,
                            tag = "switch_word_wrap"
                        )
                        StudioSwitchRow(
                            title = "Auto-Scroll Console",
                            subtitle = "Keep newest log lines in view",
                            checked = settings.autoScrollTerminal,
                            onCheckedChange = onSetAutoScroll,
                            tag = "switch_auto_scroll"
                        )
                        StudioSwitchRow(
                            title = "Auto-Clear on Restart",
                            subtitle = "Reset output buffer before each script run",
                            checked = settings.autoClearOnRestart,
                            onCheckedChange = onSetAutoClear,
                            tag = "switch_auto_clear"
                        )
                        StudioSwitchRow(
                            title = "Show Line Timestamps",
                            subtitle = "Prefix terminal output with HH:mm:ss",
                            checked = settings.showTimestamps,
                            onCheckedChange = onSetShowTimestamps,
                            tag = "switch_timestamps"
                        )
                        StudioSwitchRow(
                            title = "Show Quick Macros Bar",
                            subtitle = "Display one-tap command pills above dock",
                            checked = settings.showQuickMacros,
                            onCheckedChange = onSetShowMacros,
                            tag = "switch_quick_macros"
                        )
                    }
                }

                item {
                    var l1 by remember(settings.macro1Label) { mutableStateOf(settings.macro1Label) }
                    var c1 by remember(settings.macro1Command) { mutableStateOf(settings.macro1Command) }
                    var l2 by remember(settings.macro2Label) { mutableStateOf(settings.macro2Label) }
                    var c2 by remember(settings.macro2Command) { mutableStateOf(settings.macro2Command) }

                    DzGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Quick Macro Shortcuts",
                            style = MaterialTheme.typography.titleMedium,
                            color = DzPalette.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = l1,
                                onValueChange = { l1 = it },
                                label = { Text("Macro 1 Label") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f)
                            )
                            OutlinedTextField(
                                value = c1,
                                onValueChange = { c1 = it },
                                label = { Text("Command") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = l2,
                                onValueChange = { l2 = it },
                                label = { Text("Macro 2 Label") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f)
                            )
                            OutlinedTextField(
                                value = c2,
                                onValueChange = { c2 = it },
                                label = { Text("Command") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { onUpdateMacros(l1, c1, l2, c2) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("hub_save_macros_button")
                            ) {
                                Text("Save Macros")
                            }
                            OutlinedButton(
                                onClick = onResetSettings,
                                border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("hub_reset_defaults_button")
                            ) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reset")
                            }
                        }
                    }
                }
            }

            "VIP & Feed" -> {
                // VIP License Portal Card
                item {
                    var keyInput by remember { mutableStateOf("") }
                    val profile = cloud.userProfile

                    DzGlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "VIP License & Access",
                                style = MaterialTheme.typography.titleMedium,
                                color = DzPalette.TextPrimary
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (state.isVipValid) DzPalette.SuccessGreen.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = if (cloud.isAdmin) "ADMIN ACCESS" else if (state.isVipValid) "VIP ACTIVE" else "STANDARD",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (state.isVipValid) DzPalette.SuccessGreen else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (profile != null && profile.hasValidVip()) {
                            val expLabel = if (profile.vipExpiresAtMs > 0L) {
                                "Remaining ${cloud.vipRemainingText} (until ${expiryFormatter.format(Date(profile.vipExpiresAtMs))})"
                            } else {
                                "Lifetime access"
                            }
                            Text(
                                text = "Active Key: ${profile.vipKeyId} (${profile.vipTier}) · $expLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = DzPalette.SuccessGreen
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        OutlinedTextField(
                            value = keyInput,
                            onValueChange = { keyInput = it.uppercase() },
                            label = { Text("Enter DZ Team VIP Key") },
                            placeholder = { Text("DZ-PRO-XXXX") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hub_redeem_vip_input")
                        )

                        cloud.vipRedeemMessage?.let { msg ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (cloud.vipRedeemError) DzPalette.ErrorRose else DzPalette.SuccessGreen
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { onRedeemVipKey(keyInput) },
                            enabled = !cloud.vipRedeemBusy && keyInput.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("hub_redeem_vip_button")
                        ) {
                            if (cloud.vipRedeemBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text("Activate VIP Key")
                        }

                        val chanUrl = cloud.appConfig.channelUrl.trim()
                        val supUrl = cloud.appConfig.supportUrl.trim()
                        if (chanUrl.isNotBlank() || supUrl.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (chanUrl.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { runCatching { uriHandler.openUri(chanUrl) } },
                                        border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Telegram Channel", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                if (supUrl.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { runCatching { uriHandler.openUri(supUrl) } },
                                        border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Support Admin", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                // Admin-Only Broadcast Publisher
                if (cloud.isAdmin) {
                    item {
                        var postTitle by remember { mutableStateOf("") }
                        var postBody by remember { mutableStateOf("") }
                        var postCategory by remember { mutableStateOf("VIP Drop") }
                        var postFreeKey by remember { mutableStateOf("") }
                        var postPinned by remember { mutableStateOf(true) }

                        DzGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Publish Team Broadcast (v5_app_posts)",
                                style = MaterialTheme.typography.titleMedium,
                                color = DzPalette.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = postTitle,
                                    onValueChange = { postTitle = it },
                                    label = { Text("Broadcast Title") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .testTag("hub_notice_title_input")
                                )
                                OutlinedTextField(
                                    value = postCategory,
                                    onValueChange = { postCategory = it.take(24) },
                                    label = { Text("Tag") },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.7f)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = postFreeKey,
                                onValueChange = { postFreeKey = it.uppercase() },
                                label = { Text("Attached VIP Key (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = postBody,
                                onValueChange = { postBody = it },
                                label = { Text("Message or Free VIP Key Details") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("hub_notice_body_input")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(checked = postPinned, onCheckedChange = { postPinned = it })
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Pin to top", style = MaterialTheme.typography.bodySmall, color = DzPalette.TextSecondary)
                                }
                                FilledTonalButton(
                                    onClick = {
                                        onPublishCloudPost(
                                            postTitle,
                                            postBody,
                                            postCategory,
                                            postFreeKey,
                                            cloud.appConfig.channelUrl,
                                            cloud.appConfig.supportUrl,
                                            postPinned,
                                            false,
                                        )
                                        postTitle = ""
                                        postBody = ""
                                        postFreeKey = ""
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("hub_publish_notice_button")
                                ) {
                                    Text("Publish")
                                }
                            }
                        }
                    }
                }

                // Public Team Broadcasts Feed
                if (cloud.publicPosts.isEmpty()) {
                    item {
                        DzGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "No DZ Team cloud announcements posted yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DzPalette.TextSecondary
                            )
                        }
                    }
                } else {
                    items(cloud.publicPosts, key = { "post_${it.id}" }) { post ->
                        DzGlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = post.pinned || post.freeKeyCode.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (post.pinned) {
                                        Icon(
                                            imageVector = Icons.Rounded.PushPin,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = post.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = DzPalette.TextPrimary
                                        )
                                        Text(
                                            text = post.category,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                if (cloud.isAdmin) {
                                    IconButton(
                                        onClick = { onDeleteCloudPost(post) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete broadcast")
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = post.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = DzPalette.TextSecondary
                            )
                            if (post.freeKeyCode.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = { onRedeemVipKey(post.freeKeyCode) },
                                        enabled = !cloud.vipRedeemBusy,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text("Redeem ${post.freeKeyCode}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = { clipboard.setText(AnnotatedString(post.freeKeyCode)) },
                                        border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Copy", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "Admin" -> {
                hubAdminSectionItems(
                    state = state,
                    selectedSubTab = selectedAdminSubTab,
                    onSelectSubTab = { selectedAdminSubTab = it },
                    onCreateCloudVipKey = onCreateCloudVipKey,
                    onIncreaseVipKeySlots = onIncreaseVipKeySlots,
                    onToggleCloudVipKey = onToggleCloudVipKey,
                    onDeleteCloudVipKey = onDeleteCloudVipKey,
                    onPublishFreeVipBanner = { title, body, freeKeyCode, channelUrl, supportUrl ->
                        onPublishCloudPost(
                            title,
                            body,
                            "Free VIP",
                            freeKeyCode,
                            channelUrl,
                            supportUrl,
                            true,
                            true,
                        )
                    },
                    onSaveGlobalConfig = onSaveGlobalConfig,
                    onResetGlobalConfig = onResetGlobalConfig,
                    onSetUserBlocked = onSetUserBlocked,
                    onSetDeviceBlocked = onSetDeviceBlocked,
                    onMarkTamperAlertRead = onMarkTamperAlertRead,
                    onDeleteTamperAlert = onDeleteTamperAlert,
                    onUnlockAdminLockout = onUnlockAdminLockout,
                    onVerifyAndSaveVercelConfig = onVerifyAndSaveVercelConfig,
                    onBuildApiV5Js = onBuildApiV5Js,
                    onBuildVercelJson = onBuildVercelJson,
                    onExportTextFile = onExportTextFile,
                )
            }

            else -> {
                item {
                    val audit = state.securityAudit
                    val integrity = cloud.integrityReport
                    DzGlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = if (integrity?.clean != false) DzPalette.SuccessGreen else DzPalette.WarningAmber,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    text = "DZ Team Device Shield & Cloud Audit",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DzPalette.TextPrimary
                                )
                                Text(
                                    text = "Signed in as ${cloud.email}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DzPalette.TextSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        AuditRow("Device Shield ID", cloud.deviceId.take(20) + "…")
                        AuditBadgeRow("Runtime Integrity", integrity?.clean ?: true)

                        if (audit == null) {
                            Text("Running diagnostics…", style = MaterialTheme.typography.bodySmall, color = DzPalette.TextMuted)
                        } else {
                            AuditRow("Package ID", audit.packageName)
                            AuditRow("Version", audit.versionName)
                            AuditRow("Device", audit.deviceLabel)
                            AuditRow("OS", audit.androidVersion)
                            AuditRow("Cloud Scripts", "${cloud.cloudScripts.size} synced")
                            AuditRow("Cloud Vault Logs", "${cloud.cloudVaultLogs.size} events")
                            AuditBadgeRow("Android KeyStore", audit.androidKeyStoreAvailable)
                            AuditBadgeRow("AES-256-GCM Cipher", audit.aesGcmAvailable)

                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "APK Signing SHA-256",
                                style = MaterialTheme.typography.labelMedium,
                                color = DzPalette.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = DzPalette.TerminalCanvas,
                                border = BorderStroke(1.dp, DzPalette.HairlineBorder)
                            ) {
                                Text(
                                    text = audit.signingSha256,
                                    style = TextStyle(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { clipboard.setText(AnnotatedString(audit.toFormattedReport())) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("hub_copy_audit_button")
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy Audit")
                                }
                                FilledTonalButton(
                                    onClick = onRunIntegrityScan,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("hub_scan_integrity_button")
                                ) {
                                    Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Integrity Scan")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubStatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = DzPalette.GlassSurface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, DzPalette.HairlineBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = DzPalette.TextSecondary
            )
        }
    }
}

@Composable
private fun StudioSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = DzPalette.TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = DzPalette.TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun AuditRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = DzPalette.TextSecondary)
        Text(
            text = value,
            style = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = DzPalette.TextPrimary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

@Composable
private fun AuditBadgeRow(label: String, ok: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = DzPalette.TextSecondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (ok) DzPalette.SuccessGreen else DzPalette.ErrorRose,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = if (ok) "VERIFIED" else "ALERT",
                style = MaterialTheme.typography.labelSmall,
                color = if (ok) DzPalette.SuccessGreen else DzPalette.ErrorRose
            )
        }
    }
}

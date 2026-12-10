package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.firebase.AdminLockoutRecord
import com.example.firebase.BlockedDeviceRecord
import com.example.firebase.GlobalAppConfigRecord
import com.example.firebase.TamperAlertRecord
import com.example.firebase.VipKeyRecord
import com.example.firebase.VipTier
import com.example.network.VercelGatewayClient
import com.example.ui.DzStudioUiState
import com.example.ui.components.DzGlassCard
import com.example.ui.theme.DzPalette
import com.example.ui.theme.JetBrainsMonoFontFamily

fun LazyListScope.hubAdminSectionItems(
    state: DzStudioUiState,
    selectedSubTab: Int,
    onSelectSubTab: (Int) -> Unit,
    onCreateCloudVipKey: (label: String, tier: VipTier, prefix: String, durationHours: Long, maxUsers: Long, customCode: String?) -> Unit,
    onIncreaseVipKeySlots: (VipKeyRecord, Long) -> Unit,
    onToggleCloudVipKey: (VipKeyRecord) -> Unit,
    onDeleteCloudVipKey: (VipKeyRecord) -> Unit,
    onPublishFreeVipBanner: (title: String, body: String, freeKeyCode: String, channelUrl: String, supportUrl: String) -> Unit,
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
) {
    val subTabs = listOf(
        "Keys (${state.cloud.adminVipKeys.size})",
        "Config & Vercel",
        "Shield (${state.cloud.adminTamperAlerts.count { !it.read }})"
    )
    val safeSubTab = selectedSubTab.coerceIn(0, subTabs.lastIndex)

    item {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            subTabs.forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = safeSubTab == idx,
                    onClick = { onSelectSubTab(idx) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = subTabs.size),
                    modifier = Modifier.testTag("admin_subtab_$idx")
                ) {
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    when (safeSubTab) {
        0 -> adminKeysTabItems(
            state = state,
            onCreateCloudVipKey = onCreateCloudVipKey,
            onIncreaseVipKeySlots = onIncreaseVipKeySlots,
            onToggleCloudVipKey = onToggleCloudVipKey,
            onDeleteCloudVipKey = onDeleteCloudVipKey,
            onPublishFreeVipBanner = onPublishFreeVipBanner,
        )

        1 -> adminConfigAndVercelItems(
            state = state,
            onSaveGlobalConfig = onSaveGlobalConfig,
            onResetGlobalConfig = onResetGlobalConfig,
            onVerifyAndSaveVercelConfig = onVerifyAndSaveVercelConfig,
            onBuildApiV5Js = onBuildApiV5Js,
            onBuildVercelJson = onBuildVercelJson,
            onExportTextFile = onExportTextFile,
        )

        else -> adminDevicesAndAlertsItems(
            state = state,
            onSetUserBlocked = onSetUserBlocked,
            onSetDeviceBlocked = onSetDeviceBlocked,
            onMarkTamperAlertRead = onMarkTamperAlertRead,
            onDeleteTamperAlert = onDeleteTamperAlert,
            onUnlockAdminLockout = onUnlockAdminLockout,
        )
    }
}

private fun LazyListScope.adminKeysTabItems(
    state: DzStudioUiState,
    onCreateCloudVipKey: (label: String, tier: VipTier, prefix: String, durationHours: Long, maxUsers: Long, customCode: String?) -> Unit,
    onIncreaseVipKeySlots: (VipKeyRecord, Long) -> Unit,
    onToggleCloudVipKey: (VipKeyRecord) -> Unit,
    onDeleteCloudVipKey: (VipKeyRecord) -> Unit,
    onPublishFreeVipBanner: (title: String, body: String, freeKeyCode: String, channelUrl: String, supportUrl: String) -> Unit,
) {
    // 1. Free VIP Drop Banner Editor (v5_app_posts/vip_free)
    item {
        val currentFree = state.cloud.freeVipPost
        var bannerTitle by remember(currentFree?.title) { mutableStateOf(currentFree?.title ?: "Free VIP Drop") }
        var bannerBody by remember(currentFree?.body) {
            mutableStateOf(currentFree?.body ?: "Claim the community key below to unlock VIP runtime.")
        }
        var freeKeyCode by remember(currentFree?.freeKeyCode) { mutableStateOf(currentFree?.freeKeyCode.orEmpty()) }
        var bannerChannel by remember(currentFree?.channelUrl, state.cloud.appConfig.channelUrl) {
            mutableStateOf(currentFree?.channelUrl?.ifBlank { state.cloud.appConfig.channelUrl } ?: state.cloud.appConfig.channelUrl)
        }
        var bannerSupport by remember(currentFree?.supportUrl, state.cloud.appConfig.supportUrl) {
            mutableStateOf(currentFree?.supportUrl?.ifBlank { state.cloud.appConfig.supportUrl } ?: state.cloud.appConfig.supportUrl)
        }

        DzGlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                Text(
                    text = "Free VIP Drop Banner (v5_app_posts/vip_free)",
                    style = MaterialTheme.typography.titleMedium,
                    color = DzPalette.TextPrimary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = bannerTitle,
                    onValueChange = { bannerTitle = it },
                    label = { Text("Banner Title") },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f)
                )
                OutlinedTextField(
                    value = freeKeyCode,
                    onValueChange = { freeKeyCode = it.uppercase() },
                    label = { Text("Free Key Code") },
                    placeholder = { Text("DZ-FREE-XXXX") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = bannerBody,
                onValueChange = { bannerBody = it },
                label = { Text("Announcement Message") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = bannerChannel,
                    onValueChange = { bannerChannel = it },
                    label = { Text("Channel Link") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = bannerSupport,
                    onValueChange = { bannerSupport = it },
                    label = { Text("Support Link") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            FilledTonalButton(
                onClick = { onPublishFreeVipBanner(bannerTitle, bannerBody, freeKeyCode, bannerChannel, bannerSupport) },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("admin_publish_free_vip_banner_button")
            ) {
                Text("Update Free VIP Drop Banner")
            }
        }
    }

    // 2. Cloud VIP Key Generator
    item {
        var keyLabel by remember { mutableStateOf("Member Access") }
        var keyPrefix by remember { mutableStateOf("DZ") }
        var customCode by remember { mutableStateOf("") }
        var durationHoursInput by remember { mutableStateOf("24") }
        var maxUsersInput by remember { mutableStateOf("1") }
        var selectedTier by remember { mutableStateOf(VipTier.PRO) }

        DzGlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
            Text(
                text = "Cloud VIP Key Generator (v5_vip_keys)",
                style = MaterialTheme.typography.titleMedium,
                color = DzPalette.TextPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = keyLabel,
                    onValueChange = { keyLabel = it },
                    label = { Text("Label") },
                    singleLine = true,
                    modifier = Modifier.weight(1.3f)
                )
                OutlinedTextField(
                    value = keyPrefix,
                    onValueChange = { keyPrefix = it.take(6) },
                    label = { Text("Prefix") },
                    singleLine = true,
                    modifier = Modifier.weight(0.7f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = customCode,
                onValueChange = { customCode = it.uppercase() },
                label = { Text("Custom Key Code (optional)") },
                placeholder = { Text("Leave blank for random key") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = durationHoursInput,
                    onValueChange = { durationHoursInput = it.filter(Char::isDigit).take(4) },
                    label = { Text("Hours (1-8760)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = maxUsersInput,
                    onValueChange = { maxUsersInput = it.filter(Char::isDigit).take(3) },
                    label = { Text("Max Slots (1-500)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VipTier.entries.forEach { tier ->
                    val active = selectedTier == tier
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else DzPalette.SlateElevated,
                        border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else DzPalette.HairlineBorder),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedTier = tier }
                    ) {
                        Text(
                            text = tier.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) MaterialTheme.colorScheme.primary else DzPalette.TextSecondary,
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = {
                    val hrs = durationHoursInput.toLongOrNull()?.coerceIn(1L, 8760L) ?: 24L
                    val slots = maxUsersInput.toLongOrNull()?.coerceIn(1L, 500L) ?: 1L
                    onCreateCloudVipKey(
                        keyLabel,
                        selectedTier,
                        keyPrefix,
                        hrs,
                        slots,
                        customCode.trim().ifBlank { null },
                    )
                    customCode = ""
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("admin_create_vip_key_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Create Cloud VIP Key")
            }
        }
    }

    items(state.cloud.adminVipKeys, key = { "cloud_key_${it.keyCode}" }) { keyItem ->
        val clipboard = LocalClipboardManager.current
        val used = maxOf(keyItem.usedCount, keyItem.redeemedUids.size.toLong())
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = DzPalette.SlateElevated,
            border = BorderStroke(
                1.dp,
                if (keyItem.active) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                else DzPalette.HairlineBorder
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = keyItem.keyCode,
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 14.sp,
                                color = if (keyItem.active) MaterialTheme.colorScheme.primary else DzPalette.TextMuted
                            )
                        )
                        Text(
                            text = "${keyItem.label} · ${keyItem.tier} · ${keyItem.durationHours}h · $used/${keyItem.maxUsers} slots",
                            style = MaterialTheme.typography.bodySmall,
                            color = DzPalette.TextSecondary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { clipboard.setText(AnnotatedString(keyItem.keyCode)) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy VIP key")
                        }
                        Switch(
                            checked = keyItem.active,
                            onCheckedChange = { onToggleCloudVipKey(keyItem) }
                        )
                        IconButton(
                            onClick = { onDeleteCloudVipKey(keyItem) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete VIP key")
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onIncreaseVipKeySlots(keyItem, 1L) },
                        border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("+1 Slot", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onIncreaseVipKeySlots(keyItem, 5L) },
                        border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("+5 Slots", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.adminConfigAndVercelItems(
    state: DzStudioUiState,
    onSaveGlobalConfig: (GlobalAppConfigRecord) -> Unit,
    onResetGlobalConfig: () -> Unit,
    onVerifyAndSaveVercelConfig: (rawUrl: String, hmacSecret: String, adminPassport: String) -> Unit,
    onBuildApiV5Js: (hmacSecret: String, adminPassport: String) -> String,
    onBuildVercelJson: () -> String,
    onExportTextFile: (fileName: String, content: String) -> Unit,
) {
    // 1. Global v5 App Config
    item {
        val cfg = state.cloud.appConfig
        var title by remember(cfg.headerTitle) { mutableStateOf(cfg.headerTitle) }
        var subtitle by remember(cfg.headerSubtitle) { mutableStateOf(cfg.headerSubtitle) }
        var notice by remember(cfg.maintenanceNotice) { mutableStateOf(cfg.maintenanceNotice) }
        var welcomeNote by remember(cfg.vipWelcomeNote) { mutableStateOf(cfg.vipWelcomeNote) }
        var vipOnly by remember(cfg.vipOnlyLaunch) { mutableStateOf(cfg.vipOnlyLaunch) }
        var supportUrl by remember(cfg.supportUrl) { mutableStateOf(cfg.supportUrl) }
        var channelUrl by remember(cfg.channelUrl) { mutableStateOf(cfg.channelUrl) }

        DzGlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "Global v5 Config (v5_app_config/global)",
                    style = MaterialTheme.typography.titleMedium,
                    color = DzPalette.TextPrimary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("App Header") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = subtitle,
                    onValueChange = { subtitle = it },
                    label = { Text("Subtitle") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = notice,
                onValueChange = { notice = it },
                label = { Text("Global Maintenance Notice (optional)") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = welcomeNote,
                onValueChange = { welcomeNote = it },
                label = { Text("VIP Portal Welcome Note") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = supportUrl,
                    onValueChange = { supportUrl = it },
                    label = { Text("Support URL") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = channelUrl,
                    onValueChange = { channelUrl = it },
                    label = { Text("Channel URL") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text("VIP-Only Launch Gate", style = MaterialTheme.typography.titleSmall, color = DzPalette.TextPrimary)
                    Text("Require an active VIP key to execute scripts", style = MaterialTheme.typography.bodySmall, color = DzPalette.TextSecondary)
                }
                Switch(
                    checked = vipOnly,
                    onCheckedChange = { vipOnly = it },
                    modifier = Modifier.testTag("admin_vip_only_switch")
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        onSaveGlobalConfig(
                            cfg.copy(
                                headerTitle = title,
                                headerSubtitle = subtitle,
                                maintenanceNotice = notice,
                                vipWelcomeNote = welcomeNote,
                                vipOnlyLaunch = vipOnly,
                                supportUrl = supportUrl,
                                channelUrl = channelUrl,
                            )
                        )
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .minimumInteractiveComponentSize()
                        .testTag("admin_save_global_config_button")
                ) {
                    Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Push Config")
                }
                OutlinedButton(
                    onClick = onResetGlobalConfig,
                    border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                    modifier = Modifier
                        .weight(0.8f)
                        .minimumInteractiveComponentSize()
                        .testTag("admin_reset_global_config_button")
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset")
                }
            }
        }
    }

    // 2. Vercel /api/v5 Gateway & Vault Secrets (v5_vercel_vault/secrets)
    item {
        val clipboard = LocalClipboardManager.current
        val secrets = state.cloud.vercelSecrets
        var vercelUrl by remember(state.cloud.appConfig.vercelApiUrl, secrets?.vercelApiUrl) {
            mutableStateOf(
                secrets?.vercelApiUrl?.ifBlank { state.cloud.appConfig.vercelApiUrl }
                    ?: state.cloud.appConfig.vercelApiUrl
            )
        }
        var hmacSecret by remember(secrets?.hmacSecret) {
            mutableStateOf(secrets?.hmacSecret.orEmpty())
        }
        var adminPassport by remember(secrets?.adminPassport) {
            mutableStateOf(secrets?.adminPassport.orEmpty())
        }

        DzGlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Public, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Text(
                    text = "Vercel /api/v5 Gateway & Vault Secrets",
                    style = MaterialTheme.typography.titleMedium,
                    color = DzPalette.TextPrimary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = vercelUrl,
                onValueChange = { vercelUrl = it },
                label = { Text("https://your-app.vercel.app/api/v5") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_vercel_url_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = hmacSecret,
                    onValueChange = { hmacSecret = it },
                    label = { Text("HMAC-SHA256 Secret") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = { hmacSecret = VercelGatewayClient.generateHmacSecret() },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Gen")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = adminPassport,
                    onValueChange = { adminPassport = it },
                    label = { Text("Admin Passport (X-Dz-Admin)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = { adminPassport = VercelGatewayClient.generateAdminPassport() },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Gen")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = { onVerifyAndSaveVercelConfig(vercelUrl, hmacSecret, adminPassport) },
                enabled = !state.cloud.vercelBusy && vercelUrl.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("admin_verify_save_vercel_button")
            ) {
                if (state.cloud.vercelBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Verify Endpoint & Save Secrets")
            }

            state.cloud.vercelVerifyResult?.let { vr ->
                Spacer(modifier = Modifier.height(8.dp))
                val c = if (vr.reachable) DzPalette.SuccessGreen else DzPalette.ErrorRose
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = c.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, c.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "${if (vr.reachable) "ONLINE" else "OFFLINE"} · ${vr.summary}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    )
                }
            }

            state.cloud.vercelTelemetry?.let { tel ->
                if (tel.reachable) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${tel.service} · Check-ins: ${tel.checkInCount} · Blocked: ${tel.blockedCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = DzPalette.TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(onBuildApiV5Js(hmacSecret, adminPassport)))
                    },
                    border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copy api/v5.js", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = {
                        onExportTextFile("v5.js", onBuildApiV5Js(hmacSecret, adminPassport))
                    },
                    border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save api/v5.js", style = MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { clipboard.setText(AnnotatedString(onBuildVercelJson())) },
                    border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copy vercel.json", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = { onExportTextFile("vercel.json", onBuildVercelJson()) },
                    border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save vercel.json", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

private fun LazyListScope.adminDevicesAndAlertsItems(
    state: DzStudioUiState,
    onSetUserBlocked: (uid: String, blocked: Boolean) -> Unit,
    onSetDeviceBlocked: (deviceId: String, blocked: Boolean, reason: String) -> Unit,
    onMarkTamperAlertRead: (TamperAlertRecord) -> Unit,
    onDeleteTamperAlert: (TamperAlertRecord) -> Unit,
    onUnlockAdminLockout: (deviceId: String) -> Unit,
) {
    // 1. Device Ban Quick Action
    item {
        var banDeviceId by remember { mutableStateOf("") }
        var banReason by remember { mutableStateOf("Restricted by DZ Team Admin") }
        DzGlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Device Shield Ban Manager (v5_blocked_devices)",
                style = MaterialTheme.typography.titleMedium,
                color = DzPalette.TextPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = banDeviceId,
                onValueChange = { banDeviceId = it.trim() },
                label = { Text("Device ID (64-hex SHA256)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = banReason,
                onValueChange = { banReason = it },
                label = { Text("Restriction Reason") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    if (banDeviceId.isNotBlank()) {
                        onSetDeviceBlocked(banDeviceId, true, banReason)
                        banDeviceId = ""
                    }
                },
                enabled = banDeviceId.isNotBlank(),
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ban Device ID")
            }
        }
    }

    // 2. Tamper Alerts
    if (state.cloud.adminTamperAlerts.isNotEmpty()) {
        item {
            Text(
                text = "Tamper Alerts (${state.cloud.adminTamperAlerts.size})",
                style = MaterialTheme.typography.titleMedium,
                color = DzPalette.TextPrimary
            )
        }
        items(state.cloud.adminTamperAlerts, key = { "tamper_${it.id}" }) { alert ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = DzPalette.SlateElevated,
                border = BorderStroke(
                    1.dp,
                    if (!alert.read) DzPalette.WarningAmber.copy(alpha = 0.6f) else DzPalette.HairlineBorder
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (!alert.read) DzPalette.WarningAmber else DzPalette.TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = alert.reason.ifBlank { "Integrity Warning" },
                                style = MaterialTheme.typography.titleSmall,
                                color = DzPalette.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${alert.deviceLabel} · ${alert.deviceId.take(12)}…",
                            style = MaterialTheme.typography.labelSmall,
                            color = DzPalette.TextSecondary
                        )
                        if (alert.details.isNotBlank()) {
                            Text(
                                text = alert.details,
                                style = MaterialTheme.typography.bodySmall,
                                color = DzPalette.TextMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row {
                        IconButton(
                            onClick = { onMarkTamperAlertRead(alert) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MarkEmailRead,
                                contentDescription = if (alert.read) "Mark unread" else "Mark read",
                                tint = if (alert.read) DzPalette.SuccessGreen else DzPalette.TextSecondary
                            )
                        }
                        IconButton(
                            onClick = { onDeleteTamperAlert(alert) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete alert")
                        }
                    }
                }
            }
        }
    }

    // 3. Admin Lockouts
    if (state.cloud.adminLockouts.isNotEmpty()) {
        item {
            Text(
                text = "Admin Lockouts (${state.cloud.adminLockouts.size})",
                style = MaterialTheme.typography.titleMedium,
                color = DzPalette.TextPrimary
            )
        }
        items(state.cloud.adminLockouts, key = { "lockout_${it.deviceId}" }) { lockout: AdminLockoutRecord ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = DzPalette.SlateElevated,
                border = BorderStroke(1.dp, DzPalette.HairlineBorder)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = lockout.deviceId.take(20) + "…",
                            style = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = DzPalette.TextPrimary)
                        )
                        Text(
                            text = "Attempts: ${lockout.failedAttempts} · Locked: ${lockout.isCurrentlyLocked()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (lockout.isCurrentlyLocked()) DzPalette.ErrorRose else DzPalette.TextSecondary
                        )
                    }
                    FilledTonalButton(
                        onClick = { onUnlockAdminLockout(lockout.deviceId) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Unlock")
                    }
                }
            }
        }
    }

    // 4. Blocked Devices List
    if (state.cloud.adminBlockedDevices.isNotEmpty()) {
        item {
            Text(
                text = "Blocked Devices (${state.cloud.adminBlockedDevices.size})",
                style = MaterialTheme.typography.titleMedium,
                color = DzPalette.TextPrimary
            )
        }
        items(state.cloud.adminBlockedDevices, key = { "blk_dev_${it.deviceId}" }) { dev: BlockedDeviceRecord ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = DzPalette.SlateElevated,
                border = BorderStroke(
                    1.dp,
                    if (dev.blocked) DzPalette.ErrorRose.copy(alpha = 0.5f) else DzPalette.HairlineBorder
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = dev.deviceId.take(20) + "…",
                            style = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = DzPalette.TextPrimary)
                        )
                        Text(
                            text = dev.reason.ifBlank { "No reason provided" },
                            style = MaterialTheme.typography.bodySmall,
                            color = DzPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = dev.blocked,
                        onCheckedChange = { onSetDeviceBlocked(dev.deviceId, it, dev.reason) }
                    )
                }
            }
        }
    }

    // 5. Registered Users Access List
    item {
        Text(
            text = "Registered Users (${state.cloud.adminUsers.size})",
            style = MaterialTheme.typography.titleMedium,
            color = DzPalette.TextPrimary
        )
    }

    items(state.cloud.adminUsers, key = { "user_${it.userId}" }) { user ->
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = DzPalette.SlateElevated,
            border = BorderStroke(
                1.dp,
                if (user.blocked) DzPalette.ErrorRose.copy(alpha = 0.5f) else DzPalette.HairlineBorder
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = user.displayName.ifBlank { "DZ Member" },
                            style = MaterialTheme.typography.titleSmall,
                            color = DzPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${user.email} · ${user.deviceLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = DzPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (user.hasValidVip()) "VIP: ${user.vipKeyId} (${user.vipTier})" else "Free tier · Check-ins: ${user.checkInCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (user.hasValidVip()) DzPalette.SuccessGreen else DzPalette.TextMuted
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Block,
                            contentDescription = "Block status",
                            tint = if (user.blocked) DzPalette.ErrorRose else DzPalette.TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Switch(
                            checked = user.blocked,
                            enabled = user.userId != state.cloud.currentUserId,
                            onCheckedChange = { onSetUserBlocked(user.userId, it) }
                        )
                    }
                }
                if (user.deviceId.isNotBlank() && user.userId != state.cloud.currentUserId) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Device: ${user.deviceId.take(14)}…",
                            style = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = DzPalette.TextMuted)
                        )
                        TextButton(
                            onClick = { onSetDeviceBlocked(user.deviceId, true, "Banned via ${user.email}") },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Ban Device", style = MaterialTheme.typography.labelSmall, color = DzPalette.ErrorRose)
                        }
                    }
                }
            }
        }
    }
}

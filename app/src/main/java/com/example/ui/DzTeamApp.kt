package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.local.DzScriptEntity
import com.example.firebase.FirebaseRuntimeConfig
import com.example.firebase.authStateFlow
import com.example.firebase.signOutUser
import com.example.ui.components.FloatingMiniConsoleOverlay
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ScriptsScreen
import com.example.ui.screens.StudioHubScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.DzAccentPreset
import com.example.ui.theme.DzPalette
import com.example.ui.theme.DzTeamTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

const val ROUTE_TERMINAL = "terminal"
const val ROUTE_SCRIPTS = "scripts"
const val ROUTE_VAULT = "vault"
const val ROUTE_HUB = "hub"

private data class DzNavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val dzDestinations = listOf(
    DzNavDestination(
        route = ROUTE_TERMINAL,
        labelRes = R.string.nav_terminal,
        selectedIcon = Icons.Rounded.Terminal,
        unselectedIcon = Icons.Outlined.Terminal
    ),
    DzNavDestination(
        route = ROUTE_SCRIPTS,
        labelRes = R.string.nav_scripts,
        selectedIcon = Icons.Rounded.Code,
        unselectedIcon = Icons.Outlined.Code
    ),
    DzNavDestination(
        route = ROUTE_VAULT,
        labelRes = R.string.nav_vault,
        selectedIcon = Icons.Rounded.Lock,
        unselectedIcon = Icons.Outlined.Lock
    ),
    DzNavDestination(
        route = ROUTE_HUB,
        labelRes = R.string.nav_hub,
        selectedIcon = Icons.Rounded.Hub,
        unselectedIcon = Icons.Outlined.Hub
    ),
)

@Composable
fun DzTeamApp() {
    val context = LocalContext.current
    val appScope = rememberCoroutineScope()
    var firebaseReady by remember(context) {
        mutableStateOf(FirebaseRuntimeConfig.ensureFirebaseInitialized(context))
    }

    if (!firebaseReady) {
        DzTeamTheme(accentPreset = DzAccentPreset.CYAN) {
            FirebaseConfigMissingScreen(
                onConfigured = { firebaseReady = true }
            )
        }
        return
    }

    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    if (currentUser == null) {
        DzTeamTheme(accentPreset = DzAccentPreset.CYAN) {
            AuthScreen(
                onAuthSuccess = {
                    // authStateFlow automatically emits the signed-in FirebaseUser
                }
            )
        }
    } else {
        val uid = currentUser!!.uid
        key(uid) {
            val studioViewModel: DzStudioViewModel = viewModel(
                key = uid,
                factory = DzStudioViewModel.factory(context.applicationContext, uid)
            )
            DzAuthenticatedWorkspace(
                viewModel = studioViewModel,
                onSignOut = {
                    signOutUser(
                        credentialManager = CredentialManager.create(context),
                        scope = appScope,
                        onBeforeAuthSignOut = { studioViewModel.prepareForSignOut() }
                    )
                }
            )
        }
    }
}

@Composable
private fun FirebaseConfigMissingScreen(
    onConfigured: () -> Unit,
) {
    val context = LocalContext.current
    var jsonText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun applyConfig(rawJson: String) {
        val result = FirebaseRuntimeConfig.importAndInitialize(context, rawJson)
        result.onSuccess {
            errorMessage = null
            onConfigured()
        }.onFailure { err ->
            errorMessage = err.message ?: "Invalid google-services.json file."
        }
    }

    val pickJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Unable to read selected file.")
            }.onSuccess { content ->
                jsonText = content
                applyConfig(content)
            }.onFailure { err ->
                errorMessage = err.message ?: "Failed to read selected file."
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        DzPalette.ObsidianCanvas,
                        DzPalette.SlateElevated,
                        DzPalette.ObsidianCanvas,
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = DzPalette.GlassSurface,
            border = BorderStroke(1.dp, DzPalette.ErrorRose.copy(alpha = 0.5f)),
            modifier = Modifier.widthIn(max = 500.dp),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "DZ Team · Firebase Setup Needed",
                    style = MaterialTheme.typography.titleLarge,
                    color = DzPalette.ErrorRose,
                )
                Text(
                    text = "This APK was built without app/google-services.json, so Firebase Auth and Firestore were not bundled at compile time.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = DzPalette.TextPrimary,
                )
                Text(
                    text = "To fix permanently: place app/google-services.json from AI Studio into your GitHub repository's app/ folder and rebuild (or export the APK directly from AI Studio).",
                    style = MaterialTheme.typography.bodySmall,
                    color = DzPalette.TextSecondary,
                )
                Text(
                    text = "Or load google-services.json right now on this device:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )

                Button(
                    onClick = { pickJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("import_google_services_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import google-services.json")
                }

                OutlinedTextField(
                    value = jsonText,
                    onValueChange = {
                        jsonText = it
                        errorMessage = null
                    },
                    label = { Text("Or paste google-services.json") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_google_services_input"),
                )

                OutlinedButton(
                    onClick = { applyConfig(jsonText) },
                    enabled = jsonText.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("apply_google_services_button"),
                ) {
                    Text("Initialize Firebase")
                }

                errorMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DzPalette.ErrorRose.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, DzPalette.ErrorRose.copy(alpha = 0.45f)),
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = DzPalette.ErrorRose,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DzAuthenticatedWorkspace(
    viewModel: DzStudioViewModel,
    onSignOut: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_TERMINAL
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingExportText by remember { mutableStateOf("") }

    val importScriptLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importScriptFromUri(uri, context.contentResolver)
        }
    }

    val importVaultLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.loadFileIntoVault(uri, context.contentResolver)
        }
    }

    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null && pendingExportText.isNotEmpty()) {
            viewModel.writeTextToUri(uri, pendingExportText, context.contentResolver)
        }
        pendingExportText = ""
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    if (state.cloud.vipDialogOpen) {
        VipRedemptionDialog(
            state = state,
            onDismiss = { viewModel.setVipDialogOpen(false) },
            onRedeem = viewModel::redeemVipKey,
        )
    }

    state.cloud.vipCelebrationKey?.let { unlockedKeyLabel ->
        AlertDialog(
            onDismissRequest = viewModel::dismissVipCelebration,
            containerColor = DzPalette.SlateElevated,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Verified,
                    contentDescription = null,
                    tint = DzPalette.SuccessGreen,
                    modifier = Modifier.size(34.dp)
                )
            },
            title = {
                Text(
                    text = "DZ Team VIP Unlocked",
                    color = DzPalette.SuccessGreen
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Your license key $unlockedKeyLabel is now active and bound to this device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DzPalette.TextPrimary
                    )
                    if (state.cloud.vipRemainingText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = DzPalette.SuccessGreen.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, DzPalette.SuccessGreen.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "Remaining Time: ${state.cloud.vipRemainingText}",
                                style = MaterialTheme.typography.labelMedium,
                                color = DzPalette.SuccessGreen,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = viewModel::dismissVipCelebration,
                    modifier = Modifier.testTag("vip_celebration_dismiss_button")
                ) {
                    Text("Continue to Studio")
                }
            }
        )
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    DzTeamTheme(accentPreset = state.settings.accentPreset) {
        val bgBrush = Brush.verticalGradient(
            listOf(
                DzPalette.ObsidianCanvas,
                DzPalette.SlateElevated.copy(alpha = 0.92f),
                DzPalette.ObsidianCanvas
            )
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
        ) {
            val useNavRail = maxWidth >= 680.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            containerColor = DzPalette.SlateElevated.copy(alpha = 0.96f),
                            tonalElevation = 4.dp
                        ) {
                            dzDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                val label = stringResource(dest.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = DzPalette.TextMuted,
                                        unselectedTextColor = DzPalette.TextMuted
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = DzPalette.SlateElevated.copy(alpha = 0.96f),
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            dzDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                val label = stringResource(dest.labelRes)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = DzPalette.TextMuted,
                                        unselectedTextColor = DzPalette.TextMuted
                                    ),
                                    modifier = Modifier.testTag("rail_${dest.route}")
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_TERMINAL,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 920.dp)
                        ) {
                            composable(ROUTE_TERMINAL) {
                                TerminalScreen(
                                    state = state,
                                    onSelectScript = viewModel::selectScript,
                                    onUpdateActiveScript = viewModel::updateActiveScriptCode,
                                    onStart = viewModel::startRunner,
                                    onStop = viewModel::stopRunner,
                                    onRestart = viewModel::restartRunner,
                                    onClear = viewModel::clearTerminal,
                                    onSubmitInput = viewModel::submitTerminalInput,
                                    onImportFile = {
                                        importScriptLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
                                    },
                                    onExportLog = {
                                        pendingExportText = viewModel.buildPlainTerminalLog()
                                        exportDocumentLauncher.launch("dz_team_terminal_log.txt")
                                    },
                                    onToggleFloatingConsole = viewModel::toggleFloatingConsole,
                                    onOpenVipPortal = { viewModel.setVipDialogOpen(true) },
                                    onRedeemVipKey = viewModel::redeemVipKey,
                                    onBuildPlainLog = viewModel::buildPlainTerminalLog
                                )
                            }

                            composable(ROUTE_SCRIPTS) {
                                ScriptsScreen(
                                    state = state,
                                    onRunScript = { script ->
                                        viewModel.selectScript(script)
                                        navigateTo(ROUTE_TERMINAL)
                                        viewModel.startRunner()
                                    },
                                    onSaveScript = viewModel::saveScript,
                                    onTogglePin = viewModel::toggleScriptPin,
                                    onDeleteScript = viewModel::deleteScript,
                                    onSendToVault = { script ->
                                        viewModel.updateVaultSource(script.fileName, script.code)
                                        viewModel.setVaultMode(VaultMode.ENCRYPT)
                                        navigateTo(ROUTE_VAULT)
                                    },
                                    onImportFile = {
                                        importScriptLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
                                    },
                                    onRunModuleSnippet = { mod ->
                                        val snippetEntity = DzScriptEntity(
                                            id = 0L,
                                            title = "${mod.name} Demo",
                                            fileName = "demo_${mod.name}.py",
                                            description = mod.summary,
                                            code = mod.snippet
                                        )
                                        viewModel.selectScript(snippetEntity)
                                        navigateTo(ROUTE_TERMINAL)
                                        viewModel.startRunner()
                                    },
                                    onRestoreCloudScript = { cloudScript ->
                                        viewModel.loadCloudScriptIntoWorkspace(cloudScript)
                                        navigateTo(ROUTE_TERMINAL)
                                    }
                                )
                            }

                            composable(ROUTE_VAULT) {
                                VaultScreen(
                                    state = state,
                                    onSetMode = viewModel::setVaultMode,
                                    onSelectFormat = viewModel::setVaultFormat,
                                    onUpdateSource = viewModel::updateVaultSource,
                                    onUpdatePassword = viewModel::updateVaultPassword,
                                    onPickFile = {
                                        importVaultLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
                                    },
                                    onPullActiveScript = viewModel::loadActiveScriptIntoVault,
                                    onExecuteVault = viewModel::executeVaultAction,
                                    onClearWorkspace = viewModel::clearVaultWorkspace,
                                    onExportOutput = { fileName, content ->
                                        pendingExportText = content
                                        exportDocumentLauncher.launch(fileName.ifBlank { "dz_sealed_output.txt" })
                                    },
                                    onLoadOutputToTerminal = {
                                        viewModel.sendVaultOutputToTerminal()
                                        navigateTo(ROUTE_TERMINAL)
                                    },
                                    onClearHistory = viewModel::clearVaultHistory
                                )
                            }

                            composable(ROUTE_HUB) {
                                StudioHubScreen(
                                    state = state,
                                    onUpdateHeader = viewModel::updateHeader,
                                    onSelectAccent = viewModel::setAccentPreset,
                                    onSetFontSize = viewModel::setTerminalFontSize,
                                    onSetWordWrap = viewModel::setWordWrap,
                                    onSetAutoScroll = viewModel::setAutoScroll,
                                    onSetAutoClear = viewModel::setAutoClear,
                                    onSetShowTimestamps = viewModel::setShowTimestamps,
                                    onSetShowMacros = viewModel::setShowQuickMacros,
                                    onUpdateMacros = viewModel::updateMacros,
                                    onResetSettings = viewModel::resetStudioSettings,
                                    onRedeemVipKey = viewModel::redeemVipKey,
                                    onCreateCloudVipKey = viewModel::createCloudVipKey,
                                    onIncreaseVipKeySlots = viewModel::increaseVipKeySlots,
                                    onToggleCloudVipKey = viewModel::toggleCloudVipKey,
                                    onDeleteCloudVipKey = viewModel::deleteCloudVipKey,
                                    onPublishCloudPost = viewModel::publishCloudPost,
                                    onDeleteCloudPost = viewModel::deleteCloudPost,
                                    onSaveGlobalConfig = viewModel::saveGlobalConfig,
                                    onResetGlobalConfig = viewModel::resetGlobalConfigToDefaults,
                                    onSetUserBlocked = viewModel::setUserBlocked,
                                    onSetDeviceBlocked = viewModel::setDeviceBlocked,
                                    onMarkTamperAlertRead = viewModel::markTamperAlertRead,
                                    onDeleteTamperAlert = viewModel::deleteTamperAlert,
                                    onUnlockAdminLockout = viewModel::unlockAdminLockout,
                                    onVerifyAndSaveVercelConfig = viewModel::verifyAndSaveVercelConfig,
                                    onBuildApiV5Js = viewModel::buildApiV5JsExport,
                                    onBuildVercelJson = viewModel::buildVercelJsonExport,
                                    onExportTextFile = { fileName, content ->
                                        pendingExportText = content
                                        exportDocumentLauncher.launch(fileName)
                                    },
                                    onRunIntegrityScan = viewModel::runIntegrityScanAndSync,
                                    onSignOut = onSignOut
                                )
                            }
                        }

                        if (state.settings.floatingConsoleVisible) {
                            FloatingMiniConsoleOverlay(
                                scriptName = state.terminal.activeScriptFileName,
                                status = state.terminal.status,
                                lines = state.terminal.lines,
                                onStart = viewModel::startRunner,
                                onStop = viewModel::stopRunner,
                                onExpandToTerminal = {
                                    viewModel.setFloatingConsoleVisible(false)
                                    navigateTo(ROUTE_TERMINAL)
                                },
                                onClose = { viewModel.setFloatingConsoleVisible(false) },
                                modifier = Modifier.align(Alignment.TopStart)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VipRedemptionDialog(
    state: DzStudioUiState,
    onDismiss: () -> Unit,
    onRedeem: (String) -> Unit,
) {
    val cloud = state.cloud
    val freeKey = cloud.freeVipPost?.freeKeyCode?.trim().orEmpty()
    var keyInput by remember(freeKey) { mutableStateOf("") }
    val uriHandler = LocalUriHandler.current
    val vipActive = state.isVipValid
    val supportUrl = cloud.appConfig.supportUrl.trim()
    val channelUrl = cloud.appConfig.channelUrl.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DzPalette.SlateElevated,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = null,
                tint = if (vipActive) DzPalette.SuccessGreen else MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (vipActive) "DZ Team VIP Active" else "DZ Team VIP Portal",
                color = DzPalette.TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = when {
                        cloud.isAdmin ->
                            "Signed in as DZ Team Admin (${cloud.email}). Full v5 control is permanently enabled."
                        vipActive -> {
                            val rem = cloud.vipRemainingText.ifBlank { "Active" }
                            "Active key: ${cloud.userProfile?.vipKeyId.orEmpty().ifBlank { "VIP" }} · Remaining: $rem. Enter another key to upgrade."
                        }
                        cloud.appConfig.vipOnlyLaunch ->
                            cloud.appConfig.vipWelcomeNote.ifBlank {
                                "VIP-Only Launch is active. Redeem a valid DZ Team VIP key to run Python scripts."
                            }
                        else ->
                            cloud.appConfig.vipWelcomeNote.ifBlank {
                                "Enter a DZ Team VIP key to activate priority VIP status on this device."
                            }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = DzPalette.TextSecondary
                )

                if (freeKey.isNotBlank() && !vipActive) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Free Community Drop",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = freeKey,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = DzPalette.TextPrimary
                                )
                            }
                            TextButton(
                                onClick = { keyInput = freeKey },
                                modifier = Modifier.testTag("vip_dialog_fill_free_key_button")
                            ) {
                                Text("Use Key")
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it.uppercase() },
                    label = { Text("VIP Key Code") },
                    placeholder = { Text("DZ-PRO-XXXX") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vip_dialog_key_input")
                )

                if (supportUrl.isNotBlank() || channelUrl.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (channelUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = { runCatching { uriHandler.openUri(channelUrl) } },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("vip_dialog_channel_button")
                            ) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Channel", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (supportUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = { runCatching { uriHandler.openUri(supportUrl) } },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("vip_dialog_support_button")
                            ) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Get VIP Key", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                cloud.vipRedeemMessage?.let { msg ->
                    val bannerColor = if (cloud.vipRedeemError) DzPalette.ErrorRose else DzPalette.SuccessGreen
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = bannerColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = bannerColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onRedeem(keyInput) },
                enabled = !cloud.vipRedeemBusy && keyInput.isNotBlank(),
                modifier = Modifier.testTag("vip_dialog_redeem_button")
            ) {
                if (cloud.vipRedeemBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Redeem Key")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

package com.example.ui

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.crypto.DzLockCipher
import com.example.crypto.DzLockFormat
import com.example.crypto.DzUnlockResult
import com.example.crypto.PasswordStrength
import com.example.data.DzRepository
import com.example.data.RuntimeModuleSpec
import com.example.data.local.DzDatabase
import com.example.data.local.DzScriptEntity
import com.example.data.local.StudioPreferencesStore
import com.example.data.local.StudioSettings
import com.example.data.local.VaultHistoryEntity
import com.example.engine.AnsiParser
import com.example.engine.DzScriptEngine
import com.example.engine.TerminalLine
import com.example.engine.TerminalLineKind
import com.example.firebase.AdminLockoutRecord
import com.example.firebase.AppUserRecord
import com.example.firebase.BlockedDeviceRecord
import com.example.firebase.CloudBackendRepository
import com.example.firebase.CloudScript
import com.example.firebase.CloudUiState
import com.example.firebase.CloudVaultLog
import com.example.firebase.GlobalAppConfigRecord
import com.example.firebase.TamperAlertRecord
import com.example.firebase.VercelVaultSecretsRecord
import com.example.firebase.VipFreePostRecord
import com.example.firebase.VipKeyRecord
import com.example.firebase.VipTier
import com.example.firebase.friendlyFirestoreMessage
import com.example.network.VercelApiGenerator
import com.example.network.VercelGatewayClient
import com.example.network.VercelPanelTelemetry
import com.example.network.VercelVerifyResult
import com.example.security.DeviceSecurityAudit
import com.example.security.DeviceShield
import com.example.security.IntegrityReport
import com.example.security.SecurityAuditSnapshot
import com.example.ui.theme.DzAccentPreset
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class RunnerStatus(val label: String) {
    IDLE("IDLE"),
    RUNNING("RUNNING"),
    AWAITING_INPUT("INPUT"),
    COMPLETED("DONE"),
    STOPPED("STOPPED"),
    ERROR("ERROR")
}

enum class VaultMode {
    ENCRYPT,
    DECRYPT
}

data class TerminalRuntimeState(
    val lines: List<TerminalLine> = emptyList(),
    val status: RunnerStatus = RunnerStatus.IDLE,
    val elapsedMs: Long = 0L,
    val pendingInputPrompt: String? = null,
    val activeScriptId: Long? = null,
    val activeScriptTitle: String = "DZ Team Diagnostics",
    val activeScriptFileName: String = "dz_diagnostics.py",
    val activeScriptCode: String = "",
)

data class VaultUiState(
    val mode: VaultMode = VaultMode.ENCRYPT,
    val sourceFileName: String = "script.py",
    val sourceContent: String = "",
    val selectedFormat: DzLockFormat = DzLockFormat.DZLOCK01,
    val password: String = "",
    val passwordStrength: PasswordStrength = PasswordStrength.EMPTY,
    val detectedFormat: String? = null,
    val outputText: String = "",
    val outputFileName: String = "",
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false,
)

data class CloudSyncState(
    val currentUserId: String = "",
    val email: String = "",
    val displayName: String = "DZ Member",
    val deviceId: String = "",
    val deviceLabel: String = "",
    val isAdmin: Boolean = false,
    val userProfile: AppUserRecord? = null,
    val blockedDevice: BlockedDeviceRecord? = null,
    val deviceLockout: AdminLockoutRecord? = null,
    val appConfig: GlobalAppConfigRecord = GlobalAppConfigRecord(),
    val publicPosts: List<VipFreePostRecord> = emptyList(),
    val cloudScripts: List<CloudScript> = emptyList(),
    val cloudVaultLogs: List<CloudVaultLog> = emptyList(),
    val adminVipKeys: List<VipKeyRecord> = emptyList(),
    val adminUsers: List<AppUserRecord> = emptyList(),
    val adminBlockedDevices: List<BlockedDeviceRecord> = emptyList(),
    val adminTamperAlerts: List<TamperAlertRecord> = emptyList(),
    val adminLockouts: List<AdminLockoutRecord> = emptyList(),
    val vercelSecrets: VercelVaultSecretsRecord? = null,
    val integrityReport: IntegrityReport? = null,
    val vipRemainingText: String = "",
    val vipRedeemBusy: Boolean = false,
    val vipRedeemMessage: String? = null,
    val vipRedeemError: Boolean = false,
    val vercelBusy: Boolean = false,
    val vercelVerifyResult: VercelVerifyResult? = null,
    val vercelTelemetry: VercelPanelTelemetry? = null,
    val vipDialogOpen: Boolean = false,
    val vipCelebrationKey: String? = null,
) {
    val freeVipPost: VipFreePostRecord?
        get() = publicPosts.firstOrNull { it.id == CloudBackendRepository.VIP_FREE_POST_DOC && it.active }
            ?: publicPosts.firstOrNull { it.freeKeyCode.isNotBlank() && it.active }
}

data class DzStudioUiState(
    val settings: StudioSettings = StudioSettings(),
    val terminal: TerminalRuntimeState = TerminalRuntimeState(),
    val scripts: List<DzScriptEntity> = emptyList(),
    val modules: List<RuntimeModuleSpec> = emptyList(),
    val vault: VaultUiState = VaultUiState(),
    val vaultHistory: List<VaultHistoryEntity> = emptyList(),
    val securityAudit: SecurityAuditSnapshot? = null,
    val cloud: CloudSyncState = CloudSyncState(),
    val snackbarMessage: String? = null,
) {
    val effectiveHeaderTitle: String
        get() = if (settings.headerTitle != "DZ Team") {
            settings.headerTitle
        } else {
            cloud.appConfig.headerTitle.ifBlank { settings.headerTitle }
        }

    val effectiveHeaderSubtitle: String
        get() = if (settings.headerSubtitle != "Python & Vault Studio") {
            settings.headerSubtitle
        } else {
            cloud.appConfig.headerSubtitle.ifBlank { settings.headerSubtitle }
        }

    val isAccountBlocked: Boolean
        get() = !cloud.isAdmin && (cloud.userProfile?.blocked == true || cloud.blockedDevice?.blocked == true)

    val blockReason: String
        get() = cloud.blockedDevice?.takeIf { it.blocked }?.reason?.ifBlank { "Device restricted by DZ Team Admin" }
            ?: "Account restricted by DZ Team Admin"

    val isVipValid: Boolean
        get() = cloud.isAdmin || (!isAccountBlocked && cloud.userProfile?.hasValidVip() == true)

    val hasExecutionAccess: Boolean
        get() = !isAccountBlocked && (!cloud.appConfig.vipOnlyLaunch || isVipValid)
}

private data class LocalDataBundle(
    val settings: StudioSettings,
    val scripts: List<DzScriptEntity>,
    val vaultHistory: List<VaultHistoryEntity>,
)

private data class AdminCloudStreams(
    val vipKeys: List<VipKeyRecord> = emptyList(),
    val users: List<AppUserRecord> = emptyList(),
    val blockedDevices: List<BlockedDeviceRecord> = emptyList(),
    val tamperAlerts: List<TamperAlertRecord> = emptyList(),
    val lockouts: List<AdminLockoutRecord> = emptyList(),
    val vercelSecrets: VercelVaultSecretsRecord? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class DzStudioViewModel(
    private val appContext: Context,
    private val currentUserId: String,
    private val repository: DzRepository,
    private val cloudRepository: CloudBackendRepository,
    private val firebaseAuth: FirebaseAuth = Firebase.auth,
) : ViewModel() {

    private val deviceId: String = DeviceShield.getPersistentDeviceId(appContext)
    private val deviceLabel: String = DeviceShield.getDeviceLabel()

    private val lineIdGen = AtomicLong(1L)
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val terminalState = MutableStateFlow(TerminalRuntimeState())
    private val vaultState = MutableStateFlow(VaultUiState())
    private val securityAuditState = MutableStateFlow<SecurityAuditSnapshot?>(null)
    private val integrityReportState = MutableStateFlow<IntegrityReport?>(null)
    private val snackbarState = MutableStateFlow<String?>(null)

    private val vipRedeemBusyState = MutableStateFlow(false)
    private val vipRedeemMessageState = MutableStateFlow<String?>(null)
    private val vipRedeemErrorState = MutableStateFlow(false)
    private val vipDialogOpenState = MutableStateFlow(false)
    private val vipCelebrationKeyState = MutableStateFlow<String?>(null)
    private val vipRemainingTextState = MutableStateFlow("")

    private val vercelBusyState = MutableStateFlow(false)
    private val vercelVerifyResultState = MutableStateFlow<VercelVerifyResult?>(null)
    private val vercelTelemetryState = MutableStateFlow<VercelPanelTelemetry?>(null)

    private var runnerJob: Job? = null
    private var timerJob: Job? = null
    private var countdownJob: Job? = null
    private var pendingInputDeferred: CompletableDeferred<String>? = null

    private val scriptEngine = DzScriptEngine(
        onPrint = { msg, kind -> appendTerminalLine(msg, kind) },
        onRequestInput = { prompt -> requestStdinFromUi(prompt) },
        onClear = { clearTerminal() }
    )

    private fun <T> Flow<T>.toSafeState(initial: T): StateFlow<T> {
        return this
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(initial)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = initial,
            )
    }

    private val isAdminFlow: StateFlow<Boolean> = cloudRepository.observeAdminDocExists(currentUserId)
        .map { docExists -> docExists || CloudBackendRepository.isSeededAdmin(firebaseAuth.currentUser) }
        .toSafeState(CloudBackendRepository.isSeededAdmin(firebaseAuth.currentUser))

    private val userProfileState = cloudRepository.observeUserProfile(currentUserId).toSafeState(null)
    private val blockedDeviceState = cloudRepository.observeDeviceBlockedStatus(currentUserId, deviceId).toSafeState(null)
    private val deviceLockoutState = cloudRepository.observeDeviceLockout(currentUserId, deviceId).toSafeState(null)
    private val appConfigState = cloudRepository.observeAppConfig(currentUserId).toSafeState(GlobalAppConfigRecord())
    private val publicPostsState = cloudRepository.observePublicPosts(currentUserId).toSafeState(emptyList())
    private val cloudScriptsState = cloudRepository.observeUserScripts(currentUserId).toSafeState(emptyList())
    private val cloudVaultLogsState = cloudRepository.observeUserVaultLogs(currentUserId).toSafeState(emptyList())

    private val adminStreamsState: StateFlow<AdminCloudStreams> = isAdminFlow
        .flatMapLatest { admin ->
            if (!admin) {
                flowOf(AdminCloudStreams())
            } else {
                combine(
                    cloudRepository.observeAllVipKeys(currentUserId).catch { e -> rethrowPureCancel(e); emit(emptyList()) },
                    cloudRepository.observeAllUsers(currentUserId).catch { e -> rethrowPureCancel(e); emit(emptyList()) },
                    cloudRepository.observeAllBlockedDevices(currentUserId).catch { e -> rethrowPureCancel(e); emit(emptyList()) },
                    cloudRepository.observeTamperAlerts(currentUserId).catch { e -> rethrowPureCancel(e); emit(emptyList()) },
                    cloudRepository.observeAdminLockouts(currentUserId).catch { e -> rethrowPureCancel(e); emit(emptyList()) },
                    cloudRepository.observeVercelVaultSecrets(currentUserId).catch { e -> rethrowPureCancel(e); emit(null) },
                ) { arr ->
                    @Suppress("UNCHECKED_CAST")
                    AdminCloudStreams(
                        vipKeys = arr[0] as List<VipKeyRecord>,
                        users = arr[1] as List<AppUserRecord>,
                        blockedDevices = arr[2] as List<BlockedDeviceRecord>,
                        tamperAlerts = arr[3] as List<TamperAlertRecord>,
                        lockouts = arr[4] as List<AdminLockoutRecord>,
                        vercelSecrets = arr[5] as VercelVaultSecretsRecord?,
                    )
                }
            }
        }
        .toSafeState(AdminCloudStreams())

    val uiState: StateFlow<DzStudioUiState>

    init {
        val localBundleFlow = combine(
            repository.settingsFlow,
            repository.scriptsFlow,
            repository.vaultHistoryFlow,
        ) { settings, scripts, history ->
            LocalDataBundle(settings, scripts, history)
        }

        val cloudCoreFlow = combine(
            isAdminFlow,
            userProfileState,
            blockedDeviceState,
            deviceLockoutState,
            appConfigState,
        ) { isAdmin, profile, blockedDev, lockout, config ->
            val authUser = firebaseAuth.currentUser
            CloudSyncState(
                currentUserId = currentUserId,
                email = authUser?.email.orEmpty(),
                displayName = authUser?.displayName?.takeIf { it.isNotBlank() }
                    ?: authUser?.email?.substringBefore('@')
                    ?: "DZ Member",
                deviceId = deviceId,
                deviceLabel = deviceLabel,
                isAdmin = isAdmin,
                userProfile = profile,
                blockedDevice = blockedDev,
                deviceLockout = lockout,
                appConfig = config,
            )
        }

        val cloudWithUserCollectionsFlow = combine(
            cloudCoreFlow,
            publicPostsState,
            cloudScriptsState,
            cloudVaultLogsState,
            adminStreamsState,
        ) { base, posts, cScripts, cLogs, adminData ->
            base.copy(
                publicPosts = posts,
                cloudScripts = cScripts,
                cloudVaultLogs = cLogs,
                adminVipKeys = adminData.vipKeys,
                adminUsers = adminData.users,
                adminBlockedDevices = adminData.blockedDevices,
                adminTamperAlerts = adminData.tamperAlerts,
                adminLockouts = adminData.lockouts,
                vercelSecrets = adminData.vercelSecrets,
            )
        }

        val cloudInteractiveFlow = combine(
            vipRedeemBusyState,
            vipRedeemMessageState,
            vipRedeemErrorState,
            vipDialogOpenState,
            vipCelebrationKeyState,
        ) { busy, msg, err, open, celeb ->
            listOf(busy, msg, err, open, celeb)
        }

        val cloudCompleteFlow = combine(
            cloudWithUserCollectionsFlow,
            cloudInteractiveFlow,
            vipRemainingTextState,
            integrityReportState,
            combine(vercelBusyState, vercelVerifyResultState, vercelTelemetryState) { vb, vr, vt -> Triple(vb, vr, vt) },
        ) { base, interactive, countdownText, integrity, vercelTriple ->
            base.copy(
                vipRedeemBusy = interactive[0] as Boolean,
                vipRedeemMessage = interactive[1] as String?,
                vipRedeemError = interactive[2] as Boolean,
                vipDialogOpen = interactive[3] as Boolean,
                vipCelebrationKey = interactive[4] as String?,
                vipRemainingText = countdownText,
                integrityReport = integrity,
                vercelBusy = vercelTriple.first,
                vercelVerifyResult = vercelTriple.second,
                vercelTelemetry = vercelTriple.third,
            )
        }

        uiState = combine(
            localBundleFlow,
            terminalState,
            vaultState,
            securityAuditState,
            cloudCompleteFlow,
            snackbarState,
        ) { arr ->
            val bundle = arr[0] as LocalDataBundle
            val terminal = arr[1] as TerminalRuntimeState
            val vault = arr[2] as VaultUiState
            val audit = arr[3] as SecurityAuditSnapshot?
            val cloud = arr[4] as CloudSyncState
            val snack = arr[5] as String?
            DzStudioUiState(
                settings = bundle.settings,
                terminal = terminal,
                scripts = bundle.scripts,
                modules = repository.runtimeModules,
                vault = vault,
                vaultHistory = bundle.vaultHistory,
                securityAudit = audit,
                cloud = cloud,
                snackbarMessage = snack,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DzStudioUiState(
                modules = repository.runtimeModules,
                cloud = CloudSyncState(
                    currentUserId = currentUserId,
                    email = firebaseAuth.currentUser?.email.orEmpty(),
                    displayName = firebaseAuth.currentUser?.displayName ?: "DZ Member",
                    deviceId = deviceId,
                    deviceLabel = deviceLabel,
                    isAdmin = CloudBackendRepository.isSeededAdmin(firebaseAuth.currentUser),
                )
            )
        )

        viewModelScope.launch {
            repository.ensureSeedData()
            firebaseAuth.currentUser?.let { user ->
                cloudRepository.registerUserCheckIn(user, deviceId)
            }
            val audit = withContext(Dispatchers.Default) {
                DeviceSecurityAudit.inspect(appContext)
            }
            securityAuditState.value = audit
            val integrity = withContext(Dispatchers.Default) {
                DeviceShield.inspectIntegrity(appContext)
            }
            integrityReportState.value = integrity
            if (!integrity.clean) {
                cloudRepository.reportTamperAlert(
                    deviceId = deviceId,
                    deviceLabel = deviceLabel,
                    reason = integrity.summaryReason,
                    details = integrity.findings.joinToString("; ")
                )
            }

            appendTerminalLine(
                "\u001B[38;5;51mDZ Team v5 Backend Online\u001B[0m — Device Shield: ${deviceId.take(12)}… · Tap \u001B[38;5;46mSTART\u001B[0m",
                TerminalLineKind.SYSTEM
            )
        }

        // Report member check-in to Vercel gateway when configured
        viewModelScope.launch {
            combine(appConfigState, userProfileState) { cfg, prof -> cfg to prof }
                .collect { (cfg, prof) ->
                    val url = cfg.vercelApiUrl
                    if (url.isNotBlank() && prof != null) {
                        val hmac = adminStreamsState.value.vercelSecrets?.hmacSecret.orEmpty()
                        VercelGatewayClient.reportMemberCheckIn(
                            rawUrl = url,
                            hmacSecret = hmac,
                            deviceId = deviceId,
                            uid = currentUserId,
                            email = prof.email,
                            vipKeyCode = prof.vipKeyId,
                        )
                    }
                }
        }

        // Live 1-second VIP countdown ticker
        countdownJob = viewModelScope.launch {
            while (isActive) {
                val prof = userProfileState.value
                vipRemainingTextState.value = formatVipCountdown(prof)
                delay(1_000)
            }
        }

        viewModelScope.launch {
            repository.scriptsFlow.collect { list ->
                if (terminalState.value.activeScriptCode.isBlank() && list.isNotEmpty()) {
                    val first = list.first()
                    terminalState.update {
                        it.copy(
                            activeScriptId = first.id,
                            activeScriptTitle = first.title,
                            activeScriptFileName = first.fileName,
                            activeScriptCode = first.code
                        )
                    }
                }
            }
        }
    }

    private fun rethrowPureCancel(error: Throwable) {
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
    }

    private fun formatVipCountdown(profile: AppUserRecord?): String {
        if (profile == null || !profile.hasValidVip()) return ""
        val exp = profile.vipExpiresAtMs
        if (exp <= 0L) return "LIFETIME"
        val rem = (exp - System.currentTimeMillis()).coerceAtLeast(0L)
        val totalSec = rem / 1000L
        val days = totalSec / 86400L
        val hrs = (totalSec % 86400L) / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (days > 0) String.format(Locale.US, "%dd %02d:%02d:%02d", days, hrs, mins, secs)
        else String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
    }

    fun prepareForSignOut() {
        pendingInputDeferred?.cancel()
        pendingInputDeferred = null
        runnerJob?.cancel()
        timerJob?.cancel()
        countdownJob?.cancel()
    }

    fun consumeSnackbar() {
        snackbarState.value = null
    }

    private fun postSnackbar(message: String) {
        snackbarState.value = message
    }

    fun setVipDialogOpen(open: Boolean) {
        vipDialogOpenState.value = open
        if (!open) {
            vipRedeemMessageState.value = null
            vipRedeemErrorState.value = false
        }
    }

    fun dismissVipCelebration() {
        vipCelebrationKeyState.value = null
    }

    private fun appendTerminalLine(raw: String, kind: TerminalLineKind = TerminalLineKind.OUTPUT) {
        val now = timeFormat.format(Date())
        val splitLines = raw.split('\n')
        terminalState.update { current ->
            val updated = (current.lines + splitLines.map { text ->
                TerminalLine(
                    id = lineIdGen.getAndIncrement(),
                    timestamp = now,
                    rawText = text,
                    kind = kind
                )
            }).takeLast(450)
            current.copy(lines = updated)
        }
    }

    fun clearTerminal() {
        terminalState.update { it.copy(lines = emptyList()) }
    }

    fun selectScript(script: DzScriptEntity) {
        terminalState.update {
            it.copy(
                activeScriptId = script.id,
                activeScriptTitle = script.title,
                activeScriptFileName = script.fileName,
                activeScriptCode = script.code
            )
        }
        appendTerminalLine(
            "\u001B[38;5;51m[Loaded]\u001B[0m ${script.fileName} (${script.code.lines().size} lines)",
            TerminalLineKind.SYSTEM
        )
    }

    fun loadCloudScriptIntoWorkspace(cloudScript: CloudScript) {
        viewModelScope.launch {
            val savedId = repository.upsertScript(
                DzScriptEntity(
                    title = cloudScript.title,
                    fileName = cloudScript.fileName,
                    description = cloudScript.description,
                    code = cloudScript.code,
                    isPinned = cloudScript.pinned,
                )
            )
            terminalState.update {
                it.copy(
                    activeScriptId = savedId,
                    activeScriptTitle = cloudScript.title,
                    activeScriptFileName = cloudScript.fileName,
                    activeScriptCode = cloudScript.code,
                )
            }
            postSnackbar("Restored ${cloudScript.fileName} from Cloud")
        }
    }

    fun updateActiveScriptCode(newTitle: String, newFileName: String, newCode: String) {
        val existingId = terminalState.value.activeScriptId
        val cleanName = newFileName.trim().ifBlank { "custom_script.py" }
        val cleanTitle = newTitle.trim().ifBlank { cleanName.substringBeforeLast('.') }
        terminalState.update {
            it.copy(
                activeScriptTitle = cleanTitle,
                activeScriptFileName = cleanName,
                activeScriptCode = newCode
            )
        }
        viewModelScope.launch {
            val savedId = repository.upsertScript(
                DzScriptEntity(
                    id = existingId ?: 0L,
                    title = cleanTitle,
                    fileName = cleanName,
                    description = "Workspace script",
                    code = newCode,
                    isPinned = false,
                    updatedAt = System.currentTimeMillis()
                )
            )
            terminalState.update { it.copy(activeScriptId = savedId) }
            cloudRepository.syncLocalScriptToCloud(savedId, cleanTitle, cleanName, "Workspace script", newCode, false)
            postSnackbar("Saved & synced $cleanName")
        }
    }

    fun saveScript(
        id: Long?,
        title: String,
        fileName: String,
        description: String,
        code: String,
        isPinned: Boolean = false
    ) {
        val cleanFileName = fileName.trim().ifBlank { "script.py" }
        val cleanTitle = title.trim().ifBlank { cleanFileName }
        val cleanDesc = description.trim().ifBlank { "Custom Python script" }
        viewModelScope.launch {
            val savedId = repository.upsertScript(
                DzScriptEntity(
                    id = id ?: 0L,
                    title = cleanTitle,
                    fileName = cleanFileName,
                    description = cleanDesc,
                    code = code,
                    isPinned = isPinned,
                    updatedAt = System.currentTimeMillis()
                )
            )
            if (terminalState.value.activeScriptId == savedId || terminalState.value.activeScriptCode.isBlank()) {
                terminalState.update {
                    it.copy(
                        activeScriptId = savedId,
                        activeScriptTitle = cleanTitle,
                        activeScriptFileName = cleanFileName,
                        activeScriptCode = code
                    )
                }
            }
            cloudRepository.syncLocalScriptToCloud(savedId, cleanTitle, cleanFileName, cleanDesc, code, isPinned)
            postSnackbar("Saved & synced '$cleanTitle'")
        }
    }

    fun toggleScriptPin(script: DzScriptEntity) {
        val updated = script.copy(isPinned = !script.isPinned)
        viewModelScope.launch {
            repository.upsertScript(updated)
            cloudRepository.syncLocalScriptToCloud(
                updated.id,
                updated.title,
                updated.fileName,
                updated.description,
                updated.code,
                updated.isPinned,
            )
        }
    }

    fun deleteScript(script: DzScriptEntity) {
        viewModelScope.launch {
            repository.deleteScript(script.id)
            cloudRepository.deleteCloudScriptByLocalId(script.id)
            if (terminalState.value.activeScriptId == script.id) {
                terminalState.update { it.copy(activeScriptId = null) }
            }
            postSnackbar("Deleted ${script.fileName}")
        }
    }

    fun startRunner() {
        val currentSnapshot = uiState.value
        if (currentSnapshot.isAccountBlocked) {
            appendTerminalLine(
                "\u001B[38;5;203m✕ Access Restricted:\u001B[0m ${currentSnapshot.blockReason}",
                TerminalLineKind.ERROR
            )
            postSnackbar(currentSnapshot.blockReason)
            return
        }
        if (!currentSnapshot.hasExecutionAccess) {
            appendTerminalLine(
                "\u001B[38;5;214m★ VIP License Required:\u001B[0m Redeem a VIP key while VIP-Only Launch is enabled.",
                TerminalLineKind.WARNING
            )
            vipDialogOpenState.value = true
            return
        }

        val code = terminalState.value.activeScriptCode
        if (code.isBlank()) {
            postSnackbar("Load or create a script first.")
            return
        }
        if (runnerJob?.isActive == true) return

        if (currentSnapshot.settings.autoClearOnRestart) {
            clearTerminal()
        }
        val fileName = terminalState.value.activeScriptFileName
        appendTerminalLine("\u001B[38;5;46m▶ Running $fileName...\u001B[0m", TerminalLineKind.SYSTEM)

        val startTime = System.currentTimeMillis()
        terminalState.update {
            it.copy(
                status = RunnerStatus.RUNNING,
                elapsedMs = 0L,
                pendingInputPrompt = null
            )
        }

        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(100)
                terminalState.update { it.copy(elapsedMs = System.currentTimeMillis() - startTime) }
            }
        }

        runnerJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val vercelUrl = currentSnapshot.cloud.appConfig.vercelApiUrl
                if (vercelUrl.isNotBlank()) {
                    val gate = VercelGatewayClient.verifyPreRun(
                        rawUrl = vercelUrl,
                        hmacSecret = currentSnapshot.cloud.vercelSecrets?.hmacSecret.orEmpty(),
                        deviceId = deviceId,
                        uid = currentUserId,
                        vipKeyCode = currentSnapshot.cloud.userProfile?.vipKeyId.orEmpty(),
                    )
                    if (!gate.allowed) {
                        appendTerminalLine(
                            "\u001B[38;5;203m✕ Gateway Gate Denied:\u001B[0m ${gate.reason.ifBlank { "Device blocked on gateway" }}",
                            TerminalLineKind.ERROR
                        )
                        terminalState.update { it.copy(status = RunnerStatus.ERROR, pendingInputPrompt = null) }
                        return@launch
                    }
                }

                scriptEngine.runScript(code)
                val totalMs = System.currentTimeMillis() - startTime
                appendTerminalLine(
                    "\u001B[38;5;46m✓ Process finished in ${formatDuration(totalMs)}\u001B[0m",
                    TerminalLineKind.SUCCESS
                )
                terminalState.update {
                    it.copy(
                        status = RunnerStatus.COMPLETED,
                        elapsedMs = totalMs,
                        pendingInputPrompt = null
                    )
                }
            } catch (_: CancellationException) {
                appendTerminalLine("\u001B[38;5;214m■ Execution stopped by user.\u001B[0m", TerminalLineKind.WARNING)
                terminalState.update {
                    it.copy(status = RunnerStatus.STOPPED, pendingInputPrompt = null)
                }
            } catch (e: Exception) {
                appendTerminalLine(
                    "\u001B[38;5;203m✕ Runtime Error:\u001B[0m ${e.message ?: "Unknown error"}",
                    TerminalLineKind.ERROR
                )
                terminalState.update {
                    it.copy(status = RunnerStatus.ERROR, pendingInputPrompt = null)
                }
            } finally {
                timerJob?.cancel()
                pendingInputDeferred?.cancel()
                pendingInputDeferred = null
            }
        }
    }

    fun stopRunner() {
        pendingInputDeferred?.cancel()
        pendingInputDeferred = null
        runnerJob?.cancel()
        timerJob?.cancel()
        terminalState.update {
            it.copy(status = RunnerStatus.STOPPED, pendingInputPrompt = null)
        }
    }

    fun restartRunner() {
        stopRunner()
        startRunner()
    }

    private suspend fun requestStdinFromUi(prompt: String): String {
        val deferred = CompletableDeferred<String>()
        pendingInputDeferred = deferred
        terminalState.update {
            it.copy(status = RunnerStatus.AWAITING_INPUT, pendingInputPrompt = prompt)
        }
        return try {
            deferred.await()
        } finally {
            pendingInputDeferred = null
            terminalState.update {
                if (it.status == RunnerStatus.AWAITING_INPUT) {
                    it.copy(status = RunnerStatus.RUNNING, pendingInputPrompt = null)
                } else {
                    it.copy(pendingInputPrompt = null)
                }
            }
        }
    }

    fun submitTerminalInput(inputText: String) {
        val pending = pendingInputDeferred
        if (pending != null && !pending.isCompleted) {
            appendTerminalLine("\u001B[38;5;220m> $inputText\u001B[0m", TerminalLineKind.INPUT)
            pending.complete(inputText)
            return
        }
        val trimmed = inputText.trim()
        if (trimmed.isEmpty()) return
        appendTerminalLine("\u001B[38;5;51m>>>\u001B[0m $trimmed", TerminalLineKind.INPUT)
        viewModelScope.launch(Dispatchers.Default) {
            scriptEngine.evaluateInteractiveCommand(trimmed)
        }
    }

    fun buildPlainTerminalLog(): String {
        return terminalState.value.lines.joinToString("\n") { line ->
            val text = AnsiParser.stripAnsi(line.rawText)
            if (uiState.value.settings.showTimestamps) "[${line.timestamp}] $text" else text
        }
    }

    fun importScriptFromUri(uri: Uri, contentResolver: ContentResolver) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val fileName = resolveDisplayName(contentResolver, uri) ?: "imported_script.py"
                val content = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Unable to open file stream")

                val lockFormat = DzLockCipher.detectFormat(content)
                if (lockFormat != null) {
                    vaultState.update {
                        it.copy(
                            mode = VaultMode.DECRYPT,
                            sourceFileName = fileName,
                            sourceContent = content,
                            detectedFormat = lockFormat,
                            outputText = "",
                            statusMessage = "$lockFormat container detected. Open File Lock tab to decrypt.",
                            isError = false
                        )
                    }
                    postSnackbar("$lockFormat file loaded into File Lock Studio")
                } else {
                    val title = fileName.substringBeforeLast('.').ifBlank { "Imported Script" }
                    val newId = repository.upsertScript(
                        DzScriptEntity(
                            title = title,
                            fileName = fileName,
                            description = "Imported via System Picker",
                            code = content,
                            isPinned = false
                        )
                    )
                    cloudRepository.syncLocalScriptToCloud(
                        newId, title, fileName, "Imported via System Picker", content, false
                    )
                    terminalState.update {
                        it.copy(
                            activeScriptId = newId,
                            activeScriptTitle = title,
                            activeScriptFileName = fileName,
                            activeScriptCode = content
                        )
                    }
                    appendTerminalLine("\u001B[38;5;46m[Imported]\u001B[0m $fileName", TerminalLineKind.SYSTEM)
                    postSnackbar("Imported & synced $fileName")
                }
            }.onFailure { err ->
                postSnackbar("Import failed: ${err.message}")
            }
        }
    }

    // --- Vault / File Lock actions ---

    fun setVaultMode(mode: VaultMode) {
        vaultState.update {
            it.copy(mode = mode, statusMessage = null, isError = false, outputText = "")
        }
    }

    fun setVaultFormat(format: DzLockFormat) {
        vaultState.update { it.copy(selectedFormat = format) }
    }

    fun updateVaultSource(fileName: String, content: String) {
        val detected = DzLockCipher.detectFormat(content)
        vaultState.update {
            it.copy(
                sourceFileName = fileName,
                sourceContent = content,
                detectedFormat = detected,
                mode = if (detected != null) VaultMode.DECRYPT else it.mode,
                statusMessage = if (detected != null) "$detected encrypted container detected" else null,
                isError = false
            )
        }
    }

    fun updateVaultPassword(password: String) {
        vaultState.update {
            it.copy(
                password = password,
                passwordStrength = DzLockCipher.evaluatePasswordStrength(password),
                statusMessage = null,
                isError = false
            )
        }
    }

    fun loadFileIntoVault(uri: Uri, contentResolver: ContentResolver) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val name = resolveDisplayName(contentResolver, uri) ?: "document.py"
                val content = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Could not read file")
                updateVaultSource(name, content)
                postSnackbar("Loaded $name into File Lock")
            }.onFailure { err ->
                postSnackbar("Failed to read file: ${err.message}")
            }
        }
    }

    fun loadActiveScriptIntoVault() {
        val t = terminalState.value
        updateVaultSource(t.activeScriptFileName, t.activeScriptCode)
        vaultState.update { it.copy(mode = VaultMode.ENCRYPT) }
        postSnackbar("Loaded ${t.activeScriptFileName} into File Lock")
    }

    fun executeVaultAction() {
        val current = vaultState.value
        if (current.sourceContent.isBlank()) {
            vaultState.update { it.copy(statusMessage = "Provide or import source content first.", isError = true) }
            return
        }
        if (current.password.length < 4) {
            vaultState.update { it.copy(statusMessage = "Enter a password of at least 4 characters.", isError = true) }
            return
        }

        vaultState.update { it.copy(isBusy = true, statusMessage = null, isError = false) }
        viewModelScope.launch(Dispatchers.Default) {
            if (current.mode == VaultMode.ENCRYPT) {
                runCatching {
                    val sealed = DzLockCipher.encrypt(
                        plainText = current.sourceContent,
                        password = current.password,
                        originalFileName = current.sourceFileName,
                        format = current.selectedFormat
                    )
                    val base = current.sourceFileName.substringBeforeLast('.').ifBlank { "sealed" }
                    val outName = "${base}_locked${current.selectedFormat.extension}"
                    val outSize = sealed.toByteArray().size
                    repository.recordVaultOperation(outName, current.selectedFormat.name, "SEALED", outSize)
                    cloudRepository.logCloudVaultOperation(outName, current.selectedFormat.name, "SEALED", outSize)
                    vaultState.update {
                        it.copy(
                            isBusy = false,
                            outputText = sealed,
                            outputFileName = outName,
                            statusMessage = "Sealed with ${current.selectedFormat.title} (AES-256-GCM)",
                            isError = false
                        )
                    }
                }.onFailure { err ->
                    vaultState.update {
                        it.copy(isBusy = false, statusMessage = err.message ?: "Encryption failed", isError = true)
                    }
                }
            } else {
                when (val res = DzLockCipher.decrypt(current.sourceContent, current.password)) {
                    is DzUnlockResult.Success -> {
                        val outSize = res.plainText.toByteArray().size
                        repository.recordVaultOperation(res.originalFileName, res.detectedFormat, "UNLOCKED", outSize)
                        cloudRepository.logCloudVaultOperation(res.originalFileName, res.detectedFormat, "UNLOCKED", outSize)
                        vaultState.update {
                            it.copy(
                                isBusy = false,
                                outputText = res.plainText,
                                outputFileName = res.originalFileName,
                                statusMessage = "Verified & unlocked ${res.originalFileName} (${res.detectedFormat})",
                                isError = false
                            )
                        }
                    }
                    is DzUnlockResult.Failure -> {
                        vaultState.update {
                            it.copy(isBusy = false, statusMessage = res.reason, isError = true)
                        }
                    }
                }
            }
        }
    }

    fun clearVaultWorkspace() {
        vaultState.value = VaultUiState()
    }

    fun clearVaultHistory() {
        viewModelScope.launch {
            repository.clearVaultHistory()
            postSnackbar("Local vault history cleared")
        }
    }

    fun sendVaultOutputToTerminal() {
        val out = vaultState.value.outputText
        val name = vaultState.value.outputFileName.ifBlank { "unlocked_script.py" }
        if (out.isBlank()) return
        val title = name.substringBeforeLast('.').ifBlank { "Unlocked Script" }
        terminalState.update {
            it.copy(
                activeScriptId = null,
                activeScriptTitle = title,
                activeScriptFileName = name,
                activeScriptCode = out
            )
        }
        postSnackbar("Loaded $name into Terminal")
    }

    fun writeTextToUri(uri: Uri, text: String, contentResolver: ContentResolver) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(text) }
                    ?: error("Unable to write to destination")
                postSnackbar("Exported file successfully")
            }.onFailure { err ->
                postSnackbar("Export failed: ${err.message}")
            }
        }
    }

    // --- Cloud v5 Backend Actions (VIP, Posts, Device Shield, Tamper, Lockouts, Vercel) ---

    fun redeemVipKey(rawCode: String) {
        if (vipRedeemBusyState.value) return
        vipRedeemBusyState.value = true
        vipRedeemMessageState.value = null
        vipRedeemErrorState.value = false
        viewModelScope.launch {
            cloudRepository.redeemVipKey(rawCode, deviceId)
                .onSuccess { record ->
                    vipRedeemBusyState.value = false
                    vipRedeemErrorState.value = false
                    vipRedeemMessageState.value = "VIP activated (${record.tier} · ${record.durationHours}h)"
                    vipCelebrationKeyState.value = "${record.keyCode} (${record.tier})"
                    vipDialogOpenState.value = false
                    postSnackbar("VIP key ${record.keyCode} unlocked!")
                }
                .onFailure { err ->
                    vipRedeemBusyState.value = false
                    vipRedeemErrorState.value = true
                    vipRedeemMessageState.value = friendlyFirestoreMessage(err, err.message ?: "Invalid VIP key")
                }
        }
    }

    fun createCloudVipKey(
        label: String,
        tier: VipTier,
        prefix: String,
        durationHours: Long,
        maxUsers: Long,
        customCode: String? = null,
    ) {
        viewModelScope.launch {
            cloudRepository.createVipKey(label, tier, prefix, durationHours, maxUsers, customCode)
                .onSuccess { record ->
                    postSnackbar("Created VIP key ${record.keyCode}")
                }
                .onFailure { err ->
                    postSnackbar(friendlyFirestoreMessage(err, "Failed to create VIP key"))
                }
        }
    }

    fun increaseVipKeySlots(key: VipKeyRecord, delta: Long) {
        viewModelScope.launch {
            cloudRepository.increaseVipKeySlots(key.keyCode, key.maxUsers, delta)
                .onSuccess { newMax -> postSnackbar("${key.keyCode} slots -> $newMax") }
                .onFailure { err -> postSnackbar(friendlyFirestoreMessage(err, "Slot update failed")) }
        }
    }

    fun toggleCloudVipKey(key: VipKeyRecord) {
        viewModelScope.launch {
            cloudRepository.toggleVipKeyActive(key.keyCode, !key.active)
                .onFailure { err -> postSnackbar(friendlyFirestoreMessage(err, "Failed to update VIP key")) }
        }
    }

    fun deleteCloudVipKey(key: VipKeyRecord) {
        viewModelScope.launch {
            cloudRepository.deleteVipKey(key.keyCode)
                .onSuccess { postSnackbar("Deleted VIP key ${key.keyCode}") }
                .onFailure { err -> postSnackbar(friendlyFirestoreMessage(err, "Failed to delete VIP key")) }
        }
    }

    fun publishCloudPost(
        title: String,
        body: String,
        category: String,
        freeKeyCode: String,
        channelUrl: String,
        supportUrl: String,
        pinned: Boolean,
        isFreeVipBanner: Boolean,
    ) {
        if (title.isBlank() || body.isBlank()) {
            postSnackbar("Enter both a title and post body.")
            return
        }
        viewModelScope.launch {
            cloudRepository.publishTeamPost(
                title = title,
                body = body,
                category = category,
                freeKeyCode = freeKeyCode,
                channelUrl = channelUrl,
                supportUrl = supportUrl,
                pinned = pinned,
                isFreeVipBanner = isFreeVipBanner,
            )
                .onSuccess {
                    postSnackbar(if (isFreeVipBanner) "Updated Free VIP Banner (v5_app_posts/vip_free)" else "Published broadcast")
                }
                .onFailure { err ->
                    postSnackbar(friendlyFirestoreMessage(err, "Only admins can publish posts"))
                }
        }
    }

    fun deleteCloudPost(post: VipFreePostRecord) {
        viewModelScope.launch {
            cloudRepository.deleteTeamPost(post.id)
                .onSuccess { postSnackbar("Removed post") }
                .onFailure { err -> postSnackbar(friendlyFirestoreMessage(err, "Failed to remove post")) }
        }
    }

    fun saveGlobalConfig(config: GlobalAppConfigRecord) {
        viewModelScope.launch {
            cloudRepository.saveGlobalAppConfig(config)
                .onSuccess {
                    if (config.vercelApiUrl.isNotBlank()) {
                        val secrets = uiState.value.cloud.vercelSecrets
                        VercelGatewayClient.pushRemoteConfig(
                            rawUrl = config.vercelApiUrl,
                            hmacSecret = secrets?.hmacSecret.orEmpty(),
                            adminPassport = secrets?.adminPassport.orEmpty(),
                            config = config,
                        )
                    }
                    postSnackbar("Global v5 config saved & pushed")
                }
                .onFailure { err ->
                    postSnackbar(friendlyFirestoreMessage(err, "Failed to save global config"))
                }
        }
    }

    fun resetGlobalConfigToDefaults() {
        saveGlobalConfig(GlobalAppConfigRecord())
    }

    fun setUserBlocked(targetUid: String, blocked: Boolean) {
        viewModelScope.launch {
            cloudRepository.setUserBlocked(targetUid, blocked)
                .onSuccess { postSnackbar(if (blocked) "User blocked" else "User unblocked") }
                .onFailure { err -> postSnackbar(friendlyFirestoreMessage(err, "Failed to update user")) }
        }
    }

    fun setDeviceBlocked(targetDeviceId: String, blocked: Boolean, reason: String) {
        viewModelScope.launch {
            cloudRepository.setDeviceBlocked(targetDeviceId, blocked, reason)
                .onSuccess { postSnackbar(if (blocked) "Device banned" else "Device unbanned") }
                .onFailure { err -> postSnackbar(friendlyFirestoreMessage(err, "Failed to update device ban")) }
        }
    }

    fun markTamperAlertRead(alert: TamperAlertRecord) {
        viewModelScope.launch {
            cloudRepository.markTamperAlertRead(alert.id, !alert.read)
                .onFailure { err -> postSnackbar(friendlyFirestoreMessage(err, "Failed to update alert")) }
        }
    }

    fun deleteTamperAlert(alert: TamperAlertRecord) {
        viewModelScope.launch {
            cloudRepository.deleteTamperAlert(alert.id)
                .onSuccess { postSnackbar("Deleted tamper alert") }
                .onFailure { err -> postSnackbar(friendlyFirestoreMessage(err, "Failed to delete alert")) }
        }
    }

    fun runIntegrityScanAndSync() {
        viewModelScope.launch {
            val report = withContext(Dispatchers.Default) {
                DeviceShield.inspectIntegrity(appContext)
            }
            integrityReportState.value = report
            if (!report.clean) {
                cloudRepository.reportTamperAlert(
                    deviceId = deviceId,
                    deviceLabel = deviceLabel,
                    reason = report.summaryReason,
                    details = report.findings.joinToString("; "),
                )
                val url = uiState.value.cloud.appConfig.vercelApiUrl
                if (url.isNotBlank()) {
                    VercelGatewayClient.reportCrackAttempt(
                        rawUrl = url,
                        hmacSecret = uiState.value.cloud.vercelSecrets?.hmacSecret.orEmpty(),
                        deviceId = deviceId,
                        uid = currentUserId,
                        reason = report.summaryReason,
                        details = report.findings.joinToString("; "),
                    )
                }
                postSnackbar("Integrity issue reported to Admin Security")
            } else {
                postSnackbar("Device integrity verified clean")
            }
        }
    }

    fun unlockAdminLockout(targetDeviceId: String) {
        viewModelScope.launch {
            cloudRepository.unlockAdminLockout(targetDeviceId)
                .onSuccess { postSnackbar("Unlocked admin lockout") }
                .onFailure { err -> postSnackbar(friendlyFirestoreMessage(err, "Failed to unlock")) }
        }
    }

    fun verifyAndSaveVercelConfig(
        rawUrl: String,
        hmacSecret: String,
        adminPassport: String,
    ) {
        if (vercelBusyState.value) return
        vercelBusyState.value = true
        viewModelScope.launch {
            cloudRepository.saveVercelVaultSecrets(rawUrl, hmacSecret, adminPassport)
            val currentCfg = uiState.value.cloud.appConfig
            cloudRepository.saveGlobalAppConfig(currentCfg.copy(vercelApiUrl = rawUrl.trim()))

            val verify = VercelGatewayClient.verifyAndPinEndpoint(rawUrl, hmacSecret, adminPassport)
            vercelVerifyResultState.value = verify
            if (verify.reachable) {
                vercelTelemetryState.value = VercelGatewayClient.fetchPanelStatus(rawUrl, hmacSecret, adminPassport)
                postSnackbar("Vercel v5 gateway verified & pinned")
            } else {
                postSnackbar("Secrets saved to Firestore · ${verify.summary}")
            }
            vercelBusyState.value = false
        }
    }

    fun buildApiV5JsExport(hmacSecret: String, adminPassport: String): String {
        val dbId = appContext.getString(R.string.firestore_database_id)
        return VercelApiGenerator.buildApiV5Js(
            firebaseProjectId = "massage-ca356",
            databaseId = dbId,
            hmacSecret = hmacSecret,
            adminPassport = adminPassport,
        )
    }

    fun buildVercelJsonExport(): String = VercelApiGenerator.buildVercelJson()

    // --- Studio Hub & Local Customization ---

    fun updateHeader(title: String, subtitle: String) {
        viewModelScope.launch {
            repository.updateHeader(title, subtitle)
            postSnackbar("Updated local studio header")
        }
    }

    fun setAccentPreset(preset: DzAccentPreset) {
        viewModelScope.launch { repository.setAccentPreset(preset) }
    }

    fun setTerminalFontSize(sizeSp: Float) {
        viewModelScope.launch { repository.setTerminalFontSize(sizeSp) }
    }

    fun setWordWrap(enabled: Boolean) {
        viewModelScope.launch { repository.setWordWrap(enabled) }
    }

    fun setAutoScroll(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoScroll(enabled) }
    }

    fun setAutoClear(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoClear(enabled) }
    }

    fun setShowTimestamps(enabled: Boolean) {
        viewModelScope.launch { repository.setShowTimestamps(enabled) }
    }

    fun setShowQuickMacros(enabled: Boolean) {
        viewModelScope.launch { repository.setShowQuickMacros(enabled) }
    }

    fun updateMacros(l1: String, c1: String, l2: String, c2: String) {
        viewModelScope.launch {
            repository.updateMacros(l1, c1, l2, c2)
            postSnackbar("Saved quick macros")
        }
    }

    fun toggleFloatingConsole() {
        val current = uiState.value.settings.floatingConsoleVisible
        viewModelScope.launch { repository.setFloatingConsoleVisible(!current) }
    }

    fun setFloatingConsoleVisible(visible: Boolean) {
        viewModelScope.launch { repository.setFloatingConsoleVisible(visible) }
    }

    fun resetStudioSettings() {
        viewModelScope.launch {
            repository.resetSettings()
            postSnackbar("Restored DZ Team Studio defaults")
        }
    }

    private fun resolveDisplayName(resolver: ContentResolver, uri: Uri): String? {
        return resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    }

    companion object {
        fun factory(appContext: Context, currentUserId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val safeCtx = appContext.applicationContext
                val db = DzDatabase.getInstance(safeCtx)
                val prefs = StudioPreferencesStore(safeCtx)
                DzStudioViewModel(
                    appContext = safeCtx,
                    currentUserId = currentUserId,
                    repository = DzRepository(db.dzDao(), prefs),
                    cloudRepository = CloudBackendRepository.create(safeCtx),
                    firebaseAuth = Firebase.auth,
                )
            }
        }

        fun formatDuration(ms: Long): String {
            val totalTenths = (ms / 100L).coerceAtLeast(0L)
            val tenths = totalTenths % 10
            val totalSeconds = totalTenths / 10
            val secs = totalSeconds % 60
            val mins = totalSeconds / 60
            return if (mins > 0) String.format(Locale.US, "%d:%02d.%d", mins, secs, tenths)
            else String.format(Locale.US, "%d.%ds", secs, tenths)
        }
    }
}

package com.example.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

enum class VipTier {
    STANDARD,
    PRO,
    SOVEREIGN;

    companion object {
        fun fromRaw(raw: String?): VipTier =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: STANDARD
    }
}

@Keep
@IgnoreExtraProperties
data class AppUserRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val deviceId: String = "",
    val deviceLabel: String = "",
    val vipActive: Boolean = false,
    val vipKeyId: String = "",
    val vipTier: String = VipTier.STANDARD.name,
    val vipExpiresAtMs: Long = 0L,
    val blocked: Boolean = false,
    val checkInCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun hasValidVip(nowMs: Long = System.currentTimeMillis()): Boolean {
        return !blocked && vipActive && (vipExpiresAtMs == 0L || vipExpiresAtMs > nowMs)
    }
}

@Keep
@IgnoreExtraProperties
data class CloudScript(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val fileName: String = "",
    val description: String = "",
    val code: String = "",
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudVaultLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fileName: String = "",
    val format: String = "",
    val operation: String = "",
    val sizeBytes: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GlobalAppConfigRecord(
    @DocumentId val id: String = "",
    val headerTitle: String = "DZ Team",
    val headerSubtitle: String = "Python & Vault Studio",
    val maintenanceNotice: String = "",
    val vipWelcomeNote: String = "Redeem a DZ Team VIP key to unlock priority runtime.",
    val vipOnlyLaunch: Boolean = false,
    val supportUrl: String = "https://t.me/dzteam_support",
    val channelUrl: String = "https://t.me/dzteam_official",
    val vercelApiUrl: String = "",
    val vercelCertPins: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VipFreePostRecord(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = "Free VIP",
    val freeKeyCode: String = "",
    val channelUrl: String = "",
    val supportUrl: String = "",
    val visibility: String = "public",
    val active: Boolean = true,
    val pinned: Boolean = false,
    val authorId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VipKeyRecord(
    @DocumentId val id: String = "",
    val keyCode: String = "",
    val label: String = "",
    val tier: String = VipTier.PRO.name,
    val active: Boolean = true,
    val durationHours: Long = 24L,
    val maxUsers: Long = 1L,
    val usedCount: Long = 0L,
    val redeemedUids: List<String> = emptyList(),
    val usedByDeviceIds: List<String> = emptyList(),
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BlockedDeviceRecord(
    @DocumentId val id: String = "",
    val deviceId: String = "",
    val reason: String = "",
    val source: String = "ADMIN",
    val blocked: Boolean = true,
    val blockedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TamperAlertRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val deviceLabel: String = "",
    val reason: String = "",
    val details: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AdminLockoutRecord(
    @DocumentId val id: String = "",
    val deviceId: String = "",
    val failedAttempts: Long = 0L,
    val lockedUntilMs: Long = 0L,
    val locked: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun isCurrentlyLocked(nowMs: Long = System.currentTimeMillis()): Boolean {
        return locked && lockedUntilMs > nowMs
    }
}

@Keep
@IgnoreExtraProperties
data class VercelVaultSecretsRecord(
    @DocumentId val id: String = "",
    val vercelApiUrl: String = "",
    val hmacSecret: String = "",
    val adminPassport: String = "",
    val secretVersion: Long = 1L,
    val configured: Boolean = false,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

package com.example.firebase

import android.content.Context
import com.example.R
import com.example.security.DeviceShield
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class CloudBackendRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    companion object {
        const val ADMIN_EMAIL = "zarifsikder51@gmail.com"
        const val GLOBAL_CONFIG_DOC = "global"
        const val VIP_FREE_POST_DOC = "vip_free"
        const val VERCEL_SECRETS_DOC = "secrets"

        const val COL_USERS = "v5_app_users"
        const val COL_CONFIG = "v5_app_config"
        const val COL_POSTS = "v5_app_posts"
        const val COL_VIP_KEYS = "v5_vip_keys"
        const val COL_BLOCKED_DEVICES = "v5_blocked_devices"
        const val COL_TAMPER_ALERTS = "v5_tamper_alerts"
        const val COL_ADMIN_LOCKOUTS = "v5_admin_lockouts"
        const val COL_VERCEL_VAULT = "v5_vercel_vault"

        private const val KEY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")

        fun create(context: Context): CloudBackendRepository {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            return CloudBackendRepository(FirebaseFirestore.getInstance(dbId), Firebase.auth)
        }

        fun normalizeKeyCode(raw: String): String {
            return raw.trim().uppercase().replace(Regex("\\s+"), "-")
        }

        fun isSeededAdmin(user: FirebaseUser?): Boolean {
            if (user == null) return false
            return user.email.equals(ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
        }
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Google Sign-In required before accessing DZ Team backend.")
    }

    private fun <T> unwrapAndLogStream(
        source: Flow<T>,
        uidScope: String,
        operationType: OperationType,
        path: String,
    ): Flow<T> = source.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uidScope) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    fun observeAdminDocExists(uid: String): Flow<Boolean> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid || !VALID_ID_REGEX.matches(uid)) {
            emit(false)
            return@flow
        }
        val path = "admins/$uid"
        emitAll(
            unwrapAndLogStream(
                db.collection("admins").document(uid).snapshots().map { it.exists() },
                uidScope = uid,
                operationType = OperationType.GET,
                path = path,
            )
        )
    }

    fun observeUserProfile(uid: String): Flow<AppUserRecord?> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid || !VALID_ID_REGEX.matches(uid)) {
            emit(null)
            return@flow
        }
        val path = "$COL_USERS/$uid"
        emitAll(
            unwrapAndLogStream(
                db.collection(COL_USERS).document(uid)
                    .snapshots()
                    .map { snap ->
                        if (snap.exists()) {
                            snap.toObject(AppUserRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        } else null
                    },
                uidScope = uid,
                operationType = OperationType.GET,
                path = path,
            )
        )
    }

    fun observeDeviceBlockedStatus(uid: String, deviceId: String): Flow<BlockedDeviceRecord?> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid || !VALID_ID_REGEX.matches(deviceId)) {
            emit(null)
            return@flow
        }
        val path = "$COL_BLOCKED_DEVICES/$deviceId"
        emitAll(
            unwrapAndLogStream(
                db.collection(COL_BLOCKED_DEVICES).document(deviceId)
                    .snapshots()
                    .map { snap ->
                        if (snap.exists()) {
                            snap.toObject(BlockedDeviceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        } else null
                    },
                uidScope = uid,
                operationType = OperationType.GET,
                path = path,
            )
        )
    }

    fun observeDeviceLockout(uid: String, deviceId: String): Flow<AdminLockoutRecord?> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid || !VALID_ID_REGEX.matches(deviceId)) {
            emit(null)
            return@flow
        }
        val path = "$COL_ADMIN_LOCKOUTS/$deviceId"
        emitAll(
            unwrapAndLogStream(
                db.collection(COL_ADMIN_LOCKOUTS).document(deviceId)
                    .snapshots()
                    .map { snap ->
                        if (snap.exists()) {
                            snap.toObject(AdminLockoutRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        } else null
                    },
                uidScope = uid,
                operationType = OperationType.GET,
                path = path,
            )
        )
    }

    fun observeUserScripts(uid: String): Flow<List<CloudScript>> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid || !VALID_ID_REGEX.matches(uid)) {
            emit(emptyList())
            return@flow
        }
        val path = "$COL_USERS/$uid/scripts"
        emitAll(
            unwrapAndLogStream(
                db.collection(COL_USERS).document(uid).collection("scripts")
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(CloudScript::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedWith(
                                compareByDescending<CloudScript> { it.pinned }
                                    .thenByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                            )
                    },
                uidScope = uid,
                operationType = OperationType.LIST,
                path = path,
            )
        )
    }

    fun observeUserVaultLogs(uid: String): Flow<List<CloudVaultLog>> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid || !VALID_ID_REGEX.matches(uid)) {
            emit(emptyList())
            return@flow
        }
        val path = "$COL_USERS/$uid/vaultLogs"
        emitAll(
            unwrapAndLogStream(
                db.collection(COL_USERS).document(uid).collection("vaultLogs")
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(CloudVaultLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                            .take(40)
                    },
                uidScope = uid,
                operationType = OperationType.LIST,
                path = path,
            )
        )
    }

    fun observeAppConfig(uid: String): Flow<GlobalAppConfigRecord> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid) {
            emit(GlobalAppConfigRecord())
            return@flow
        }
        val path = "$COL_CONFIG/$GLOBAL_CONFIG_DOC"
        emitAll(
            unwrapAndLogStream(
                db.collection(COL_CONFIG).document(GLOBAL_CONFIG_DOC)
                    .snapshots()
                    .map { snap ->
                        if (snap.exists()) {
                            snap.toObject(GlobalAppConfigRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                ?: GlobalAppConfigRecord()
                        } else GlobalAppConfigRecord()
                    },
                uidScope = uid,
                operationType = OperationType.GET,
                path = path,
            )
        )
    }

    fun observePublicPosts(uid: String): Flow<List<VipFreePostRecord>> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid) {
            emit(emptyList())
            return@flow
        }
        val path = COL_POSTS
        emitAll(
            unwrapAndLogStream(
                db.collection(COL_POSTS)
                    .whereEqualTo("visibility", "public")
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(VipFreePostRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedWith(
                                compareByDescending<VipFreePostRecord> { it.id == VIP_FREE_POST_DOC }
                                    .thenByDescending { it.pinned }
                                    .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
                            )
                    },
                uidScope = uid,
                operationType = OperationType.LIST,
                path = path,
            )
        )
    }

    // --- Admin-Only Realtime Streams ---

    fun observeAllVipKeys(uid: String): Flow<List<VipKeyRecord>> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            unwrapAndLogStream(
                db.collection(COL_VIP_KEYS)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(VipKeyRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    },
                uidScope = uid,
                operationType = OperationType.LIST,
                path = COL_VIP_KEYS,
            )
        )
    }

    fun observeAllUsers(uid: String): Flow<List<AppUserRecord>> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            unwrapAndLogStream(
                db.collection(COL_USERS)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(AppUserRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                    },
                uidScope = uid,
                operationType = OperationType.LIST,
                path = COL_USERS,
            )
        )
    }

    fun observeAllBlockedDevices(uid: String): Flow<List<BlockedDeviceRecord>> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            unwrapAndLogStream(
                db.collection(COL_BLOCKED_DEVICES)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(BlockedDeviceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                    },
                uidScope = uid,
                operationType = OperationType.LIST,
                path = COL_BLOCKED_DEVICES,
            )
        )
    }

    fun observeTamperAlerts(uid: String): Flow<List<TamperAlertRecord>> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            unwrapAndLogStream(
                db.collection(COL_TAMPER_ALERTS)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(TamperAlertRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                            .take(60)
                    },
                uidScope = uid,
                operationType = OperationType.LIST,
                path = COL_TAMPER_ALERTS,
            )
        )
    }

    fun observeAdminLockouts(uid: String): Flow<List<AdminLockoutRecord>> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            unwrapAndLogStream(
                db.collection(COL_ADMIN_LOCKOUTS)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(AdminLockoutRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                    },
                uidScope = uid,
                operationType = OperationType.LIST,
                path = COL_ADMIN_LOCKOUTS,
            )
        )
    }

    fun observeVercelVaultSecrets(uid: String): Flow<VercelVaultSecretsRecord?> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid) {
            emit(null)
            return@flow
        }
        val path = "$COL_VERCEL_VAULT/$VERCEL_SECRETS_DOC"
        emitAll(
            unwrapAndLogStream(
                db.collection(COL_VERCEL_VAULT).document(VERCEL_SECRETS_DOC)
                    .snapshots()
                    .map { snap ->
                        if (snap.exists()) {
                            snap.toObject(VercelVaultSecretsRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        } else null
                    },
                uidScope = uid,
                operationType = OperationType.GET,
                path = path,
            )
        )
    }

    // --- Mutations (Always Result<T>) ---

    suspend fun registerUserCheckIn(user: FirebaseUser, deviceId: String): Result<Unit> {
        val docPath = "$COL_USERS/${user.uid}"
        return try {
            require(VALID_ID_REGEX.matches(user.uid)) { "Invalid UID" }
            require(VALID_ID_REGEX.matches(deviceId)) { "Invalid deviceId" }
            val docRef = db.collection(COL_USERS).document(user.uid)
            val snap = docRef.get().await()
            val cleanEmail = user.email.orEmpty().take(160)
            val cleanName = (user.displayName?.takeIf { it.isNotBlank() }
                ?: cleanEmail.substringBefore('@').ifBlank { "DZ Member" }).take(80)
            val deviceLabel = DeviceShield.getDeviceLabel()

            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to user.uid,
                        "email" to cleanEmail,
                        "displayName" to cleanName,
                        "deviceId" to deviceId.take(128),
                        "deviceLabel" to deviceLabel,
                        "vipActive" to false,
                        "vipKeyId" to "",
                        "vipTier" to VipTier.STANDARD.name,
                        "vipExpiresAtMs" to 0L,
                        "blocked" to false,
                        "checkInCount" to 1L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val existingCount = snap.getLong("checkInCount") ?: 0L
                docRef.update(
                    mapOf(
                        "email" to cleanEmail,
                        "displayName" to cleanName,
                        "deviceId" to deviceId.take(128),
                        "deviceLabel" to deviceLabel,
                        "checkInCount" to (existingCount + 1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncLocalScriptToCloud(
        localId: Long,
        title: String,
        fileName: String,
        description: String,
        code: String,
        pinned: Boolean,
    ): Result<String> {
        var docPath = "$COL_USERS/unauthenticated/scripts"
        return try {
            val uid = requireUserId()
            val docId = "local_$localId"
            val docRef = db.collection(COL_USERS).document(uid).collection("scripts").document(docId)
            docPath = docRef.path
            val cleanTitle = title.trim().ifBlank { "Untitled Script" }.take(80)
            val cleanFile = fileName.trim().ifBlank { "script.py" }.take(80)
            val cleanDesc = description.trim().take(240)
            val cleanCode = code.take(100_000)

            val existing = docRef.get().await()
            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "fileName" to cleanFile,
                        "description" to cleanDesc,
                        "code" to cleanCode,
                        "pinned" to pinned,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "fileName" to cleanFile,
                        "description" to cleanDesc,
                        "code" to cleanCode,
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudScriptByLocalId(localId: Long): Result<Unit> {
        var docPath = "$COL_USERS/unauthenticated/scripts"
        return try {
            val uid = requireUserId()
            val docId = "local_$localId"
            val docRef = db.collection(COL_USERS).document(uid).collection("scripts").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun logCloudVaultOperation(
        fileName: String,
        format: String,
        operation: String,
        sizeBytes: Int,
    ): Result<Unit> {
        var docPath = "$COL_USERS/unauthenticated/vaultLogs"
        return try {
            val uid = requireUserId()
            val normalizedOp = if (operation.equals("UNLOCKED", ignoreCase = true)) "UNLOCKED" else "SEALED"
            val docRef = db.collection(COL_USERS).document(uid).collection("vaultLogs").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "fileName" to fileName.trim().ifBlank { "vault_file" }.take(120),
                    "format" to format.trim().ifBlank { "DZLOCK01" }.take(32),
                    "operation" to normalizedOp,
                    "sizeBytes" to sizeBytes.toLong().coerceIn(0L, 50_000_000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun redeemVipKey(rawCode: String, deviceId: String): Result<VipKeyRecord> {
        val code = normalizeKeyCode(rawCode)
        if (code.length !in 4..64 || !VALID_ID_REGEX.matches(code)) {
            return Result.failure(IllegalArgumentException("Enter a valid VIP key (letters, numbers, '-' or '_')."))
        }
        val keyPath = "$COL_VIP_KEYS/$code"
        return try {
            val uid = requireUserId()
            require(VALID_ID_REGEX.matches(deviceId)) { "Invalid device ID" }
            val keyRef = db.collection(COL_VIP_KEYS).document(code)
            val userRef = db.collection(COL_USERS).document(uid)

            val redeemedKey = db.runTransaction { tx ->
                val keySnap = tx.get(keyRef)
                if (!keySnap.exists()) {
                    throw IllegalStateException("VIP key '$code' not found.")
                }
                val record = keySnap.toObject(VipKeyRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Invalid VIP key payload.")

                if (!record.active) {
                    throw IllegalStateException("This VIP key has been deactivated by an admin.")
                }
                val alreadyUsedByUser = record.redeemedUids.contains(uid)
                if (!alreadyUsedByUser && record.redeemedUids.size >= record.maxUsers) {
                    throw IllegalStateException("VIP key slot limit reached (${record.maxUsers}/${record.maxUsers} used).")
                }

                val updatedUids = if (alreadyUsedByUser) record.redeemedUids else record.redeemedUids + uid
                val updatedDevices = if (record.usedByDeviceIds.contains(deviceId)) record.usedByDeviceIds else record.usedByDeviceIds + deviceId
                val updatedCount = updatedUids.size.toLong()
                val expiresAtMs = System.currentTimeMillis() + (record.durationHours.coerceIn(1L, 8760L) * 3_600_000L)

                tx.update(
                    keyRef,
                    mapOf(
                        "usedCount" to updatedCount,
                        "redeemedUids" to updatedUids,
                        "usedByDeviceIds" to updatedDevices,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                tx.update(
                    userRef,
                    mapOf(
                        "vipActive" to true,
                        "vipKeyId" to record.keyCode,
                        "vipTier" to record.tier,
                        "vipExpiresAtMs" to expiresAtMs,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                record.copy(usedCount = updatedCount, redeemedUids = updatedUids, usedByDeviceIds = updatedDevices)
            }.await()

            Result.success(redeemedKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, keyPath)
            Result.failure(e)
        }
    }

    suspend fun createVipKey(
        label: String,
        tier: VipTier,
        prefix: String,
        durationHours: Long,
        maxUsers: Long,
        customCode: String? = null,
    ): Result<VipKeyRecord> {
        val cleanPrefix = prefix.trim().uppercase().replace(Regex("[^A-Z0-9]"), "").ifBlank { "DZ" }.take(8)
        val generatedCode = if (!customCode.isNullOrBlank()) {
            normalizeKeyCode(customCode).take(64)
        } else {
            val rnd = SecureRandom()
            val token = buildString {
                repeat(8) { append(KEY_ALPHABET[rnd.nextInt(KEY_ALPHABET.length)]) }
            }
            "$cleanPrefix-${tier.name.take(3)}-$token"
        }

        if (generatedCode.length !in 4..64 || !VALID_ID_REGEX.matches(generatedCode)) {
            return Result.failure(IllegalArgumentException("Key code must be 4-64 valid characters (A-Z, 0-9, -, _)."))
        }

        val docPath = "$COL_VIP_KEYS/$generatedCode"
        return try {
            val uid = requireUserId()
            val cleanLabel = label.trim().ifBlank { "DZ VIP Access" }.take(80)
            val safeHours = durationHours.coerceIn(1L, 8760L)
            val safeMaxUsers = maxUsers.coerceIn(1L, 50L)

            db.collection(COL_VIP_KEYS).document(generatedCode).set(
                mapOf(
                    "keyCode" to generatedCode,
                    "label" to cleanLabel,
                    "tier" to tier.name,
                    "active" to true,
                    "durationHours" to safeHours,
                    "maxUsers" to safeMaxUsers,
                    "usedCount" to 0L,
                    "redeemedUids" to emptyList<String>(),
                    "usedByDeviceIds" to emptyList<String>(),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            Result.success(
                VipKeyRecord(
                    id = generatedCode,
                    keyCode = generatedCode,
                    label = cleanLabel,
                    tier = tier.name,
                    active = true,
                    durationHours = safeHours,
                    maxUsers = safeMaxUsers,
                    usedCount = 0L,
                    createdBy = uid,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun increaseVipKeySlots(keyCode: String, currentMax: Long, delta: Long): Result<Long> {
        val docPath = "$COL_VIP_KEYS/$keyCode"
        return try {
            requireUserId()
            require(VALID_ID_REGEX.matches(keyCode)) { "Invalid key ID" }
            val newMax = (currentMax + delta).coerceIn(1L, 50L)
            db.collection(COL_VIP_KEYS).document(keyCode)
                .update(
                    mapOf(
                        "maxUsers" to newMax,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(newMax)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleVipKeyActive(keyCode: String, active: Boolean): Result<Unit> {
        val docPath = "$COL_VIP_KEYS/$keyCode"
        return try {
            requireUserId()
            require(VALID_ID_REGEX.matches(keyCode)) { "Invalid key ID" }
            db.collection(COL_VIP_KEYS).document(keyCode)
                .update(mapOf("active" to active, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteVipKey(keyCode: String): Result<Unit> {
        val docPath = "$COL_VIP_KEYS/$keyCode"
        return try {
            requireUserId()
            require(VALID_ID_REGEX.matches(keyCode)) { "Invalid key ID" }
            db.collection(COL_VIP_KEYS).document(keyCode).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun publishTeamPost(
        title: String,
        body: String,
        category: String,
        freeKeyCode: String,
        channelUrl: String,
        supportUrl: String,
        pinned: Boolean,
        isFreeVipBanner: Boolean = false,
    ): Result<Unit> {
        var docPath = COL_POSTS
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanBody = body.trim().take(2000)
            require(cleanTitle.isNotEmpty() && cleanBody.isNotEmpty()) { "Title and message are required." }
            val cleanCategory = category.trim().ifBlank { if (isFreeVipBanner) "Free VIP" else "DZ Team" }.take(40)
            val cleanKey = freeKeyCode.trim().take(64)
            val cleanChannel = channelUrl.trim().take(300)
            val cleanSupport = supportUrl.trim().take(300)

            val docRef = if (isFreeVipBanner) {
                db.collection(COL_POSTS).document(VIP_FREE_POST_DOC)
            } else {
                db.collection(COL_POSTS).document()
            }
            docPath = docRef.path

            val existing = docRef.get().await()
            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "title" to cleanTitle,
                        "body" to cleanBody,
                        "category" to cleanCategory,
                        "freeKeyCode" to cleanKey,
                        "channelUrl" to cleanChannel,
                        "supportUrl" to cleanSupport,
                        "visibility" to "public",
                        "active" to true,
                        "pinned" to pinned,
                        "authorId" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "body" to cleanBody,
                        "category" to cleanCategory,
                        "freeKeyCode" to cleanKey,
                        "channelUrl" to cleanChannel,
                        "supportUrl" to cleanSupport,
                        "visibility" to "public",
                        "active" to true,
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTeamPost(postId: String): Result<Unit> {
        val docPath = "$COL_POSTS/$postId"
        return try {
            requireUserId()
            require(VALID_ID_REGEX.matches(postId)) { "Invalid post ID" }
            db.collection(COL_POSTS).document(postId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveGlobalAppConfig(config: GlobalAppConfigRecord): Result<Unit> {
        val docPath = "$COL_CONFIG/$GLOBAL_CONFIG_DOC"
        return try {
            requireUserId()
            db.collection(COL_CONFIG).document(GLOBAL_CONFIG_DOC).set(
                mapOf(
                    "headerTitle" to config.headerTitle.trim().ifBlank { "DZ Team" }.take(40),
                    "headerSubtitle" to config.headerSubtitle.trim().take(80),
                    "maintenanceNotice" to config.maintenanceNotice.trim().take(500),
                    "vipWelcomeNote" to config.vipWelcomeNote.trim().take(300),
                    "vipOnlyLaunch" to config.vipOnlyLaunch,
                    "supportUrl" to config.supportUrl.trim().take(300),
                    "channelUrl" to config.channelUrl.trim().take(300),
                    "vercelApiUrl" to config.vercelApiUrl.trim().take(300),
                    "vercelCertPins" to config.vercelCertPins.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setUserBlocked(targetUid: String, blocked: Boolean): Result<Unit> {
        val docPath = "$COL_USERS/$targetUid"
        return try {
            requireUserId()
            require(VALID_ID_REGEX.matches(targetUid)) { "Invalid target user ID" }
            db.collection(COL_USERS).document(targetUid)
                .update(mapOf("blocked" to blocked, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setDeviceBlocked(
        targetDeviceId: String,
        blocked: Boolean,
        reason: String,
        source: String = "ADMIN",
    ): Result<Unit> {
        val cleanDev = targetDeviceId.trim().take(128)
        if (!VALID_ID_REGEX.matches(cleanDev)) {
            return Result.failure(IllegalArgumentException("Device ID must contain alphanumeric, '-' or '_' characters."))
        }
        val docPath = "$COL_BLOCKED_DEVICES/$cleanDev"
        return try {
            val adminUid = requireUserId()
            val docRef = db.collection(COL_BLOCKED_DEVICES).document(cleanDev)
            if (!blocked) {
                val snap = docRef.get().await()
                if (snap.exists()) {
                    docRef.update(
                        mapOf(
                            "blocked" to false,
                            "reason" to reason.trim().ifBlank { "Unblocked by admin" }.take(300),
                            "source" to source.take(40),
                            "blockedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            } else {
                val snap = docRef.get().await()
                val cleanReason = reason.trim().ifBlank { "Restricted by DZ Team Admin" }.take(300)
                if (!snap.exists()) {
                    docRef.set(
                        mapOf(
                            "deviceId" to cleanDev,
                            "reason" to cleanReason,
                            "source" to source.take(40),
                            "blocked" to true,
                            "blockedBy" to adminUid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                } else {
                    docRef.update(
                        mapOf(
                            "blocked" to true,
                            "reason" to cleanReason,
                            "source" to source.take(40),
                            "blockedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun reportTamperAlert(
        deviceId: String,
        deviceLabel: String,
        reason: String,
        details: String,
    ): Result<Unit> {
        var docPath = COL_TAMPER_ALERTS
        return try {
            val uid = requireUserId()
            val docRef = db.collection(COL_TAMPER_ALERTS).document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "deviceId" to deviceId.take(128),
                    "deviceLabel" to deviceLabel.take(120),
                    "reason" to reason.trim().ifBlank { "INTEGRITY_ALERT" }.take(120),
                    "details" to details.trim().take(1000),
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markTamperAlertRead(alertId: String, read: Boolean): Result<Unit> {
        val docPath = "$COL_TAMPER_ALERTS/$alertId"
        return try {
            requireUserId()
            require(VALID_ID_REGEX.matches(alertId)) { "Invalid alert ID" }
            db.collection(COL_TAMPER_ALERTS).document(alertId)
                .update(mapOf("read" to read))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTamperAlert(alertId: String): Result<Unit> {
        val docPath = "$COL_TAMPER_ALERTS/$alertId"
        return try {
            requireUserId()
            require(VALID_ID_REGEX.matches(alertId)) { "Invalid alert ID" }
            db.collection(COL_TAMPER_ALERTS).document(alertId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordFailedAdminAttempt(deviceId: String): Result<AdminLockoutRecord> {
        val docPath = "$COL_ADMIN_LOCKOUTS/$deviceId"
        return try {
            requireUserId()
            require(VALID_ID_REGEX.matches(deviceId)) { "Invalid device ID" }
            val docRef = db.collection(COL_ADMIN_LOCKOUTS).document(deviceId)
            val snap = docRef.get().await()
            val prevAttempts = snap.getLong("failedAttempts") ?: 0L
            val nextAttempts = (prevAttempts + 1L).coerceAtMost(20L)
            val shouldLock = nextAttempts >= 5L
            val lockedUntil = if (shouldLock) System.currentTimeMillis() + 1_800_000L else 0L

            val payload = mapOf(
                "deviceId" to deviceId,
                "failedAttempts" to nextAttempts,
                "lockedUntilMs" to lockedUntil,
                "locked" to shouldLock,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!snap.exists()) docRef.set(payload).await() else docRef.update(payload).await()

            Result.success(
                AdminLockoutRecord(
                    id = deviceId,
                    deviceId = deviceId,
                    failedAttempts = nextAttempts,
                    lockedUntilMs = lockedUntil,
                    locked = shouldLock,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun unlockAdminLockout(deviceId: String): Result<Unit> {
        val docPath = "$COL_ADMIN_LOCKOUTS/$deviceId"
        return try {
            requireUserId()
            require(VALID_ID_REGEX.matches(deviceId)) { "Invalid device ID" }
            val docRef = db.collection(COL_ADMIN_LOCKOUTS).document(deviceId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "failedAttempts" to 0L,
                        "lockedUntilMs" to 0L,
                        "locked" to false,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveVercelVaultSecrets(
        vercelApiUrl: String,
        hmacSecret: String,
        adminPassport: String,
    ): Result<Unit> {
        val docPath = "$COL_VERCEL_VAULT/$VERCEL_SECRETS_DOC"
        return try {
            val uid = requireUserId()
            val docRef = db.collection(COL_VERCEL_VAULT).document(VERCEL_SECRETS_DOC)
            val snap = docRef.get().await()
            val nextVersion = ((snap.getLong("secretVersion") ?: 0L) + 1L).coerceAtLeast(1L)
            val cleanHmac = hmacSecret.trim().take(128)
            val cleanPassport = adminPassport.trim().take(128)
            val cleanUrl = vercelApiUrl.trim().take(300)

            val payload = mapOf(
                "vercelApiUrl" to cleanUrl,
                "hmacSecret" to cleanHmac,
                "adminPassport" to cleanPassport,
                "secretVersion" to nextVersion,
                "configured" to (cleanUrl.isNotBlank() && cleanHmac.length >= 16),
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!snap.exists()) docRef.set(payload).await() else docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}

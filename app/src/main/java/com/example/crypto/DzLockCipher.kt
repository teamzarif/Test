package com.example.crypto

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class DzLockFormat(
    val title: String,
    val extension: String,
    val summary: String
) {
    DZLOCK01(
        title = "DZLOCK01 Vault",
        extension = ".dzlock",
        summary = "AES-256-GCM + 200k PBKDF2-SHA256 container"
    ),
    PYLOCK01(
        title = "PYLOCK01 Script",
        extension = ".py",
        summary = "Self-contained protected Python script wrapper"
    )
}

enum class PasswordStrength(val label: String, val score: Float) {
    EMPTY("Enter password", 0f),
    WEAK("Weak", 0.25f),
    FAIR("Fair", 0.55f),
    STRONG("Strong", 0.8f),
    SOVEREIGN("Sovereign", 1.0f)
}

sealed interface DzUnlockResult {
    data class Success(
        val originalFileName: String,
        val plainText: String,
        val detectedFormat: String
    ) : DzUnlockResult

    data class Failure(val reason: String) : DzUnlockResult
}

object DzLockCipher {
    private const val PBKDF2_ITERATIONS = 200_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val MAGIC_DZLOCK = "DZLOCK01"
    private const val MAGIC_PYLOCK_HEADER = "# DZ TEAM STUDIO — Protected Python Runtime Script (PYLOCK01)"

    private val secureRandom = SecureRandom()

    fun evaluatePasswordStrength(password: String): PasswordStrength {
        if (password.isEmpty()) return PasswordStrength.EMPTY
        var points = 0
        if (password.length >= 8) points++
        if (password.length >= 12) points++
        if (password.any { it.isUpperCase() } && password.any { it.isLowerCase() }) points++
        if (password.any { it.isDigit() }) points++
        if (password.any { !it.isLetterOrDigit() }) points++
        return when {
            points <= 1 -> PasswordStrength.WEAK
            points == 2 -> PasswordStrength.FAIR
            points in 3..4 -> PasswordStrength.STRONG
            else -> PasswordStrength.SOVEREIGN
        }
    }

    fun detectFormat(content: String): String? {
        val trimmed = content.trim()
        return when {
            trimmed.startsWith("$MAGIC_DZLOCK|") -> MAGIC_DZLOCK
            trimmed.contains("PYLOCK01") && trimmed.contains("DZ_PAYLOAD = ") -> "PYLOCK01"
            trimmed.startsWith("ARLOCK01|") -> "ARLOCK01"
            else -> null
        }
    }

    fun encrypt(
        plainText: String,
        password: String,
        originalFileName: String,
        format: DzLockFormat
    ): String {
        require(password.length >= 4) { "Password must be at least 4 characters." }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val secretKey = deriveAesKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val cipherB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        val safeName = originalFileName.replace("|", "_").ifBlank { "script.py" }

        return when (format) {
            DzLockFormat.DZLOCK01 -> "$MAGIC_DZLOCK|$saltB64|$ivB64|$cipherB64|$safeName"
            DzLockFormat.PYLOCK01 -> buildPyLockWrapper(saltB64, ivB64, cipherB64, safeName)
        }
    }

    fun decrypt(lockedContent: String, password: String): DzUnlockResult {
        if (password.isBlank()) {
            return DzUnlockResult.Failure("Password is required to unlock this container.")
        }
        val trimmed = lockedContent.trim()
        return when {
            trimmed.startsWith("$MAGIC_DZLOCK|") -> decryptDzLockContainer(trimmed, password, MAGIC_DZLOCK)
            trimmed.startsWith("ARLOCK01|") -> decryptDzLockContainer(trimmed, password, "ARLOCK01")
            trimmed.contains("DZ_PAYLOAD = ") -> decryptPyLockWrapper(trimmed, password)
            else -> DzUnlockResult.Failure("Unrecognized container format. Expected DZLOCK01 or PYLOCK01.")
        }
    }

    private fun decryptDzLockContainer(raw: String, password: String, formatLabel: String): DzUnlockResult {
        val parts = raw.split("|")
        if (parts.size < 4) {
            return DzUnlockResult.Failure("Corrupted $formatLabel header structure.")
        }
        return try {
            val salt = Base64.decode(parts[1], Base64.NO_WRAP)
            val iv = Base64.decode(parts[2], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[3], Base64.NO_WRAP)
            val originalName = parts.getOrNull(4)?.ifBlank { "unlocked_script.py" } ?: "unlocked_script.py"
            val secretKey = deriveAesKey(password, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(cipherBytes)
            DzUnlockResult.Success(
                originalFileName = originalName,
                plainText = String(plainBytes, Charsets.UTF_8),
                detectedFormat = formatLabel
            )
        } catch (_: Exception) {
            DzUnlockResult.Failure("Incorrect password or integrity check failed (AEAD tag mismatch).")
        }
    }

    private fun decryptPyLockWrapper(raw: String, password: String): DzUnlockResult {
        val regex = Regex("""DZ_PAYLOAD\s*=\s*["']([^"']+)["']""")
        val match = regex.find(raw)
            ?: return DzUnlockResult.Failure("Could not locate encrypted DZ_PAYLOAD inside PYLOCK01 script.")
        return decryptDzLockContainer(match.groupValues[1], password, "PYLOCK01")
    }

    private fun deriveAesKey(password: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val encoded = factory.generateSecret(spec).encoded
        return SecretKeySpec(encoded, "AES")
    }

    private fun buildPyLockWrapper(saltB64: String, ivB64: String, cipherB64: String, safeName: String): String {
        val packed = "$MAGIC_DZLOCK|$saltB64|$ivB64|$cipherB64|$safeName"
        return """
            $MAGIC_PYLOCK_HEADER
            # Original File: $safeName
            # Cipher: AES-256-GCM · Key Derivation: PBKDF2-HMAC-SHA256 (200,000 rounds)
            
            DZ_FORMAT = "PYLOCK01"
            DZ_SOURCE_FILE = "$safeName"
            DZ_PAYLOAD = "$packed"
            
            if __name__ == "__main__":
                print("Protected by DZ Team Studio (PYLOCK01). Open inside DZ Team File Lock to unlock.")
        """.trimIndent()
    }
}

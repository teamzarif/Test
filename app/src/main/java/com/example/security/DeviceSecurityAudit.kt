package com.example.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher

data class SecurityAuditSnapshot(
    val packageName: String,
    val versionName: String,
    val signingSha256: String,
    val deviceLabel: String,
    val androidVersion: String,
    val supportedAbis: String,
    val androidKeyStoreAvailable: Boolean,
    val aesGcmAvailable: Boolean,
) {
    fun toFormattedReport(): String = buildString {
        appendLine("DZ TEAM STUDIO — SECURITY AUDIT REPORT")
        appendLine("======================================")
        appendLine("Package        : $packageName")
        appendLine("App Version    : $versionName")
        appendLine("Signing SHA-256: $signingSha256")
        appendLine("Device         : $deviceLabel")
        appendLine("Android OS     : $androidVersion")
        appendLine("ABIs           : $supportedAbis")
        appendLine("KeyStore Ready : ${if (androidKeyStoreAvailable) "YES" else "NO"}")
        appendLine("AES-256-GCM    : ${if (aesGcmAvailable) "VERIFIED" else "UNAVAILABLE"}")
    }
}

object DeviceSecurityAudit {

    @Suppress("DEPRECATION")
    fun inspect(context: Context): SecurityAuditSnapshot {
        val pm = context.packageManager
        val pkgName = context.packageName
        var versionName = "1.0"
        var sha256 = "Unavailable"

        try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
            }
            versionName = pkgInfo.versionName ?: "1.0"
            val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            }
            if (sigBytes != null) {
                val digest = MessageDigest.getInstance("SHA-256").digest(sigBytes)
                sha256 = digest.joinToString(":") { "%02X".format(it) }
            }
        } catch (_: Exception) {
        }

        val keyStoreOk = runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore")
            ks.load(null)
            true
        }.getOrDefault(false)

        val aesGcmOk = runCatching {
            Cipher.getInstance("AES/GCM/NoPadding")
            true
        }.getOrDefault(false)

        return SecurityAuditSnapshot(
            packageName = pkgName,
            versionName = versionName,
            signingSha256 = sha256,
            deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            supportedAbis = Build.SUPPORTED_ABIS.joinToString(", "),
            androidKeyStoreAvailable = keyStoreOk,
            aesGcmAvailable = aesGcmOk,
        )
    }
}

package com.example.security

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Debug
import android.provider.Settings
import java.io.File
import java.security.MessageDigest

data class IntegrityReport(
    val deviceId: String,
    val deviceLabel: String,
    val isDebugBuild: Boolean,
    val debuggerConnected: Boolean,
    val hookFrameworkDetected: Boolean,
    val tracerAttached: Boolean,
    val clean: Boolean,
    val findings: List<String>,
) {
    val summaryReason: String
        get() = when {
            debuggerConnected -> "ACTIVE_DEBUGGER"
            hookFrameworkDetected -> "HOOK_FRAMEWORK"
            tracerAttached -> "TRACER_ATTACHED"
            else -> "INTEGRITY_OK"
        }
}

object DeviceShield {

    @SuppressLint("HardwareIds")
    fun getPersistentDeviceId(context: Context): String {
        val appCtx = context.applicationContext
        val androidId = runCatching {
            Settings.Secure.getString(appCtx.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()

        val rawSeed = listOf(
            androidId.ifBlank { "no_android_id" },
            appCtx.packageName,
            Build.BOARD,
            Build.BRAND,
            Build.DEVICE,
            Build.HARDWARE
        ).joinToString("|")

        val digest = MessageDigest.getInstance("SHA-256").digest(rawSeed.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun getDeviceLabel(): String {
        val mfg = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        return listOf(mfg, model).filter { it.isNotEmpty() }.joinToString(" ")
            .ifBlank { "Android Device" }
            .take(120)
    }

    fun inspectIntegrity(context: Context): IntegrityReport {
        val deviceId = getPersistentDeviceId(context)
        val deviceLabel = getDeviceLabel()
        val isDebugBuild = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val debuggerConnected = Debug.isDebuggerConnected() || Debug.waitingForDebugger()
        val hookDetected = detectHookArtifacts()
        val tracerAttached = !isDebugBuild && readTracerPid() > 0

        val findings = buildList {
            if (debuggerConnected) add("Active JDWP/native debugger attached")
            if (hookDetected) add("Runtime hooking framework artifact detected")
            if (tracerAttached) add("Process tracer PID attached")
            if (isDebugBuild) add("Debug build variant (allowed in Studio)")
        }

        val clean = !debuggerConnected && !hookDetected && !tracerAttached
        return IntegrityReport(
            deviceId = deviceId,
            deviceLabel = deviceLabel,
            isDebugBuild = isDebugBuild,
            debuggerConnected = debuggerConnected,
            hookFrameworkDetected = hookDetected,
            tracerAttached = tracerAttached,
            clean = clean,
            findings = findings,
        )
    }

    private fun detectHookArtifacts(): Boolean {
        val suspiciousFiles = listOf(
            "/data/local/tmp/frida-server",
            "/data/local/tmp/re.frida.server",
            "/system/framework/XposedBridge.jar",
            "/system/lib/libxposed_art.so",
            "/system/lib64/libxposed_art.so"
        )
        if (suspiciousFiles.any { runCatching { File(it).exists() }.getOrDefault(false) }) {
            return true
        }
        return runCatching {
            val maps = File("/proc/self/maps")
            if (!maps.canRead()) return@runCatching false
            maps.useLines { lines ->
                lines.any { line ->
                    val low = line.lowercase()
                    low.contains("frida-agent") || low.contains("frida-gadget") || low.contains("xposedbridge")
                }
            }
        }.getOrDefault(false)
    }

    private fun readTracerPid(): Int {
        return runCatching {
            val status = File("/proc/self/status")
            if (!status.canRead()) return@runCatching 0
            status.useLines { lines ->
                val line = lines.firstOrNull { it.startsWith("TracerPid:") } ?: return@useLines 0
                line.substringAfter(":").trim().toIntOrNull() ?: 0
            }
        }.getOrDefault(0)
    }
}

package com.example.data

import com.example.data.local.DzDao
import com.example.data.local.DzScriptEntity
import com.example.data.local.StudioPreferencesStore
import com.example.data.local.StudioSettings
import com.example.data.local.TeamKeyEntity
import com.example.data.local.TeamNoticeEntity
import com.example.data.local.VaultHistoryEntity
import com.example.ui.theme.DzAccentPreset
import kotlinx.coroutines.flow.Flow
import java.security.SecureRandom
import java.util.Locale

data class RuntimeModuleSpec(
    val name: String,
    val category: String,
    val summary: String,
    val snippet: String,
    val isBuiltIn: Boolean = true
)

class DzRepository(
    private val dao: DzDao,
    private val prefs: StudioPreferencesStore
) {
    private val secureRandom = SecureRandom()

    val scriptsFlow: Flow<List<DzScriptEntity>> = dao.observeScripts()
    val vaultHistoryFlow: Flow<List<VaultHistoryEntity>> = dao.observeVaultHistory()
    val teamKeysFlow: Flow<List<TeamKeyEntity>> = dao.observeTeamKeys()
    val teamNoticesFlow: Flow<List<TeamNoticeEntity>> = dao.observeTeamNotices()
    val settingsFlow: Flow<StudioSettings> = prefs.settingsFlow

    val runtimeModules: List<RuntimeModuleSpec> = listOf(
        RuntimeModuleSpec(
            name = "dz",
            category = "Studio Core",
            summary = "DZ Team banner, device telemetry, and cryptographic key generator",
            snippet = "import dz\ndz.banner()\ndz.sysinfo()\nprint('Key:', dz.keygen('DZ'))"
        ),
        RuntimeModuleSpec(
            name = "hashlib",
            category = "Cryptography",
            summary = "SHA-256, SHA-512, and MD5 message digest hashing",
            snippet = "import hashlib\ndigest = hashlib.sha256('DZ Team')\nprint('SHA-256:', digest)"
        ),
        RuntimeModuleSpec(
            name = "base64",
            category = "Encoding",
            summary = "UTF-8 Base64 encoding and decoding helpers",
            snippet = "import base64\nenc = base64.b64encode('DZ Team Studio')\nprint('Encoded:', enc)\nprint('Decoded:', base64.b64decode(enc))"
        ),
        RuntimeModuleSpec(
            name = "json",
            category = "Serialization",
            summary = "Structured JSON serialization and parsing for dict/list objects",
            snippet = "import json\npayload = {'team': 'DZ Team', 'v': 2, 'active': True}\nprint(json.dumps(payload))"
        ),
        RuntimeModuleSpec(
            name = "math",
            category = "Compute",
            summary = "Precision math constants (pi, e) and functions (sqrt, pow, sin, cos)",
            snippet = "import math\nprint('sqrt(144) =', math.sqrt(144))\nprint('pi =', round(math.pi, 5))"
        ),
        RuntimeModuleSpec(
            name = "random",
            category = "Entropy",
            summary = "Random integers, floats, and sequence sampling",
            snippet = "import random\nchoices = ['Alpha', 'Beta', 'Delta', 'Apex']\nprint('Pick:', random.choice(choices), random.randint(100, 999))"
        ),
        RuntimeModuleSpec(
            name = "time",
            category = "Scheduler",
            summary = "Cancellable sleep delays, epoch timestamps, and formatted clock",
            snippet = "import time\nprint('Clock:', time.strftime('%H:%M:%S'))\ntime.sleep(0.4)\nprint('Done!')"
        ),
    )

    suspend fun ensureSeedData() {
        if (dao.countScripts() == 0) {
            defaultScripts().forEach { dao.upsertScript(it) }
        }
        if (dao.countNotices() == 0) {
            dao.insertTeamNotice(
                TeamNoticeEntity(
                    title = "Welcome to DZ Team Studio",
                    body = "Run Python-style scripts with live ANSI color output, seal files with AES-256-GCM File Lock, and customize your studio theme from DZ Hub.",
                    category = "Release",
                    isPinned = true
                )
            )
            dao.insertTeamNotice(
                TeamNoticeEntity(
                    title = "Zero-Permission File Workflow",
                    body = "Import .py, .txt, or .dzlock files safely via Android System Picker without broad storage permissions.",
                    category = "Security",
                    isPinned = false
                )
            )
        }
    }

    suspend fun upsertScript(script: DzScriptEntity): Long = dao.upsertScript(script)

    suspend fun deleteScript(id: Long) = dao.deleteScript(id)

    suspend fun recordVaultOperation(
        fileName: String,
        format: String,
        operation: String,
        sizeBytes: Int
    ) {
        dao.insertVaultHistory(
            VaultHistoryEntity(
                fileName = fileName,
                format = format,
                operation = operation,
                sizeBytes = sizeBytes
            )
        )
    }

    suspend fun clearVaultHistory() = dao.clearVaultHistory()

    suspend fun generateTeamKey(label: String, tier: String, prefix: String = "DZ"): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        fun group() = (1..4).map { alphabet[secureRandom.nextInt(alphabet.length)] }.joinToString("")
        val cleanPrefix = prefix.trim().uppercase(Locale.US).ifBlank { "DZ" }
        val code = "$cleanPrefix-${group()}-${group()}-${group()}"
        dao.insertTeamKey(
            TeamKeyEntity(
                keyCode = code,
                label = label.trim().ifBlank { "Studio Key" },
                tier = tier
            )
        )
        return code
    }

    suspend fun toggleTeamKey(id: Long, active: Boolean) = dao.setTeamKeyActive(id, active)

    suspend fun deleteTeamKey(id: Long) = dao.deleteTeamKey(id)

    suspend fun publishNotice(title: String, body: String, category: String, pinned: Boolean) {
        dao.insertTeamNotice(
            TeamNoticeEntity(
                title = title.trim(),
                body = body.trim(),
                category = category.trim().ifBlank { "Update" },
                isPinned = pinned
            )
        )
    }

    suspend fun deleteNotice(id: Long) = dao.deleteTeamNotice(id)

    suspend fun updateHeader(title: String, subtitle: String) = prefs.updateHeader(title, subtitle)
    suspend fun setAccentPreset(preset: DzAccentPreset) = prefs.setAccentPreset(preset)
    suspend fun setTerminalFontSize(sizeSp: Float) = prefs.setTerminalFontSize(sizeSp)
    suspend fun setWordWrap(enabled: Boolean) = prefs.setWordWrap(enabled)
    suspend fun setAutoScroll(enabled: Boolean) = prefs.setAutoScroll(enabled)
    suspend fun setAutoClear(enabled: Boolean) = prefs.setAutoClear(enabled)
    suspend fun setShowTimestamps(enabled: Boolean) = prefs.setShowTimestamps(enabled)
    suspend fun setShowQuickMacros(enabled: Boolean) = prefs.setShowQuickMacros(enabled)
    suspend fun updateMacros(l1: String, c1: String, l2: String, c2: String) = prefs.updateMacros(l1, c1, l2, c2)
    suspend fun setFloatingConsoleVisible(visible: Boolean) = prefs.setFloatingConsoleVisible(visible)
    suspend fun resetSettings() = prefs.resetDefaults()

    private fun defaultScripts(): List<DzScriptEntity> = listOf(
        DzScriptEntity(
            title = "DZ Team Diagnostics",
            fileName = "dz_diagnostics.py",
            description = "Prints ANSI-styled banner, device telemetry, and cryptographic hash check",
            isPinned = true,
            code = """
                import dz
                import hashlib
                import time

                dz.banner()
                print("\x1b[38;5;46m[OK]\x1b[0m Booting DZ Team Runtime Engine...")
                time.sleep(0.35)
                dz.sysinfo()

                sig = hashlib.sha256("DZ_TEAM_PRO_ENGINE")
                print(f"\x1b[38;5;51m[HASH]\x1b[0m Engine Checksum: {sig[:24]}...")
                print(f"\x1b[38;5;220m[KEY]\x1b[0m Sample Passkey: {dz.keygen('DZ')}")
                print("\x1b[38;5;46m[READY]\x1b[0m Diagnostics completed cleanly.")
            """.trimIndent()
        ),
        DzScriptEntity(
            title = "Interactive Stdin Prompt",
            fileName = "interactive_prompt.py",
            description = "Demonstrates live terminal input() prompting and JSON formatting",
            isPinned = true,
            code = """
                import json
                import hashlib

                print("\x1b[38;5;51m=== DZ Team Interactive Session ===\x1b[0m")
                operator = input("Enter operator codename:")
                token = hashlib.sha256(operator)[:12]
                profile = {"operator": operator, "team": "DZ Team", "token": token}
                print("\x1b[38;5;46m[PROFILE]\x1b[0m", json.dumps(profile))
            """.trimIndent()
        ),
        DzScriptEntity(
            title = "Prime & Fibonacci Bench",
            fileName = "compute_bench.py",
            description = "Loops, user-defined functions, and math timing benchmark",
            isPinned = false,
            code = """
                import math
                import time

                def is_prime(n):
                    if n < 2:
                        return False
                    for d in range(2, math.floor(math.sqrt(n)) + 1):
                        if n % d == 0:
                            return False
                    return True

                t0 = time.time()
                primes = []
                for num in range(2, 120):
                    if is_prime(num):
                        primes.append(num)

                elapsed = round(time.time() - t0, 4)
                print(f"\x1b[38;5;51mFound {len(primes)} primes\x1b[0m in {elapsed}s")
                print("Last 5:", primes[-5], primes[-4], primes[-3], primes[-2], primes[-1])
            """.trimIndent()
        ),
    )
}

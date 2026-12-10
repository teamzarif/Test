package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.DzAccentPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore by preferencesDataStore(name = "dz_studio_prefs")

data class StudioSettings(
    val headerTitle: String = "DZ Team",
    val headerSubtitle: String = "Python & Vault Studio",
    val accentPreset: DzAccentPreset = DzAccentPreset.CYAN,
    val terminalFontSizeSp: Float = 13f,
    val terminalWordWrap: Boolean = true,
    val autoScrollTerminal: Boolean = true,
    val autoClearOnRestart: Boolean = true,
    val showTimestamps: Boolean = false,
    val showQuickMacros: Boolean = true,
    val macro1Label: String = "SysInfo",
    val macro1Command: String = "sysinfo",
    val macro2Label: String = "KeyGen",
    val macro2Command: String = "keygen DZ",
    val floatingConsoleVisible: Boolean = false,
)

class StudioPreferencesStore(private val context: Context) {

    private object Keys {
        val HEADER_TITLE = stringPreferencesKey("header_title")
        val HEADER_SUBTITLE = stringPreferencesKey("header_subtitle")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val FONT_SIZE_SP = floatPreferencesKey("terminal_font_size_sp")
        val WORD_WRAP = booleanPreferencesKey("terminal_word_wrap")
        val AUTO_SCROLL = booleanPreferencesKey("auto_scroll_terminal")
        val AUTO_CLEAR = booleanPreferencesKey("auto_clear_on_restart")
        val SHOW_TIMESTAMPS = booleanPreferencesKey("show_timestamps")
        val SHOW_MACROS = booleanPreferencesKey("show_quick_macros")
        val MACRO1_LABEL = stringPreferencesKey("macro1_label")
        val MACRO1_CMD = stringPreferencesKey("macro1_cmd")
        val MACRO2_LABEL = stringPreferencesKey("macro2_label")
        val MACRO2_CMD = stringPreferencesKey("macro2_cmd")
        val FLOATING_CONSOLE = booleanPreferencesKey("floating_console_visible")
    }

    val settingsFlow: Flow<StudioSettings> = context.studioDataStore.data.map { prefs ->
        val accentName = prefs[Keys.ACCENT_PRESET] ?: DzAccentPreset.CYAN.name
        val accent = DzAccentPreset.entries.firstOrNull { it.name == accentName } ?: DzAccentPreset.CYAN
        StudioSettings(
            headerTitle = prefs[Keys.HEADER_TITLE]?.ifBlank { "DZ Team" } ?: "DZ Team",
            headerSubtitle = prefs[Keys.HEADER_SUBTITLE]?.ifBlank { "Python & Vault Studio" }
                ?: "Python & Vault Studio",
            accentPreset = accent,
            terminalFontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: 13f).coerceIn(10f, 20f),
            terminalWordWrap = prefs[Keys.WORD_WRAP] ?: true,
            autoScrollTerminal = prefs[Keys.AUTO_SCROLL] ?: true,
            autoClearOnRestart = prefs[Keys.AUTO_CLEAR] ?: true,
            showTimestamps = prefs[Keys.SHOW_TIMESTAMPS] ?: false,
            showQuickMacros = prefs[Keys.SHOW_MACROS] ?: true,
            macro1Label = prefs[Keys.MACRO1_LABEL]?.ifBlank { "SysInfo" } ?: "SysInfo",
            macro1Command = prefs[Keys.MACRO1_CMD]?.ifBlank { "sysinfo" } ?: "sysinfo",
            macro2Label = prefs[Keys.MACRO2_LABEL]?.ifBlank { "KeyGen" } ?: "KeyGen",
            macro2Command = prefs[Keys.MACRO2_CMD]?.ifBlank { "keygen DZ" } ?: "keygen DZ",
            floatingConsoleVisible = prefs[Keys.FLOATING_CONSOLE] ?: false,
        )
    }

    suspend fun updateHeader(title: String, subtitle: String) {
        context.studioDataStore.edit {
            it[Keys.HEADER_TITLE] = title.trim().take(28).ifBlank { "DZ Team" }
            it[Keys.HEADER_SUBTITLE] = subtitle.trim().take(40).ifBlank { "Python & Vault Studio" }
        }
    }

    suspend fun setAccentPreset(preset: DzAccentPreset) {
        context.studioDataStore.edit { it[Keys.ACCENT_PRESET] = preset.name }
    }

    suspend fun setTerminalFontSize(sizeSp: Float) {
        context.studioDataStore.edit { it[Keys.FONT_SIZE_SP] = sizeSp.coerceIn(10f, 20f) }
    }

    suspend fun setWordWrap(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.WORD_WRAP] = enabled }
    }

    suspend fun setAutoScroll(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.AUTO_SCROLL] = enabled }
    }

    suspend fun setAutoClear(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.AUTO_CLEAR] = enabled }
    }

    suspend fun setShowTimestamps(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.SHOW_TIMESTAMPS] = enabled }
    }

    suspend fun setShowQuickMacros(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.SHOW_MACROS] = enabled }
    }

    suspend fun updateMacros(label1: String, cmd1: String, label2: String, cmd2: String) {
        context.studioDataStore.edit {
            it[Keys.MACRO1_LABEL] = label1.trim().take(16).ifBlank { "SysInfo" }
            it[Keys.MACRO1_CMD] = cmd1.trim().ifBlank { "sysinfo" }
            it[Keys.MACRO2_LABEL] = label2.trim().take(16).ifBlank { "KeyGen" }
            it[Keys.MACRO2_CMD] = cmd2.trim().ifBlank { "keygen DZ" }
        }
    }

    suspend fun setFloatingConsoleVisible(visible: Boolean) {
        context.studioDataStore.edit { it[Keys.FLOATING_CONSOLE] = visible }
    }

    suspend fun resetDefaults() {
        context.studioDataStore.edit { it.clear() }
    }
}

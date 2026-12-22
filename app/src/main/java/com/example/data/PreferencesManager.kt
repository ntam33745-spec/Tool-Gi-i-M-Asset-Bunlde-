package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.engine.CompressionType
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.hyperLockDataStore by preferencesDataStore(name = "hyperlock_prefs")

data class HyperLockSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultCompression: CompressionType = CompressionType.LZ4,
    val hexBytesPerRow: Int = 8,
    val autoScanOnOpen: Boolean = true
)

class PreferencesManager(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_COMPRESSION = stringPreferencesKey("default_compression")
        val HEX_BYTES_PER_ROW = intPreferencesKey("hex_bytes_per_row")
        val AUTO_SCAN_ON_OPEN = booleanPreferencesKey("auto_scan_on_open")
    }

    val settings: Flow<HyperLockSettings> = context.hyperLockDataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]?.let { name ->
            ThemeMode.entries.find { it.name == name }
        } ?: ThemeMode.DARK

        val comp = prefs[Keys.DEFAULT_COMPRESSION]?.let { name ->
            if (name == CompressionType.NONE.name) CompressionType.NONE else CompressionType.LZ4
        } ?: CompressionType.LZ4

        val hexWidth = prefs[Keys.HEX_BYTES_PER_ROW]?.takeIf { it == 8 || it == 16 } ?: 8
        val autoScan = prefs[Keys.AUTO_SCAN_ON_OPEN] ?: true

        HyperLockSettings(
            themeMode = theme,
            defaultCompression = comp,
            hexBytesPerRow = hexWidth,
            autoScanOnOpen = autoScan
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.hyperLockDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultCompression(type: CompressionType) {
        context.hyperLockDataStore.edit { it[Keys.DEFAULT_COMPRESSION] = type.name }
    }

    suspend fun setHexBytesPerRow(count: Int) {
        context.hyperLockDataStore.edit { it[Keys.HEX_BYTES_PER_ROW] = count }
    }

    suspend fun setAutoScanOnOpen(enabled: Boolean) {
        context.hyperLockDataStore.edit { it[Keys.AUTO_SCAN_ON_OPEN] = enabled }
    }
}

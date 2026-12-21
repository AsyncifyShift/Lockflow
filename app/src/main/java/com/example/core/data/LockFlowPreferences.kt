package com.example.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.LockFlowBackup
import com.example.core.model.LockFlowSettings
import com.example.core.model.LockScreenPage
import com.example.core.model.defaultPages
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.lockFlowDataStore: DataStore<Preferences> by preferencesDataStore(name = "lockflow_prefs")

class LockFlowPreferences(private val context: Context) {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val pageListType = Types.newParameterizedType(List::class.java, LockScreenPage::class.java)
    private val pagesAdapter = moshi.adapter<List<LockScreenPage>>(pageListType)
    private val settingsAdapter = moshi.adapter(LockFlowSettings::class.java)
    private val backupAdapter = moshi.adapter(LockFlowBackup::class.java)

    private object Keys {
        val PAGES_JSON = stringPreferencesKey("pages_json")
        val SETTINGS_JSON = stringPreferencesKey("settings_json")
        val CRASH_STREAK = intPreferencesKey("crash_streak")
        val LOCK_ENABLED_QUICK = booleanPreferencesKey("lock_enabled_quick")
    }

    val pagesFlow: Flow<List<LockScreenPage>> = context.lockFlowDataStore.data.map { prefs ->
        val raw = prefs[Keys.PAGES_JSON]
        if (raw.isNullOrBlank()) {
            defaultPages()
        } else {
            runCatching { pagesAdapter.fromJson(raw) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?: defaultPages()
        }
    }

    val settingsFlow: Flow<LockFlowSettings> = context.lockFlowDataStore.data.map { prefs ->
        val raw = prefs[Keys.SETTINGS_JSON]
        if (raw.isNullOrBlank()) {
            LockFlowSettings()
        } else {
            runCatching { settingsAdapter.fromJson(raw) }.getOrNull() ?: LockFlowSettings()
        }
    }

    val crashStreakFlow: Flow<Int> = context.lockFlowDataStore.data.map { prefs ->
        prefs[Keys.CRASH_STREAK] ?: 0
    }

    suspend fun savePages(pages: List<LockScreenPage>) {
        val safePages = pages.ifEmpty { defaultPages() }
        val json = pagesAdapter.toJson(safePages)
        context.lockFlowDataStore.edit { prefs ->
            prefs[Keys.PAGES_JSON] = json
        }
    }

    suspend fun saveSettings(settings: LockFlowSettings) {
        val json = settingsAdapter.toJson(settings)
        context.lockFlowDataStore.edit { prefs ->
            prefs[Keys.SETTINGS_JSON] = json
            prefs[Keys.LOCK_ENABLED_QUICK] = settings.enabled && !settings.safeMode
        }
    }

    suspend fun updateSettings(transform: (LockFlowSettings) -> LockFlowSettings) {
        context.lockFlowDataStore.edit { prefs ->
            val current = prefs[Keys.SETTINGS_JSON]?.let {
                runCatching { settingsAdapter.fromJson(it) }.getOrNull()
            } ?: LockFlowSettings()
            val updated = transform(current)
            prefs[Keys.SETTINGS_JSON] = settingsAdapter.toJson(updated)
            prefs[Keys.LOCK_ENABLED_QUICK] = updated.enabled && !updated.safeMode
        }
    }

    suspend fun activateSafeMode() {
        updateSettings { it.copy(safeMode = true, enabled = false) }
    }

    suspend fun recordLockCrash(): Int {
        var newStreak = 0
        context.lockFlowDataStore.edit { prefs ->
            newStreak = (prefs[Keys.CRASH_STREAK] ?: 0) + 1
            prefs[Keys.CRASH_STREAK] = newStreak
            if (newStreak >= 2) {
                val current = prefs[Keys.SETTINGS_JSON]?.let {
                    runCatching { settingsAdapter.fromJson(it) }.getOrNull()
                } ?: LockFlowSettings()
                val safe = current.copy(safeMode = true, enabled = false)
                prefs[Keys.SETTINGS_JSON] = settingsAdapter.toJson(safe)
                prefs[Keys.LOCK_ENABLED_QUICK] = false
            }
        }
        return newStreak
    }

    suspend fun clearCrashStreak() {
        context.lockFlowDataStore.edit { prefs ->
            prefs[Keys.CRASH_STREAK] = 0
        }
    }

    suspend fun exportBackupJson(maskFiles: List<String>): String {
        val pages = pagesFlow.first()
        val settings = settingsFlow.first()
        val backup = LockFlowBackup(
            version = 1,
            exportedAtMillis = System.currentTimeMillis(),
            pages = pages,
            settings = settings,
            maskFileReferences = maskFiles
        )
        return backupAdapter.indent("  ").toJson(backup)
    }

    suspend fun importBackupJson(json: String): Result<LockFlowBackup> = runCatching {
        val backup = backupAdapter.fromJson(json)
            ?: throw IllegalArgumentException("Invalid LockFlow backup JSON")
        require(backup.pages.isNotEmpty()) { "Backup contains no lock screen pages" }
        savePages(backup.pages)
        saveSettings(backup.settings)
        backup
    }
}

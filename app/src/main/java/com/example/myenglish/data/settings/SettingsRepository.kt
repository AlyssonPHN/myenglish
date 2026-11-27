package com.example.myenglish.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    val settings: Flow<Settings> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toSettings() }

    suspend fun current(): Settings = settings.first()

    /** Whether the user already went through the "how to use" guide (kept apart from [Settings] on purpose). */
    val guideSeen: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[GUIDE_SEEN] ?: false }

    suspend fun markGuideSeen() {
        dataStore.edit { it[GUIDE_SEEN] = true }
    }

    suspend fun save(settings: Settings) {
        dataStore.edit {
            it[BOT_TOKEN] = settings.botToken.trim()
            it[CHAT_ID] = settings.chatId.trim()
            it[GEMINI_KEY] = settings.geminiApiKey.trim()
            it[GEMINI_MODEL] = settings.geminiModel.trim()
            it[AI_PROVIDER] = settings.aiProvider.name
            it[GROK_KEY] = settings.grokApiKey.trim()
            it[GROK_MODEL] = settings.grokModel.trim()
            it[GROQ_CLOUD_KEY] = settings.groqCloudApiKey.trim()
            it[GROQ_CLOUD_MODEL] = settings.groqCloudModel.trim()
            it[LOCAL_MODEL_PATH] = settings.localModelPath.trim()
            it[LEVEL] = settings.level.name
            it[INTERVAL] = settings.intervalMinutes
            it[ACTIVE_START] = settings.activeStartHour
            it[ACTIVE_END] = settings.activeEndHour
            it[ENABLED] = settings.enabled
        }
    }

    suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { it[ENABLED] = enabled }
    }

    private fun Preferences.toSettings() = Settings(
        botToken = this[BOT_TOKEN].orEmpty(),
        chatId = this[CHAT_ID].orEmpty(),
        geminiApiKey = this[GEMINI_KEY].orEmpty(),
        geminiModel = this[GEMINI_MODEL] ?: Settings.DEFAULT_GEMINI_MODEL,
        aiProvider = this[AI_PROVIDER]?.let { name -> AiProvider.entries.firstOrNull { it.name == name } }
            ?: AiProvider.GEMINI,
        grokApiKey = this[GROK_KEY].orEmpty(),
        grokModel = this[GROK_MODEL] ?: Settings.DEFAULT_GROK_MODEL,
        groqCloudApiKey = this[GROQ_CLOUD_KEY].orEmpty(),
        groqCloudModel = this[GROQ_CLOUD_MODEL] ?: Settings.DEFAULT_GROQ_CLOUD_MODEL,
        localModelPath = this[LOCAL_MODEL_PATH].orEmpty(),
        level = this[LEVEL]?.let { name -> EnglishLevel.entries.firstOrNull { it.name == name } } ?: EnglishLevel.B1,
        intervalMinutes = this[INTERVAL] ?: Settings.DEFAULT_INTERVAL_MINUTES,
        activeStartHour = this[ACTIVE_START] ?: 8,
        activeEndHour = this[ACTIVE_END] ?: 22,
        enabled = this[ENABLED] ?: false,
    )

    private companion object {
        val BOT_TOKEN = stringPreferencesKey("bot_token")
        val CHAT_ID = stringPreferencesKey("chat_id")
        val GEMINI_KEY = stringPreferencesKey("gemini_key")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val GROK_KEY = stringPreferencesKey("grok_key")
        val GROK_MODEL = stringPreferencesKey("grok_model")
        val GROQ_CLOUD_KEY = stringPreferencesKey("groq_cloud_key")
        val GROQ_CLOUD_MODEL = stringPreferencesKey("groq_cloud_model")
        val LOCAL_MODEL_PATH = stringPreferencesKey("local_model_path")
        val LEVEL = stringPreferencesKey("level")
        val INTERVAL = intPreferencesKey("interval_minutes")
        val ACTIVE_START = intPreferencesKey("active_start_hour")
        val ACTIVE_END = intPreferencesKey("active_end_hour")
        val ENABLED = booleanPreferencesKey("enabled")
        val GUIDE_SEEN = booleanPreferencesKey("guide_seen")
    }
}

package com.example.myenglish.domain

import com.example.myenglish.data.settings.Settings
import com.example.myenglish.data.state.TutorState
import com.example.myenglish.data.settings.AiProvider
import com.example.myenglish.data.litert.LocalModelDownloadProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Facade used by the UI layer; keeps Android/framework details out of the ViewModel. */
interface TutorController {
    val settings: Flow<Settings>
    val tutorState: Flow<TutorState>
    val serviceRunning: StateFlow<Boolean>
    val guideSeen: Flow<Boolean>

    suspend fun markGuideSeen()

    suspend fun save(settings: Settings)
    suspend fun setEnabled(enabled: Boolean)
    suspend fun detectChatId(botToken: String): Long?
    suspend fun listModels(provider: AiProvider, apiKey: String): List<String>
    suspend fun downloadLocalModel(onProgress: suspend (LocalModelDownloadProgress) -> Unit): String
    suspend fun prepareLocalModel(modelPath: String): Boolean

    /** Validates both APIs and returns a human readable summary. */
    suspend fun testConnection(settings: Settings): String
    suspend fun sendQuestionNow()
}

package com.example.myenglish.di

import android.content.Context
import com.example.myenglish.data.gemini.GeminiApi
import com.example.myenglish.data.litert.LocalModelDownloadProgress
import com.example.myenglish.data.litert.LocalLiteRtModel
import com.example.myenglish.data.grok.GrokApi
import com.example.myenglish.data.groqcloud.GroqCloudApi
import com.example.myenglish.data.settings.AiProvider
import com.example.myenglish.data.settings.Settings
import com.example.myenglish.data.settings.SettingsRepository
import com.example.myenglish.data.state.TutorState
import com.example.myenglish.data.state.TutorStateRepository
import com.example.myenglish.data.telegram.TelegramApi
import com.example.myenglish.domain.TutorController
import com.example.myenglish.domain.TutorEngine
import com.example.myenglish.service.TutorService
import com.example.myenglish.worker.TutorScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

class DefaultTutorController(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val stateRepository: TutorStateRepository,
    private val engine: TutorEngine,
    private val telegram: TelegramApi,
    private val gemini: GeminiApi,
    private val grok: GrokApi,
    private val groqCloud: GroqCloudApi,
    private val localLiteRtModel: LocalLiteRtModel,
) : TutorController {

    override val settings: Flow<Settings> = settingsRepository.settings
    override val tutorState: Flow<TutorState> = stateRepository.state
    override val serviceRunning: StateFlow<Boolean> = TutorService.running
    override val guideSeen: Flow<Boolean> = settingsRepository.guideSeen

    override suspend fun markGuideSeen() = settingsRepository.markGuideSeen()

    override suspend fun save(settings: Settings) {
        if (settings.aiProvider == AiProvider.LITERT_LOCAL) {
            check(File(settings.localModelPath).isFile) {
                "O arquivo do modelo local não foi encontrado. Importe novamente o modelo .litertlm."
            }
        }
        val previous = settingsRepository.current()
        settingsRepository.save(settings)
        if (previous.botToken.trim() != settings.botToken.trim()) stateRepository.resetForNewBot()
        if (settings.enabled) {
            TutorScheduler.schedule(context, settings.intervalMinutes)
            TutorService.start(context)
        }
    }

    override suspend fun setEnabled(enabled: Boolean) {
        settingsRepository.setEnabled(enabled)
        if (enabled) {
            TutorScheduler.schedule(context, settingsRepository.current().intervalMinutes)
            check(TutorService.start(context)) { "Não foi possível iniciar o serviço em segundo plano." }
        } else {
            TutorScheduler.cancel(context)
            TutorService.stop(context)
        }
    }

    override suspend fun detectChatId(botToken: String): Long? = engine.detectChatId(botToken)

    override suspend fun listModels(provider: AiProvider, apiKey: String): List<String> = when (provider) {
        AiProvider.GEMINI -> gemini.listModels(apiKey).map { it.name }
        AiProvider.GROK -> grok.listModels(apiKey).map { it.id }
        AiProvider.GROQ_CLOUD -> groqCloud.listModels(apiKey).map { it.id }
        AiProvider.LITERT_LOCAL -> emptyList()
    }

    override suspend fun downloadLocalModel(
        onProgress: suspend (LocalModelDownloadProgress) -> Unit,
    ): String = localLiteRtModel.download(onProgress)

    override suspend fun prepareLocalModel(modelPath: String): Boolean = localLiteRtModel.prepare(modelPath)

    override suspend fun testConnection(settings: Settings): String {
        val botName = if (settings.botToken.isNotBlank() && settings.chatId.isNotBlank()) {
            telegram.getMe(settings.botToken)
        } else null
        engine.generateForTutor(settings, "Reply with the single word: OK")
        if (botName != null) {
            telegram.sendMessage(settings.botToken, settings.chatId, "✅ MyEnglish conectado! Envie /help para ver os comandos.")
        }
        return buildString {
            if (botName != null) append("Bot @$botName OK • ")
            append("${settings.aiProvider.label} OK")
            if (botName != null) append(" • mensagem de teste enviada")
        }
    }

    override suspend fun sendQuestionNow() = engine.sendQuestionNow()
}

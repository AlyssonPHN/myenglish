package com.example.myenglish.domain

import com.example.myenglish.data.gemini.GeminiApi
import com.example.myenglish.data.grok.GrokApi
import com.example.myenglish.data.groqcloud.GroqCloudApi
import com.example.myenglish.data.gemini.InlineMedia
import com.example.myenglish.data.settings.Settings
import com.example.myenglish.data.settings.AiProvider
import com.example.myenglish.data.settings.SettingsRepository
import com.example.myenglish.data.state.TutorStateRepository
import com.example.myenglish.data.telegram.TelegramApi
import com.example.myenglish.data.telegram.TelegramAudio
import com.example.myenglish.data.telegram.TelegramUpdate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Core tutor logic shared by the foreground service and the WorkManager fallback.
 * [pollMutex] guarantees a single getUpdates call at a time (Telegram returns 409 otherwise);
 * [actionMutex] serializes question/answer handling so the persisted state stays consistent.
 */
class TutorEngine(
    private val settingsRepository: SettingsRepository,
    private val stateRepository: TutorStateRepository,
    private val telegram: TelegramApi,
    private val gemini: GeminiApi,
    private val grok: GrokApi,
    private val groqCloud: GroqCloudApi,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val pollMutex = Mutex()
    private val actionMutex = Mutex()

    suspend fun pollOnce(timeoutSeconds: Int) = pollMutex.withLock { poll(timeoutSeconds) }

    /** Non-blocking variant for the worker: skips if the service is already polling. */
    suspend fun tryPollOnce(): Boolean {
        if (!pollMutex.tryLock()) return false
        try {
            poll(timeoutSeconds = 0)
        } finally {
            pollMutex.unlock()
        }
        return true
    }

    /** Reads pending messages without confirming them and returns the chat id of the latest one. */
    suspend fun detectChatId(botToken: String): Long? = pollMutex.withLock {
        telegram.getUpdates(botToken, offset = null, timeoutSeconds = 0)
            .lastOrNull { it.chatId != null && it.text != null }
            ?.chatId
    }

    suspend fun prepareBot(botToken: String) = telegram.deleteWebhook(botToken)

    suspend fun sendQuestionNow() {
        val settings = settingsRepository.current()
        check(settings.isConfigured) { "Preencha e salve as configurações antes." }
        sendNewQuestion(settings)
    }

    suspend fun maybeSendScheduledQuestion() {
        val settings = settingsRepository.current()
        if (!settings.enabled || !settings.isConfigured) return
        val state = stateRepository.current()
        val shouldSend = TutorSchedule.shouldSendQuestion(
            now = clock(),
            lastActivityAt = state.lastActivityAt,
            intervalMinutes = settings.intervalMinutes,
            startHour = settings.activeStartHour,
            endHour = settings.activeEndHour,
        )
        if (shouldSend) sendNewQuestion(settings)
    }

    suspend fun reportError(error: Throwable) {
        stateRepository.setError(error.message ?: error.javaClass.simpleName, clock())
    }

    private suspend fun poll(timeoutSeconds: Int) {
        val settings = settingsRepository.current()
        if (!settings.isConfigured) return
        val offset = stateRepository.current().updateOffset
        val updates = telegram.getUpdates(settings.botToken, offset, timeoutSeconds)
        stateRepository.clearError()
        for (update in updates) {
            try {
                handleUpdate(settings, update)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportError(e)
                runCatching {
                    telegram.sendMessage(
                        settings.botToken,
                        settings.chatId,
                        "⚠️ Não consegui processar sua mensagem: ${e.message}\nTente reenviar daqui a pouco.",
                    )
                }
            }
            stateRepository.setUpdateOffset(update.updateId + 1)
        }
    }

    private suspend fun handleUpdate(settings: Settings, update: TelegramUpdate) {
        val chatId = update.chatId ?: return
        val isOwner = chatId.toString() == settings.chatId.trim()
        val audio = update.audio
        if (audio != null) {
            if (isOwner) evaluateVoiceAnswer(settings, audio)
            return
        }
        val text = update.text?.trim()?.takeIf { it.isNotEmpty() }
        if (text == null) {
            if (isOwner) telegram.sendMessage(settings.botToken, settings.chatId, UNSUPPORTED)
            return
        }
        val command = text.substringBefore(' ').substringBefore('@').lowercase()

        if (command == "/start" || command == "/id") {
            telegram.sendMessage(settings.botToken, chatId.toString(), startMessage(chatId))
            return
        }
        if (!isOwner) return

        when (command) {
            "/help" -> telegram.sendMessage(settings.botToken, settings.chatId, HELP)
            "/next" -> sendNewQuestion(settings)
            else -> evaluateAnswer(settings, text)
        }
    }

    private suspend fun sendNewQuestion(settings: Settings) = actionMutex.withLock {
        val state = stateRepository.current()
        val raw = generateForTutor(settings, TutorPrompts.questionPrompt(settings.level, state.recentQuestions))
        val question = TutorPrompts.cleanQuestion(raw)
        telegram.sendMessage(settings.botToken, settings.chatId, TutorPrompts.formatQuestion(question))
        stateRepository.onQuestionSent(question, clock())
    }

    private suspend fun evaluateAnswer(settings: Settings, answer: String) = actionMutex.withLock {
        val state = stateRepository.current()
        val raw = generateForTutor(
            settings,
            TutorPrompts.evaluationPrompt(settings.level, state.pendingQuestion, answer, state.recentQuestions),
            jsonOutput = true,
        )
        deliverEvaluation(settings, raw)
    }

    private suspend fun evaluateVoiceAnswer(settings: Settings, audio: TelegramAudio) = actionMutex.withLock {
        audioLimitMessage(audio)?.let {
            telegram.sendMessage(settings.botToken, settings.chatId, it)
            return@withLock
        }
        runCatching { telegram.sendChatAction(settings.botToken, settings.chatId) }
        val bytes = telegram.downloadFile(settings.botToken, audio.fileId)
        val state = stateRepository.current()
        val raw = when (settings.aiProvider) {
            AiProvider.GEMINI -> gemini.generate(
                settings.activeApiKey,
                settings.activeModel,
                TutorPrompts.voiceEvaluationPrompt(settings.level, state.pendingQuestion, state.recentQuestions),
                jsonOutput = true,
                media = InlineMedia(audio.mimeType, bytes),
                temperature = 0.3,
            )
            AiProvider.GROK -> {
                val transcript = grok.transcribe(settings.activeApiKey, bytes, audio.mimeType)
                grok.generate(
                    settings.activeApiKey,
                    settings.activeModel,
                    TutorPrompts.transcribedVoiceEvaluationPrompt(
                        settings.level,
                        state.pendingQuestion,
                        transcript,
                        state.recentQuestions,
                    ),
                    jsonOutput = true,
                    temperature = 0.3,
                )
            }
            AiProvider.GROQ_CLOUD -> {
                val transcript = groqCloud.transcribe(settings.activeApiKey, bytes, audio.mimeType)
                groqCloud.generate(
                    settings.activeApiKey,
                    settings.activeModel,
                    TutorPrompts.transcribedVoiceEvaluationPrompt(
                        settings.level,
                        state.pendingQuestion,
                        transcript,
                        state.recentQuestions,
                    ),
                    jsonOutput = true,
                )
            }
        }
        deliverEvaluation(settings, raw)
    }

    suspend fun generateForTutor(settings: Settings, prompt: String, jsonOutput: Boolean = false): String =
        when (settings.aiProvider) {
            AiProvider.GEMINI -> gemini.generate(settings.activeApiKey, settings.activeModel, prompt, jsonOutput)
            AiProvider.GROK -> grok.generate(settings.activeApiKey, settings.activeModel, prompt, jsonOutput)
            AiProvider.GROQ_CLOUD -> groqCloud.generate(settings.activeApiKey, settings.activeModel, prompt, jsonOutput)
        }

    suspend fun generateVoiceForTutor(
        settings: Settings,
        prompt: String,
        transcribedPrompt: (String) -> String,
        media: InlineMedia,
    ): String = when (settings.aiProvider) {
        AiProvider.GEMINI -> gemini.generate(
            settings.activeApiKey,
            settings.activeModel,
            prompt,
            jsonOutput = true,
            media = media,
            temperature = 0.3,
        )
        AiProvider.GROK -> {
            val transcript = grok.transcribe(settings.activeApiKey, media.bytes, media.mimeType)
            grok.generate(
                settings.activeApiKey,
                settings.activeModel,
                transcribedPrompt(transcript),
                jsonOutput = true,
                temperature = 0.3,
            )
        }
        AiProvider.GROQ_CLOUD -> {
            val transcript = groqCloud.transcribe(settings.activeApiKey, media.bytes, media.mimeType)
            groqCloud.generate(
                settings.activeApiKey,
                settings.activeModel,
                transcribedPrompt(transcript),
                jsonOutput = true,
            )
        }
    }

    private suspend fun deliverEvaluation(settings: Settings, raw: String) {
        val evaluation = TutorPrompts.parseEvaluation(raw)
        telegram.sendMessage(settings.botToken, settings.chatId, TutorPrompts.formatEvaluation(evaluation))
        val next = evaluation.nextQuestion?.let(TutorPrompts::cleanQuestion)
        if (next != null) {
            telegram.sendMessage(settings.botToken, settings.chatId, TutorPrompts.formatQuestion(next))
            stateRepository.onQuestionSent(next, clock())
        } else {
            stateRepository.onAnswerProcessed(clock())
        }
    }

    private fun startMessage(chatId: Long) = """
        👋 Olá! Eu sou o seu tutor de inglês do app MyEnglish.

        Seu Chat ID é: $chatId
        Cole esse número no app (ou toque em "Detectar") para começar.

        $HELP
    """.trimIndent()

    companion object {
        const val MAX_AUDIO_SECONDS = 120
        const val MAX_AUDIO_BYTES = 19L * 1024 * 1024

        /** Returns a user-facing message when the audio exceeds the limits, or null if it is OK. */
        fun audioLimitMessage(audio: TelegramAudio): String? = when {
            audio.durationSeconds > MAX_AUDIO_SECONDS ->
                "⏱️ Seu áudio tem ${audio.durationSeconds}s. Envie áudios de até ${MAX_AUDIO_SECONDS / 60} minutos, por favor."
            (audio.fileSize ?: 0) > MAX_AUDIO_BYTES ->
                "📦 Esse arquivo é grande demais. Envie um áudio menor (até ${MAX_AUDIO_SECONDS / 60} minutos)."
            else -> null
        }

        private const val UNSUPPORTED = "🤔 Só entendo texto ou áudio. Responda em inglês digitando ou gravando uma mensagem de voz 🎙️."

        private const val HELP = """Comandos:
/next – receber uma nova pergunta agora
/id – mostrar seu Chat ID
/help – ajuda

Responda às perguntas em inglês por texto ou por áudio 🎙️ e eu corrijo e explico os erros. Nos áudios, também mostro o que entendi (transcrição) e dou dicas de pronúncia. Você também pode mandar qualquer texto ou áudio em inglês para correção (áudios de até 2 minutos)."""
    }
}

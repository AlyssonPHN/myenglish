package com.example.myenglish.ui.settings

import com.example.myenglish.data.settings.AiProvider
import com.example.myenglish.data.settings.EnglishLevel
import com.example.myenglish.data.settings.Settings

enum class FormField { BotToken, ChatId, AiApiKey, GeminiModel, LocalModel, Interval, ActiveStart, ActiveEnd }

enum class BusyAction { Saving, Toggling, Testing, DetectingChatId, SendingQuestion, LoadingModels, DownloadingLocalModel }

data class SettingsForm(
    val botToken: String = "",
    val chatId: String = "",
    val geminiApiKey: String = "",
    val geminiModel: String = Settings.DEFAULT_GEMINI_MODEL,
    val aiProvider: AiProvider = AiProvider.GEMINI,
    val grokApiKey: String = "",
    val grokModel: String = Settings.DEFAULT_GROK_MODEL,
    val groqCloudApiKey: String = "",
    val groqCloudModel: String = Settings.DEFAULT_GROQ_CLOUD_MODEL,
    val localModelPath: String = "",
    val level: EnglishLevel = EnglishLevel.B1,
    val intervalMinutes: String = Settings.DEFAULT_INTERVAL_MINUTES.toString(),
    val activeStartHour: String = "8",
    val activeEndHour: String = "22",
) {
    val activeApiKey: String get() = when (aiProvider) {
        AiProvider.GEMINI -> geminiApiKey
        AiProvider.GROK -> grokApiKey
        AiProvider.GROQ_CLOUD -> groqCloudApiKey
        AiProvider.LITERT_LOCAL -> ""
    }

    val activeModel: String get() = when (aiProvider) {
        AiProvider.GEMINI -> geminiModel
        AiProvider.GROK -> grokModel
        AiProvider.GROQ_CLOUD -> groqCloudModel
        AiProvider.LITERT_LOCAL -> localModelPath
    }
}

data class TutorStatusUi(
    val pendingQuestion: String? = null,
    val lastActivity: String? = null,
    val lastError: String? = null,
)

data class SettingsState(
    val isLoading: Boolean = true,
    val form: SettingsForm = SettingsForm(),
    val errors: Map<FormField, String> = emptyMap(),
    val enabled: Boolean = false,
    val serviceRunning: Boolean = false,
    val busy: BusyAction? = null,
    val status: TutorStatusUi = TutorStatusUi(),
    val availableModels: List<String> = emptyList(),
    val modelsProvider: AiProvider? = null,
    val modelsLoaded: Boolean = false,
    val showLocalModelConfirmation: Boolean = false,
    val localModelDownloadProgress: com.example.myenglish.data.litert.LocalModelDownloadProgress? = null,
    val showGuide: Boolean = false,
    /** True until the user closes the guide for the first time (changes its call-to-action). */
    val firstLaunch: Boolean = false,
) {
    val isBusy: Boolean get() = busy != null
}

/** Contextual "what should I do now?" hint shown on the status card. */
fun SettingsState.nextStepHint(): String = when {
    form.aiProvider == AiProvider.LITERT_LOCAL && form.localModelPath.isBlank() ->
        "Baixe o modelo LiteRT-LM em Configurações para conversar sem enviar mensagens à nuvem."
    form.aiProvider != AiProvider.LITERT_LOCAL && form.activeApiKey.isBlank() ->
        "Configure a API key de ${form.aiProvider.label}, salve e volte ao chat."
    form.botToken.isBlank() || form.chatId.isBlank() ->
        "Para conversar no app, salve as configurações. O Telegram é opcional."
    !enabled ->
        "Para usar também o Telegram, teste a conexão e ative o tutor."
    !serviceRunning ->
        "O tutor está ativado, mas o serviço não está rodando. Desative e ative de novo e libere a otimização de bateria."
    else ->
        "Tudo certo! Responda às perguntas no Telegram. Envie /next para outra pergunta ou /help para ajuda."
}

sealed interface SettingsIntent {
    /** Pure, synchronous form edits handled by [SettingsReducer]. */
    sealed interface FormIntent : SettingsIntent

    data class BotTokenChanged(val value: String) : FormIntent
    data class ChatIdChanged(val value: String) : FormIntent
    data class GeminiApiKeyChanged(val value: String) : FormIntent
    data class GeminiModelChanged(val value: String) : FormIntent
    data class AiProviderSelected(val provider: AiProvider) : FormIntent
    data class GrokApiKeyChanged(val value: String) : FormIntent
    data class GrokModelChanged(val value: String) : FormIntent
    data class GroqCloudApiKeyChanged(val value: String) : FormIntent
    data class GroqCloudModelChanged(val value: String) : FormIntent
    data class LocalModelPathChanged(val value: String) : FormIntent
    data class LevelSelected(val level: EnglishLevel) : FormIntent
    data class IntervalChanged(val value: String) : FormIntent
    data class ActiveStartChanged(val value: String) : FormIntent
    data class ActiveEndChanged(val value: String) : FormIntent

    data object Save : SettingsIntent
    data class ToggleTutor(val enabled: Boolean) : SettingsIntent
    data object DetectChatId : SettingsIntent
    data object LoadModels : SettingsIntent
    data object PrepareLocalModelDownload : SettingsIntent
    data object ConfirmLocalModelDownload : SettingsIntent
    data object DismissLocalModelDownload : SettingsIntent
    data object TestConnection : SettingsIntent
    data object SendQuestionNow : SettingsIntent
    data object OpenBatterySettings : SettingsIntent
    data object OpenGuide : SettingsIntent
    data object CloseGuide : SettingsIntent
}

sealed interface SettingsEffect {
    data class ShowMessage(val message: String) : SettingsEffect
    data object RequestNotificationPermission : SettingsEffect
    data object OpenBatteryOptimizationSettings : SettingsEffect
}

fun Settings.toForm() = SettingsForm(
    botToken = botToken,
    chatId = chatId,
    geminiApiKey = geminiApiKey,
    geminiModel = geminiModel,
    aiProvider = aiProvider,
    grokApiKey = grokApiKey,
    grokModel = grokModel,
    groqCloudApiKey = groqCloudApiKey,
    groqCloudModel = groqCloudModel,
    localModelPath = localModelPath,
    level = level,
    intervalMinutes = intervalMinutes.toString(),
    activeStartHour = activeStartHour.toString(),
    activeEndHour = activeEndHour.toString(),
)

fun SettingsForm.validate(requireTelegram: Boolean = false): Map<FormField, String> = buildMap {
    val checkTelegram = requireTelegram || botToken.isNotBlank() || chatId.isNotBlank()
    if (checkTelegram && botToken.isBlank()) put(FormField.BotToken, "Informe o token do bot")
    else if (botToken.isNotBlank() && !BOT_TOKEN_REGEX.matches(botToken.trim())) put(FormField.BotToken, "Formato esperado: 123456:ABC...")
    if (checkTelegram && chatId.isBlank()) put(FormField.ChatId, "Informe o Chat ID (ou toque em Detectar)")
    else if (chatId.isNotBlank() && chatId.trim().toLongOrNull() == null) put(FormField.ChatId, "Chat ID deve ser numérico")
    if (aiProvider == AiProvider.LITERT_LOCAL) {
        if (localModelPath.isBlank()) put(FormField.LocalModel, "Baixe o modelo local para continuar")
    } else {
        if (activeApiKey.isBlank()) put(FormField.AiApiKey, "Informe a API key de ${aiProvider.label}")
        if (activeModel.isBlank()) put(FormField.GeminiModel, "Informe o modelo")
    }
    val interval = intervalMinutes.trim().toIntOrNull()
    if (interval == null || interval < Settings.MIN_INTERVAL_MINUTES) {
        put(FormField.Interval, "Mínimo de ${Settings.MIN_INTERVAL_MINUTES} minutos")
    }
    if (activeStartHour.trim().toIntOrNull() !in 0..23) put(FormField.ActiveStart, "0 a 23")
    if (activeEndHour.trim().toIntOrNull() !in 0..23) put(FormField.ActiveEnd, "0 a 23")
}

/** Call only after [validate] returned no errors. */
fun SettingsForm.toSettings(enabled: Boolean) = Settings(
    botToken = botToken.trim(),
    chatId = chatId.trim(),
    geminiApiKey = geminiApiKey.trim(),
    geminiModel = geminiModel.trim(),
    aiProvider = aiProvider,
    grokApiKey = grokApiKey.trim(),
    grokModel = grokModel.trim(),
    groqCloudApiKey = groqCloudApiKey.trim(),
    groqCloudModel = groqCloudModel.trim(),
    localModelPath = localModelPath.trim(),
    level = level,
    intervalMinutes = intervalMinutes.trim().toInt(),
    activeStartHour = activeStartHour.trim().toInt(),
    activeEndHour = activeEndHour.trim().toInt(),
    enabled = enabled,
)

private val BOT_TOKEN_REGEX = Regex("""^\d+:[A-Za-z0-9_-]{20,}$""")

package com.example.myenglish.data.settings

enum class EnglishLevel(val label: String) {
    A1("A1 – Iniciante"),
    A2("A2 – Básico"),
    B1("B1 – Intermediário"),
    B2("B2 – Intermediário superior"),
    C1("C1 – Avançado"),
    C2("C2 – Proficiente"),
}

enum class AiProvider(val label: String) {
    GEMINI("Gemini"),
    GROK("Grok (xAI)"),
    GROQ_CLOUD("Groq Cloud"),
    LITERT_LOCAL("LiteRT-LM (neste aparelho)"),
}

data class Settings(
    val botToken: String = "",
    val chatId: String = "",
    val geminiApiKey: String = "",
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val aiProvider: AiProvider = AiProvider.GEMINI,
    val grokApiKey: String = "",
    val grokModel: String = DEFAULT_GROK_MODEL,
    val groqCloudApiKey: String = "",
    val groqCloudModel: String = DEFAULT_GROQ_CLOUD_MODEL,
    val localModelPath: String = "",
    val level: EnglishLevel = EnglishLevel.B1,
    val intervalMinutes: Int = DEFAULT_INTERVAL_MINUTES,
    val activeStartHour: Int = 8,
    val activeEndHour: Int = 22,
    val enabled: Boolean = false,
) {
    val isAiConfigured: Boolean
        get() = when (aiProvider) {
            AiProvider.LITERT_LOCAL -> localModelPath.isNotBlank()
            else -> activeApiKey.isNotBlank() && activeModel.isNotBlank()
        }

    val isConfigured: Boolean
        get() = botToken.isNotBlank() && chatId.isNotBlank() && isAiConfigured

    val activeApiKey: String
        get() = when (aiProvider) {
            AiProvider.GEMINI -> geminiApiKey
            AiProvider.GROK -> grokApiKey
            AiProvider.GROQ_CLOUD -> groqCloudApiKey
            AiProvider.LITERT_LOCAL -> ""
        }

    val activeModel: String
        get() = when (aiProvider) {
            AiProvider.GEMINI -> geminiModel
            AiProvider.GROK -> grokModel
            AiProvider.GROQ_CLOUD -> groqCloudModel
            AiProvider.LITERT_LOCAL -> localModelPath
        }

    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
        const val DEFAULT_GROK_MODEL = "grok-4.7"
        const val DEFAULT_GROQ_CLOUD_MODEL = "llama-3.3-70b-versatile"
        const val DEFAULT_INTERVAL_MINUTES = 60
        // WorkManager does not run periodic work more often than every 15 minutes.
        const val MIN_INTERVAL_MINUTES = 15
    }
}

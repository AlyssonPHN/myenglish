package com.example.myenglish.ui.settings

import com.example.myenglish.ui.settings.SettingsIntent.ActiveEndChanged
import com.example.myenglish.ui.settings.SettingsIntent.ActiveStartChanged
import com.example.myenglish.ui.settings.SettingsIntent.BotTokenChanged
import com.example.myenglish.ui.settings.SettingsIntent.ChatIdChanged
import com.example.myenglish.ui.settings.SettingsIntent.GeminiApiKeyChanged
import com.example.myenglish.ui.settings.SettingsIntent.GeminiModelChanged
import com.example.myenglish.ui.settings.SettingsIntent.AiProviderSelected
import com.example.myenglish.ui.settings.SettingsIntent.GrokApiKeyChanged
import com.example.myenglish.ui.settings.SettingsIntent.GrokModelChanged
import com.example.myenglish.ui.settings.SettingsIntent.GroqCloudApiKeyChanged
import com.example.myenglish.ui.settings.SettingsIntent.GroqCloudModelChanged
import com.example.myenglish.ui.settings.SettingsIntent.IntervalChanged
import com.example.myenglish.ui.settings.SettingsIntent.LevelSelected
import com.example.myenglish.ui.settings.SettingsIntent.LocalModelPathChanged

object SettingsReducer {

    fun reduce(state: SettingsState, intent: SettingsIntent.FormIntent): SettingsState = when (intent) {
        is BotTokenChanged -> state.edit(FormField.BotToken) { copy(botToken = intent.value) }
        is ChatIdChanged -> state.edit(FormField.ChatId) { copy(chatId = intent.value.filter { it.isDigit() || it == '-' }) }
        is GeminiApiKeyChanged -> state.edit(FormField.AiApiKey) { copy(geminiApiKey = intent.value) }
            .copy(availableModels = emptyList(), modelsProvider = null, modelsLoaded = false)
        is GeminiModelChanged -> state.edit(FormField.GeminiModel) { copy(geminiModel = intent.value) }
        is GrokApiKeyChanged -> state.edit(FormField.AiApiKey) { copy(grokApiKey = intent.value) }
            .copy(availableModels = emptyList(), modelsProvider = null, modelsLoaded = false)
        is GrokModelChanged -> state.edit(FormField.GeminiModel) { copy(grokModel = intent.value) }
        is GroqCloudApiKeyChanged -> state.edit(FormField.AiApiKey) { copy(groqCloudApiKey = intent.value) }
            .copy(availableModels = emptyList(), modelsProvider = null, modelsLoaded = false)
        is GroqCloudModelChanged -> state.edit(FormField.GeminiModel) { copy(groqCloudModel = intent.value) }
        is LocalModelPathChanged -> state.edit(FormField.LocalModel) { copy(localModelPath = intent.value) }
        is AiProviderSelected -> state.copy(
            form = state.form.copy(aiProvider = intent.provider),
            errors = state.errors - FormField.AiApiKey - FormField.GeminiModel - FormField.LocalModel,
            availableModels = emptyList(),
            modelsProvider = null,
            modelsLoaded = false,
        )
        is LevelSelected -> state.copy(form = state.form.copy(level = intent.level))
        is IntervalChanged -> state.edit(FormField.Interval) { copy(intervalMinutes = intent.value.digits(4)) }
        is ActiveStartChanged -> state.edit(FormField.ActiveStart) { copy(activeStartHour = intent.value.digits(2)) }
        is ActiveEndChanged -> state.edit(FormField.ActiveEnd) { copy(activeEndHour = intent.value.digits(2)) }
    }

    private fun SettingsState.edit(field: FormField, change: SettingsForm.() -> SettingsForm) =
        copy(form = form.change(), errors = errors - field)

    private fun String.digits(max: Int) = filter(Char::isDigit).take(max)
}

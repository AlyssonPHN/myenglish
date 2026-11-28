package com.example.myenglish.ui.settings

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.myenglish.data.settings.AiProvider
import com.example.myenglish.data.state.TutorState
import com.example.myenglish.data.litert.LocalModelDownloadProgress
import com.example.myenglish.domain.TutorController
import com.example.myenglish.ui.mvi.MviViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class SettingsViewModel(
    private val controller: TutorController,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : MviViewModel<SettingsState, SettingsIntent, SettingsEffect>(SettingsState()) {
    private var localModelPreparationJob: Job? = null

    init {
        viewModelScope.launch {
            val settings = controller.settings.first()
            val guideSeen = controller.guideSeen.first()
            setState {
                copy(
                    isLoading = false,
                    form = settings.toForm(),
                    enabled = settings.enabled,
                    showGuide = !guideSeen,
                    firstLaunch = !guideSeen,
                )
            }
            prepareLocalModelIfSelected()
        }
        viewModelScope.launch {
            controller.tutorState.collect { tutorState -> setState { copy(status = tutorState.toUi()) } }
        }
        viewModelScope.launch {
            controller.serviceRunning.collect { running -> setState { copy(serviceRunning = running) } }
        }
    }

    override fun onIntent(intent: SettingsIntent) {
        when (intent) {
            is SettingsIntent.FormIntent -> {
                setState { SettingsReducer.reduce(this, intent) }
                when (intent) {
                    is SettingsIntent.AiProviderSelected -> prepareLocalModelIfSelected()
                    is SettingsIntent.LocalModelPathChanged -> prepareLocalModelIfSelected()
                    else -> Unit
                }
            }
            SettingsIntent.Save -> runAction(BusyAction.Saving) {
                if (validateAndSave() != null) sendEffect(SettingsEffect.ShowMessage("Configurações salvas"))
            }
            is SettingsIntent.ToggleTutor -> toggle(intent.enabled)
            SettingsIntent.DetectChatId -> detectChatId()
            SettingsIntent.LoadModels -> loadModels()
            SettingsIntent.PrepareLocalModelDownload -> setState { copy(showLocalModelConfirmation = true) }
            SettingsIntent.ConfirmLocalModelDownload -> downloadLocalModel()
            SettingsIntent.DismissLocalModelDownload -> setState { copy(showLocalModelConfirmation = false) }
            SettingsIntent.TestConnection -> runAction(BusyAction.Testing) {
                val form = currentState.form
                val errors = form.validate()
                if (errors.isNotEmpty()) {
                    showErrors(errors)
                    return@runAction
                }
                sendEffect(SettingsEffect.ShowMessage(controller.testConnection(form.toSettings(currentState.enabled))))
            }
            SettingsIntent.SendQuestionNow -> runAction(BusyAction.SendingQuestion) {
                validateAndSave(requireTelegram = true) ?: return@runAction
                controller.sendQuestionNow()
                sendEffect(SettingsEffect.ShowMessage("Pergunta enviada no Telegram"))
            }
            SettingsIntent.OpenBatterySettings -> sendEffect(SettingsEffect.OpenBatteryOptimizationSettings)
            SettingsIntent.OpenGuide -> setState { copy(showGuide = true) }
            SettingsIntent.CloseGuide -> closeGuide()
        }
    }

    private fun closeGuide() {
        val wasFirstLaunch = currentState.firstLaunch
        setState { copy(showGuide = false, firstLaunch = false) }
        if (wasFirstLaunch) viewModelScope.launch { controller.markGuideSeen() }
    }

    private fun toggle(enable: Boolean) = runAction(BusyAction.Toggling) {
        if (enable) {
            validateAndSave(requireTelegram = true) ?: return@runAction
            controller.setEnabled(true)
            setState { copy(enabled = true) }
            sendEffect(SettingsEffect.RequestNotificationPermission)
            sendEffect(SettingsEffect.ShowMessage("Tutor ativado"))
        } else {
            controller.setEnabled(false)
            setState { copy(enabled = false) }
            sendEffect(SettingsEffect.ShowMessage("Tutor pausado"))
        }
    }

    private fun detectChatId() = runAction(BusyAction.DetectingChatId) {
        val token = currentState.form.botToken.trim()
        if (token.isEmpty()) {
            showErrors(mapOf(FormField.BotToken to "Informe o token do bot primeiro"))
            return@runAction
        }

        val chatId = controller.detectChatId(token)
        if (chatId == null) {
            sendEffect(
                SettingsEffect.ShowMessage("Nenhuma mensagem encontrada. Envie /start para o seu bot no Telegram e tente de novo.")
            )
        } else {
            setState { SettingsReducer.reduce(this, SettingsIntent.ChatIdChanged(chatId.toString())) }
            sendEffect(SettingsEffect.ShowMessage("Chat ID detectado: $chatId"))
        }
    }

    private fun loadModels() = runAction(BusyAction.LoadingModels) {
        val provider = currentState.form.aiProvider
        val apiKey = currentState.form.activeApiKey.trim()
        if (apiKey.isEmpty()) {
            showErrors(mapOf(FormField.AiApiKey to "Informe a API key de ${provider.label}"))
            return@runAction
        }
        val models = controller.listModels(provider, apiKey)
        if (currentState.form.aiProvider != provider || currentState.form.activeApiKey.trim() != apiKey) return@runAction
        setState { copy(availableModels = models, modelsProvider = provider, modelsLoaded = true) }
        if (models.isEmpty()) {
            sendEffect(SettingsEffect.ShowMessage("A API não retornou modelos disponíveis para ${provider.label} com essa chave."))
        } else {
            sendEffect(SettingsEffect.ShowMessage("${models.size} modelos de ${provider.label} carregados"))
        }
    }

    private fun downloadLocalModel() {
        setState { copy(showLocalModelConfirmation = false) }
        runAction(BusyAction.DownloadingLocalModel) {
            try {
                val path = controller.downloadLocalModel { progress ->
                    setState { copy(localModelDownloadProgress = progress) }
                }
                setState {
                    SettingsReducer.reduce(this, SettingsIntent.LocalModelPathChanged(path))
                        .copy(availableModels = emptyList(), modelsProvider = null, modelsLoaded = false)
                }
                prepareLocalModelIfSelected()
                sendEffect(SettingsEffect.ShowMessage("Modelo baixado e verificado. Toque em Salvar para ativá-lo."))
            } finally {
                setState { copy(localModelDownloadProgress = null) }
            }
        }
    }

    private fun prepareLocalModelIfSelected() {
        val form = currentState.form
        if (form.aiProvider != AiProvider.LITERT_LOCAL || form.localModelPath.isBlank()) {
            localModelPreparationJob?.cancel()
            localModelPreparationJob = null
            return
        }

        localModelPreparationJob?.cancel()
        val modelPath = form.localModelPath
        localModelPreparationJob = viewModelScope.launch {
            try {
                val usedGpu = controller.prepareLocalModel(modelPath)
                if (!usedGpu && isLocalModelSelected(modelPath)) {
                    sendEffect(SettingsEffect.ShowMessage("GPU indisponível; o modelo local foi preparado usando a CPU."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isLocalModelSelected(modelPath)) {
                    sendEffect(SettingsEffect.ShowMessage(e.message ?: "Não foi possível preparar o modelo local."))
                }
            }
        }
    }

    private fun isLocalModelSelected(modelPath: String) =
        currentState.form.aiProvider == AiProvider.LITERT_LOCAL && currentState.form.localModelPath == modelPath

    /** Returns the saved settings, or null (and shows errors) when the form is invalid. */
    private suspend fun validateAndSave(requireTelegram: Boolean = currentState.enabled): com.example.myenglish.data.settings.Settings? {
        val errors = currentState.form.validate(requireTelegram)
        if (errors.isNotEmpty()) {
            showErrors(errors)
            return null
        }
        val settings = currentState.form.toSettings(currentState.enabled)
        controller.save(settings)
        return settings
    }

    private fun showErrors(errors: Map<FormField, String>) {
        setState { copy(errors = errors) }
        sendEffect(SettingsEffect.ShowMessage("Corrija os campos destacados"))
    }

    private fun runAction(action: BusyAction, block: suspend () -> Unit) {
        if (currentState.isBusy) return
        viewModelScope.launch {
            setState { copy(busy = action) }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sendEffect(SettingsEffect.ShowMessage(e.message ?: "Erro inesperado"))
            } finally {
                setState { copy(busy = null) }
            }
        }
    }

    private fun TutorState.toUi() = TutorStatusUi(
        pendingQuestion = pendingQuestion,
        lastActivity = lastActivityAt.takeIf { it > 0 }?.let(::formatTime),
        lastError = lastError?.let { "${formatTime(lastErrorAt)} – $it" },
    )

    private fun formatTime(millis: Long) =
        DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(zone).format(Instant.ofEpochMilli(millis))

    companion object {
        fun factory(controller: TutorController): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(controller) }
        }
    }
}

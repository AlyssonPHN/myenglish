package com.example.myenglish.ui.settings

import com.example.myenglish.data.settings.EnglishLevel
import com.example.myenglish.data.settings.AiProvider
import com.example.myenglish.data.settings.Settings
import com.example.myenglish.data.state.TutorState
import com.example.myenglish.data.litert.LocalModelDownloadProgress
import com.example.myenglish.domain.TutorController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private class FakeController(initial: Settings) : TutorController {
        val stored = MutableStateFlow(initial)
        var enabledCalls = mutableListOf<Boolean>()
        var detectedChatId: Long? = 123456L
        val preparedModelPaths = mutableListOf<String>()

        override val settings: Flow<Settings> = stored
        override val tutorState: Flow<TutorState> = MutableStateFlow(TutorState())
        override val serviceRunning: StateFlow<Boolean> = MutableStateFlow(false)
        val guideSeenFlow = MutableStateFlow(true)
        override val guideSeen: Flow<Boolean> = guideSeenFlow
        override suspend fun markGuideSeen() { guideSeenFlow.value = true }
        override suspend fun save(settings: Settings) { stored.value = settings }
        override suspend fun setEnabled(enabled: Boolean) {
            enabledCalls += enabled
            stored.value = stored.value.copy(enabled = enabled)
        }
        override suspend fun detectChatId(botToken: String) = detectedChatId
        override suspend fun listModels(provider: AiProvider, apiKey: String) = when (provider) {
            AiProvider.GEMINI -> listOf("gemini-2.5-flash")
            AiProvider.GROK -> listOf("grok-4.7")
            AiProvider.GROQ_CLOUD -> listOf("llama-3.3-70b-versatile")
            AiProvider.LITERT_LOCAL -> emptyList()
        }
        override suspend fun downloadLocalModel(
            onProgress: suspend (LocalModelDownloadProgress) -> Unit,
        ): String {
            onProgress(LocalModelDownloadProgress(343_490_560L, 343_490_560L))
            return "/models/test.litertlm"
        }
        override suspend fun prepareLocalModel(modelPath: String): Boolean {
            preparedModelPaths += modelPath
            return true
        }
        override suspend fun testConnection(settings: Settings) = "ok"
        override suspend fun sendQuestionNow() = Unit
    }

    private val validSettings = Settings(
        botToken = "123456:ABCDEFGHIJKLMNOPQRSTUVWXYZ",
        chatId = "42",
        geminiApiKey = "key",
        level = EnglishLevel.B2,
    )

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `loads saved settings into the form`() = runTest {
        val vm = SettingsViewModel(FakeController(validSettings))
        assertFalse(vm.state.value.isLoading)
        assertEquals("42", vm.state.value.form.chatId)
        assertEquals(EnglishLevel.B2, vm.state.value.form.level)
    }

    @Test fun `first launch shows guide and closing it marks it as seen`() = runTest {
        val controller = FakeController(Settings()).apply { guideSeenFlow.value = false }
        val vm = SettingsViewModel(controller)
        assertTrue(vm.state.value.showGuide)
        assertTrue(vm.state.value.firstLaunch)

        vm.onIntent(SettingsIntent.CloseGuide)
        assertFalse(vm.state.value.showGuide)
        assertFalse(vm.state.value.firstLaunch)
        assertTrue(controller.guideSeenFlow.value)
    }

    @Test fun `guide is hidden when already seen and can be reopened`() = runTest {
        val vm = SettingsViewModel(FakeController(validSettings))
        assertFalse(vm.state.value.showGuide)
        vm.onIntent(SettingsIntent.OpenGuide)
        assertTrue(vm.state.value.showGuide)
        assertFalse(vm.state.value.firstLaunch)
    }

    @Test fun `next step hint follows setup progress`() {
        val empty = SettingsState(isLoading = false)
        assertTrue(empty.nextStepHint().contains("API key"))
        val withToken = empty.copy(form = empty.form.copy(botToken = "t"))
        assertTrue(withToken.nextStepHint().contains("API key"))
        val withChat = withToken.copy(form = withToken.form.copy(chatId = "1"))
        assertTrue(withChat.nextStepHint().contains("API key"))
        val configured = withChat.copy(form = withChat.form.copy(geminiApiKey = "k"))
        assertTrue(configured.nextStepHint().contains("Telegram"))
        assertTrue(configured.copy(enabled = true, serviceRunning = true).nextStepHint().startsWith("Tudo certo"))
    }

    @Test fun `AI settings can be saved without Telegram but Telegram activation requires it`() = runTest {
        val controller = FakeController(Settings(geminiApiKey = "key"))
        val vm = SettingsViewModel(controller)
        vm.onIntent(SettingsIntent.Save)
        assertTrue(vm.state.value.errors.isEmpty())
        vm.onIntent(SettingsIntent.ToggleTutor(true))
        assertTrue(FormField.BotToken in vm.state.value.errors)
        assertTrue(FormField.ChatId in vm.state.value.errors)
        assertTrue(controller.enabledCalls.isEmpty())
    }

    @Test fun `switching provider preserves separate API keys and validates selected provider`() {
        val grokForm = Settings(
            botToken = "123456:ABCDEFGHIJKLMNOPQRSTUVWXYZ",
            chatId = "42",
            geminiApiKey = "gemini-key",
            grokApiKey = "xai-key",
            aiProvider = AiProvider.GROK,
        ).toForm()
        assertEquals("xai-key", grokForm.activeApiKey)
        assertEquals("grok-4.7", grokForm.activeModel)
        assertTrue(grokForm.validate().isEmpty())

        val missingGrokKey = grokForm.copy(grokApiKey = "")
        assertTrue(FormField.AiApiKey in missingGrokKey.validate())
        assertEquals("gemini-key", missingGrokKey.copy(aiProvider = AiProvider.GEMINI).activeApiKey)
        val groqForm = grokForm.copy(aiProvider = AiProvider.GROQ_CLOUD, groqCloudApiKey = "groq-key")
        assertEquals("groq-key", groqForm.activeApiKey)
        assertEquals("llama-3.3-70b-versatile", groqForm.activeModel)
    }

    @Test fun `local provider requires an imported model and not an API key`() {
        val local = Settings(aiProvider = AiProvider.LITERT_LOCAL).toForm()
        assertTrue(FormField.LocalModel in local.validate())
        val installed = local.copy(localModelPath = "/models/model.litertlm")
        assertTrue(installed.validate().isEmpty())
        assertTrue(installed.toSettings(enabled = false).isAiConfigured)
        assertEquals("", installed.activeApiKey)
    }

    @Test fun `model download requires confirmation then saves its path and progress`() = runTest {
        val controller = FakeController(Settings(aiProvider = AiProvider.LITERT_LOCAL))
        val vm = SettingsViewModel(controller)
        vm.onIntent(SettingsIntent.PrepareLocalModelDownload)
        assertTrue(vm.state.value.showLocalModelConfirmation)
        assertNull(vm.state.value.busy)

        vm.onIntent(SettingsIntent.ConfirmLocalModelDownload)

        assertFalse(vm.state.value.showLocalModelConfirmation)
        assertEquals("/models/test.litertlm", vm.state.value.form.localModelPath)
        assertEquals(listOf("/models/test.litertlm"), controller.preparedModelPaths)
        assertNull(vm.state.value.localModelDownloadProgress)
        assertNull(vm.state.value.busy)
    }

    @Test fun `selecting local provider prepares an already downloaded model`() = runTest {
        val controller = FakeController(
            Settings(aiProvider = AiProvider.GEMINI, localModelPath = "/models/model.litertlm"),
        )
        val vm = SettingsViewModel(controller)

        vm.onIntent(SettingsIntent.AiProviderSelected(AiProvider.LITERT_LOCAL))

        assertEquals(listOf("/models/model.litertlm"), controller.preparedModelPaths)
    }

    @Test fun `saved local provider prepares its model when settings load`() = runTest {
        val controller = FakeController(
            Settings(aiProvider = AiProvider.LITERT_LOCAL, localModelPath = "/models/model.litertlm"),
        )

        SettingsViewModel(controller)

        assertEquals(listOf("/models/model.litertlm"), controller.preparedModelPaths)
    }

    @Test fun `loads models for the selected provider and tags the result`() = runTest {
        val settings = validSettings.copy(
            aiProvider = AiProvider.GROQ_CLOUD,
            groqCloudApiKey = "groq-key",
        )
        val vm = SettingsViewModel(FakeController(settings))
        vm.onIntent(SettingsIntent.LoadModels)
        assertEquals(AiProvider.GROQ_CLOUD, vm.state.value.modelsProvider)
        assertEquals(listOf("llama-3.3-70b-versatile"), vm.state.value.availableModels)
    }

    @Test fun `changing provider clears model list from previous provider`() {
        val state = SettingsState(
            isLoading = false,
            availableModels = listOf("gemini-2.5-flash"),
            modelsProvider = AiProvider.GEMINI,
            modelsLoaded = true,
        )
        val changed = SettingsReducer.reduce(state, SettingsIntent.AiProviderSelected(AiProvider.GROQ_CLOUD))
        assertTrue(changed.availableModels.isEmpty())
        assertNull(changed.modelsProvider)
        assertFalse(changed.modelsLoaded)
    }

    @Test fun `reducer edits field and clears its error`() {
        val state = SettingsState(errors = mapOf(FormField.Interval to "x", FormField.ChatId to "y"))
        val result = SettingsReducer.reduce(state, SettingsIntent.IntervalChanged("3a0"))
        assertEquals("30", result.form.intervalMinutes)
        assertEquals(setOf(FormField.ChatId), result.errors.keys)
    }

    @Test fun `enabling with invalid form shows errors and does not enable`() = runTest {
        val controller = FakeController(Settings())
        val vm = SettingsViewModel(controller)
        vm.onIntent(SettingsIntent.ToggleTutor(true))
        assertTrue(FormField.BotToken in vm.state.value.errors)
        assertTrue(controller.enabledCalls.isEmpty())
        assertFalse(vm.state.value.enabled)
        assertNull(vm.state.value.busy)
    }

    @Test fun `enabling with valid form saves and requests notification permission`() = runTest {
        val controller = FakeController(validSettings)
        val vm = SettingsViewModel(controller)
        vm.onIntent(SettingsIntent.ToggleTutor(true))
        assertEquals(listOf(true), controller.enabledCalls)
        assertTrue(vm.state.value.enabled)
        assertEquals(SettingsEffect.RequestNotificationPermission, vm.effects.first())
    }

    @Test fun `detect chat id fills the form`() = runTest {
        val controller = FakeController(validSettings.copy(chatId = ""))
        val vm = SettingsViewModel(controller)
        vm.onIntent(SettingsIntent.DetectChatId)
        assertEquals("123456", vm.state.value.form.chatId)
    }
}

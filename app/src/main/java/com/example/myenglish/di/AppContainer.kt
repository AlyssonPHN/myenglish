package com.example.myenglish.di

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import com.example.myenglish.MyEnglishApp
import com.example.myenglish.data.gemini.GeminiApi
import com.example.myenglish.data.chat.ChatRepository
import com.example.myenglish.data.grok.GrokApi
import com.example.myenglish.data.groqcloud.GroqCloudApi
import com.example.myenglish.data.litert.LocalLiteRtModel
import com.example.myenglish.data.settings.SettingsRepository
import com.example.myenglish.data.state.TutorStateRepository
import com.example.myenglish.data.telegram.TelegramApi
import com.example.myenglish.domain.TutorEngine
import com.example.myenglish.domain.DefaultInAppChat
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

private val Context.settingsDataStore by preferencesDataStore("settings")
private val Context.tutorStateDataStore by preferencesDataStore("tutor_state")
private val Context.chatDataStore by preferencesDataStore("in_app_chat")

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    val settingsRepository = SettingsRepository(appContext.settingsDataStore)
    val stateRepository = TutorStateRepository(appContext.tutorStateDataStore)
    val telegramApi = TelegramApi(httpClient)
    val geminiApi = GeminiApi(httpClient)
    val grokApi = GrokApi(httpClient)
    val groqCloudApi = GroqCloudApi(httpClient)
    val localLiteRtModel = LocalLiteRtModel(appContext)
    val engine = TutorEngine(
        settingsRepository,
        stateRepository,
        telegramApi,
        geminiApi,
        grokApi,
        groqCloudApi,
        localLiteRtModel = localLiteRtModel,
    )
    val inAppChat = DefaultInAppChat(ChatRepository(appContext.chatDataStore), settingsRepository, engine::generateForTutor)

    val tutorController = DefaultTutorController(
        context = appContext,
        settingsRepository = settingsRepository,
        stateRepository = stateRepository,
        engine = engine,
        telegram = telegramApi,
        gemini = geminiApi,
        grok = grokApi,
        groqCloud = groqCloudApi,
        localLiteRtModel = localLiteRtModel,
    )
}

val Context.appContainer: AppContainer
    get() = (applicationContext as MyEnglishApp).container

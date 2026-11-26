package com.example.myenglish

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.myenglish.di.appContainer
import com.example.myenglish.ui.chat.ChatRoute
import com.example.myenglish.ui.chat.ChatViewModel
import com.example.myenglish.ui.guide.GuideScreen
import com.example.myenglish.ui.settings.SettingsIntent
import com.example.myenglish.ui.settings.SettingsRoute
import com.example.myenglish.ui.settings.SettingsViewModel
import com.example.myenglish.ui.theme.MyEnglishTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val factory = SettingsViewModel.factory(appContainer.tutorController)
        val chatFactory = ChatViewModel.factory(appContainer.inAppChat)
        setContent {
            MyEnglishTheme {
                val settingsViewModel: SettingsViewModel = viewModel(factory = factory)
                val chatViewModel: ChatViewModel = viewModel(factory = chatFactory)
                val settingsState by settingsViewModel.state.collectAsStateWithLifecycle()
                var showSettings by rememberSaveable { mutableStateOf(false) }
                when {
                    settingsState.showGuide -> {
                        val closeGuide = {
                            if (settingsState.firstLaunch) showSettings = true
                            settingsViewModel.onIntent(SettingsIntent.CloseGuide)
                        }
                        BackHandler(onBack = closeGuide)
                        GuideScreen(firstLaunch = settingsState.firstLaunch, onClose = closeGuide)
                    }
                    showSettings -> {
                        BackHandler { showSettings = false }
                        SettingsRoute(viewModel = settingsViewModel, onBack = { showSettings = false })
                    }
                    else -> ChatRoute(
                        viewModel = chatViewModel,
                        onOpenSettings = { showSettings = true },
                        onOpenGuide = { settingsViewModel.onIntent(SettingsIntent.OpenGuide) },
                    )
                }
            }
        }
    }
}

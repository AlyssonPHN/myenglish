package com.example.myenglish

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myenglish.di.appContainer
import com.example.myenglish.ui.settings.SettingsRoute
import com.example.myenglish.ui.settings.SettingsViewModel
import com.example.myenglish.ui.theme.MyEnglishTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val factory = SettingsViewModel.factory(appContainer.tutorController)
        setContent {
            MyEnglishTheme {
                SettingsRoute(viewModel = viewModel(factory = factory))
            }
        }
    }
}

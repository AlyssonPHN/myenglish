package com.example.myenglish

import android.app.Application
import com.example.myenglish.di.AppContainer
import com.example.myenglish.service.TutorService

class MyEnglishApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        TutorService.createNotificationChannel(this)
    }
}

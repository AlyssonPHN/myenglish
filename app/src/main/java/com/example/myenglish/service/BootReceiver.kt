package com.example.myenglish.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.myenglish.di.appContainer
import com.example.myenglish.worker.TutorScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Restarts the tutor after reboot or app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = context.appContainer.settingsRepository.current()
                if (settings.enabled && settings.isConfigured) {
                    TutorScheduler.schedule(context, settings.intervalMinutes)
                    TutorService.start(context)
                }
            } finally {
                pending.finish()
            }
        }
    }
}

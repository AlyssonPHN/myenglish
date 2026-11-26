package com.example.myenglish.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.myenglish.data.settings.Settings
import com.example.myenglish.di.appContainer
import com.example.myenglish.service.TutorService
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * Doze-friendly safety net: even if the foreground service was killed, this periodic job
 * tries to revive it, processes pending answers and sends the scheduled question.
 */
class QuestionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = applicationContext.appContainer
        val settings = container.settingsRepository.current()
        if (!settings.enabled || !settings.isConfigured) return Result.success()

        if (!TutorService.running.value) TutorService.start(applicationContext)

        return try {
            container.engine.tryPollOnce()
            container.engine.maybeSendScheduledQuestion()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            container.engine.reportError(e)
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }
}

object TutorScheduler {
    private const val WORK_NAME = "tutor_question_work"

    fun schedule(context: Context, intervalMinutes: Int) {
        val interval = intervalMinutes.coerceAtLeast(Settings.MIN_INTERVAL_MINUTES).toLong()
        val request = PeriodicWorkRequestBuilder<QuestionWorker>(interval, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}

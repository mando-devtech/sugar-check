package com.sugarcheck.app.data.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sugarcheck.app.SugarCheckApplication
import com.sugarcheck.app.data.ble.GlucoseNotificationHelper
import com.sugarcheck.app.data.remote.gemini.GeminiCallResult

class PendingVoiceSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? SugarCheckApplication ?: return Result.failure()
        val aiPrefs = app.container.aiPreferences
        val apiKey = aiPrefs.getApiKey() ?: return Result.success()
        val model = aiPrefs.getModel()
        val repository = app.container.repository
        val gemini = app.container.geminiClient

        val pending = repository.getPendingParseDrafts()
        if (pending.isEmpty()) return Result.success()

        val locations = repository.getSavedLocationLabels()
        var readyCount = 0
        var hadNetworkFailure = false

        for (draft in pending) {
            val transcript = draft.rawVoiceTranscript ?: continue
            when (val res = gemini.extractFromTranscript(apiKey, model, transcript, locations)) {
                is GeminiCallResult.Success -> {
                    repository.markVoiceDraftReady(draft.id, res.extraction)
                    readyCount++
                }
                is GeminiCallResult.Error -> {
                    if (res.isNetworkError) hadNetworkFailure = true
                }
            }
        }

        if (readyCount > 0) {
            GlucoseNotificationHelper.showVoiceDraftReadyNotification(applicationContext, readyCount)
        }

        return if (hadNetworkFailure) Result.retry() else Result.success()
    }

    companion object {
        private const val UNIQUE_VOICE_SYNC = "pending_voice_drafts_sync"

        fun enqueueWhenOnline(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<PendingVoiceSyncWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_VOICE_SYNC,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}

package com.sugarcheck.app.data.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sugarcheck.app.SugarCheckApplication
import com.sugarcheck.app.data.ble.BleSyncResult

class BleSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? SugarCheckApplication ?: return Result.failure()
        return when (app.container.bleManager.syncPairedMeter()) {
            is BleSyncResult.Success, is BleSyncResult.PartialPaired -> Result.success()
            is BleSyncResult.Error -> Result.retry()
        }
    }
}

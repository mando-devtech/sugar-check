package com.sugarcheck.app.data.ble

import android.bluetooth.le.BluetoothLeScanner
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.sugarcheck.app.data.worker.BleSyncWorker

/**
 * Wakes up via PendingIntent when the paired Accu-Chek Guide advertises after a measurement.
 */
class BleScanReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_BLE_DEVICE_FOUND) return
        val errorCode = intent.getIntExtra(BluetoothLeScanner.EXTRA_ERROR_CODE, -1)
        if (errorCode != -1) {
            Log.w("SugarCheckBLE", "BleScanReceiver scan errorCode=$errorCode")
            return
        }
        Log.d("SugarCheckBLE", "BleScanReceiver woke up -> enqueueing BleSyncWorker")

        val request = OneTimeWorkRequestBuilder<BleSyncWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_BLE_SYNC_WORK,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    companion object {
        const val ACTION_BLE_DEVICE_FOUND = "com.sugarcheck.app.ACTION_BLE_DEVICE_FOUND"
        private const val UNIQUE_BLE_SYNC_WORK = "accu_chek_ble_sync"
    }
}

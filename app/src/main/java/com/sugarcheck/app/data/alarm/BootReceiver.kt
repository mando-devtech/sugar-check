package com.sugarcheck.app.data.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sugarcheck.app.SugarCheckApplication
import com.sugarcheck.app.data.worker.PenExpiryCheckWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as? SugarCheckApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                ReminderAlarmScheduler.rescheduleAllEnabled(context, app.container.repository)
                PenExpiryCheckWorker.scheduleDaily(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

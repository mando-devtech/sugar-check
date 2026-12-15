package com.sugarcheck.app.data.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sugarcheck.app.SugarCheckApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ReminderNotificationHelper.ACTION_SNOOZE_20M) return
        val ruleId = intent.getStringExtra(ReminderNotificationHelper.EXTRA_REMINDER_RULE_ID) ?: return
        val app = context.applicationContext as? SugarCheckApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                ReminderNotificationHelper.cancelReminderNotification(context, ruleId)
                val snoozeUntil = System.currentTimeMillis() + SNOOZE_MINUTES * 60_000L
                app.container.repository.setReminderSnooze(ruleId, snoozeUntil)
                ReminderAlarmScheduler.scheduleSnooze(context, ruleId, snoozeUntil)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val SNOOZE_MINUTES = 20L
    }
}

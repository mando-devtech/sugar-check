package com.sugarcheck.app.data.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sugarcheck.app.SugarCheckApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val ruleId = intent?.getStringExtra(ReminderNotificationHelper.EXTRA_REMINDER_RULE_ID) ?: return
        val app = context.applicationContext as? SugarCheckApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = app.container.repository
                val rule = repo.getReminderById(ruleId) ?: return@launch
                if (!rule.isEnabled) {
                    ReminderAlarmScheduler.cancelRule(context, rule.id)
                    return@launch
                }

                val insulin = rule.insulinId?.let { id ->
                    repo.getActiveInsulinsList().firstOrNull { it.id == id }
                }
                val suggestedSite = rule.insulinId?.let { id ->
                    repo.getSuggestedSiteForInsulin(id)
                }

                ReminderNotificationHelper.showInsulinReminderNotification(
                    context = context,
                    rule = rule,
                    insulin = insulin,
                    suggestedSite = suggestedSite
                )

                repo.markReminderTriggered(rule.id, LocalDate.now().toString())
                if (rule.snoozeUntil != null) {
                    repo.setReminderSnooze(rule.id, null)
                }

                ReminderAlarmScheduler.scheduleRule(context, rule)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

package com.sugarcheck.app.data.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.sugarcheck.app.data.local.entity.ReminderRuleEntity
import com.sugarcheck.app.data.repository.SugarCheckRepository
import com.sugarcheck.app.domain.model.ClinicalMetrics

object ReminderAlarmScheduler {

    fun scheduleRule(
        context: Context,
        rule: ReminderRuleEntity,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        if (!rule.isEnabled) {
            cancelRule(context, rule.id)
            return
        }
        val triggerAt = ClinicalMetrics.computeNextTriggerEpochMs(
            hour = rule.hour,
            minute = rule.minute,
            daysOfWeekMask = rule.daysOfWeekMask,
            nowEpochMs = nowEpochMs
        )
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        setAlarmCompat(alarmManager, triggerAt, buildAlarmPendingIntent(context, rule.id, isSnooze = false))
    }

    fun scheduleSnooze(
        context: Context,
        ruleId: String,
        snoozeAtEpochMs: Long
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        setAlarmCompat(alarmManager, snoozeAtEpochMs, buildAlarmPendingIntent(context, ruleId, isSnooze = true))
    }

    fun cancelRule(context: Context, ruleId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(buildAlarmPendingIntent(context, ruleId, isSnooze = false))
        alarmManager.cancel(buildAlarmPendingIntent(context, ruleId, isSnooze = true))
    }

    suspend fun rescheduleAllEnabled(
        context: Context,
        repository: SugarCheckRepository,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        val rules = repository.getRemindersList()
        for (rule in rules) {
            if (!rule.isEnabled) {
                cancelRule(context, rule.id)
            } else {
                scheduleRule(context, rule, nowEpochMs)
                val snoozeUntil = rule.snoozeUntil
                if (snoozeUntil != null && snoozeUntil > nowEpochMs) {
                    scheduleSnooze(context, rule.id, snoozeUntil)
                }
            }
        }
    }

    private fun setAlarmCompat(
        alarmManager: AlarmManager,
        triggerAtEpochMs: Long,
        pendingIntent: PendingIntent
    ) {
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtEpochMs,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtEpochMs,
                pendingIntent
            )
        }
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        ruleId: String,
        isSnooze: Boolean
    ): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(ReminderNotificationHelper.EXTRA_REMINDER_RULE_ID, ruleId)
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
        }
        val reqCode = ((ruleId.hashCode() and 0x0FFFFFFF) * 2) + if (isSnooze) 1 else 0
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
}

package com.sugarcheck.app.data.alarm

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sugarcheck.app.MainActivity
import com.sugarcheck.app.data.local.entity.ReminderRuleEntity
import com.sugarcheck.app.data.local.entity.UserInsulinEntity
import com.sugarcheck.app.domain.model.InjectionSite

object ReminderNotificationHelper {

    const val REMINDER_CHANNEL_ID = "insulin_reminders"
    const val PEN_EXPIRY_CHANNEL_ID = "insulin_pen_expiry"

    const val EXTRA_REMINDER_RULE_ID = "extra_reminder_rule_id"
    const val EXTRA_REMINDER_MODE = "extra_reminder_mode"
    const val EXTRA_OPEN_TAB = "extra_open_tab"

    const val MODE_NOW = "NOW"
    const val MODE_OTHER_TIME = "OTHER_TIME"

    const val ACTION_SNOOZE_20M = "com.sugarcheck.app.ACTION_REMINDER_SNOOZE_20M"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        if (nm.getNotificationChannel(REMINDER_CHANNEL_ID) == null) {
            val reminderChannel = NotificationChannel(
                REMINDER_CHANNEL_ID,
                "Recordatorios de insulina",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alertas con botones rápidos para confirmar tu dosis de insulina"
            }
            nm.createNotificationChannel(reminderChannel)
        }

        if (nm.getNotificationChannel(PEN_EXPIRY_CHANNEL_ID) == null) {
            val expiryChannel = NotificationChannel(
                PEN_EXPIRY_CHANNEL_ID,
                "Caducidad de plumas (30 días)",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Avisos a los 7 días antes y el día de vencimiento de plumas abiertas"
            }
            nm.createNotificationChannel(expiryChannel)
        }
    }

    fun showInsulinReminderNotification(
        context: Context,
        rule: ReminderRuleEntity,
        insulin: UserInsulinEntity?,
        suggestedSite: InjectionSite?
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val nowIntent = activityConfirmIntent(context, rule.id, MODE_NOW, reqOffset = 1)
        val otherTimeIntent = activityConfirmIntent(context, rule.id, MODE_OTHER_TIME, reqOffset = 2)
        val snoozeIntent = PendingIntent.getBroadcast(
            context,
            requestCode(rule.id, offset = 3),
            Intent(context, ReminderActionReceiver::class.java).apply {
                action = ACTION_SNOOZE_20M
                putExtra(EXTRA_REMINDER_RULE_ID, rule.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val contentIntent = activityConfirmIntent(context, rule.id, MODE_NOW, reqOffset = 0)

        val unitsLabel = insulin?.defaultUnits?.let { u ->
            if (u % 1f == 0f) "${u.toInt()} U" else "$u U"
        }
        val siteLabel = suggestedSite?.displayName
        val body = buildString {
            if (insulin != null) append(insulin.brandName)
            if (unitsLabel != null) {
                if (isNotEmpty()) append(" · ")
                append("Dosis habitual: $unitsLabel")
            }
            if (siteLabel != null) {
                if (isNotEmpty()) append("\n")
                append("Sitio sugerido: $siteLabel ★")
            }
            if (isEmpty()) {
                append("Toca para confirmar si ya te aplicaste esta dosis.")
            }
        }

        val notification = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Recordatorio: ${rule.title}")
            .setContentText(body.replace("\n", " · "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .addAction(0, "Ya me inyecté (ahora)", nowIntent)
            .addAction(0, "Me inyecté a otra hora", otherTimeIntent)
            .addAction(0, "Posponer 20 min", snoozeIntent)
            .build()

        NotificationManagerCompat.from(context).notify(reminderNotificationId(rule.id), notification)
    }

    fun cancelReminderNotification(context: Context, ruleId: String) {
        NotificationManagerCompat.from(context).cancel(reminderNotificationId(ruleId))
    }

    fun showPenExpiryNotification(
        context: Context,
        penId: String,
        title: String,
        message: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openInsulinsIntent = PendingIntent.getActivity(
            context,
            penNotificationId(penId),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_TAB, 2)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, PEN_EXPIRY_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openInsulinsIntent)
            .build()

        NotificationManagerCompat.from(context).notify(penNotificationId(penId), notification)
    }

    private fun activityConfirmIntent(
        context: Context,
        ruleId: String,
        mode: String,
        reqOffset: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_REMINDER_RULE_ID, ruleId)
            putExtra(EXTRA_REMINDER_MODE, mode)
        }
        return PendingIntent.getActivity(
            context,
            requestCode(ruleId, reqOffset),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun requestCode(ruleId: String, offset: Int): Int {
        return ((ruleId.hashCode() and 0x0FFFFFFF) * 10) + offset
    }

    fun reminderNotificationId(ruleId: String): Int = 40_000 + (ruleId.hashCode() and 0x0FFF)

    private fun penNotificationId(penId: String): Int = 50_000 + (penId.hashCode() and 0x0FFF)

    private fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}

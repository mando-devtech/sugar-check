package com.sugarcheck.app.data.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sugarcheck.app.SugarCheckApplication
import com.sugarcheck.app.data.alarm.ReminderNotificationHelper
import com.sugarcheck.app.domain.model.ClinicalMetrics
import com.sugarcheck.app.domain.model.PenAlertType
import java.util.concurrent.TimeUnit
import kotlin.math.ceil

class PenExpiryCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? SugarCheckApplication ?: return Result.failure()
        val repo = app.container.repository
        val activePens = repo.getActivePens()
        if (activePens.isEmpty()) return Result.success()

        val insulinsById = repo.getActiveInsulinsList().associateBy { it.id }
        val now = System.currentTimeMillis()

        for (pen in activePens) {
            val brand = insulinsById[pen.insulinId]?.brandName ?: "Insulina"
            when (
                ClinicalMetrics.evaluatePenAlert(
                    expiresAtEpochMs = pen.expiresAt,
                    alerted7DaysAt = pen.alerted7DaysAt,
                    alertedExpiryAt = pen.alertedExpiryAt,
                    nowEpochMs = now
                )
            ) {
                PenAlertType.SEVEN_DAYS_WARNING -> {
                    val daysLeft = ceil((pen.expiresAt - now).coerceAtLeast(0L).toDouble() / DAY_MS).toInt()
                    ReminderNotificationHelper.showPenExpiryNotification(
                        context = applicationContext,
                        penId = pen.id,
                        title = "Pluma $brand por vencer",
                        message = "Quedan $daysLeft días de vida útil fuera de refrigeración (30 días)."
                    )
                    repo.markPenAlerted7Days(pen.id, now)
                }
                PenAlertType.EXPIRED_TODAY -> {
                    ReminderNotificationHelper.showPenExpiryNotification(
                        context = applicationContext,
                        penId = pen.id,
                        title = "Pluma $brand vencida",
                        message = "Cumplió ${pen.shelfLifeDays} días abierta. Abre una nueva pluma y reemplázala."
                    )
                    repo.markPenExpiredAndAlerted(pen.id, now)
                }
                PenAlertType.NONE -> Unit
            }
        }
        return Result.success()
    }

    companion object {
        private const val UNIQUE_DAILY_PEN_EXPIRY = "daily_pen_expiry_check"
        private const val UNIQUE_IMMEDIATE_PEN_EXPIRY = "immediate_pen_expiry_check"
        private const val DAY_MS = 86_400_000L

        fun scheduleDaily(context: Context) {
            val request = PeriodicWorkRequestBuilder<PenExpiryCheckWorker>(24, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_DAILY_PEN_EXPIRY,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun enqueueImmediate(context: Context) {
            val request = OneTimeWorkRequestBuilder<PenExpiryCheckWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_IMMEDIATE_PEN_EXPIRY,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}

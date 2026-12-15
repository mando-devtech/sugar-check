package com.sugarcheck.app

import android.app.Application
import com.sugarcheck.app.data.alarm.ReminderAlarmScheduler
import com.sugarcheck.app.data.alarm.ReminderNotificationHelper
import com.sugarcheck.app.data.ble.AccuChekBleManager
import com.sugarcheck.app.data.ble.BlePreferences
import com.sugarcheck.app.data.local.db.SugarCheckDatabase
import com.sugarcheck.app.data.local.prefs.SecureAiPreferences
import com.sugarcheck.app.data.remote.gemini.GeminiVoiceClient
import com.sugarcheck.app.data.repository.SugarCheckRepository
import com.sugarcheck.app.data.worker.PenExpiryCheckWorker
import com.sugarcheck.app.data.worker.PendingVoiceSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    private val database: SugarCheckDatabase by lazy {
        SugarCheckDatabase.getInstance(application)
    }

    val blePreferences: BlePreferences by lazy {
        BlePreferences(application)
    }

    val aiPreferences: SecureAiPreferences by lazy {
        SecureAiPreferences(application)
    }

    val geminiClient: GeminiVoiceClient by lazy {
        GeminiVoiceClient()
    }

    val repository: SugarCheckRepository by lazy {
        SugarCheckRepository(
            userDao = database.userDao(),
            insulinDao = database.insulinDao(),
            locationAndReminderDao = database.locationAndReminderDao(),
            logDao = database.logDao()
        )
    }

    val bleManager: AccuChekBleManager by lazy {
        AccuChekBleManager(
            context = application,
            blePreferences = blePreferences,
            repository = repository
        )
    }
}

class SugarCheckApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.bleManager.registerPassiveBackgroundScan()
        PendingVoiceSyncWorker.enqueueWhenOnline(this)
        ReminderNotificationHelper.ensureChannels(this)
        PenExpiryCheckWorker.scheduleDaily(this)
        PenExpiryCheckWorker.enqueueImmediate(this)
        CoroutineScope(Dispatchers.IO).launch {
            ReminderAlarmScheduler.rescheduleAllEnabled(this@SugarCheckApplication, container.repository)
        }
    }
}

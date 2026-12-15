package com.sugarcheck.app.data.repository

import com.sugarcheck.app.data.ble.ParsedGlucoseMeasurement
import com.sugarcheck.app.data.remote.gemini.VoiceExtractionResult
import com.sugarcheck.app.data.remote.gemini.VoiceJsonParser
import com.sugarcheck.app.data.local.dao.InsulinDao
import com.sugarcheck.app.data.local.dao.LocationAndReminderDao
import com.sugarcheck.app.data.local.dao.LogDao
import com.sugarcheck.app.data.local.dao.UserDao
import com.sugarcheck.app.data.local.entity.GlucoseReadingEntity
import com.sugarcheck.app.data.local.entity.InsulinDoseEntity
import com.sugarcheck.app.data.local.entity.InsulinPenEntity
import com.sugarcheck.app.data.local.entity.LogEntryEntity
import com.sugarcheck.app.data.local.entity.LogEntryWithDetails
import com.sugarcheck.app.data.local.entity.MealLogEntity
import com.sugarcheck.app.data.local.entity.ReminderRuleEntity
import com.sugarcheck.app.data.local.entity.SavedLocationEntity
import com.sugarcheck.app.data.local.entity.UserEntity
import com.sugarcheck.app.data.local.entity.UserInsulinEntity
import com.sugarcheck.app.domain.model.AiSyncStatus
import com.sugarcheck.app.domain.model.ClinicalMetrics
import com.sugarcheck.app.domain.model.EntrySource
import com.sugarcheck.app.domain.model.ExercisePhase
import com.sugarcheck.app.domain.model.InjectionSite
import com.sugarcheck.app.domain.model.MealRelation
import com.sugarcheck.app.domain.model.PenStatus
import com.sugarcheck.app.domain.model.SleepQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

data class ManualEntryDraft(
    val occurredAt: Long,
    val glucoseMgDl: Int?,
    val insulinId: String?,
    val insulinUnits: Float?,
    val mealRelation: MealRelation = MealRelation.NONE,
    val injectionSite: InjectionSite? = null,
    val mealDescription: String? = null,
    val carbsConfirmedG: Int? = null,
    val wakeUp: Boolean = false,
    val sleepQuality: SleepQuality? = null,
    val exercisePhase: ExercisePhase? = null,
    val exerciseNotes: String? = null,
    val feelingText: String? = null,
    val locationLabel: String? = null,
    val notes: String? = null
)

class SugarCheckRepository(
    private val userDao: UserDao,
    private val insulinDao: InsulinDao,
    private val locationAndReminderDao: LocationAndReminderDao,
    private val logDao: LogDao
) {
    private val userId = ClinicalMetrics.DEFAULT_USER_ID

    fun observeUser(): Flow<UserEntity?> = userDao.observeUser(userId)

    fun observeActiveInsulins(): Flow<List<UserInsulinEntity>> = insulinDao.observeActiveInsulins(userId)

    fun observeActivePens(): Flow<List<InsulinPenEntity>> = insulinDao.observeActivePens(userId)

    fun observeLocations(): Flow<List<SavedLocationEntity>> = locationAndReminderDao.observeLocations(userId)

    fun observeReminders(): Flow<List<ReminderRuleEntity>> = locationAndReminderDao.observeReminders(userId)

    fun observeDayEntries(startEpochMs: Long, endEpochMs: Long): Flow<List<LogEntryWithDetails>> =
        logDao.observeEntriesBetween(userId, startEpochMs, endEpochMs)

    fun observeRecentGlucoseValues(daysBack: Int = 90): Flow<List<Int>> {
        val since = System.currentTimeMillis() - daysBack * DAY_MS
        return logDao.observeGlucoseValuesSince(userId, since)
    }

    fun observeLastUsedBySite(insulinId: String?): Flow<Map<InjectionSite, Long>> {
        val source = if (insulinId != null) {
            logDao.observeLastUsedBySiteForInsulin(userId, insulinId)
        } else {
            logDao.observeLastUsedBySiteAll(userId)
        }
        return source.map { rows ->
            rows.associate { InjectionSite.fromDb(it.injectionSite) to it.lastUsedAt }
        }
    }

    suspend fun saveManualEntry(draft: ManualEntryDraft) {
        val now = System.currentTimeMillis()
        val entryId = UUID.randomUUID().toString()
        val user = userDao.getUser(userId)
        val low = user?.targetLowRedBelow ?: 70
        val greenMax = user?.targetGreenMax ?: 180
        val orangeMax = user?.targetOrangeMax ?: 250

        val entry = LogEntryEntity(
            id = entryId,
            userId = userId,
            occurredAt = draft.occurredAt,
            entrySource = EntrySource.MANUAL.dbValue,
            wakeUp = draft.wakeUp,
            sleepQuality = draft.sleepQuality?.dbValue,
            exercisePhase = draft.exercisePhase?.dbValue,
            exerciseNotes = draft.exerciseNotes?.takeIf { it.isNotBlank() },
            feelingText = draft.feelingText?.takeIf { it.isNotBlank() },
            moodTagsCsv = null,
            locationId = null,
            locationLabel = draft.locationLabel?.takeIf { it.isNotBlank() },
            latitude = null,
            longitude = null,
            rawVoiceTranscript = null,
            aiStatus = AiSyncStatus.NONE.dbValue,
            notes = draft.notes?.takeIf { it.isNotBlank() },
            createdAt = now,
            updatedAt = now
        )

        val glucose = draft.glucoseMgDl?.let { value ->
            GlucoseReadingEntity(
                id = UUID.randomUUID().toString(),
                logEntryId = entryId,
                userId = userId,
                valueMgDl = value,
                measuredAt = draft.occurredAt,
                rangeZone = ClinicalMetrics.classifyGlucose(value, low, greenMax, orangeMax).dbValue,
                meterDeviceName = null,
                meterMacAddress = null,
                meterSequenceNumber = null,
                isBleSynced = false
            )
        }

        val doses = if (draft.insulinId != null && draft.insulinUnits != null && draft.insulinUnits > 0f && draft.injectionSite != null) {
            val activePen = insulinDao.getActivePenForInsulin(userId, draft.insulinId)
            listOf(
                InsulinDoseEntity(
                    id = UUID.randomUUID().toString(),
                    logEntryId = entryId,
                    userId = userId,
                    insulinId = draft.insulinId,
                    penId = activePen?.id,
                    units = draft.insulinUnits,
                    mealRelation = draft.mealRelation.dbValue,
                    injectionSite = draft.injectionSite.dbValue,
                    administeredAt = draft.occurredAt
                )
            )
        } else {
            emptyList()
        }

        val meals = if (!draft.mealDescription.isNullOrBlank()) {
            listOf(
                MealLogEntity(
                    id = UUID.randomUUID().toString(),
                    logEntryId = entryId,
                    userId = userId,
                    description = draft.mealDescription.trim(),
                    carbsMinG = draft.carbsConfirmedG,
                    carbsMaxG = draft.carbsConfirmedG,
                    carbsConfirmedG = draft.carbsConfirmedG,
                    carbsBreakdownJson = null,
                    isAiEstimated = false
                )
            )
        } else {
            emptyList()
        }

        logDao.insertFullLogEntry(entry, glucose, doses, meals)
    }

    suspend fun deleteEntry(entryId: String) {
        logDao.deleteLogEntry(entryId)
    }

    suspend fun openNewPen(insulinId: String, shelfLifeDays: Int = 30, openedAt: Long = System.currentTimeMillis()) {
        insulinDao.discardActivePensForInsulin(userId, insulinId)
        val expiresAt = openedAt + shelfLifeDays * DAY_MS
        val pen = InsulinPenEntity(
            id = UUID.randomUUID().toString(),
            userId = userId,
            insulinId = insulinId,
            openedAt = openedAt,
            shelfLifeDays = shelfLifeDays,
            expiresAt = expiresAt,
            status = PenStatus.ACTIVE.dbValue,
            alerted7DaysAt = null,
            alertedExpiryAt = null,
            notes = null,
            createdAt = System.currentTimeMillis()
        )
        insulinDao.insertPen(pen)
    }

    suspend fun discardPen(penId: String) {
        insulinDao.discardPenById(penId)
    }

    suspend fun updateNotifyOnBleReading(enabled: Boolean) {
        userDao.updateNotifyOnBleReading(userId, enabled, System.currentTimeMillis())
    }

    /**
     * Saves parsed BLE readings inside Room, skipping duplicates by (userId, mac, sequenceNumber).
     * Returns only the newly inserted readings so callers can trigger a discrete notification.
     */
    suspend fun saveBleReadings(
        deviceName: String,
        macAddress: String,
        measurements: List<ParsedGlucoseMeasurement>
    ): List<ParsedGlucoseMeasurement> {
        if (measurements.isEmpty()) return emptyList()

        val user = userDao.getUser(userId)
        val low = user?.targetLowRedBelow ?: 70
        val greenMax = user?.targetGreenMax ?: 180
        val orangeMax = user?.targetOrangeMax ?: 250
        val now = System.currentTimeMillis()
        val inserted = mutableListOf<ParsedGlucoseMeasurement>()

        measurements.sortedBy { it.sequenceNumber }.forEach { m ->
            val exists = logDao.countBleReading(userId, macAddress, m.sequenceNumber) > 0
            if (!exists) {
                val entryId = UUID.randomUUID().toString()
                val entry = LogEntryEntity(
                    id = entryId,
                    userId = userId,
                    occurredAt = m.measuredAtEpochMs,
                    entrySource = EntrySource.BLE_ACCU_CHEK.dbValue,
                    wakeUp = false,
                    sleepQuality = null,
                    exercisePhase = null,
                    exerciseNotes = null,
                    feelingText = null,
                    moodTagsCsv = null,
                    locationId = null,
                    locationLabel = null,
                    latitude = null,
                    longitude = null,
                    rawVoiceTranscript = null,
                    aiStatus = AiSyncStatus.NONE.dbValue,
                    notes = null,
                    createdAt = now,
                    updatedAt = now
                )
                val reading = GlucoseReadingEntity(
                    id = UUID.randomUUID().toString(),
                    logEntryId = entryId,
                    userId = userId,
                    valueMgDl = m.valueMgDl,
                    measuredAt = m.measuredAtEpochMs,
                    rangeZone = ClinicalMetrics.classifyGlucose(m.valueMgDl, low, greenMax, orangeMax).dbValue,
                    meterDeviceName = deviceName,
                    meterMacAddress = macAddress,
                    meterSequenceNumber = m.sequenceNumber,
                    isBleSynced = true
                )
                logDao.insertLogEntry(entry)
                val rowId = logDao.insertGlucoseReading(reading)
                if (rowId != -1L) {
                    inserted += m
                } else {
                    logDao.deleteLogEntry(entryId)
                }
            }
        }
        return inserted
    }

    fun observePendingVoiceDrafts(): Flow<List<LogEntryEntity>> =
        logDao.observePendingVoiceDrafts(userId)

    suspend fun getPendingParseDrafts(): List<LogEntryEntity> =
        logDao.getPendingParseDrafts(userId)

    suspend fun markVoiceDraftReady(entryId: String, extraction: VoiceExtractionResult) {
        logDao.updateVoiceDraftStatus(
            entryId = entryId,
            aiStatus = AiSyncStatus.NEEDS_CONFIRMATION.dbValue,
            notes = extraction.toJsonString(),
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun savePendingVoiceDraft(
        transcript: String,
        occurredAt: Long = System.currentTimeMillis(),
        locationLabel: String? = null
    ): String {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val draftEntry = LogEntryEntity(
            id = id,
            userId = userId,
            occurredAt = occurredAt,
            entrySource = EntrySource.VOICE_AI.dbValue,
            wakeUp = false,
            sleepQuality = null,
            exercisePhase = null,
            exerciseNotes = null,
            feelingText = null,
            moodTagsCsv = null,
            locationId = null,
            locationLabel = locationLabel?.takeIf { it.isNotBlank() },
            latitude = null,
            longitude = null,
            rawVoiceTranscript = transcript.trim(),
            aiStatus = AiSyncStatus.PENDING_PARSE.dbValue,
            notes = null,
            createdAt = now,
            updatedAt = now
        )
        logDao.insertLogEntry(draftEntry)
        return id
    }

    suspend fun saveConfirmedVoiceEntry(
        existingDraftId: String?,
        transcript: String,
        occurredAt: Long,
        glucoseMgDl: Int?,
        insulinId: String?,
        insulinUnits: Float?,
        mealRelation: MealRelation,
        injectionSite: InjectionSite?,
        openedPenBrand: String?,
        openedPenDaysAgo: Int,
        mealDescription: String?,
        carbsMinG: Int?,
        carbsMaxG: Int?,
        carbsConfirmedG: Int?,
        carbsBreakdownJson: String?,
        wakeUp: Boolean,
        sleepQuality: SleepQuality?,
        exercisePhase: ExercisePhase?,
        exerciseNotes: String?,
        feelingText: String?,
        moodTags: List<String>,
        locationLabel: String?
    ) {
        val now = System.currentTimeMillis()
        val entryId = existingDraftId ?: UUID.randomUUID().toString()
        val user = userDao.getUser(userId)
        val low = user?.targetLowRedBelow ?: 70
        val greenMax = user?.targetGreenMax ?: 180
        val orangeMax = user?.targetOrangeMax ?: 250

        val entry = LogEntryEntity(
            id = entryId,
            userId = userId,
            occurredAt = occurredAt,
            entrySource = EntrySource.VOICE_AI.dbValue,
            wakeUp = wakeUp,
            sleepQuality = sleepQuality?.dbValue,
            exercisePhase = exercisePhase?.dbValue,
            exerciseNotes = exerciseNotes?.takeIf { it.isNotBlank() },
            feelingText = feelingText?.takeIf { it.isNotBlank() },
            moodTagsCsv = moodTags.takeIf { it.isNotEmpty() }?.joinToString(","),
            locationId = null,
            locationLabel = locationLabel?.takeIf { it.isNotBlank() },
            latitude = null,
            longitude = null,
            rawVoiceTranscript = transcript.trim().takeIf { it.isNotEmpty() },
            aiStatus = AiSyncStatus.CONFIRMED.dbValue,
            notes = null,
            createdAt = now,
            updatedAt = now
        )

        val glucose = glucoseMgDl?.let { value ->
            GlucoseReadingEntity(
                id = UUID.randomUUID().toString(),
                logEntryId = entryId,
                userId = userId,
                valueMgDl = value,
                measuredAt = occurredAt,
                rangeZone = ClinicalMetrics.classifyGlucose(value, low, greenMax, orangeMax).dbValue,
                meterDeviceName = null,
                meterMacAddress = null,
                meterSequenceNumber = null,
                isBleSynced = false
            )
        }

        val doses = if (insulinId != null && insulinUnits != null && insulinUnits > 0f && injectionSite != null) {
            val activePen = insulinDao.getActivePenForInsulin(userId, insulinId)
            listOf(
                InsulinDoseEntity(
                    id = UUID.randomUUID().toString(),
                    logEntryId = entryId,
                    userId = userId,
                    insulinId = insulinId,
                    penId = activePen?.id,
                    units = insulinUnits,
                    mealRelation = mealRelation.dbValue,
                    injectionSite = injectionSite.dbValue,
                    administeredAt = occurredAt
                )
            )
        } else {
            emptyList()
        }

        val meals = if (!mealDescription.isNullOrBlank()) {
            listOf(
                MealLogEntity(
                    id = UUID.randomUUID().toString(),
                    logEntryId = entryId,
                    userId = userId,
                    description = mealDescription.trim(),
                    carbsMinG = carbsMinG,
                    carbsMaxG = carbsMaxG,
                    carbsConfirmedG = carbsConfirmedG ?: carbsMaxG ?: carbsMinG,
                    carbsBreakdownJson = carbsBreakdownJson,
                    isAiEstimated = true
                )
            )
        } else {
            emptyList()
        }

        logDao.insertFullLogEntry(entry, glucose, doses, meals)

        if (openedPenBrand == "LANTUS" || openedPenBrand == "HUMALOG") {
            val targetInsulinId = if (openedPenBrand == "LANTUS") ClinicalMetrics.LANTUS_ID else ClinicalMetrics.HUMALOG_ID
            val openedAt = now - openedPenDaysAgo.coerceAtLeast(0) * DAY_MS
            openNewPen(insulinId = targetInsulinId, shelfLifeDays = 30, openedAt = openedAt)
        }
    }

    suspend fun getSavedLocationLabels(): List<String> =
        locationAndReminderDao.getLocationLabels(userId)

    suspend fun shouldNotifyOnBleReading(): Boolean {
        return userDao.getUser(userId)?.notifyOnBleReading ?: true
    }

    suspend fun getActivePens(): List<InsulinPenEntity> = insulinDao.getActivePens(userId)

    suspend fun getActiveInsulinsList(): List<UserInsulinEntity> = insulinDao.getActiveInsulins(userId)

    suspend fun markPenAlerted7Days(penId: String, now: Long = System.currentTimeMillis()) {
        insulinDao.markPenAlerted7Days(penId, now)
    }

    suspend fun markPenExpiredAndAlerted(penId: String, now: Long = System.currentTimeMillis()) {
        insulinDao.markPenExpiredAndAlerted(penId, now)
    }

    suspend fun getRemindersList(): List<ReminderRuleEntity> = locationAndReminderDao.getReminders(userId)

    suspend fun getReminderById(ruleId: String): ReminderRuleEntity? = locationAndReminderDao.getReminderById(ruleId)

    suspend fun saveNewReminder(insulinId: String?, title: String, hour: Int, minute: Int): ReminderRuleEntity {
        val rule = ReminderRuleEntity(
            id = UUID.randomUUID().toString(),
            userId = userId,
            insulinId = insulinId,
            title = title.trim(),
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            daysOfWeekMask = 127,
            isEnabled = true,
            lastTriggeredDate = null,
            lastConfirmedAt = null,
            snoozeUntil = null
        )
        locationAndReminderDao.upsertReminder(rule)
        return rule
    }

    suspend fun setReminderEnabled(ruleId: String, enabled: Boolean) {
        locationAndReminderDao.setReminderEnabled(ruleId, enabled)
    }

    suspend fun updateReminderTime(ruleId: String, hour: Int, minute: Int) {
        locationAndReminderDao.updateReminderTime(ruleId, hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }

    suspend fun deleteReminder(ruleId: String) {
        locationAndReminderDao.deleteReminder(ruleId)
    }

    suspend fun markReminderTriggered(ruleId: String, dateStr: String) {
        locationAndReminderDao.markReminderTriggered(ruleId, dateStr)
    }

    suspend fun setReminderSnooze(ruleId: String, snoozeUntil: Long?) {
        locationAndReminderDao.setReminderSnooze(ruleId, snoozeUntil)
    }

    suspend fun confirmReminderDose(
        ruleId: String,
        insulinId: String,
        units: Float,
        injectionSite: InjectionSite,
        mealRelation: MealRelation,
        administeredAt: Long
    ) {
        val now = System.currentTimeMillis()
        val entryId = UUID.randomUUID().toString()
        val activePen = insulinDao.getActivePenForInsulin(userId, insulinId)
        val entry = LogEntryEntity(
            id = entryId,
            userId = userId,
            occurredAt = administeredAt,
            entrySource = EntrySource.NOTIFICATION_ACTION.dbValue,
            wakeUp = false,
            sleepQuality = null,
            exercisePhase = null,
            exerciseNotes = null,
            feelingText = null,
            moodTagsCsv = null,
            locationId = null,
            locationLabel = null,
            latitude = null,
            longitude = null,
            rawVoiceTranscript = null,
            aiStatus = AiSyncStatus.NONE.dbValue,
            notes = null,
            createdAt = now,
            updatedAt = now
        )
        val dose = InsulinDoseEntity(
            id = UUID.randomUUID().toString(),
            logEntryId = entryId,
            userId = userId,
            insulinId = insulinId,
            penId = activePen?.id,
            units = units,
            mealRelation = mealRelation.dbValue,
            injectionSite = injectionSite.dbValue,
            administeredAt = administeredAt
        )
        logDao.insertFullLogEntry(entry, null, listOf(dose), emptyList())
        locationAndReminderDao.markReminderConfirmed(ruleId, now)
    }

    suspend fun getSuggestedSiteForInsulin(insulinId: String): InjectionSite {
        val ins = insulinDao.getActiveInsulins(userId).firstOrNull { it.id == insulinId }
        val allowed = ins?.let { InjectionSite.parseCsv(it.allowedSitesCsv) }?.takeIf { it.isNotEmpty() }
            ?: InjectionSite.entries
        val lastUsedMap = logDao.getLastUsedBySiteForInsulinOnce(userId, insulinId)
            .mapNotNull { tuple ->
                val site = InjectionSite.entries.firstOrNull { it.dbValue == tuple.injectionSite }
                if (site != null) site to tuple.lastUsedAt else null
            }.toMap()
        return ClinicalMetrics.suggestNextSite(allowed, lastUsedMap) ?: allowed.first()
    }

    companion object {
        const val DAY_MS = 86_400_000L
    }
}

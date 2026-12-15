package com.sugarcheck.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.sugarcheck.app.data.local.entity.GlucoseReadingEntity
import com.sugarcheck.app.data.local.entity.InsulinDoseEntity
import com.sugarcheck.app.data.local.entity.InsulinPenEntity
import com.sugarcheck.app.data.local.entity.LogEntryEntity
import com.sugarcheck.app.data.local.entity.LogEntryWithDetails
import com.sugarcheck.app.data.local.entity.MealLogEntity
import com.sugarcheck.app.data.local.entity.ReminderRuleEntity
import com.sugarcheck.app.data.local.entity.SavedLocationEntity
import com.sugarcheck.app.data.local.entity.SiteLastUsedTuple
import com.sugarcheck.app.data.local.entity.UserEntity
import com.sugarcheck.app.data.local.entity.UserInsulinEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    fun observeUser(userId: String): Flow<UserEntity?>

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    suspend fun getUser(userId: String): UserEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(user: UserEntity)

    @Query("UPDATE users SET notify_on_ble_reading = :enabled, updated_at = :updatedAt WHERE id = :userId")
    suspend fun updateNotifyOnBleReading(userId: String, enabled: Boolean, updatedAt: Long)
}

@Dao
interface InsulinDao {
    @Query("SELECT * FROM user_insulins WHERE user_id = :userId AND is_active = 1 ORDER BY insulin_type ASC")
    fun observeActiveInsulins(userId: String): Flow<List<UserInsulinEntity>>

    @Query("SELECT * FROM user_insulins WHERE user_id = :userId AND is_active = 1")
    suspend fun getActiveInsulins(userId: String): List<UserInsulinEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(insulins: List<UserInsulinEntity>)

    @Query("SELECT * FROM insulin_pens WHERE user_id = :userId AND status = 'ACTIVE' ORDER BY opened_at DESC")
    fun observeActivePens(userId: String): Flow<List<InsulinPenEntity>>

    @Query("SELECT * FROM insulin_pens WHERE user_id = :userId AND status = 'ACTIVE'")
    suspend fun getActivePens(userId: String): List<InsulinPenEntity>

    @Query("SELECT * FROM insulin_pens WHERE user_id = :userId AND insulin_id = :insulinId AND status = 'ACTIVE' LIMIT 1")
    suspend fun getActivePenForInsulin(userId: String, insulinId: String): InsulinPenEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPen(pen: InsulinPenEntity)

    @Query("UPDATE insulin_pens SET status = 'DISCARDED' WHERE user_id = :userId AND insulin_id = :insulinId AND status = 'ACTIVE'")
    suspend fun discardActivePensForInsulin(userId: String, insulinId: String)

    @Query("UPDATE insulin_pens SET status = 'DISCARDED' WHERE id = :penId")
    suspend fun discardPenById(penId: String)

    @Query("UPDATE insulin_pens SET alerted_7_days_at = :alertedAt WHERE id = :penId")
    suspend fun markPenAlerted7Days(penId: String, alertedAt: Long)

    @Query("UPDATE insulin_pens SET alerted_expiry_at = :alertedAt, status = 'EXPIRED' WHERE id = :penId")
    suspend fun markPenExpiredAndAlerted(penId: String, alertedAt: Long)
}

@Dao
interface LocationAndReminderDao {
    @Query("SELECT * FROM saved_locations WHERE user_id = :userId ORDER BY label ASC")
    fun observeLocations(userId: String): Flow<List<SavedLocationEntity>>

    @Query("SELECT label FROM saved_locations WHERE user_id = :userId ORDER BY label ASC")
    suspend fun getLocationLabels(userId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLocations(locations: List<SavedLocationEntity>)

    @Query("SELECT * FROM reminder_rules WHERE user_id = :userId ORDER BY hour ASC, minute ASC")
    fun observeReminders(userId: String): Flow<List<ReminderRuleEntity>>

    @Query("SELECT * FROM reminder_rules WHERE user_id = :userId")
    suspend fun getReminders(userId: String): List<ReminderRuleEntity>

    @Query("SELECT * FROM reminder_rules WHERE id = :ruleId LIMIT 1")
    suspend fun getReminderById(ruleId: String): ReminderRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminder(rule: ReminderRuleEntity)

    @Query("UPDATE reminder_rules SET is_enabled = :enabled WHERE id = :ruleId")
    suspend fun setReminderEnabled(ruleId: String, enabled: Boolean)

    @Query("UPDATE reminder_rules SET hour = :hour, minute = :minute WHERE id = :ruleId")
    suspend fun updateReminderTime(ruleId: String, hour: Int, minute: Int)

    @Query("UPDATE reminder_rules SET last_triggered_date = :dateStr WHERE id = :ruleId")
    suspend fun markReminderTriggered(ruleId: String, dateStr: String)

    @Query("UPDATE reminder_rules SET last_confirmed_at = :confirmedAt, snooze_until = NULL WHERE id = :ruleId")
    suspend fun markReminderConfirmed(ruleId: String, confirmedAt: Long)

    @Query("UPDATE reminder_rules SET snooze_until = :snoozeUntil WHERE id = :ruleId")
    suspend fun setReminderSnooze(ruleId: String, snoozeUntil: Long?)

    @Query("DELETE FROM reminder_rules WHERE id = :ruleId")
    suspend fun deleteReminder(ruleId: String)
}

@Dao
interface LogDao {
    @Transaction
    @Query(
        """
        SELECT * FROM log_entries
        WHERE user_id = :userId AND occurred_at >= :startEpochMs AND occurred_at < :endEpochMs
        ORDER BY occurred_at DESC
        """
    )
    fun observeEntriesBetween(
        userId: String,
        startEpochMs: Long,
        endEpochMs: Long
    ): Flow<List<LogEntryWithDetails>>

    @Query(
        """
        SELECT value_mg_dl FROM glucose_readings
        WHERE user_id = :userId AND measured_at >= :sinceEpochMs
        ORDER BY measured_at ASC
        """
    )
    fun observeGlucoseValuesSince(userId: String, sinceEpochMs: Long): Flow<List<Int>>

    @Query(
        """
        SELECT injection_site, MAX(administered_at) AS last_used_at
        FROM insulin_doses
        WHERE user_id = :userId AND insulin_id = :insulinId
        GROUP BY injection_site
        """
    )
    fun observeLastUsedBySiteForInsulin(userId: String, insulinId: String): Flow<List<SiteLastUsedTuple>>

    @Query(
        """
        SELECT injection_site, MAX(administered_at) AS last_used_at
        FROM insulin_doses
        WHERE user_id = :userId AND insulin_id = :insulinId
        GROUP BY injection_site
        """
    )
    suspend fun getLastUsedBySiteForInsulinOnce(userId: String, insulinId: String): List<SiteLastUsedTuple>

    @Query(
        """
        SELECT injection_site, MAX(administered_at) AS last_used_at
        FROM insulin_doses
        WHERE user_id = :userId
        GROUP BY injection_site
        """
    )
    fun observeLastUsedBySiteAll(userId: String): Flow<List<SiteLastUsedTuple>>

    @Query(
        """
        SELECT COUNT(*) FROM glucose_readings
        WHERE user_id = :userId AND meter_mac_address = :mac AND meter_sequence_number = :seq
        """
    )
    suspend fun countBleReading(userId: String, mac: String, seq: Int): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLogEntry(entry: LogEntryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGlucoseReading(reading: GlucoseReadingEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInsulinDoses(doses: List<InsulinDoseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeals(meals: List<MealLogEntity>)

    @Query(
        """
        SELECT * FROM log_entries
        WHERE user_id = :userId AND ai_status IN ('PENDING_PARSE', 'NEEDS_CONFIRMATION')
        ORDER BY occurred_at DESC
        """
    )
    fun observePendingVoiceDrafts(userId: String): Flow<List<LogEntryEntity>>

    @Query(
        """
        SELECT * FROM log_entries
        WHERE user_id = :userId AND ai_status = 'PENDING_PARSE'
        ORDER BY occurred_at ASC
        """
    )
    suspend fun getPendingParseDrafts(userId: String): List<LogEntryEntity>

    @Query("UPDATE log_entries SET ai_status = :aiStatus, notes = :notes, updated_at = :updatedAt WHERE id = :entryId")
    suspend fun updateVoiceDraftStatus(entryId: String, aiStatus: String, notes: String?, updatedAt: Long)

    @Query("DELETE FROM log_entries WHERE id = :entryId")
    suspend fun deleteLogEntry(entryId: String)

    @Transaction
    suspend fun insertFullLogEntry(
        entry: LogEntryEntity,
        glucose: GlucoseReadingEntity?,
        doses: List<InsulinDoseEntity>,
        meals: List<MealLogEntity>
    ) {
        insertLogEntry(entry)
        if (glucose != null) insertGlucoseReading(glucose)
        if (doses.isNotEmpty()) insertInsulinDoses(doses)
        if (meals.isNotEmpty()) insertMeals(meals)
    }
}

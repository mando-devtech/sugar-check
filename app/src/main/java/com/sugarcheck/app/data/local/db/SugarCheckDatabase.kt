package com.sugarcheck.app.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sugarcheck.app.data.local.dao.InsulinDao
import com.sugarcheck.app.data.local.dao.LocationAndReminderDao
import com.sugarcheck.app.data.local.dao.LogDao
import com.sugarcheck.app.data.local.dao.UserDao
import com.sugarcheck.app.data.local.entity.GlucoseReadingEntity
import com.sugarcheck.app.data.local.entity.InsulinDoseEntity
import com.sugarcheck.app.data.local.entity.InsulinPenEntity
import com.sugarcheck.app.data.local.entity.LogEntryEntity
import com.sugarcheck.app.data.local.entity.MealLogEntity
import com.sugarcheck.app.data.local.entity.ReminderRuleEntity
import com.sugarcheck.app.data.local.entity.SavedLocationEntity
import com.sugarcheck.app.data.local.entity.UserEntity
import com.sugarcheck.app.data.local.entity.UserInsulinEntity
import com.sugarcheck.app.domain.model.ClinicalMetrics
import com.sugarcheck.app.domain.model.InjectionSite
import com.sugarcheck.app.domain.model.InsulinType

@Database(
    entities = [
        UserEntity::class,
        UserInsulinEntity::class,
        InsulinPenEntity::class,
        SavedLocationEntity::class,
        LogEntryEntity::class,
        GlucoseReadingEntity::class,
        InsulinDoseEntity::class,
        MealLogEntity::class,
        ReminderRuleEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class SugarCheckDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun insulinDao(): InsulinDao
    abstract fun locationAndReminderDao(): LocationAndReminderDao
    abstract fun logDao(): LogDao

    companion object {
        private const val DB_NAME = "sugar_check.db"

        @Volatile
        private var INSTANCE: SugarCheckDatabase? = null

        fun getInstance(context: Context): SugarCheckDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }

        private fun buildDatabase(context: Context): SugarCheckDatabase =
            Room.databaseBuilder(context, SugarCheckDatabase::class.java, DB_NAME)
                .addCallback(SeedCallback())
                // Never use fallbackToDestructiveMigration(): medical logs must always migrate safely.
                .build()
    }

    private class SeedCallback : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            val now = System.currentTimeMillis()
            val userId = ClinicalMetrics.DEFAULT_USER_ID
            val lantusSites = "${InjectionSite.ABDOMEN_LEFT.dbValue},${InjectionSite.ABDOMEN_RIGHT.dbValue}"
            val allSixSites = InjectionSite.entries.joinToString(",") { it.dbValue }

            db.execSQL(
                """
                INSERT OR IGNORE INTO users (
                    id, display_name, diabetes_type, glucose_unit,
                    target_low_red_below, target_green_min, target_green_max, target_orange_max,
                    notify_on_ble_reading, created_at, updated_at
                ) VALUES (
                    '$userId', 'Armando', 'TYPE_1', 'mg/dL',
                    70, 70, 180, 250,
                    1, $now, $now
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                INSERT OR IGNORE INTO user_insulins (
                    id, user_id, brand_name, generic_name, insulin_type,
                    default_units, default_shelf_life_days, allowed_sites_csv, is_active, created_at
                ) VALUES
                (
                    '${ClinicalMetrics.LANTUS_ID}', '$userId', 'Lantus', 'Glargina', '${InsulinType.BASAL.dbValue}',
                    30.0, 30, '$lantusSites', 1, $now
                ),
                (
                    '${ClinicalMetrics.HUMALOG_ID}', '$userId', 'Humalog', 'Lispro', '${InsulinType.RAPID.dbValue}',
                    NULL, 30, '$allSixSites', 1, $now
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                INSERT OR IGNORE INTO saved_locations (id, user_id, label, latitude, longitude, radius_meters, created_at)
                VALUES
                ('loc-casa', '$userId', 'Casa', NULL, NULL, 150, $now),
                ('loc-trabajo', '$userId', 'Trabajo', NULL, NULL, 150, $now),
                ('loc-gimnasio', '$userId', 'Gimnasio', NULL, NULL, 150, $now)
                """.trimIndent()
            )

            db.execSQL(
                """
                INSERT OR IGNORE INTO reminder_rules (
                    id, user_id, insulin_id, title, hour, minute,
                    days_of_week_mask, is_enabled, last_triggered_date, last_confirmed_at, snooze_until
                ) VALUES (
                    'rem-lantus-1900', '$userId', '${ClinicalMetrics.LANTUS_ID}',
                    'Insulina de base (Lantus)', 19, 0,
                    127, 1, NULL, NULL, NULL
                )
                """.trimIndent()
            )
        }
    }
}

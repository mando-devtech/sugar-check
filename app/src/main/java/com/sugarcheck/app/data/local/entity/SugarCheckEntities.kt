package com.sugarcheck.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "diabetes_type") val diabetesType: String,
    @ColumnInfo(name = "glucose_unit") val glucoseUnit: String,
    @ColumnInfo(name = "target_low_red_below") val targetLowRedBelow: Int,
    @ColumnInfo(name = "target_green_min") val targetGreenMin: Int,
    @ColumnInfo(name = "target_green_max") val targetGreenMax: Int,
    @ColumnInfo(name = "target_orange_max") val targetOrangeMax: Int,
    @ColumnInfo(name = "notify_on_ble_reading") val notifyOnBleReading: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "user_insulins",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["user_id", "is_active"])]
)
data class UserInsulinEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "brand_name") val brandName: String,
    @ColumnInfo(name = "generic_name") val genericName: String,
    @ColumnInfo(name = "insulin_type") val insulinType: String,
    @ColumnInfo(name = "default_units") val defaultUnits: Float?,
    @ColumnInfo(name = "default_shelf_life_days") val defaultShelfLifeDays: Int,
    @ColumnInfo(name = "allowed_sites_csv") val allowedSitesCsv: String,
    @ColumnInfo(name = "is_active") val isActive: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "insulin_pens",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = UserInsulinEntity::class,
            parentColumns = ["id"],
            childColumns = ["insulin_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["user_id", "insulin_id", "status"]),
        Index(value = ["insulin_id"])
    ]
)
data class InsulinPenEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "insulin_id") val insulinId: String,
    @ColumnInfo(name = "opened_at") val openedAt: Long,
    @ColumnInfo(name = "shelf_life_days") val shelfLifeDays: Int,
    @ColumnInfo(name = "expires_at") val expiresAt: Long,
    val status: String,
    @ColumnInfo(name = "alerted_7_days_at") val alerted7DaysAt: Long?,
    @ColumnInfo(name = "alerted_expiry_at") val alertedExpiryAt: Long?,
    val notes: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "saved_locations",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["user_id"])]
)
data class SavedLocationEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    val label: String,
    val latitude: Double?,
    val longitude: Double?,
    @ColumnInfo(name = "radius_meters") val radiusMeters: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "log_entries",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SavedLocationEntity::class,
            parentColumns = ["id"],
            childColumns = ["location_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["user_id", "occurred_at"]),
        Index(value = ["location_id"])
    ]
)
data class LogEntryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "occurred_at") val occurredAt: Long,
    @ColumnInfo(name = "entry_source") val entrySource: String,
    @ColumnInfo(name = "wake_up") val wakeUp: Boolean,
    @ColumnInfo(name = "sleep_quality") val sleepQuality: String?,
    @ColumnInfo(name = "exercise_phase") val exercisePhase: String?,
    @ColumnInfo(name = "exercise_notes") val exerciseNotes: String?,
    @ColumnInfo(name = "feeling_text") val feelingText: String?,
    @ColumnInfo(name = "mood_tags_csv") val moodTagsCsv: String?,
    @ColumnInfo(name = "location_id") val locationId: String?,
    @ColumnInfo(name = "location_label") val locationLabel: String?,
    val latitude: Double?,
    val longitude: Double?,
    @ColumnInfo(name = "raw_voice_transcript") val rawVoiceTranscript: String?,
    @ColumnInfo(name = "ai_status") val aiStatus: String,
    val notes: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "glucose_readings",
    foreignKeys = [
        ForeignKey(
            entity = LogEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["log_entry_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["log_entry_id"], unique = true),
        Index(value = ["user_id", "measured_at"]),
        Index(value = ["user_id", "meter_mac_address", "meter_sequence_number"], unique = true)
    ]
)
data class GlucoseReadingEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "log_entry_id") val logEntryId: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "value_mg_dl") val valueMgDl: Int,
    @ColumnInfo(name = "measured_at") val measuredAt: Long,
    @ColumnInfo(name = "range_zone") val rangeZone: String,
    @ColumnInfo(name = "meter_device_name") val meterDeviceName: String?,
    @ColumnInfo(name = "meter_mac_address") val meterMacAddress: String?,
    @ColumnInfo(name = "meter_sequence_number") val meterSequenceNumber: Int?,
    @ColumnInfo(name = "is_ble_synced") val isBleSynced: Boolean
)

@Entity(
    tableName = "insulin_doses",
    foreignKeys = [
        ForeignKey(
            entity = LogEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["log_entry_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = UserInsulinEntity::class,
            parentColumns = ["id"],
            childColumns = ["insulin_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = InsulinPenEntity::class,
            parentColumns = ["id"],
            childColumns = ["pen_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["log_entry_id"]),
        Index(value = ["user_id", "administered_at"]),
        Index(value = ["user_id", "injection_site", "administered_at"]),
        Index(value = ["insulin_id"]),
        Index(value = ["pen_id"])
    ]
)
data class InsulinDoseEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "log_entry_id") val logEntryId: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "insulin_id") val insulinId: String,
    @ColumnInfo(name = "pen_id") val penId: String?,
    val units: Float,
    @ColumnInfo(name = "meal_relation") val mealRelation: String,
    @ColumnInfo(name = "injection_site") val injectionSite: String,
    @ColumnInfo(name = "administered_at") val administeredAt: Long
)

@Entity(
    tableName = "meal_logs",
    foreignKeys = [
        ForeignKey(
            entity = LogEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["log_entry_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["log_entry_id"]),
        Index(value = ["user_id"])
    ]
)
data class MealLogEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "log_entry_id") val logEntryId: String,
    @ColumnInfo(name = "user_id") val userId: String,
    val description: String,
    @ColumnInfo(name = "carbs_min_g") val carbsMinG: Int?,
    @ColumnInfo(name = "carbs_max_g") val carbsMaxG: Int?,
    @ColumnInfo(name = "carbs_confirmed_g") val carbsConfirmedG: Int?,
    @ColumnInfo(name = "carbs_breakdown_json") val carbsBreakdownJson: String?,
    @ColumnInfo(name = "is_ai_estimated") val isAiEstimated: Boolean
)

@Entity(
    tableName = "reminder_rules",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = UserInsulinEntity::class,
            parentColumns = ["id"],
            childColumns = ["insulin_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["user_id", "is_enabled"]),
        Index(value = ["insulin_id"])
    ]
)
data class ReminderRuleEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "insulin_id") val insulinId: String?,
    val title: String,
    val hour: Int,
    val minute: Int,
    @ColumnInfo(name = "days_of_week_mask") val daysOfWeekMask: Int,
    @ColumnInfo(name = "is_enabled") val isEnabled: Boolean,
    @ColumnInfo(name = "last_triggered_date") val lastTriggeredDate: String?,
    @ColumnInfo(name = "last_confirmed_at") val lastConfirmedAt: Long?,
    @ColumnInfo(name = "snooze_until") val snoozeUntil: Long?
)

data class LogEntryWithDetails(
    @Embedded val entry: LogEntryEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "log_entry_id"
    )
    val glucose: GlucoseReadingEntity?,
    @Relation(
        parentColumn = "id",
        entityColumn = "log_entry_id"
    )
    val doses: List<InsulinDoseEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "log_entry_id"
    )
    val meals: List<MealLogEntity>
)

data class SiteLastUsedTuple(
    @ColumnInfo(name = "injection_site") val injectionSite: String,
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long
)

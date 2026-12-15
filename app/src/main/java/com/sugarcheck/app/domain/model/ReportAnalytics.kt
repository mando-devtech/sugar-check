package com.sugarcheck.app.domain.model

import com.sugarcheck.app.data.local.entity.LogEntryWithDetails
import com.sugarcheck.app.data.local.entity.UserEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

enum class ReportPeriod(val label: String, val days: Long?) {
    LAST_7("7 días", 7L),
    LAST_14("14 días", 14L),
    LAST_30("30 días", 30L),
    LAST_90("90 días", 90L),
    CUSTOM("Personalizado", null)
}

enum class ExerciseFilter(val label: String) {
    ALL("Todos"),
    ANY_EXERCISE("Con ejercicio"),
    GOING("Voy a hacer"),
    BEFORE("Antes"),
    AFTER("Después")
}

enum class SleepFilter(val label: String) {
    ALL("Todos"),
    GOOD("Dormí bien"),
    BAD("Dormí mal")
}

data class ReportFilter(
    val period: ReportPeriod = ReportPeriod.LAST_7,
    val customStartDate: LocalDate = LocalDate.now().minusDays(6),
    val customEndDate: LocalDate = LocalDate.now(),
    val insulinId: String? = null,
    val exerciseFilter: ExerciseFilter = ExerciseFilter.ALL,
    val sleepFilter: SleepFilter = SleepFilter.ALL,
    val moodOrNoteQuery: String = ""
)

data class ReportSummary(
    val totalEntries: Int = 0,
    val readingsCount: Int = 0,
    val averageMgDl: Int? = null,
    val minMgDl: Int? = null,
    val maxMgDl: Int? = null,
    val pctLowRed: Int = 0,
    val pctInRangeGreen: Int = 0,
    val pctElevatedOrange: Int = 0,
    val pctHighRed: Int = 0,
    val estimatedHbA1c: Double? = null,
    val avgDailyLantusUnits: Float = 0f,
    val avgDailyHumalogUnits: Float = 0f,
    val periodDaysCount: Int = 7
)

object ReportAnalytics {

    fun resolveDateRange(
        filter: ReportFilter,
        today: LocalDate = LocalDate.now()
    ): Pair<LocalDate, LocalDate> {
        val days = filter.period.days
        return if (days != null) {
            today.minusDays((days - 1).coerceAtLeast(0)) to today
        } else {
            val start = minOf(filter.customStartDate, filter.customEndDate)
            val end = maxOf(filter.customStartDate, filter.customEndDate)
            start to end
        }
    }

    fun resolveEpochBounds(
        filter: ReportFilter,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long, Long> {
        val (startDate, endDate) = resolveDateRange(filter, today)
        val startMs = startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMs = endDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return startMs to endMs
    }

    fun filterEntries(
        entries: List<LogEntryWithDetails>,
        filter: ReportFilter
    ): List<LogEntryWithDetails> {
        val query = filter.moodOrNoteQuery.trim().lowercase()
        return entries.filter { item ->
            val entry = item.entry
            if (entry.aiStatus == AiSyncStatus.PENDING_PARSE.dbValue ||
                entry.aiStatus == AiSyncStatus.NEEDS_CONFIRMATION.dbValue
            ) {
                return@filter false
            }

            if (filter.insulinId != null) {
                val hasInsulin = item.doses.any { it.insulinId == filter.insulinId }
                if (!hasInsulin) return@filter false
            }

            val exMatches = when (filter.exerciseFilter) {
                ExerciseFilter.ALL -> true
                ExerciseFilter.ANY_EXERCISE -> entry.exercisePhase != null || !entry.exerciseNotes.isNullOrBlank()
                ExerciseFilter.GOING -> entry.exercisePhase == ExercisePhase.GOING.dbValue
                ExerciseFilter.BEFORE -> entry.exercisePhase == ExercisePhase.BEFORE.dbValue
                ExerciseFilter.AFTER -> entry.exercisePhase == ExercisePhase.AFTER.dbValue
            }
            if (!exMatches) return@filter false

            val sleepMatches = when (filter.sleepFilter) {
                SleepFilter.ALL -> true
                SleepFilter.GOOD -> entry.sleepQuality == SleepQuality.GOOD.dbValue
                SleepFilter.BAD -> entry.sleepQuality == SleepQuality.BAD.dbValue
            }
            if (!sleepMatches) return@filter false

            if (query.isNotEmpty()) {
                val haystack = buildString {
                    append(entry.feelingText.orEmpty()).append(' ')
                    append(entry.moodTagsCsv.orEmpty()).append(' ')
                    append(entry.notes.orEmpty()).append(' ')
                    append(entry.exerciseNotes.orEmpty()).append(' ')
                    append(entry.locationLabel.orEmpty()).append(' ')
                    item.meals.forEach { append(it.description).append(' ') }
                }.lowercase()
                if (!haystack.contains(query)) return@filter false
            }

            true
        }
    }

    fun computeSummary(
        filteredEntries: List<LogEntryWithDetails>,
        startDate: LocalDate,
        endDate: LocalDate,
        user: UserEntity? = null
    ): ReportSummary {
        val lowRed = user?.targetLowRedBelow ?: 70
        val greenMax = user?.targetGreenMax ?: 180
        val orangeMax = user?.targetOrangeMax ?: 250

        val glucoseValues = filteredEntries.mapNotNull { it.glucose?.valueMgDl }
        val readingsCount = glucoseValues.size

        var lowCount = 0
        var greenCount = 0
        var orangeCount = 0
        var highCount = 0
        for (v in glucoseValues) {
            when (ClinicalMetrics.classifyGlucose(v, lowRed, greenMax, orangeMax)) {
                GlucoseRangeZone.LOW_RED -> lowCount++
                GlucoseRangeZone.IN_RANGE_GREEN -> greenCount++
                GlucoseRangeZone.ELEVATED_ORANGE -> orangeCount++
                GlucoseRangeZone.HIGH_RED -> highCount++
            }
        }

        val periodDays = (ChronoUnit.DAYS.between(startDate, endDate).toInt() + 1).coerceAtLeast(1)
        val allDoses = filteredEntries.flatMap { it.doses }
        val totalLantus = allDoses.filter { it.insulinId == ClinicalMetrics.LANTUS_ID }.sumOf { it.units.toDouble() }
        val totalHumalog = allDoses.filter { it.insulinId == ClinicalMetrics.HUMALOG_ID }.sumOf { it.units.toDouble() }

        return ReportSummary(
            totalEntries = filteredEntries.size,
            readingsCount = readingsCount,
            averageMgDl = if (readingsCount > 0) glucoseValues.average().roundToInt() else null,
            minMgDl = glucoseValues.minOrNull(),
            maxMgDl = glucoseValues.maxOrNull(),
            pctLowRed = if (readingsCount > 0) ((lowCount * 100.0) / readingsCount).roundToInt() else 0,
            pctInRangeGreen = if (readingsCount > 0) ((greenCount * 100.0) / readingsCount).roundToInt() else 0,
            pctElevatedOrange = if (readingsCount > 0) ((orangeCount * 100.0) / readingsCount).roundToInt() else 0,
            pctHighRed = if (readingsCount > 0) ((highCount * 100.0) / readingsCount).roundToInt() else 0,
            estimatedHbA1c = ClinicalMetrics.estimateHbA1c(glucoseValues),
            avgDailyLantusUnits = ((totalLantus / periodDays) * 10.0).roundToInt() / 10f,
            avgDailyHumalogUnits = ((totalHumalog / periodDays) * 10.0).roundToInt() / 10f,
            periodDaysCount = periodDays
        )
    }

    fun formatAppliedFilters(filter: ReportFilter, insulinsById: Map<String, String>): String {
        val parts = mutableListOf<String>()
        filter.insulinId?.let { id ->
            parts += "Insulina: ${insulinsById[id] ?: id}"
        }
        if (filter.exerciseFilter != ExerciseFilter.ALL) {
            parts += "Ejercicio: ${filter.exerciseFilter.label}"
        }
        if (filter.sleepFilter != SleepFilter.ALL) {
            parts += "Sueño: ${filter.sleepFilter.label}"
        }
        if (filter.moodOrNoteQuery.isNotBlank()) {
            parts += "Texto: \"${filter.moodOrNoteQuery.trim()}\""
        }
        return if (parts.isEmpty()) "Sin filtros adicionales" else parts.joinToString(" · ")
    }

    fun describeContext(item: LogEntryWithDetails, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val e = item.entry
        val tags = mutableListOf<String>()
        if (e.wakeUp) tags += "Al despertar"
        SleepQuality.fromDb(e.sleepQuality)?.let { tags += it.label }
        ExercisePhase.fromDb(e.exercisePhase)?.let { phase ->
            val extra = e.exerciseNotes?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
            tags += "${phase.label}$extra"
        } ?: e.exerciseNotes?.takeIf { it.isNotBlank() }?.let { tags += "Ejercicio: $it" }
        e.feelingText?.takeIf { it.isNotBlank() }?.let { tags += it }
        e.locationLabel?.takeIf { it.isNotBlank() }?.let { tags += "Lugar: $it" }
        e.notes?.takeIf { it.isNotBlank() }?.let { tags += it }
        return tags.joinToString(" · ")
    }

    fun formatEntryTimestamp(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): Pair<String, String> {
        val zdt = Instant.ofEpochMilli(epochMs).atZone(zoneId)
        val dateStr = String.format("%04d-%02d-%02d", zdt.year, zdt.monthValue, zdt.dayOfMonth)
        val timeStr = String.format("%02d:%02d", zdt.hour, zdt.minute)
        return dateStr to timeStr
    }
}

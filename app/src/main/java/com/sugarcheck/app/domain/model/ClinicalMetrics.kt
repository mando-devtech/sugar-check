package com.sugarcheck.app.domain.model

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class PenAlertType {
    NONE,
    SEVEN_DAYS_WARNING,
    EXPIRED_TODAY
}

/**
 * Pure clinical helpers (logging & wellness only — never calculates or recommends insulin doses).
 */
object ClinicalMetrics {
    const val MIN_READINGS_FOR_EHBA1C = 14
    const val DEFAULT_USER_ID = "armando-local-user"
    const val LANTUS_ID = "insulin-lantus"
    const val HUMALOG_ID = "insulin-humalog"
    private const val DAY_MS = 86_400_000L

    fun classifyGlucose(
        valueMgDl: Int,
        lowRedBelow: Int = 70,
        greenMax: Int = 180,
        orangeMax: Int = 250
    ): GlucoseRangeZone = when {
        valueMgDl < lowRedBelow -> GlucoseRangeZone.LOW_RED
        valueMgDl <= greenMax -> GlucoseRangeZone.IN_RANGE_GREEN
        valueMgDl <= orangeMax -> GlucoseRangeZone.ELEVATED_ORANGE
        else -> GlucoseRangeZone.HIGH_RED
    }

    /**
     * ADAG formula: eHbA1c (%) = (meanGlucoseMgDl + 46.7) / 28.7.
     * Returns null until sufficient readings are available to avoid misleading single-day noise.
     */
    fun estimateHbA1c(
        glucoseValuesMgDl: List<Int>,
        minReadings: Int = MIN_READINGS_FOR_EHBA1C
    ): Double? {
        if (glucoseValuesMgDl.size < minReadings) return null
        val average = glucoseValuesMgDl.average()
        val raw = (average + 46.7) / 28.7
        return (raw * 10.0).roundToInt() / 10.0
    }

    /**
     * Picks the least-recently-used allowed injection site to avoid lipohypertrophy.
     */
    fun suggestNextSite(
        allowedSites: List<InjectionSite>,
        lastUsedEpochBySite: Map<InjectionSite, Long>
    ): InjectionSite? {
        if (allowedSites.isEmpty()) return null
        return allowedSites.minByOrNull { site -> lastUsedEpochBySite[site] ?: Long.MIN_VALUE }
    }

    /**
     * Evaluates whether an active insulin pen needs a -7 day preventive alert or expiry alert.
     */
    fun evaluatePenAlert(
        expiresAtEpochMs: Long,
        alerted7DaysAt: Long?,
        alertedExpiryAt: Long?,
        nowEpochMs: Long = System.currentTimeMillis()
    ): PenAlertType {
        if (nowEpochMs >= expiresAtEpochMs) {
            return if (alertedExpiryAt == null) PenAlertType.EXPIRED_TODAY else PenAlertType.NONE
        }
        val remainingMs = expiresAtEpochMs - nowEpochMs
        val daysLeft = ceil(remainingMs.toDouble() / DAY_MS).toInt()
        if (daysLeft <= 7 && alerted7DaysAt == null) {
            return PenAlertType.SEVEN_DAYS_WARNING
        }
        return PenAlertType.NONE
    }

    /**
     * Computes the next trigger timestamp in epoch ms for a daily/weekly bitmask reminder rule.
     * Bit 0 = Monday .. Bit 6 = Sunday (ISO DayOfWeek value - 1).
     */
    fun computeNextTriggerEpochMs(
        hour: Int,
        minute: Int,
        daysOfWeekMask: Int = 127,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val effectiveMask = if (daysOfWeekMask and 127 == 0) 127 else daysOfWeekMask
        val nowZdt = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId)
        for (dayOffset in 0..7) {
            val candidate = nowZdt.toLocalDate()
                .plusDays(dayOffset.toLong())
                .atTime(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
                .atZone(zoneId)
            val bit = 1 shl (candidate.dayOfWeek.value - 1)
            val isAllowedDay = (effectiveMask and bit) != 0
            if (isAllowedDay && candidate.toInstant().toEpochMilli() > nowEpochMs + 1_000L) {
                return candidate.toInstant().toEpochMilli()
            }
        }
        return nowZdt.plusDays(1)
            .toLocalDate()
            .atTime(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
    }
}

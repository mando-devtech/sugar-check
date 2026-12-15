package com.sugarcheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ClinicalMetricsTest {

    @Test
    fun classifyGlucose_respectsClinicalThresholds() {
        assertEquals(GlucoseRangeZone.LOW_RED, ClinicalMetrics.classifyGlucose(69))
        assertEquals(GlucoseRangeZone.IN_RANGE_GREEN, ClinicalMetrics.classifyGlucose(70))
        assertEquals(GlucoseRangeZone.IN_RANGE_GREEN, ClinicalMetrics.classifyGlucose(180))
        assertEquals(GlucoseRangeZone.ELEVATED_ORANGE, ClinicalMetrics.classifyGlucose(181))
        assertEquals(GlucoseRangeZone.ELEVATED_ORANGE, ClinicalMetrics.classifyGlucose(250))
        assertEquals(GlucoseRangeZone.HIGH_RED, ClinicalMetrics.classifyGlucose(251))
    }

    @Test
    fun estimateHbA1c_requiresMinimumReadingsAndUsesAdagFormula() {
        assertNull(ClinicalMetrics.estimateHbA1c(List(13) { 120 }))
        // (140 + 46.7) / 28.7 = 6.505 -> 6.5
        assertEquals(6.5, ClinicalMetrics.estimateHbA1c(List(14) { 140 })!!, 0.01)
    }

    @Test
    fun suggestNextSite_picksUnusedOrOldestAllowedSite() {
        val allowed = listOf(InjectionSite.ABDOMEN_LEFT, InjectionSite.ABDOMEN_RIGHT)
        val suggestionNeverUsed = ClinicalMetrics.suggestNextSite(
            allowedSites = allowed,
            lastUsedEpochBySite = mapOf(InjectionSite.ABDOMEN_LEFT to 1_000L)
        )
        assertEquals(InjectionSite.ABDOMEN_RIGHT, suggestionNeverUsed)

        val suggestionOldest = ClinicalMetrics.suggestNextSite(
            allowedSites = allowed,
            lastUsedEpochBySite = mapOf(
                InjectionSite.ABDOMEN_LEFT to 2_000L,
                InjectionSite.ABDOMEN_RIGHT to 1_000L
            )
        )
        assertEquals(InjectionSite.ABDOMEN_RIGHT, suggestionOldest)
    }

    @Test
    fun evaluatePenAlert_handlesPreExpiryAndExpiryWithoutDuplicates() {
        val dayMs = 86_400_000L
        val now = 1_700_000_000_000L

        assertEquals(
            PenAlertType.NONE,
            ClinicalMetrics.evaluatePenAlert(expiresAtEpochMs = now + 8 * dayMs, alerted7DaysAt = null, alertedExpiryAt = null, nowEpochMs = now)
        )
        assertEquals(
            PenAlertType.SEVEN_DAYS_WARNING,
            ClinicalMetrics.evaluatePenAlert(expiresAtEpochMs = now + 7 * dayMs, alerted7DaysAt = null, alertedExpiryAt = null, nowEpochMs = now)
        )
        assertEquals(
            PenAlertType.NONE,
            ClinicalMetrics.evaluatePenAlert(expiresAtEpochMs = now + 5 * dayMs, alerted7DaysAt = now - dayMs, alertedExpiryAt = null, nowEpochMs = now)
        )
        assertEquals(
            PenAlertType.EXPIRED_TODAY,
            ClinicalMetrics.evaluatePenAlert(expiresAtEpochMs = now, alerted7DaysAt = now - 7 * dayMs, alertedExpiryAt = null, nowEpochMs = now)
        )
        assertEquals(
            PenAlertType.NONE,
            ClinicalMetrics.evaluatePenAlert(expiresAtEpochMs = now - dayMs, alerted7DaysAt = now - 8 * dayMs, alertedExpiryAt = now - dayMs, nowEpochMs = now)
        )
    }

    @Test
    fun computeNextTriggerEpochMs_rollsOverWhenPastAndRespectsDayMask() {
        val zone = ZoneId.of("America/Mexico_City")
        // 2026-12-14 is Monday (bit 0)
        val monday1000 = ZonedDateTime.of(2026, 12, 14, 10, 0, 0, 0, zone).toInstant().toEpochMilli()

        // Future today at 19:00
        val sameDay1900 = ZonedDateTime.of(2026, 12, 14, 19, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(
            sameDay1900,
            ClinicalMetrics.computeNextTriggerEpochMs(hour = 19, minute = 0, daysOfWeekMask = 127, nowEpochMs = monday1000, zoneId = zone)
        )

        // Past today (08:00) rolls to tomorrow Tuesday 08:00
        val tuesday0800 = ZonedDateTime.of(2026, 12, 15, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(
            tuesday0800,
            ClinicalMetrics.computeNextTriggerEpochMs(hour = 8, minute = 0, daysOfWeekMask = 127, nowEpochMs = monday1000, zoneId = zone)
        )

        // Mask allowing only Wednesday (bit 2 = 4) picks 2026-12-16 19:00
        val wednesday1900 = ZonedDateTime.of(2026, 12, 16, 19, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(
            wednesday1900,
            ClinicalMetrics.computeNextTriggerEpochMs(hour = 19, minute = 0, daysOfWeekMask = 4, nowEpochMs = monday1000, zoneId = zone)
        )
    }
}

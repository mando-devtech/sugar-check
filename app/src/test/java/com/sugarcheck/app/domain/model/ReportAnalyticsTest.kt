package com.sugarcheck.app.domain.model

import com.sugarcheck.app.data.export.ReportExporter
import com.sugarcheck.app.data.local.entity.GlucoseReadingEntity
import com.sugarcheck.app.data.local.entity.InsulinDoseEntity
import com.sugarcheck.app.data.local.entity.LogEntryEntity
import com.sugarcheck.app.data.local.entity.LogEntryWithDetails
import com.sugarcheck.app.data.local.entity.MealLogEntity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ReportAnalyticsTest {

    private val zone = ZoneId.of("America/Mexico_City")
    private val insulinsById = mapOf(
        ClinicalMetrics.LANTUS_ID to "Lantus",
        ClinicalMetrics.HUMALOG_ID to "Humalog"
    )

    private fun sampleEntry(
        id: String,
        hour: Int,
        glucoseMgDl: Int? = null,
        insulinId: String? = null,
        units: Float = 0f,
        sleepQuality: SleepQuality? = null,
        exercisePhase: ExercisePhase? = null,
        feelingText: String? = null,
        mealDescription: String? = null,
        aiStatus: AiSyncStatus = AiSyncStatus.CONFIRMED
    ): LogEntryWithDetails {
        val ts = ZonedDateTime.of(2026, 12, 14, hour, 0, 0, 0, zone).toInstant().toEpochMilli()
        val entry = LogEntryEntity(
            id = id,
            userId = ClinicalMetrics.DEFAULT_USER_ID,
            occurredAt = ts,
            entrySource = EntrySource.MANUAL.dbValue,
            wakeUp = false,
            sleepQuality = sleepQuality?.dbValue,
            exercisePhase = exercisePhase?.dbValue,
            exerciseNotes = null,
            feelingText = feelingText,
            moodTagsCsv = null,
            locationId = null,
            locationLabel = null,
            latitude = null,
            longitude = null,
            rawVoiceTranscript = null,
            aiStatus = aiStatus.dbValue,
            notes = null,
            createdAt = ts,
            updatedAt = ts
        )
        val glucose = glucoseMgDl?.let {
            GlucoseReadingEntity(
                id = "g-$id",
                logEntryId = id,
                userId = ClinicalMetrics.DEFAULT_USER_ID,
                valueMgDl = it,
                measuredAt = ts,
                rangeZone = ClinicalMetrics.classifyGlucose(it).dbValue,
                meterDeviceName = null,
                meterMacAddress = null,
                meterSequenceNumber = null,
                isBleSynced = false
            )
        }
        val doses = if (insulinId != null) {
            listOf(
                InsulinDoseEntity(
                    id = "d-$id",
                    logEntryId = id,
                    userId = ClinicalMetrics.DEFAULT_USER_ID,
                    insulinId = insulinId,
                    penId = null,
                    units = units,
                    mealRelation = MealRelation.BEFORE_MEAL.dbValue,
                    injectionSite = InjectionSite.ABDOMEN_LEFT.dbValue,
                    administeredAt = ts
                )
            )
        } else {
            emptyList()
        }
        val meals = if (mealDescription != null) {
            listOf(
                MealLogEntity(
                    id = "m-$id",
                    logEntryId = id,
                    userId = ClinicalMetrics.DEFAULT_USER_ID,
                    description = mealDescription,
                    carbsMinG = 30,
                    carbsMaxG = 40,
                    carbsConfirmedG = 35,
                    carbsBreakdownJson = null,
                    isAiEstimated = false
                )
            )
        } else {
            emptyList()
        }
        return LogEntryWithDetails(entry = entry, glucose = glucose, doses = doses, meals = meals)
    }

    @Test
    fun filterEntries_excludesPendingDraftsAndAppliesClinicalFilters() {
        val e1 = sampleEntry(
            id = "e1",
            hour = 8,
            glucoseMgDl = 110,
            insulinId = ClinicalMetrics.HUMALOG_ID,
            units = 6f,
            sleepQuality = SleepQuality.BAD,
            exercisePhase = ExercisePhase.BEFORE,
            feelingText = "Cansado"
        )
        val e2 = sampleEntry(
            id = "e2",
            hour = 19,
            glucoseMgDl = 140,
            insulinId = ClinicalMetrics.LANTUS_ID,
            units = 30f,
            sleepQuality = SleepQuality.GOOD
        )
        val ePending = sampleEntry(
            id = "e3",
            hour = 20,
            glucoseMgDl = 200,
            aiStatus = AiSyncStatus.PENDING_PARSE
        )

        val allConfirmed = ReportAnalytics.filterEntries(listOf(e1, e2, ePending), ReportFilter())
        assertEquals(2, allConfirmed.size)

        val onlyBadSleepAndExercise = ReportAnalytics.filterEntries(
            listOf(e1, e2, ePending),
            ReportFilter(
                sleepFilter = SleepFilter.BAD,
                exerciseFilter = ExerciseFilter.BEFORE,
                moodOrNoteQuery = "cansado"
            )
        )
        assertEquals(listOf("e1"), onlyBadSleepAndExercise.map { it.entry.id })

        val onlyLantus = ReportAnalytics.filterEntries(
            listOf(e1, e2, ePending),
            ReportFilter(insulinId = ClinicalMetrics.LANTUS_ID)
        )
        assertEquals(listOf("e2"), onlyLantus.map { it.entry.id })
    }

    @Test
    fun computeSummary_calculatesRangePercentagesAndInsulinDailyAverages() {
        val entries = listOf(
            sampleEntry("1", hour = 7, glucoseMgDl = 60, insulinId = ClinicalMetrics.HUMALOG_ID, units = 4f),
            sampleEntry("2", hour = 10, glucoseMgDl = 120, insulinId = ClinicalMetrics.HUMALOG_ID, units = 6f),
            sampleEntry("3", hour = 14, glucoseMgDl = 200),
            sampleEntry("4", hour = 19, glucoseMgDl = 280, insulinId = ClinicalMetrics.LANTUS_ID, units = 30f)
        )

        val start = LocalDate.of(2026, 12, 13)
        val end = LocalDate.of(2026, 12, 14) // 2 days
        val summary = ReportAnalytics.computeSummary(entries, start, end)

        assertEquals(4, summary.totalEntries)
        assertEquals(4, summary.readingsCount)
        assertEquals(165, summary.averageMgDl)
        assertEquals(60, summary.minMgDl)
        assertEquals(280, summary.maxMgDl)
        assertEquals(25, summary.pctLowRed)
        assertEquals(25, summary.pctInRangeGreen)
        assertEquals(25, summary.pctElevatedOrange)
        assertEquals(25, summary.pctHighRed)
        assertEquals(15f, summary.avgDailyLantusUnits, 0.01f)
        assertEquals(5f, summary.avgDailyHumalogUnits, 0.01f)
    }

    @Test
    fun exporter_buildsValidEscapedCsvAndStructuredJson() {
        val entries = listOf(
            sampleEntry(
                id = "e1",
                hour = 13,
                glucoseMgDl = 152,
                insulinId = ClinicalMetrics.HUMALOG_ID,
                units = 6f,
                mealDescription = "Tacos, arroz y \"salsa\"",
                feelingText = "Tranquilo"
            )
        )

        val csv = ReportExporter.buildCsvString(entries, insulinsById, zone)
        assertTrue(csv.startsWith("Fecha,Hora,Glucosa_mg_dL,Zona,"))
        assertTrue(csv.contains("\"Tacos, arroz y \"\"salsa\"\"\""))
        assertTrue(csv.contains(",152,En rango,Humalog,6,"))

        val filter = ReportFilter(period = ReportPeriod.LAST_7)
        val start = LocalDate.of(2026, 12, 8)
        val end = LocalDate.of(2026, 12, 14)
        val summary = ReportAnalytics.computeSummary(entries, start, end)
        val jsonStr = ReportExporter.buildJsonString(
            user = null,
            summary = summary,
            filter = filter,
            startDate = start,
            endDate = end,
            activePens = emptyList(),
            entries = entries,
            insulinsById = insulinsById,
            zoneId = zone
        )
        val json = JSONObject(jsonStr)
        assertEquals("Sugar Check", json.getString("app"))
        assertEquals(1, json.getJSONObject("summary").getInt("readingsCount"))
        assertEquals(152, json.getJSONObject("summary").getInt("averageMgDl"))
        assertEquals(1, json.getJSONArray("entries").length())
    }
}

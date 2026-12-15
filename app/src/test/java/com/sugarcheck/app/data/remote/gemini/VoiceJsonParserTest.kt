package com.sugarcheck.app.data.remote.gemini

import com.sugarcheck.app.domain.model.ExercisePhase
import com.sugarcheck.app.domain.model.InjectionSite
import com.sugarcheck.app.domain.model.MealRelation
import com.sugarcheck.app.domain.model.SleepQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceJsonParserTest {

    @Test
    fun parse_decodesFullCompoundVoicePayload() {
        val raw = """
            ```json
            {
              "occurredAtOffsetMinutes": -15,
              "occurredAtExplicitIso": null,
              "glucoseMgDl": 118,
              "insulinDoses": [
                {
                  "brand": "HUMALOG",
                  "units": 6.0,
                  "mealRelation": "BEFORE_MEAL",
                  "injectionSite": "ABDOMEN_LEFT"
                }
              ],
              "openedPen": { "brand": "LANTUS", "daysAgo": 0 },
              "meal": {
                "description": "2 huevos revueltos con 2 tortillas de maíz",
                "carbsMinG": 24,
                "carbsMaxG": 28,
                "breakdown": [
                  { "item": "2 huevos revueltos", "minG": 0, "maxG": 1 },
                  { "item": "2 tortillas de maíz", "minG": 24, "maxG": 27 }
                ]
              },
              "sleep": { "wakeUp": true, "quality": "GOOD" },
              "exercise": { "phase": "BEFORE", "notes": "Caminata" },
              "wellbeing": { "feelingText": "Con energía", "moodTags": ["ENERGIA"] },
              "locationHint": "Casa",
              "ambiguities": [],
              "needsClarificationFields": []
            }
            ```
        """.trimIndent()

        val parsed = VoiceJsonParser.parse(raw)
        assertNotNull(parsed)
        assertEquals(-15, parsed!!.occurredAtOffsetMinutes)
        assertEquals(118, parsed.glucoseMgDl)
        assertEquals(1, parsed.insulinDoses.size)
        assertEquals("HUMALOG", parsed.insulinDoses[0].brand)
        assertEquals(6.0f, parsed.insulinDoses[0].units!!, 0.01f)
        assertEquals(MealRelation.BEFORE_MEAL, parsed.insulinDoses[0].mealRelation)
        assertEquals(InjectionSite.ABDOMEN_LEFT, parsed.insulinDoses[0].injectionSite)
        assertEquals("LANTUS", parsed.openedPen?.brand)
        assertEquals(24, parsed.meal?.carbsMinG)
        assertEquals(28, parsed.meal?.carbsMaxG)
        assertEquals(2, parsed.meal?.breakdown?.size)
        assertTrue(parsed.sleep.wakeUp)
        assertEquals(SleepQuality.GOOD, parsed.sleep.quality)
        assertEquals(ExercisePhase.BEFORE, parsed.exercise.phase)
        assertEquals("Casa", parsed.locationHint)
    }

    @Test
    fun toJsonAndBack_roundTripsCleanly() {
        val original = VoiceExtractionResult(
            occurredAtOffsetMinutes = -20,
            occurredAtExplicitIso = null,
            glucoseMgDl = null,
            insulinDoses = listOf(
                ExtractedInsulinDose("UNKNOWN", 5f, MealRelation.NONE, null)
            ),
            openedPen = null,
            meal = null,
            sleep = ExtractedSleep(false, null),
            exercise = ExtractedExercise(null, null),
            wellbeing = ExtractedWellbeing("Cansado", listOf("CANSANCIO")),
            locationHint = "Trabajo",
            ambiguities = listOf("No se mencionó marca ni sitio de inyección"),
            needsClarificationFields = listOf("insulin_brand", "injection_site")
        )

        val roundTrip = VoiceJsonParser.parse(original.toJsonString())
        assertNotNull(roundTrip)
        assertEquals("UNKNOWN", roundTrip!!.insulinDoses[0].brand)
        assertEquals(5f, roundTrip.insulinDoses[0].units!!, 0.01f)
        assertEquals(listOf("insulin_brand", "injection_site"), roundTrip.needsClarificationFields)
        assertEquals("Cansado", roundTrip.wellbeing.feelingText)
    }

    @Test
    fun resolveOccurredAtEpochMs_appliesRelativeMinutes() {
        val base = 1_700_000_000_000L
        val res = VoiceJsonParser.parse(
            """{"occurredAtOffsetMinutes": -15, "insulinDoses": [], "sleep": {"wakeUp": false}, "exercise": {}, "wellbeing": {}, "ambiguities": [], "needsClarificationFields": []}"""
        )!!
        assertEquals(base - 15 * 60_000L, res.resolveOccurredAtEpochMs(base))
    }
}

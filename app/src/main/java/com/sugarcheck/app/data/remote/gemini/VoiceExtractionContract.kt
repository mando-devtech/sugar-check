package com.sugarcheck.app.data.remote.gemini

import com.sugarcheck.app.domain.model.ExercisePhase
import com.sugarcheck.app.domain.model.InjectionSite
import com.sugarcheck.app.domain.model.MealRelation
import com.sugarcheck.app.domain.model.SleepQuality
import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime
import java.time.ZoneId

data class ExtractedInsulinDose(
    val brand: String, // "LANTUS" | "HUMALOG" | "UNKNOWN"
    val units: Float?,
    val mealRelation: MealRelation,
    val injectionSite: InjectionSite?
)

data class ExtractedOpenedPen(
    val brand: String, // "LANTUS" | "HUMALOG"
    val daysAgo: Int
)

data class CarbBreakdownItem(
    val item: String,
    val minG: Int,
    val maxG: Int
)

data class ExtractedMeal(
    val description: String,
    val carbsMinG: Int?,
    val carbsMaxG: Int?,
    val breakdown: List<CarbBreakdownItem>
)

data class ExtractedSleep(
    val wakeUp: Boolean,
    val quality: SleepQuality?
)

data class ExtractedExercise(
    val phase: ExercisePhase?,
    val notes: String?
)

data class ExtractedWellbeing(
    val feelingText: String?,
    val moodTags: List<String>
)

data class VoiceExtractionResult(
    val occurredAtOffsetMinutes: Int?,
    val occurredAtExplicitIso: String?,
    val glucoseMgDl: Int?,
    val insulinDoses: List<ExtractedInsulinDose>,
    val openedPen: ExtractedOpenedPen?,
    val meal: ExtractedMeal?,
    val sleep: ExtractedSleep,
    val exercise: ExtractedExercise,
    val wellbeing: ExtractedWellbeing,
    val locationHint: String?,
    val ambiguities: List<String>,
    val needsClarificationFields: List<String>
) {
    fun resolveOccurredAtEpochMs(nowEpochMs: Long = System.currentTimeMillis()): Long {
        if (!occurredAtExplicitIso.isNullOrBlank()) {
            val parsed = runCatching { OffsetDateTime.parse(occurredAtExplicitIso).toInstant().toEpochMilli() }.getOrNull()
            if (parsed != null) return parsed
        }
        val offsetMin = occurredAtOffsetMinutes ?: 0
        return nowEpochMs + offsetMin * 60_000L
    }

    fun toJsonString(): String = VoiceJsonParser.toJson(this).toString()
}

object VoiceJsonParser {

    fun parse(rawText: String): VoiceExtractionResult? {
        val cleaned = stripMarkdownFences(rawText)
        val root = runCatching { JSONObject(cleaned) }.getOrNull() ?: return null

        val offsetMinutes = root.optIntOrNull("occurredAtOffsetMinutes")
        val explicitIso = root.optStringOrNull("occurredAtExplicitIso")
        val glucose = root.optIntOrNull("glucoseMgDl")?.takeIf { it in 20..1200 }

        val doses = mutableListOf<ExtractedInsulinDose>()
        root.optJSONArray("insulinDoses")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val brand = obj.optStringOrNull("brand")?.uppercase()?.let {
                    when {
                        it.contains("LANTUS") || it.contains("GLARGIN") -> "LANTUS"
                        it.contains("HUMALOG") || it.contains("LISPRO") -> "HUMALOG"
                        else -> "UNKNOWN"
                    }
                } ?: "UNKNOWN"
                val units = obj.optDoubleOrNull("units")?.toFloat()?.takeIf { it > 0f }
                val mealRel = obj.optStringOrNull("mealRelation")?.let { MealRelation.fromDb(it) } ?: MealRelation.NONE
                val siteRaw = obj.optStringOrNull("injectionSite")
                val site = siteRaw?.let { token -> InjectionSite.entries.firstOrNull { it.dbValue == token } }
                doses += ExtractedInsulinDose(brand, units, mealRel, site)
            }
        }

        val openedPen = root.optJSONObject("openedPen")?.let { obj ->
            val brand = obj.optStringOrNull("brand")?.uppercase()
            if (brand == "LANTUS" || brand == "HUMALOG") {
                ExtractedOpenedPen(brand = brand, daysAgo = (obj.optIntOrNull("daysAgo") ?: 0).coerceAtLeast(0))
            } else {
                null
            }
        }

        val meal = root.optJSONObject("meal")?.let { obj ->
            val desc = obj.optStringOrNull("description")
            if (desc != null) {
                val breakdown = mutableListOf<CarbBreakdownItem>()
                obj.optJSONArray("breakdown")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val itemObj = arr.optJSONObject(i) ?: continue
                        val name = itemObj.optStringOrNull("item") ?: continue
                        val minG = itemObj.optIntOrNull("minG") ?: 0
                        val maxG = itemObj.optIntOrNull("maxG") ?: minG
                        breakdown += CarbBreakdownItem(name, minG.coerceAtLeast(0), maxG.coerceAtLeast(minG))
                    }
                }
                val minTotal = obj.optIntOrNull("carbsMinG")
                val maxTotal = obj.optIntOrNull("carbsMaxG")
                ExtractedMeal(desc, minTotal, maxTotal, breakdown)
            } else {
                null
            }
        }

        val sleepObj = root.optJSONObject("sleep")
        val sleep = ExtractedSleep(
            wakeUp = sleepObj?.optBoolean("wakeUp", false) ?: false,
            quality = sleepObj?.optStringOrNull("quality")?.let { SleepQuality.fromDb(it) }
        )

        val exObj = root.optJSONObject("exercise")
        val exercise = ExtractedExercise(
            phase = exObj?.optStringOrNull("phase")?.let { ExercisePhase.fromDb(it) },
            notes = exObj?.optStringOrNull("notes")
        )

        val wbObj = root.optJSONObject("wellbeing")
        val moodTags = mutableListOf<String>()
        wbObj?.optJSONArray("moodTags")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optString(i)?.trim()?.takeIf { it.isNotEmpty() && it != "null" }?.let { moodTags += it }
            }
        }
        val wellbeing = ExtractedWellbeing(
            feelingText = wbObj?.optStringOrNull("feelingText"),
            moodTags = moodTags
        )

        val locationHint = root.optStringOrNull("locationHint")
        val ambiguities = root.optStringList("ambiguities")
        val clarification = root.optStringList("needsClarificationFields")

        return VoiceExtractionResult(
            occurredAtOffsetMinutes = offsetMinutes,
            occurredAtExplicitIso = explicitIso,
            glucoseMgDl = glucose,
            insulinDoses = doses,
            openedPen = openedPen,
            meal = meal,
            sleep = sleep,
            exercise = exercise,
            wellbeing = wellbeing,
            locationHint = locationHint,
            ambiguities = ambiguities,
            needsClarificationFields = clarification
        )
    }

    fun toJson(result: VoiceExtractionResult): JSONObject {
        val root = JSONObject()
        root.put("occurredAtOffsetMinutes", result.occurredAtOffsetMinutes ?: JSONObject.NULL)
        root.put("occurredAtExplicitIso", result.occurredAtExplicitIso ?: JSONObject.NULL)
        root.put("glucoseMgDl", result.glucoseMgDl ?: JSONObject.NULL)

        val dosesArr = JSONArray()
        result.insulinDoses.forEach { d ->
            dosesArr.put(
                JSONObject().apply {
                    put("brand", d.brand)
                    put("units", d.units?.toDouble() ?: JSONObject.NULL)
                    put("mealRelation", d.mealRelation.dbValue)
                    put("injectionSite", d.injectionSite?.dbValue ?: JSONObject.NULL)
                }
            )
        }
        root.put("insulinDoses", dosesArr)

        root.put(
            "openedPen",
            result.openedPen?.let { pen ->
                JSONObject().apply {
                    put("brand", pen.brand)
                    put("daysAgo", pen.daysAgo)
                }
            } ?: JSONObject.NULL
        )

        root.put(
            "meal",
            result.meal?.let { m ->
                JSONObject().apply {
                    put("description", m.description)
                    put("carbsMinG", m.carbsMinG ?: JSONObject.NULL)
                    put("carbsMaxG", m.carbsMaxG ?: JSONObject.NULL)
                    val bArr = JSONArray()
                    m.breakdown.forEach { item ->
                        bArr.put(
                            JSONObject().apply {
                                put("item", item.item)
                                put("minG", item.minG)
                                put("maxG", item.maxG)
                            }
                        )
                    }
                    put("breakdown", bArr)
                }
            } ?: JSONObject.NULL
        )

        root.put(
            "sleep",
            JSONObject().apply {
                put("wakeUp", result.sleep.wakeUp)
                put("quality", result.sleep.quality?.dbValue ?: JSONObject.NULL)
            }
        )

        root.put(
            "exercise",
            JSONObject().apply {
                put("phase", result.exercise.phase?.dbValue ?: JSONObject.NULL)
                put("notes", result.exercise.notes ?: JSONObject.NULL)
            }
        )

        root.put(
            "wellbeing",
            JSONObject().apply {
                put("feelingText", result.wellbeing.feelingText ?: JSONObject.NULL)
                put("moodTags", JSONArray(result.wellbeing.moodTags))
            }
        )

        root.put("locationHint", result.locationHint ?: JSONObject.NULL)
        root.put("ambiguities", JSONArray(result.ambiguities))
        root.put("needsClarificationFields", JSONArray(result.needsClarificationFields))
        return root
    }

    fun breakdownToJsonString(breakdown: List<CarbBreakdownItem>): String {
        val arr = JSONArray()
        breakdown.forEach { b ->
            arr.put(
                JSONObject().apply {
                    put("item", b.item)
                    put("minG", b.minG)
                    put("maxG", b.maxG)
                }
            )
        }
        return arr.toString()
    }

    private fun stripMarkdownFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }
    }

    private fun JSONObject.optIntOrNull(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return runCatching { getInt(key) }.getOrNull()
    }

    private fun JSONObject.optDoubleOrNull(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        return runCatching { getDouble(key) }.getOrNull()?.takeIf { !it.isNaN() }
    }

    private fun JSONObject.optStringList(key: String): List<String> {
        val arr = optJSONArray(key) ?: return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            arr.optString(i)?.trim()?.takeIf { it.isNotEmpty() && it != "null" }?.let { list += it }
        }
        return list
    }
}

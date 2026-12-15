package com.sugarcheck.app.data.export

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.sugarcheck.app.data.local.entity.InsulinPenEntity
import com.sugarcheck.app.data.local.entity.LogEntryWithDetails
import com.sugarcheck.app.data.local.entity.UserEntity
import com.sugarcheck.app.data.local.entity.UserInsulinEntity
import com.sugarcheck.app.domain.model.ClinicalMetrics
import com.sugarcheck.app.domain.model.GlucoseRangeZone
import com.sugarcheck.app.domain.model.InjectionSite
import com.sugarcheck.app.domain.model.MealRelation
import com.sugarcheck.app.domain.model.ReportAnalytics
import com.sugarcheck.app.domain.model.ReportFilter
import com.sugarcheck.app.domain.model.ReportSummary
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil

object ReportExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val DAY_MS = 86_400_000L

    fun buildCsvString(
        entries: List<LogEntryWithDetails>,
        insulinsById: Map<String, String>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val sb = StringBuilder()
        sb.append("Fecha,Hora,Glucosa_mg_dL,Zona,Insulina,Unidades,Sitio,Relacion_Comida,Comida,Carbs_g,Contexto_Notas,Origen\n")
        val ordered = entries.sortedBy { it.entry.occurredAt }
        for (item in ordered) {
            val (dateStr, timeStr) = ReportAnalytics.formatEntryTimestamp(item.entry.occurredAt, zoneId)
            val glucose = item.glucose?.valueMgDl?.toString() ?: ""
            val zone = item.glucose?.rangeZone?.let { GlucoseRangeZone.fromDb(it).label } ?: ""
            val doses = item.doses.joinToString(" | ") { d -> insulinsById[d.insulinId] ?: d.insulinId }
            val units = item.doses.joinToString(" | ") { d -> formatUnits(d.units) }
            val sites = item.doses.joinToString(" | ") { d -> InjectionSite.fromDb(d.injectionSite).shortLabel }
            val mealRel = item.doses.joinToString(" | ") { d -> MealRelation.fromDb(d.mealRelation).label }
            val meals = item.meals.joinToString(" | ") { it.description }
            val carbs = item.meals.mapNotNull { m ->
                m.carbsConfirmedG?.toString()
                    ?: if (m.carbsMinG != null && m.carbsMaxG != null) "${m.carbsMinG}-${m.carbsMaxG}" else null
            }.joinToString(" | ")
            val context = ReportAnalytics.describeContext(item, zoneId)
            val row = listOf(
                dateStr,
                timeStr,
                glucose,
                zone,
                doses,
                units,
                sites,
                mealRel,
                meals,
                carbs,
                context,
                item.entry.entrySource
            )
            sb.append(row.joinToString(",") { escapeCsv(it) }).append('\n')
        }
        return sb.toString()
    }

    fun buildJsonString(
        user: UserEntity?,
        summary: ReportSummary,
        filter: ReportFilter,
        startDate: LocalDate,
        endDate: LocalDate,
        activePens: List<InsulinPenEntity>,
        entries: List<LogEntryWithDetails>,
        insulinsById: Map<String, String>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val root = JSONObject()
        root.put("app", "Sugar Check")
        root.put("exportedAtEpochMs", System.currentTimeMillis())
        root.put("patient", JSONObject().apply {
            put("displayName", user?.displayName ?: "Armando")
            put("diabetesType", user?.diabetesType ?: "T1D")
            put("glucoseUnit", user?.glucoseUnit ?: "mg/dL")
        })
        root.put("period", JSONObject().apply {
            put("label", filter.period.label)
            put("startDate", startDate.toString())
            put("endDate", endDate.toString())
            put("filtersApplied", ReportAnalytics.formatAppliedFilters(filter, insulinsById))
        })
        root.put("summary", JSONObject().apply {
            put("totalEntries", summary.totalEntries)
            put("readingsCount", summary.readingsCount)
            put("averageMgDl", summary.averageMgDl ?: JSONObject.NULL)
            put("minMgDl", summary.minMgDl ?: JSONObject.NULL)
            put("maxMgDl", summary.maxMgDl ?: JSONObject.NULL)
            put("pctLowRed", summary.pctLowRed)
            put("pctInRangeGreen", summary.pctInRangeGreen)
            put("pctElevatedOrange", summary.pctElevatedOrange)
            put("pctHighRed", summary.pctHighRed)
            put("estimatedHbA1c", summary.estimatedHbA1c ?: JSONObject.NULL)
            put("avgDailyLantusUnits", summary.avgDailyLantusUnits.toDouble())
            put("avgDailyHumalogUnits", summary.avgDailyHumalogUnits.toDouble())
        })
        val pensArray = JSONArray()
        for (pen in activePens) {
            pensArray.put(JSONObject().apply {
                put("insulin", insulinsById[pen.insulinId] ?: pen.insulinId)
                put("openedAtEpochMs", pen.openedAt)
                put("expiresAtEpochMs", pen.expiresAt)
                put("shelfLifeDays", pen.shelfLifeDays)
                put("status", pen.status)
            })
        }
        root.put("activePens", pensArray)

        val entriesArray = JSONArray()
        for (item in entries.sortedBy { it.entry.occurredAt }) {
            val (dateStr, timeStr) = ReportAnalytics.formatEntryTimestamp(item.entry.occurredAt, zoneId)
            val obj = JSONObject()
            obj.put("id", item.entry.id)
            obj.put("occurredAtEpochMs", item.entry.occurredAt)
            obj.put("date", dateStr)
            obj.put("time", timeStr)
            obj.put("source", item.entry.entrySource)
            if (item.glucose != null) {
                obj.put("glucose", JSONObject().apply {
                    put("valueMgDl", item.glucose.valueMgDl)
                    put("rangeZone", item.glucose.rangeZone)
                    put("isBleSynced", item.glucose.isBleSynced)
                })
            }
            val dosesArr = JSONArray()
            for (d in item.doses) {
                dosesArr.put(JSONObject().apply {
                    put("insulin", insulinsById[d.insulinId] ?: d.insulinId)
                    put("units", d.units.toDouble())
                    put("injectionSite", d.injectionSite)
                    put("mealRelation", d.mealRelation)
                })
            }
            obj.put("doses", dosesArr)
            val mealsArr = JSONArray()
            for (m in item.meals) {
                mealsArr.put(JSONObject().apply {
                    put("description", m.description)
                    put("carbsConfirmedG", m.carbsConfirmedG ?: JSONObject.NULL)
                    put("carbsMinG", m.carbsMinG ?: JSONObject.NULL)
                    put("carbsMaxG", m.carbsMaxG ?: JSONObject.NULL)
                })
            }
            obj.put("meals", mealsArr)
            obj.put("context", ReportAnalytics.describeContext(item, zoneId))
            entriesArray.put(obj)
        }
        root.put("entries", entriesArray)
        return root.toString(2)
    }

    fun exportCsvFile(
        context: Context,
        entries: List<LogEntryWithDetails>,
        insulins: List<UserInsulinEntity>,
        startDate: LocalDate,
        endDate: LocalDate
    ): File {
        val insulinsById = insulins.associate { it.id to it.brandName }
        val csv = buildCsvString(entries, insulinsById)
        val file = createExportFile(context, "sugarcheck_${startDate}_a_${endDate}.csv")
        file.writeText("\uFEFF$csv", Charsets.UTF_8)
        return file
    }

    fun exportJsonFile(
        context: Context,
        user: UserEntity?,
        summary: ReportSummary,
        filter: ReportFilter,
        startDate: LocalDate,
        endDate: LocalDate,
        activePens: List<InsulinPenEntity>,
        entries: List<LogEntryWithDetails>,
        insulins: List<UserInsulinEntity>
    ): File {
        val insulinsById = insulins.associate { it.id to it.brandName }
        val json = buildJsonString(user, summary, filter, startDate, endDate, activePens, entries, insulinsById)
        val file = createExportFile(context, "sugarcheck_${startDate}_a_${endDate}.json")
        file.writeText(json, Charsets.UTF_8)
        return file
    }

    fun exportMedicalPdf(
        context: Context,
        user: UserEntity?,
        summary: ReportSummary,
        filter: ReportFilter,
        startDate: LocalDate,
        endDate: LocalDate,
        activePens: List<InsulinPenEntity>,
        entries: List<LogEntryWithDetails>,
        insulins: List<UserInsulinEntity>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): File {
        val insulinsById = insulins.associate { it.id to it.brandName }
        val document = PdfDocument()
        val file = createExportFile(context, "sugarcheck_reporte_${startDate}_a_${endDate}.pdf")

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D9488")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 9.2f
        }
        val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 8.2f
        }
        val boxBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F9")
            style = Paint.Style.FILL
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.8f
        }

        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        var canvas = page.canvas
        var y = MARGIN + 10f

        // Header
        canvas.drawText("Sugar Check — Reporte Clínico de Seguimiento", MARGIN, y, titlePaint)
        y += 15f
        val fmtDate = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        val nowStr = Instant.now().atZone(zoneId).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
        canvas.drawText(
            "Paciente: ${user?.displayName ?: "Armando"} (${user?.diabetesType ?: "T1D"}) · Periodo: ${startDate.format(fmtDate)} al ${endDate.format(fmtDate)}",
            MARGIN,
            y,
            bodyPaint
        )
        y += 12f
        canvas.drawText(
            "Filtros: ${ReportAnalytics.formatAppliedFilters(filter, insulinsById)} · Generado: $nowStr",
            MARGIN,
            y,
            mutedPaint
        )
        y += 14f

        // Summary box
        val summaryRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 84f)
        canvas.drawRoundRect(summaryRect, 8f, 8f, boxBgPaint)
        var sy = y + 16f
        canvas.drawText("RESUMEN DEL PERIODO (${summary.readingsCount} glucosas · ${summary.totalEntries} registros)", MARGIN + 10f, sy, sectionPaint)
        sy += 15f
        val avgTxt = summary.averageMgDl?.let { "$it mg/dL (mín ${summary.minMgDl} / máx ${summary.maxMgDl})" } ?: "Sin lecturas"
        val a1cTxt = summary.estimatedHbA1c?.let { "$it%" } ?: "< ${ClinicalMetrics.MIN_READINGS_FOR_EHBA1C} lecturas"
        canvas.drawText("Promedio glucosa: $avgTxt   ·   eHbA1c* orientativa: $a1cTxt", MARGIN + 10f, sy, boldBodyPaint)
        sy += 14f
        canvas.drawText(
            "En rango (70–180): ${summary.pctInRangeGreen}%   ·   Moderado (181–250): ${summary.pctElevatedOrange}%   ·   Bajo (<70): ${summary.pctLowRed}%   ·   Alto (>250): ${summary.pctHighRed}%",
            MARGIN + 10f,
            sy,
            bodyPaint
        )
        sy += 14f
        canvas.drawText(
            "Insulina promedio diario: Lantus ${formatUnits(summary.avgDailyLantusUnits)} U/día  ·  Humalog ${formatUnits(summary.avgDailyHumalogUnits)} U/día",
            MARGIN + 10f,
            sy,
            bodyPaint
        )
        sy += 14f
        val nowMs = System.currentTimeMillis()
        val pensSummary = if (activePens.isEmpty()) {
            "Sin plumas activas registradas"
        } else {
            activePens.joinToString(" · ") { pen ->
                val name = insulinsById[pen.insulinId] ?: pen.insulinId
                val daysLeft = ceil((pen.expiresAt - nowMs).coerceAtLeast(0L).toDouble() / DAY_MS).toInt()
                "$name (${if (daysLeft <= 0) "Vencida" else "${daysLeft}d restantes"})"
            }
        }
        canvas.drawText("Plumas activas: $pensSummary", MARGIN + 10f, sy, mutedPaint)
        y += 96f

        // Glucose chart
        val chartEntries = entries.filter { it.glucose != null }.sortedBy { it.entry.occurredAt }
        if (chartEntries.isNotEmpty()) {
            canvas.drawText("TENDENCIA GLUCÉMICA DEL PERIODO (mg/dL)", MARGIN, y + 8f, sectionPaint)
            y += 14f
            drawPdfGlucoseChart(canvas, RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 110f), chartEntries, user)
            y += 124f
        }

        // Disclaimer
        canvas.drawText(
            "* Aviso clínico: Reporte generado localmente solo para registro y apoyo en consulta. No sustituye análisis de laboratorio ni criterio médico.",
            MARGIN,
            y,
            mutedPaint
        )
        y += 16f

        // Table Header
        fun drawTableHeader(targetCanvas: Canvas, topY: Float): Float {
            targetCanvas.drawLine(MARGIN, topY, PAGE_WIDTH - MARGIN, topY, dividerPaint)
            val textY = topY + 13f
            targetCanvas.drawText("Fecha / Hora", MARGIN + 2f, textY, boldBodyPaint)
            targetCanvas.drawText("Glucosa", MARGIN + 92f, textY, boldBodyPaint)
            targetCanvas.drawText("Insulina / Sitio", MARGIN + 150f, textY, boldBodyPaint)
            targetCanvas.drawText("Comida y Contexto", MARGIN + 292f, textY, boldBodyPaint)
            targetCanvas.drawLine(MARGIN, topY + 18f, PAGE_WIDTH - MARGIN, topY + 18f, dividerPaint)
            return topY + 28f
        }

        canvas.drawText("DETALLE CRONOLÓGICO", MARGIN, y, sectionPaint)
        y += 6f
        y = drawTableHeader(canvas, y)

        val ordered = entries.sortedByDescending { it.entry.occurredAt }
        if (ordered.isEmpty()) {
            canvas.drawText("No hay registros que coincidan con los filtros seleccionados.", MARGIN + 4f, y + 6f, mutedPaint)
        } else {
            for (item in ordered) {
                if (y > PAGE_HEIGHT - 54f) {
                    canvas.drawText("Página $pageNumber", PAGE_WIDTH - MARGIN - 44f, PAGE_HEIGHT - 18f, mutedPaint)
                    document.finishPage(page)
                    pageNumber++
                    page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    y = MARGIN
                    y = drawTableHeader(canvas, y)
                }

                val (dateStr, timeStr) = ReportAnalytics.formatEntryTimestamp(item.entry.occurredAt, zoneId)
                val shortDate = dateStr.substring(5) + " " + timeStr
                val gVal = item.glucose?.let { "${it.valueMgDl} mg/dL" } ?: "--"
                val doseTxt = if (item.doses.isEmpty()) {
                    "--"
                } else {
                    item.doses.joinToString("; ") { d ->
                        val brand = insulinsById[d.insulinId] ?: d.insulinId
                        "$brand ${formatUnits(d.units)}U (${InjectionSite.fromDb(d.injectionSite).shortLabel})"
                    }
                }
                val mealsTxt = item.meals.joinToString("; ") { m ->
                    val carbs = m.carbsConfirmedG?.let { " (~${it}g)" } ?: ""
                    "${m.description}$carbs"
                }
                val ctxTxt = ReportAnalytics.describeContext(item, zoneId)
                val detailCombined = listOf(mealsTxt, ctxTxt).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "--" }

                canvas.drawText(shortDate, MARGIN + 2f, y, bodyPaint)
                canvas.drawText(gVal, MARGIN + 92f, y, boldBodyPaint)
                canvas.drawText(truncateText(doseTxt, 26), MARGIN + 150f, y, bodyPaint)
                canvas.drawText(truncateText(detailCombined, 42), MARGIN + 292f, y, bodyPaint)
                canvas.drawLine(MARGIN, y + 5f, PAGE_WIDTH - MARGIN, y + 5f, dividerPaint)
                y += 17f
            }
        }

        canvas.drawText("Página $pageNumber", PAGE_WIDTH - MARGIN - 44f, PAGE_HEIGHT - 18f, mutedPaint)
        document.finishPage(page)

        FileOutputStream(file).use { out ->
            document.writeTo(out)
        }
        document.close()
        return file
    }

    fun shareExportedFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, chooserTitle)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun drawPdfGlucoseChart(
        canvas: Canvas,
        bounds: RectF,
        chartEntries: List<LogEntryWithDetails>,
        user: UserEntity?
    ) {
        val minVal = 40f
        val maxVal = 340f
        val lowRed = (user?.targetLowRedBelow ?: 70).toFloat()
        val greenMax = (user?.targetGreenMax ?: 180).toFloat()
        val orangeMax = (user?.targetOrangeMax ?: 250).toFloat()

        fun mapY(v: Float): Float {
            val clamped = v.coerceIn(minVal, maxVal)
            val norm = (clamped - minVal) / (maxVal - minVal)
            return bounds.bottom - norm * bounds.height()
        }

        val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        bandPaint.color = Color.parseColor("#DCFCE7")
        canvas.drawRect(bounds.left, mapY(greenMax), bounds.right, mapY(lowRed), bandPaint)

        bandPaint.color = Color.parseColor("#FEF3C7")
        canvas.drawRect(bounds.left, mapY(orangeMax), bounds.right, mapY(greenMax), bandPaint)

        bandPaint.color = Color.parseColor("#FEE2E2")
        canvas.drawRect(bounds.left, bounds.top, bounds.right, mapY(orangeMax), bandPaint)
        canvas.drawRect(bounds.left, mapY(lowRed), bounds.right, bounds.bottom, bandPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        canvas.drawRect(bounds, borderPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 7.5f
        }
        canvas.drawText("${greenMax.toInt()}", bounds.left + 3f, mapY(greenMax) + 8f, labelPaint)
        canvas.drawText("${lowRed.toInt()}", bounds.left + 3f, mapY(lowRed) - 2f, labelPaint)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            strokeWidth = 1.4f
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        val tStart = chartEntries.first().entry.occurredAt
        val tEnd = chartEntries.last().entry.occurredAt
        val span = (tEnd - tStart).coerceAtLeast(1L)

        var prevX: Float? = null
        var prevY: Float? = null
        for (item in chartEntries) {
            val g = item.glucose ?: continue
            val x = if (chartEntries.size == 1) {
                bounds.centerX()
            } else {
                bounds.left + 14f + ((item.entry.occurredAt - tStart).toFloat() / span.toFloat()) * (bounds.width() - 28f)
            }
            val y = mapY(g.valueMgDl.toFloat())
            if (prevX != null && prevY != null) {
                canvas.drawLine(prevX, prevY, x, y, linePaint)
            }
            dotPaint.color = when (ClinicalMetrics.classifyGlucose(g.valueMgDl, lowRed.toInt(), greenMax.toInt(), orangeMax.toInt())) {
                GlucoseRangeZone.IN_RANGE_GREEN -> Color.parseColor("#16A34A")
                GlucoseRangeZone.ELEVATED_ORANGE -> Color.parseColor("#D97706")
                GlucoseRangeZone.LOW_RED, GlucoseRangeZone.HIGH_RED -> Color.parseColor("#DC2626")
            }
            canvas.drawCircle(x, y, 2.8f, dotPaint)
            prevX = x
            prevY = y
        }
    }

    private fun createExportFile(context: Context, fileName: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        return File(dir, fileName)
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        if (!needsQuotes) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }

    private fun formatUnits(units: Float): String {
        return if (units % 1f == 0f) units.toInt().toString()
        else String.format(Locale.US, "%.1f", units)
    }

    private fun truncateText(text: String, maxChars: Int): String {
        return if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"
    }
}

package com.sugarcheck.app.ui.voice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sugarcheck.app.data.local.entity.SavedLocationEntity
import com.sugarcheck.app.data.local.entity.UserInsulinEntity
import com.sugarcheck.app.data.remote.gemini.VoiceExtractionResult
import com.sugarcheck.app.data.remote.gemini.VoiceJsonParser
import com.sugarcheck.app.domain.model.ClinicalMetrics
import com.sugarcheck.app.domain.model.ExercisePhase
import com.sugarcheck.app.domain.model.InjectionSite
import com.sugarcheck.app.domain.model.MealRelation
import com.sugarcheck.app.domain.model.SleepQuality
import com.sugarcheck.app.ui.VoiceUiState
import com.sugarcheck.app.ui.theme.ClinicalColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VoiceCaptureSheet(
    voiceState: VoiceUiState,
    insulins: List<UserInsulinEntity>,
    locations: List<SavedLocationEntity>,
    suggestedSite: InjectionSite?,
    onDismiss: () -> Unit,
    onToggleMic: () -> Unit,
    onTranscriptChange: (String) -> Unit,
    onAnalyzeWithGemini: () -> Unit,
    onSaveOfflineDraft: () -> Unit,
    onStartEditByVoice: () -> Unit,
    onConfirmAndSave: (
        occurredAt: Long,
        glucoseMgDl: Int?,
        insulinId: String?,
        insulinUnits: Float?,
        mealRelation: MealRelation,
        injectionSite: InjectionSite?,
        openedPenBrand: String?,
        openedPenDaysAgo: Int,
        mealDescription: String?,
        carbsMinG: Int?,
        carbsMaxG: Int?,
        carbsConfirmedG: Int?,
        carbsBreakdownJson: String?,
        wakeUp: Boolean,
        sleepQuality: SleepQuality?,
        exercisePhase: ExercisePhase?,
        exerciseNotes: String?,
        feelingText: String?,
        moodTags: List<String>,
        locationLabel: String?
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extraction = voiceState.extraction
    val showConfirmation = extraction != null && !voiceState.isEditByVoiceMode

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (voiceState.isEditByVoiceMode) "Editar por Voz" else "Asistente de Voz",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = voiceState.selectedModel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!showConfirmation) {
                // Step 1: Capture / Edit Transcript
                Button(
                    onClick = onToggleMic,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !voiceState.isProcessingAi
                ) {
                    Icon(
                        imageVector = if (voiceState.speech.isListening) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = null
                    )
                    Text(
                        text = if (voiceState.speech.isListening) "  Escuchando... (Toca para detener al terminar)"
                        else "  Tocar para dictar (es-MX)"
                    )
                }

                OutlinedTextField(
                    value = voiceState.speech.transcript,
                    onValueChange = onTranscriptChange,
                    label = {
                        Text(
                            if (voiceState.isEditByVoiceMode) "Di el cambio (ej. 'Cámbialo a 5 unidades')"
                            else "Transcripción en vivo (también editable)"
                        )
                    },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                voiceState.speech.errorMessage?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                if (voiceState.isProcessingAi) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        "Extrayendo datos estructurados con Gemini Flash...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                voiceState.aiError?.let { err ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, ClinicalColors.ElevatedOrange),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            text = err,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = ClinicalColors.ElevatedOrange
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = onAnalyzeWithGemini,
                        enabled = voiceState.speech.transcript.isNotBlank() && !voiceState.isProcessingAi,
                        modifier = Modifier.weight(1.3f)
                    ) {
                        Text("Analizar con Gemini")
                    }
                }

                if (voiceState.canSaveOffline || !voiceState.hasApiKey) {
                    OutlinedButton(
                        onClick = onSaveOfflineDraft,
                        enabled = voiceState.speech.transcript.isNotBlank() && !voiceState.isProcessingAi,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Guardar borrador offline (procesar al volver red)")
                    }
                }
            } else if (extraction != null) {
                // Step 2: Editable Confirmation Card (Rule #2: Mandatory Human Confirmation)
                VoiceConfirmationEditor(
                    extraction = extraction,
                    insulins = insulins,
                    locations = locations,
                    suggestedSite = suggestedSite,
                    onCancel = onDismiss,
                    onEditByVoice = onStartEditByVoice,
                    onConfirmAndSave = onConfirmAndSave
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceConfirmationEditor(
    extraction: VoiceExtractionResult,
    insulins: List<UserInsulinEntity>,
    locations: List<SavedLocationEntity>,
    suggestedSite: InjectionSite?,
    onCancel: () -> Unit,
    onEditByVoice: () -> Unit,
    onConfirmAndSave: (
        occurredAt: Long,
        glucoseMgDl: Int?,
        insulinId: String?,
        insulinUnits: Float?,
        mealRelation: MealRelation,
        injectionSite: InjectionSite?,
        openedPenBrand: String?,
        openedPenDaysAgo: Int,
        mealDescription: String?,
        carbsMinG: Int?,
        carbsMaxG: Int?,
        carbsConfirmedG: Int?,
        carbsBreakdownJson: String?,
        wakeUp: Boolean,
        sleepQuality: SleepQuality?,
        exercisePhase: ExercisePhase?,
        exerciseNotes: String?,
        feelingText: String?,
        moodTags: List<String>,
        locationLabel: String?
    ) -> Unit
) {
    val resolvedEpoch = remember(extraction) { extraction.resolveOccurredAtEpochMs() }
    val firstDose = extraction.insulinDoses.firstOrNull()
    val initialInsulinId = when (firstDose?.brand) {
        "LANTUS" -> ClinicalMetrics.LANTUS_ID
        "HUMALOG" -> ClinicalMetrics.HUMALOG_ID
        else -> null
    }

    var occurredAtEpoch by remember(extraction) { mutableStateOf(resolvedEpoch) }
    var glucoseText by remember(extraction) { mutableStateOf(extraction.glucoseMgDl?.toString() ?: "") }
    var selectedInsulinId by remember(extraction) { mutableStateOf(initialInsulinId) }
    var unitsText by remember(extraction) {
        mutableStateOf(
            firstDose?.units?.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() } ?: ""
        )
    }
    var mealRelation by remember(extraction) { mutableStateOf(firstDose?.mealRelation ?: MealRelation.NONE) }
    var selectedSite by remember(extraction) {
        mutableStateOf(firstDose?.injectionSite ?: suggestedSite ?: InjectionSite.ABDOMEN_LEFT)
    }
    var openedPenBrand by remember(extraction) { mutableStateOf(extraction.openedPen?.brand) }
    var openedPenDaysAgo by remember(extraction) { mutableIntStateOf(extraction.openedPen?.daysAgo ?: 0) }
    var mealDescription by remember(extraction) { mutableStateOf(extraction.meal?.description ?: "") }
    var carbsConfirmedText by remember(extraction) {
        mutableStateOf(
            (extraction.meal?.carbsMaxG ?: extraction.meal?.carbsMinG)?.toString() ?: ""
        )
    }
    var wakeUp by remember(extraction) { mutableStateOf(extraction.sleep.wakeUp) }
    var sleepQuality by remember(extraction) { mutableStateOf(extraction.sleep.quality) }
    var exercisePhase by remember(extraction) { mutableStateOf(extraction.exercise.phase) }
    var exerciseNotes by remember(extraction) { mutableStateOf(extraction.exercise.notes ?: "") }
    var feelingText by remember(extraction) { mutableStateOf(extraction.wellbeing.feelingText ?: "") }
    var locationLabel by remember(extraction) { mutableStateOf(extraction.locationHint ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val timeFmt = remember { DateTimeFormatter.ofPattern("dd MMM · HH:mm", Locale("es", "MX")) }
    val formattedTime = Instant.ofEpochMilli(occurredAtEpoch).atZone(ZoneId.systemDefault()).format(timeFmt)

    if (extraction.ambiguities.isNotEmpty() || extraction.needsClarificationFields.isNotEmpty()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, ClinicalColors.ElevatedOrange),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Revisa / completa antes de guardar:", fontWeight = FontWeight.Bold, color = ClinicalColors.ElevatedOrange)
                extraction.ambiguities.forEach { msg ->
                    Text("• $msg", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    // Timestamp quick adjust
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Hora: $formattedTime", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { occurredAtEpoch -= 15 * 60_000L }) { Text("-15m") }
                OutlinedButton(onClick = { occurredAtEpoch += 15 * 60_000L }) { Text("+15m") }
            }
        }
    }

    // Optional glucose
    OutlinedTextField(
        value = glucoseText,
        onValueChange = { glucoseText = it.filter(Char::isDigit) },
        label = { Text("Glucosa (mg/dL, opcional)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    // Insulin & site
    val highlightBrand = "insulin_brand" in extraction.needsClarificationFields
    Text(
        text = if (highlightBrand) "Insulina aplicada (¡Elige marca!)" else "Insulina aplicada",
        fontWeight = FontWeight.SemiBold,
        color = if (highlightBrand) ClinicalColors.ElevatedOrange else MaterialTheme.colorScheme.onSurface
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = selectedInsulinId == null,
            onClick = { selectedInsulinId = null },
            label = { Text("Ninguna") }
        )
        insulins.forEach { ins ->
            FilterChip(
                selected = selectedInsulinId == ins.id,
                onClick = { selectedInsulinId = ins.id },
                label = { Text(ins.brandName) }
            )
        }
    }

    if (selectedInsulinId != null || firstDose != null) {
        OutlinedTextField(
            value = unitsText,
            onValueChange = { unitsText = it.filter { ch -> ch.isDigit() || ch == '.' } },
            label = { Text("Unidades aplicadas") },
            isError = "insulin_units" in extraction.needsClarificationFields && unitsText.isBlank(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MealRelation.entries.forEach { rel ->
                FilterChip(
                    selected = mealRelation == rel,
                    onClick = { mealRelation = rel },
                    label = { Text(rel.label) }
                )
            }
        }

        val highlightSite = "injection_site" in extraction.needsClarificationFields && firstDose?.injectionSite == null
        Text(
            text = if (highlightSite) "Sitio de inyección (sugerido ★ — confirma):" else "Sitio de inyección",
            style = MaterialTheme.typography.labelMedium,
            color = if (highlightSite) ClinicalColors.ElevatedOrange else MaterialTheme.colorScheme.onSurface
        )
        val activeInsulin = insulins.firstOrNull { it.id == selectedInsulinId }
        val allowedSites = activeInsulin?.let { InjectionSite.parseCsv(it.allowedSitesCsv) }
            ?.takeIf { it.isNotEmpty() } ?: InjectionSite.entries
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            allowedSites.forEach { site ->
                val suffix = if (site == suggestedSite) " ★" else ""
                FilterChip(
                    selected = selectedSite == site,
                    onClick = { selectedSite = site },
                    label = { Text("${site.shortLabel}$suffix") }
                )
            }
        }
    }

    // Opened pen
    if (openedPenBrand != null) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, ClinicalColors.LantusBlue),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Nueva pluma abierta: $openedPenBrand (hace $openedPenDaysAgo d)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedButton(onClick = { openedPenBrand = null }) { Text("Quitar") }
            }
        }
    }

    // Meal + Carb breakdown + Mandatory safety disclaimer (US-05)
    OutlinedTextField(
        value = mealDescription,
        onValueChange = { mealDescription = it },
        label = { Text("Comida / alimento") },
        modifier = Modifier.fillMaxWidth()
    )
    if (mealDescription.isNotBlank()) {
        extraction.meal?.let { m ->
            if (m.breakdown.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Desglose orientativo: ~${m.carbsMinG ?: 0}–${m.carbsMaxG ?: 0} g carbos",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        m.breakdown.forEach { item ->
                            Text(
                                text = "• ${item.item}: ~${item.minG}–${item.maxG} g",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Referencia aproximada por IA. Verifica porciones reales antes de tomar decisiones médicas.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ClinicalColors.ElevatedOrange
                        )
                    }
                }
            }
        }
        OutlinedTextField(
            value = carbsConfirmedText,
            onValueChange = { carbsConfirmedText = it.filter(Char::isDigit) },
            label = { Text("Carbohidratos confirmados (g)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }

    // Contexts: sleep, exercise, feeling, location
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = wakeUp, onCheckedChange = { wakeUp = it })
        Text("Al despertar")
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SleepQuality.entries.forEach { q ->
            FilterChip(
                selected = sleepQuality == q,
                onClick = { sleepQuality = if (sleepQuality == q) null else q },
                label = { Text(q.label) }
            )
        }
        ExercisePhase.entries.forEach { p ->
            FilterChip(
                selected = exercisePhase == p,
                onClick = { exercisePhase = if (exercisePhase == p) null else p },
                label = { Text(p.label) }
            )
        }
    }

    OutlinedTextField(
        value = feelingText,
        onValueChange = { feelingText = it },
        label = { Text("¿Cómo me siento?") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    OutlinedTextField(
        value = locationLabel,
        onValueChange = { locationLabel = it },
        label = { Text("Ubicación (ej. Casa, Trabajo)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        locations.forEach { loc ->
            FilterChip(
                selected = locationLabel.equals(loc.label, ignoreCase = true),
                onClick = { locationLabel = loc.label },
                label = { Text(loc.label) }
            )
        }
    }

    validationError?.let {
        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(0.9f)) {
            Text("Cancelar")
        }
        OutlinedButton(onClick = onEditByVoice, modifier = Modifier.weight(1f)) {
            Text("🎙️ Editar")
        }
        Button(
            onClick = {
                val unitsVal = unitsText.toFloatOrNull()
                if (selectedInsulinId != null && (unitsVal == null || unitsVal <= 0f)) {
                    validationError = "Indica las unidades aplicadas (o elige 'Ninguna')."
                    return@Button
                }
                val breakdownJson = extraction.meal?.breakdown
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { VoiceJsonParser.breakdownToJsonString(it) }

                onConfirmAndSave(
                    occurredAtEpoch,
                    glucoseText.toIntOrNull(),
                    selectedInsulinId,
                    unitsVal,
                    mealRelation,
                    if (selectedInsulinId != null) selectedSite else null,
                    openedPenBrand,
                    openedPenDaysAgo,
                    mealDescription.takeIf { it.isNotBlank() },
                    extraction.meal?.carbsMinG,
                    extraction.meal?.carbsMaxG,
                    carbsConfirmedText.toIntOrNull(),
                    breakdownJson,
                    wakeUp,
                    sleepQuality,
                    exercisePhase,
                    exerciseNotes.takeIf { it.isNotBlank() },
                    feelingText.takeIf { it.isNotBlank() },
                    extraction.wellbeing.moodTags,
                    locationLabel.takeIf { it.isNotBlank() }
                )
            },
            modifier = Modifier.weight(1f)
        ) {
            Text("Guardar")
        }
    }
}

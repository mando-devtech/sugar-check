package com.sugarcheck.app.ui.dashboard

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
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sugarcheck.app.data.local.entity.SavedLocationEntity
import com.sugarcheck.app.data.local.entity.UserInsulinEntity
import com.sugarcheck.app.data.repository.ManualEntryDraft
import com.sugarcheck.app.domain.model.ClinicalMetrics
import com.sugarcheck.app.domain.model.ExercisePhase
import com.sugarcheck.app.domain.model.InjectionSite
import com.sugarcheck.app.domain.model.MealRelation
import com.sugarcheck.app.domain.model.SleepQuality

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ManualEntrySheet(
    insulins: List<UserInsulinEntity>,
    locations: List<SavedLocationEntity>,
    suggestedSite: InjectionSite?,
    onDismiss: () -> Unit,
    onSave: (ManualEntryDraft) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var glucoseText by remember { mutableStateOf("") }
    var selectedInsulinId by remember { mutableStateOf<String?>(null) }
    var unitsText by remember { mutableStateOf("") }
    var mealRelation by remember { mutableStateOf(MealRelation.NONE) }
    var selectedSite by remember { mutableStateOf(suggestedSite ?: InjectionSite.ABDOMEN_LEFT) }
    var mealDescription by remember { mutableStateOf("") }
    var carbsText by remember { mutableStateOf("") }
    var wakeUp by remember { mutableStateOf(false) }
    var sleepQuality by remember { mutableStateOf<SleepQuality?>(null) }
    var exercisePhase by remember { mutableStateOf<ExercisePhase?>(null) }
    var feelingText by remember { mutableStateOf("") }
    var selectedLocation by remember { mutableStateOf<String?>(null) }
    var minutesAgoText by remember { mutableStateOf("0") }
    var validationError by remember { mutableStateOf<String?>(null) }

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
            Text("Registro Rápido Manual", style = MaterialTheme.typography.titleLarge)

            // Glucose & time offset
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = glucoseText,
                    onValueChange = { glucoseText = it.filter(Char::isDigit) },
                    label = { Text("Glucosa (mg/dL)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = minutesAgoText,
                    onValueChange = { minutesAgoText = it.filter(Char::isDigit) },
                    label = { Text("Hace (min)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(0.75f)
                )
            }

            // Insulin selector
            Text("Insulina aplicada (opcional)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedInsulinId == null,
                    onClick = { selectedInsulinId = null; unitsText = "" },
                    label = { Text("Ninguna") }
                )
                insulins.forEach { ins ->
                    FilterChip(
                        selected = selectedInsulinId == ins.id,
                        onClick = {
                            selectedInsulinId = ins.id
                            if (unitsText.isBlank() && ins.defaultUnits != null) {
                                unitsText = ins.defaultUnits.toInt().toString()
                            }
                            val allowed = InjectionSite.parseCsv(ins.allowedSitesCsv)
                            if (selectedSite !in allowed && allowed.isNotEmpty()) {
                                selectedSite = allowed.first()
                            }
                        },
                        label = { Text("${ins.brandName} (${ins.genericName})") }
                    )
                }
            }

            if (selectedInsulinId != null) {
                OutlinedTextField(
                    value = unitsText,
                    onValueChange = { unitsText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Unidades aplicadas") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Relación con comida", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MealRelation.entries.forEach { rel ->
                        FilterChip(
                            selected = mealRelation == rel,
                            onClick = { mealRelation = rel },
                            label = { Text(rel.label) }
                        )
                    }
                }

                Text("Sitio de inyección", style = MaterialTheme.typography.labelMedium)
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

            // Meal
            OutlinedTextField(
                value = mealDescription,
                onValueChange = { mealDescription = it },
                label = { Text("Comida / alimento (opcional)") },
                modifier = Modifier.fillMaxWidth()
            )
            if (mealDescription.isNotBlank()) {
                OutlinedTextField(
                    value = carbsText,
                    onValueChange = { carbsText = it.filter(Char::isDigit) },
                    label = { Text("Carbohidratos aprox. (g)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Sleep & Wake up
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = wakeUp, onCheckedChange = { wakeUp = it })
                Text("Al despertar")
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SleepQuality.entries.forEach { quality ->
                    FilterChip(
                        selected = sleepQuality == quality,
                        onClick = { sleepQuality = if (sleepQuality == quality) null else quality },
                        label = { Text(quality.label) }
                    )
                }
            }

            // Exercise
            Text("Ejercicio", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExercisePhase.entries.forEach { phase ->
                    FilterChip(
                        selected = exercisePhase == phase,
                        onClick = { exercisePhase = if (exercisePhase == phase) null else phase },
                        label = { Text(phase.label) }
                    )
                }
            }

            // Feeling & Location
            OutlinedTextField(
                value = feelingText,
                onValueChange = { feelingText = it },
                label = { Text("¿Cómo me siento? (opcional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                locations.forEach { loc ->
                    FilterChip(
                        selected = selectedLocation == loc.label,
                        onClick = {
                            selectedLocation = if (selectedLocation == loc.label) null else loc.label
                        },
                        label = { Text(loc.label) }
                    )
                }
            }

            validationError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancelar")
                }
                Button(
                    onClick = {
                        val glucoseVal = glucoseText.toIntOrNull()
                        val unitsVal = unitsText.toFloatOrNull()
                        val hasAnyContent = glucoseVal != null ||
                            (selectedInsulinId != null && unitsVal != null && unitsVal > 0f) ||
                            mealDescription.isNotBlank() ||
                            wakeUp ||
                            sleepQuality != null ||
                            exercisePhase != null ||
                            feelingText.isNotBlank()

                        if (!hasAnyContent) {
                            validationError = "Ingresa al menos glucosa, insulina, comida o contexto."
                            return@Button
                        }

                        val offsetMinutes = minutesAgoText.toLongOrNull() ?: 0L
                        val occurredAt = System.currentTimeMillis() - offsetMinutes * 60_000L

                        onSave(
                            ManualEntryDraft(
                                occurredAt = occurredAt,
                                glucoseMgDl = glucoseVal,
                                insulinId = selectedInsulinId,
                                insulinUnits = unitsVal,
                                mealRelation = mealRelation,
                                injectionSite = if (selectedInsulinId != null) selectedSite else null,
                                mealDescription = mealDescription.takeIf { it.isNotBlank() },
                                carbsConfirmedG = carbsText.toIntOrNull(),
                                wakeUp = wakeUp,
                                sleepQuality = sleepQuality,
                                exercisePhase = exercisePhase,
                                feelingText = feelingText.takeIf { it.isNotBlank() },
                                locationLabel = selectedLocation
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Guardar")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

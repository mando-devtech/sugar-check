package com.sugarcheck.app.ui.insulins

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.sugarcheck.app.data.local.entity.ReminderRuleEntity
import com.sugarcheck.app.domain.model.ClinicalMetrics
import com.sugarcheck.app.domain.model.InjectionSite
import com.sugarcheck.app.ui.SugarCheckUiState
import com.sugarcheck.app.ui.theme.ClinicalColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun RotationScreen(
    uiState: SugarCheckUiState,
    onSelectInsulin: (String) -> Unit
) {
    val selectedInsulin = uiState.insulins.firstOrNull { it.id == uiState.selectedRotationInsulinId }
    val allowedSites = selectedInsulin?.let { InjectionSite.parseCsv(it.allowedSitesCsv) }
        ?: InjectionSite.entries

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Rotación de Sitios", style = MaterialTheme.typography.titleLarge)
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                uiState.insulins.forEach { insulin ->
                    FilterChip(
                        selected = insulin.id == uiState.selectedRotationInsulinId,
                        onClick = { onSelectInsulin(insulin.id) },
                        label = { Text(insulin.brandName) }
                    )
                }
            }
        }

        item {
            val s = uiState.dayInjectionSummary
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Hoy: ${s.totalCount} inyecciones", fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "L: ${s.lantusUnits.toInt()}U (${s.lantusCount}x) · H: ${s.humalogUnits.toInt()}U (${s.humalogCount}x)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        uiState.suggestedSiteForSelected?.let { suggested ->
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.5.dp, ClinicalColors.InRangeGreenBright),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Siguiente zona sugerida: ${suggested.displayName}",
                            color = ClinicalColors.InRangeGreenBright,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Zona permitida menos reciente para ${selectedInsulin?.brandName ?: "esta insulina"}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        items(InjectionSite.entries.chunked(2)) { rowSites ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowSites.forEach { site ->
                    val isAllowed = site in allowedSites
                    val isSuggested = site == uiState.suggestedSiteForSelected
                    val lastUsed = uiState.lastUsedBySiteForSelected[site]
                    val subtitle = when {
                        !isAllowed -> "Desactivada p/ ${selectedInsulin?.brandName ?: "insulina"}"
                        lastUsed == null -> "Sin registros previos"
                        else -> "Último uso: ${formatRelativeTime(lastUsed)}"
                    }
                    Card(
                        modifier = Modifier.weight(1f),
                        border = if (isSuggested) BorderStroke(1.5.dp, ClinicalColors.InRangeGreenBright) else null,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = site.displayName + if (isSuggested) " ★" else "",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InsulinsScreen(
    uiState: SugarCheckUiState,
    onOpenNewPen: (insulinId: String, shelfLifeDays: Int) -> Unit,
    onToggleReminder: (ruleId: String, enabled: Boolean) -> Unit,
    onUpdateReminderTime: (ruleId: String, hour: Int, minute: Int) -> Unit,
    onCreateReminder: (insulinId: String?, title: String, hour: Int, minute: Int) -> Unit,
    onDeleteReminder: (ruleId: String) -> Unit,
    onTestReminderNow: (ruleId: String) -> Unit
) {
    var showOpenPenDialog by remember { mutableStateOf(false) }
    var showNewReminderDialog by remember { mutableStateOf(false) }
    var editingReminder by remember { mutableStateOf<ReminderRuleEntity?>(null) }
    val insulinBrandById = remember(uiState.insulins) {
        uiState.insulins.associate { it.id to it.brandName }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mis Insulinas (30 días)", style = MaterialTheme.typography.titleLarge)
                Button(onClick = { showOpenPenDialog = true }) {
                    Text("+ Abrir pluma")
                }
            }
        }

        if (uiState.activePens.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("No hay plumas activas registradas", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Registra cuándo abriste tu Lantus y Humalog para recibir la alerta preventiva 7 días antes de vencer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(uiState.activePens, key = { it.pen.id }) { penUi ->
                val statusColor = when {
                    penUi.daysRemaining <= 0 -> ClinicalColors.LowRed
                    penUi.daysRemaining <= 7 -> ClinicalColors.ElevatedOrange
                    else -> ClinicalColors.InRangeGreenBright
                }
                val dateFmt = DateTimeFormatter.ofPattern("dd MMM", Locale("es", "MX"))
                val openedStr = Instant.ofEpochMilli(penUi.pen.openedAt).atZone(ZoneId.systemDefault()).toLocalDate().format(dateFmt)
                val expiresStr = Instant.ofEpochMilli(penUi.pen.expiresAt).atZone(ZoneId.systemDefault()).toLocalDate().format(dateFmt)

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${penUi.brandName} (${penUi.genericName})", fontWeight = FontWeight.Bold)
                            Text(
                                text = if (penUi.daysRemaining <= 0) "Vencida" else "Quedan ${penUi.daysRemaining} días",
                                color = statusColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { penUi.progressFraction },
                            modifier = Modifier.fillMaxWidth(),
                            color = statusColor
                        )
                        Text(
                            text = "Abierta: $openedStr · Vence: $expiresStr (${penUi.pen.shelfLifeDays} días)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recordatorios (AlarmManager)", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { showNewReminderDialog = true }) {
                    Text("+ Recordatorio")
                }
            }
        }

        items(uiState.reminders, key = { it.id }) { rule ->
            val brandLabel = rule.insulinId?.let { insulinBrandById[it] } ?: "General"
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.title, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = String.format(
                                    Locale.getDefault(),
                                    "%02d:%02d hrs · %s",
                                    rule.hour,
                                    rule.minute,
                                    brandLabel
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = rule.isEnabled,
                            onCheckedChange = { onToggleReminder(rule.id, it) }
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedButton(onClick = { editingReminder = rule }) {
                            Text("Cambiar hora")
                        }
                        TextButton(onClick = { onTestReminderNow(rule.id) }) {
                            Text("Probar alerta")
                        }
                        IconButton(onClick = { onDeleteReminder(rule.id) }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Eliminar recordatorio",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    editingReminder?.let { rule ->
        ReminderTimePickerDialog(
            title = "Editar hora · ${rule.title}",
            initialHour = rule.hour,
            initialMinute = rule.minute,
            onDismiss = { editingReminder = null },
            onConfirm = { h, m ->
                onUpdateReminderTime(rule.id, h, m)
                editingReminder = null
            }
        )
    }

    if (showNewReminderDialog) {
        var titleText by remember { mutableStateOf("Basal Lantus") }
        var selectedInsulinId by remember { mutableStateOf<String?>(ClinicalMetrics.LANTUS_ID) }
        var hourText by remember { mutableStateOf("19") }
        var minuteText by remember { mutableStateOf("00") }

        AlertDialog(
            onDismissRequest = { showNewReminderDialog = false },
            title = { Text("Nuevo recordatorio") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleText,
                        onValueChange = { titleText = it },
                        label = { Text("Título") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Insulina asociada:")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        uiState.insulins.forEach { ins ->
                            FilterChip(
                                selected = selectedInsulinId == ins.id,
                                onClick = { selectedInsulinId = ins.id },
                                label = { Text(ins.brandName) }
                            )
                        }
                        FilterChip(
                            selected = selectedInsulinId == null,
                            onClick = { selectedInsulinId = null },
                            label = { Text("General") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = hourText,
                            onValueChange = { hourText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Hora (0-23)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minuteText,
                            onValueChange = { minuteText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Min (0-59)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val h = (hourText.toIntOrNull() ?: 19).coerceIn(0, 23)
                    val m = (minuteText.toIntOrNull() ?: 0).coerceIn(0, 59)
                    onCreateReminder(selectedInsulinId, titleText, h, m)
                    showNewReminderDialog = false
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { showNewReminderDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showOpenPenDialog) {
        var selectedId by remember { mutableStateOf(ClinicalMetrics.LANTUS_ID) }
        var shelfDays by remember { mutableIntStateOf(30) }

        AlertDialog(
            onDismissRequest = { showOpenPenDialog = false },
            title = { Text("Abrir nueva pluma") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Selecciona insulina:")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        uiState.insulins.forEach { ins ->
                            FilterChip(
                                selected = selectedId == ins.id,
                                onClick = { selectedId = ins.id },
                                label = { Text(ins.brandName) }
                            )
                        }
                    }
                    Text("Vida útil:")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30, 28).forEach { days ->
                            FilterChip(
                                selected = shelfDays == days,
                                onClick = { shelfDays = days },
                                label = { Text("$days días") }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onOpenNewPen(selectedId, shelfDays)
                    showOpenPenDialog = false
                }) { Text("Confirmar") }
            },
            dismissButton = {
                TextButton(onClick = { showOpenPenDialog = false }) { Text("Cancelar") }
            }
        )
    }
}

private fun formatRelativeTime(epochMs: Long): String {
    val diffMin = ((System.currentTimeMillis() - epochMs) / 60_000L).coerceAtLeast(0L)
    return when {
        diffMin < 60 -> "hace ${diffMin}m"
        diffMin < 1440 -> "hace ${diffMin / 60}h"
        else -> "hace ${diffMin / 1440}d"
    }
}

@Composable
private fun ReminderTimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    var hourText by remember { mutableStateOf(String.format(Locale.getDefault(), "%02d", initialHour)) }
    var minuteText by remember { mutableStateOf(String.format(Locale.getDefault(), "%02d", initialMinute)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = hourText,
                    onValueChange = { hourText = it.filter(Char::isDigit).take(2) },
                    label = { Text("Hora (0-23)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(4.dp))
                OutlinedTextField(
                    value = minuteText,
                    onValueChange = { minuteText = it.filter(Char::isDigit).take(2) },
                    label = { Text("Minuto (0-59)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val h = (hourText.toIntOrNull() ?: initialHour).coerceIn(0, 23)
                val m = (minuteText.toIntOrNull() ?: initialMinute).coerceIn(0, 59)
                onConfirm(h, m)
            }) { Text("Guardar hora") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

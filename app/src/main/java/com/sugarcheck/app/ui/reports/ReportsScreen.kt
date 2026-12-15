package com.sugarcheck.app.ui.reports

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.sugarcheck.app.domain.model.ClinicalMetrics
import com.sugarcheck.app.domain.model.ExerciseFilter
import com.sugarcheck.app.domain.model.InjectionSite
import com.sugarcheck.app.domain.model.ReportAnalytics
import com.sugarcheck.app.domain.model.ReportPeriod
import com.sugarcheck.app.domain.model.SleepFilter
import com.sugarcheck.app.ui.SugarCheckUiState
import com.sugarcheck.app.ui.theme.ClinicalColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsAndSettingsScreen(
    uiState: SugarCheckUiState,
    onSelectReportPeriod: (ReportPeriod) -> Unit,
    onSelectCustomDates: (LocalDate, LocalDate) -> Unit,
    onSelectReportInsulin: (String?) -> Unit,
    onSelectReportExercise: (ExerciseFilter) -> Unit,
    onSelectReportSleep: (SleepFilter) -> Unit,
    onUpdateReportMoodQuery: (String) -> Unit,
    onClearReportFilters: () -> Unit,
    onExportPdf: () -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onPairDevice: (address: String, name: String) -> Unit,
    onSyncNow: () -> Unit,
    onUnpair: () -> Unit,
    onToggleBleNotification: (Boolean) -> Unit,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onSelectGeminiModel: (String) -> Unit,
    onTestGeminiConnection: () -> Unit
) {
    val context = LocalContext.current
    var pendingActionAfterPerms by remember { mutableStateOf<(() -> Unit)?>(null) }
    var apiKeyInput by remember { mutableStateOf("") }
    var customModelInput by remember(uiState.voice.selectedModel) {
        mutableStateOf(uiState.voice.selectedModel)
    }

    val requiredPermissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val bleGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            results[Manifest.permission.BLUETOOTH_SCAN] == true &&
                results[Manifest.permission.BLUETOOTH_CONNECT] == true
        } else {
            results[Manifest.permission.ACCESS_FINE_LOCATION] == true
        }
        if (bleGranted) {
            pendingActionAfterPerms?.invoke()
        }
        pendingActionAfterPerms = null
    }

    fun runWithBlePermissions(action: () -> Unit) {
        val missing = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            action()
        } else {
            pendingActionAfterPerms = action
            permLauncher.launch(missing.toTypedArray())
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Reportes y Ajustes", style = MaterialTheme.typography.titleLarge)
        }

        // Slice 5 (US-09): Historial filtrado + Exportación PDF / CSV / JSON
        item {
            val rep = uiState.report
            val filter = rep.filter
            val summary = rep.summary
            val dateFmt = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }
            var customStartText by remember(filter.customStartDate) {
                mutableStateOf(filter.customStartDate.toString())
            }
            var customEndText by remember(filter.customEndDate) {
                mutableStateOf(filter.customEndDate.toString())
            }
            var showFilters by remember { mutableStateOf(false) }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Historial Clínico y Exportación", fontWeight = FontWeight.Bold)
                        Text(
                            text = "${rep.startDate.format(dateFmt)} – ${rep.endDate.format(dateFmt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ReportPeriod.entries.forEach { period ->
                            FilterChip(
                                selected = filter.period == period,
                                onClick = { onSelectReportPeriod(period) },
                                label = { Text(period.label) }
                            )
                        }
                    }

                    if (filter.period == ReportPeriod.CUSTOM) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customStartText,
                                onValueChange = { text ->
                                    customStartText = text
                                    runCatching { LocalDate.parse(text.trim()) }.getOrNull()?.let { parsed ->
                                        onSelectCustomDates(parsed, filter.customEndDate)
                                    }
                                },
                                label = { Text("Desde (yyyy-MM-dd)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customEndText,
                                onValueChange = { text ->
                                    customEndText = text
                                    runCatching { LocalDate.parse(text.trim()) }.getOrNull()?.let { parsed ->
                                        onSelectCustomDates(filter.customStartDate, parsed)
                                    }
                                },
                                label = { Text("Hasta (yyyy-MM-dd)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(onClick = { showFilters = !showFilters }) {
                            Text(if (showFilters) "Ocultar filtros" else "Filtros (insulina, ejercicio, sueño)")
                        }
                        if (filter.insulinId != null ||
                            filter.exerciseFilter != ExerciseFilter.ALL ||
                            filter.sleepFilter != SleepFilter.ALL ||
                            filter.moodOrNoteQuery.isNotBlank()
                        ) {
                            OutlinedButton(onClick = onClearReportFilters) {
                                Text("Limpiar")
                            }
                        }
                    }

                    if (showFilters) {
                        Text("Insulina:", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = filter.insulinId == null,
                                onClick = { onSelectReportInsulin(null) },
                                label = { Text("Todas") }
                            )
                            uiState.insulins.forEach { ins ->
                                FilterChip(
                                    selected = filter.insulinId == ins.id,
                                    onClick = { onSelectReportInsulin(ins.id) },
                                    label = { Text(ins.brandName) }
                                )
                            }
                        }

                        Text("Ejercicio:", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ExerciseFilter.entries.forEach { ex ->
                                FilterChip(
                                    selected = filter.exerciseFilter == ex,
                                    onClick = { onSelectReportExercise(ex) },
                                    label = { Text(ex.label) }
                                )
                            }
                        }

                        Text("Calidad de sueño:", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SleepFilter.entries.forEach { sl ->
                                FilterChip(
                                    selected = filter.sleepFilter == sl,
                                    onClick = { onSelectReportSleep(sl) },
                                    label = { Text(sl.label) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = filter.moodOrNoteQuery,
                            onValueChange = onUpdateReportMoodQuery,
                            label = { Text("Buscar ánimo, comida, lugar o nota") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Vista previa clínica resumida
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val avgText = summary.averageMgDl?.let { "$it mg/dL (mín ${summary.minMgDl} / máx ${summary.maxMgDl})" } ?: "Sin glucosas"
                            val a1cText = summary.estimatedHbA1c?.let { "$it%" } ?: "< ${ClinicalMetrics.MIN_READINGS_FOR_EHBA1C} lecturas"
                            Text(
                                text = "Vista previa (${summary.totalEntries} registros · ${summary.readingsCount} glucosas)",
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text("Promedio: $avgText · eHbA1c*: $a1cText", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "En rango 70–180: ${summary.pctInRangeGreen}% · Moderado: ${summary.pctElevatedOrange}% · Bajo: ${summary.pctLowRed}% · Alto: ${summary.pctHighRed}%",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "Promedio insulina/día: Lantus ${summary.avgDailyLantusUnits} U · Humalog ${summary.avgDailyHumalogUnits} U",
                                style = MaterialTheme.typography.bodySmall
                            )
                            val previewItems = rep.filteredEntries.take(3)
                            if (previewItems.isNotEmpty()) {
                                val insMap = uiState.insulins.associate { it.id to it.brandName }
                                previewItems.forEach { item ->
                                    val (d, t) = ReportAnalytics.formatEntryTimestamp(item.entry.occurredAt)
                                    val gStr = item.glucose?.let { "${it.valueMgDl} mg/dL" } ?: "--"
                                    val doseStr = item.doses.joinToString(", ") { dose ->
                                        "${insMap[dose.insulinId] ?: dose.insulinId} ${dose.units}U (${InjectionSite.fromDb(dose.injectionSite).shortLabel})"
                                    }.ifBlank { "" }
                                    val ctxStr = ReportAnalytics.describeContext(item)
                                    val tail = listOf(doseStr, ctxStr).filter { it.isNotBlank() }.joinToString(" · ")
                                    Text(
                                        text = "• ${d.substring(5)} $t | $gStr${if (tail.isNotBlank()) " · $tail" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Button(
                            onClick = onExportPdf,
                            enabled = !rep.isExporting
                        ) {
                            Text("Exportar PDF")
                        }
                        OutlinedButton(
                            onClick = onExportCsv,
                            enabled = !rep.isExporting
                        ) {
                            Text("Exportar CSV")
                        }
                        OutlinedButton(
                            onClick = onExportJson,
                            enabled = !rep.isExporting
                        ) {
                            Text("Exportar JSON")
                        }
                    }

                    if (rep.isExporting) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    rep.exportMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Gemini Flash AI Settings (Slice 3)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Asistente de Voz e IA (Gemini Flash)", fontWeight = FontWeight.Bold)
                    Text(
                        text = if (uiState.voice.hasApiKey) {
                            "API Key guardada (cifrada): ${uiState.voice.maskedApiKey}"
                        } else {
                            "Sin API Key configurada. Pega tu clave gratuita de Google AI Studio:"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.voice.hasApiKey) ClinicalColors.InRangeGreenBright else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text("Pegar Gemini API Key (AIza...)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Button(
                            onClick = {
                                onSaveApiKey(apiKeyInput)
                                apiKeyInput = ""
                            },
                            enabled = apiKeyInput.isNotBlank()
                        ) {
                            Text("Guardar Key")
                        }
                        OutlinedButton(
                            onClick = onTestGeminiConnection,
                            enabled = uiState.voice.hasApiKey && !uiState.voice.isTestingApi
                        ) {
                            Text("Probar conexión")
                        }
                        if (uiState.voice.hasApiKey) {
                            OutlinedButton(onClick = onClearApiKey) {
                                Text("Borrar")
                            }
                        }
                    }

                    Text("Modelo Gemini Flash activo:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.voice.availableFlashModels.take(6).forEach { model ->
                            FilterChip(
                                selected = uiState.voice.selectedModel == model,
                                onClick = { onSelectGeminiModel(model) },
                                label = { Text(model) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customModelInput,
                            onValueChange = { customModelInput = it },
                            label = { Text("Modelo manual") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { onSelectGeminiModel(customModelInput) },
                            enabled = customModelInput.isNotBlank()
                        ) {
                            Text("Usar")
                        }
                    }

                    if (uiState.voice.isTestingApi) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    uiState.voice.apiTestMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Glucómetro Accu-Chek Guide Wizard (Slice 2)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Glucómetro Accu-Chek Guide (BLE 0x1808)", fontWeight = FontWeight.Bold)

                    val paired = uiState.ble.pairedMeter
                    if (paired == null) {
                        Text(
                            "1. En tu medidor ve a Configuración → Inalámbrico → Emparejar.\n" +
                                "2. Pulsa buscar abajo y acepta el PIN de 6 dígitos en pantalla.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (uiState.ble.isScanning) {
                                        onStopScan()
                                    } else {
                                        runWithBlePermissions { onStartScan() }
                                    }
                                },
                                enabled = !uiState.ble.isSyncing
                            ) {
                                Text(if (uiState.ble.isScanning) "Detener búsqueda" else "Buscar Accu-Chek Guide")
                            }
                        }
                    } else {
                        val lastSyncStr = paired.lastSyncEpochMs?.let { epoch ->
                            Instant.ofEpochMilli(epoch)
                                .atZone(ZoneId.systemDefault())
                                .toLocalDateTime()
                                .format(DateTimeFormatter.ofPattern("dd MMM HH:mm", Locale("es", "MX")))
                        } ?: "Sin sincronización previa"

                        Text(
                            text = "Conectado: ${paired.name} (${paired.address})",
                            color = ClinicalColors.InRangeGreenBright,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Última sync: $lastSyncStr · Secuencia: ${if (paired.lastSequenceNumber >= 0) paired.lastSequenceNumber else "--"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { runWithBlePermissions { onSyncNow() } },
                                enabled = !uiState.ble.isSyncing,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Sincronizar ahora")
                            }
                            OutlinedButton(
                                onClick = onUnpair,
                                enabled = !uiState.ble.isSyncing
                            ) {
                                Text("Desvincular")
                            }
                        }
                    }

                    if (uiState.ble.isScanning || uiState.ble.isSyncing) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    uiState.ble.statusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Notificación discreta BLE", fontWeight = FontWeight.Medium)
                            Text(
                                "Avisar al recibir nueva lectura para agregar contexto.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.user?.notifyOnBleReading ?: true,
                            onCheckedChange = onToggleBleNotification
                        )
                    }
                }
            }
        }

        if (uiState.ble.discoveredDevices.isNotEmpty() && uiState.ble.pairedMeter == null) {
            items(uiState.ble.discoveredDevices, key = { it.address }) { dev ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val badge = if (dev.isAlreadyBonded) " (Ya vinculado en Pixel)" else ""
                            Text("${dev.name}$badge", fontWeight = FontWeight.SemiBold)
                            Text(
                                "${dev.address}${if (dev.rssi != 0) " · Señal ${dev.rssi} dBm" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { runWithBlePermissions { onPairDevice(dev.address, dev.name) } },
                            enabled = !uiState.ble.isSyncing
                        ) {
                            Text("Emparejar")
                        }
                    }
                }
            }
        }

        // Resumen estadístico
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Resumen últimos 90 días", fontWeight = FontWeight.Bold)
                    Text("Mediciones acumuladas: ${uiState.recentReadingsCount}")
                    Text(
                        text = uiState.estimatedHbA1c?.let { "eHbA1c orientativa: $it%" }
                            ?: "eHbA1c orientativa disponible al alcanzar ${ClinicalMetrics.MIN_READINGS_FOR_EHBA1C} lecturas."
                    )
                    Text(
                        text = "Aviso: estimación orientativa, no sustituye análisis de laboratorio.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

package com.sugarcheck.app.ui.dashboard

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.sugarcheck.app.data.local.entity.LogEntryEntity
import com.sugarcheck.app.data.local.entity.LogEntryWithDetails
import com.sugarcheck.app.data.repository.ManualEntryDraft
import com.sugarcheck.app.domain.model.AiSyncStatus
import com.sugarcheck.app.domain.model.ClinicalMetrics
import com.sugarcheck.app.domain.model.ExercisePhase
import com.sugarcheck.app.domain.model.GlucoseRangeZone
import com.sugarcheck.app.domain.model.InjectionSite
import com.sugarcheck.app.domain.model.MealRelation
import com.sugarcheck.app.domain.model.SleepQuality
import com.sugarcheck.app.ui.SugarCheckUiState
import com.sugarcheck.app.ui.theme.ClinicalColors
import com.sugarcheck.app.ui.voice.VoiceCaptureSheet
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DashboardScreen(
    uiState: SugarCheckUiState,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onSaveManual: (ManualEntryDraft) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onSyncBleNow: () -> Unit,
    onOpenBleSetup: () -> Unit,
    onOpenVoiceCapture: (autoStartMic: Boolean) -> Unit,
    onOpenVoiceDraft: (LogEntryEntity) -> Unit,
    onRetryPendingDrafts: () -> Unit,
    onCloseVoiceCapture: () -> Unit,
    onToggleMic: () -> Unit,
    onTranscriptChange: (String) -> Unit,
    onAnalyzeVoice: () -> Unit,
    onSaveVoiceOffline: () -> Unit,
    onStartEditByVoice: () -> Unit,
    onConfirmVoiceEntry: (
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
    val context = LocalContext.current
    var showManualSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onOpenVoiceCapture(granted)
    }

    fun launchVoiceSheet() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onOpenVoiceCapture(true)
        } else {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val lowBelow = uiState.user?.targetLowRedBelow ?: 70
    val greenMax = uiState.user?.targetGreenMax ?: 180
    val orangeMax = uiState.user?.targetOrangeMax ?: 250

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SmallFloatingActionButton(onClick = { showManualSheet = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Registro manual")
                }
                FloatingActionButton(onClick = { launchVoiceSheet() }) {
                    Icon(Icons.Default.Mic, contentDescription = "Dictar por voz")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Day header + BLE pill
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onPreviousDay) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Día anterior")
                        }
                        Text(
                            text = formatDayTitle(uiState.selectedDate),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(
                            onClick = onNextDay,
                            enabled = uiState.selectedDate.isBefore(LocalDate.now())
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Día siguiente")
                        }
                    }
                    val bleLabel = when {
                        uiState.ble.isSyncing -> "BLE: Sincronizando..."
                        uiState.ble.pairedMeter != null -> "BLE: Listo"
                        else -> "BLE: Vincular"
                    }
                    AssistChip(
                        onClick = {
                            if (uiState.ble.pairedMeter != null) {
                                onSyncBleNow()
                                scope.launch {
                                    snackbarHostState.showSnackbar("Sincronizando lecturas con Accu-Chek Guide...")
                                }
                            } else {
                                onOpenBleSetup()
                            }
                        },
                        label = {
                            Text(
                                text = bleLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.ble.pairedMeter != null) {
                                    ClinicalColors.InRangeGreenBright
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    )
                }
            }

            // Summary metrics
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SummaryCard(
                        title = "Promedio hoy",
                        value = uiState.dayAverageMgDl?.let { "$it mg/dL" } ?: "--",
                        modifier = Modifier.weight(1f)
                    )
                    SummaryCard(
                        title = "eHbA1c*",
                        value = uiState.estimatedHbA1c?.let { "$it%" }
                            ?: "${uiState.recentReadingsCount}/${ClinicalMetrics.MIN_READINGS_FOR_EHBA1C} lect.",
                        modifier = Modifier.weight(1f)
                    )
                    val penLabel = if (uiState.activePens.isEmpty()) {
                        "Sin plumas"
                    } else {
                        uiState.activePens.joinToString(" · ") { "${it.brandName.first()}:${it.daysRemaining}d" }
                    }
                    SummaryCard(
                        title = "Plumas 30d",
                        value = penLabel,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // mySugr-style chart
            item {
                MySugrChart(
                    selectedDate = uiState.selectedDate,
                    entries = uiState.dayEntries,
                    lowBelow = lowBelow,
                    greenMax = greenMax,
                    orangeMax = orangeMax
                )
            }

            if (uiState.pendingVoiceDrafts.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Borradores de voz pendientes (${uiState.pendingVoiceDrafts.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = ClinicalColors.ElevatedOrange
                        )
                        if (uiState.pendingVoiceDrafts.any { it.aiStatus == AiSyncStatus.PENDING_PARSE.dbValue }) {
                            AssistChip(
                                onClick = onRetryPendingDrafts,
                                label = { Text("Procesar pendientes", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                items(uiState.pendingVoiceDrafts, key = { "draft-${it.id}" }) { draft ->
                    val isReady = draft.aiStatus == AiSyncStatus.NEEDS_CONFIRMATION.dbValue
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenVoiceDraft(draft) },
                        border = BorderStroke(
                            1.dp,
                            if (isReady) ClinicalColors.InRangeGreenBright else ClinicalColors.ElevatedOrange
                        ),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (isReady) "Listo para confirmar" else "Pendiente de red (offline)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isReady) ClinicalColors.InRangeGreenBright else ClinicalColors.ElevatedOrange
                                )
                                Text(
                                    text = draft.rawVoiceTranscript ?: "",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            IconButton(onClick = { onDeleteEntry(draft.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Descartar borrador")
                            }
                        }
                    }
                }
            }

            // Logbook title
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Línea de tiempo", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${uiState.dayEntries.size} registros",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (uiState.dayEntries.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Sin registros en este día", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Toca el botón + para registrar tu glucosa, dosis de insulina, comida o estado.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(uiState.dayEntries, key = { it.entry.id }) { item ->
                    LogEntryCard(item = item, onDelete = { onDeleteEntry(item.entry.id) })
                }
            }
        }
    }

    if (showManualSheet) {
        ManualEntrySheet(
            insulins = uiState.insulins,
            locations = uiState.savedLocations,
            suggestedSite = uiState.suggestedSiteForSelected,
            onDismiss = { showManualSheet = false },
            onSave = { draft ->
                onSaveManual(draft)
                showManualSheet = false
            }
        )
    }

    if (uiState.voice.isSheetOpen) {
        VoiceCaptureSheet(
            voiceState = uiState.voice,
            insulins = uiState.insulins,
            locations = uiState.savedLocations,
            suggestedSite = uiState.suggestedSiteForSelected,
            onDismiss = onCloseVoiceCapture,
            onToggleMic = {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) onToggleMic() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onTranscriptChange = onTranscriptChange,
            onAnalyzeWithGemini = onAnalyzeVoice,
            onSaveOfflineDraft = onSaveVoiceOffline,
            onStartEditByVoice = onStartEditByVoice,
            onConfirmAndSave = onConfirmVoiceEntry
        )
    }
}

@Composable
private fun SummaryCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LogEntryCard(item: LogEntryWithDetails, onDelete: () -> Unit) {
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()) }
    val localTime = Instant.ofEpochMilli(item.entry.occurredAt)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .format(timeFormatter)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(localTime, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    item.glucose?.let { g ->
                        val zone = GlucoseRangeZone.fromDb(g.rangeZone)
                        val bleTag = if (g.isBleSynced) " · BLE" else ""
                        Text(
                            text = "${g.valueMgDl} mg/dL (${zone.label})$bleTag",
                            color = ClinicalColors.forZone(zone),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                item.doses.forEach { dose ->
                    val brand = if (dose.insulinId == ClinicalMetrics.LANTUS_ID) "Lantus" else "Humalog"
                    val site = InjectionSite.fromDb(dose.injectionSite).displayName
                    val rel = MealRelation.fromDb(dose.mealRelation).label
                    Text(
                        text = "$brand · ${dose.units} U · $site ($rel)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                item.meals.forEach { meal ->
                    val carbs = meal.carbsConfirmedG?.let { " (~${it}g carbos)" } ?: ""
                    Text("Comida: ${meal.description}$carbs", style = MaterialTheme.typography.bodySmall)
                }

                val contextTags = buildList {
                    if (item.entry.wakeUp) add("Al despertar")
                    SleepQuality.fromDb(item.entry.sleepQuality)?.let { add(it.label) }
                    ExercisePhase.fromDb(item.entry.exercisePhase)?.let { add(it.label) }
                    item.entry.feelingText?.let { add(it) }
                    item.entry.locationLabel?.let { add(it) }
                }
                if (contextTags.isNotEmpty()) {
                    Text(
                        text = contextTags.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = "Eliminar",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatDayTitle(date: LocalDate): String {
    val today = LocalDate.now()
    return when (date) {
        today -> "Hoy"
        today.minusDays(1) -> "Ayer"
        else -> date.format(DateTimeFormatter.ofPattern("dd MMM", Locale("es", "MX")))
    }
}

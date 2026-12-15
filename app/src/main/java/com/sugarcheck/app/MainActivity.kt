package com.sugarcheck.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sugarcheck.app.data.alarm.ReminderNotificationHelper
import com.sugarcheck.app.domain.model.InjectionSite
import com.sugarcheck.app.domain.model.MealRelation
import com.sugarcheck.app.ui.PendingReminderConfirm
import com.sugarcheck.app.ui.SugarCheckViewModel
import com.sugarcheck.app.ui.dashboard.DashboardScreen
import com.sugarcheck.app.ui.insulins.InsulinsScreen
import com.sugarcheck.app.ui.insulins.RotationScreen
import com.sugarcheck.app.ui.reports.ReportsAndSettingsScreen
import com.sugarcheck.app.ui.theme.SugarCheckTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val pendingIntentState = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingIntentState.value = intent
        val app = application as SugarCheckApplication
        setContent {
            SugarCheckTheme {
                val viewModel: SugarCheckViewModel = viewModel(
                    factory = SugarCheckViewModel.Factory(
                        application = app,
                        repository = app.container.repository,
                        bleManager = app.container.bleManager,
                        blePreferences = app.container.blePreferences,
                        aiPreferences = app.container.aiPreferences,
                        geminiClient = app.container.geminiClient
                    )
                )
                SugarCheckAppRoot(
                    viewModel = viewModel,
                    pendingIntent = pendingIntentState.value,
                    onConsumeIntent = { pendingIntentState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingIntentState.value = intent
    }
}

@Composable
private fun SugarCheckAppRoot(
    viewModel: SugarCheckViewModel,
    pendingIntent: Intent?,
    onConsumeIntent: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(pendingIntent) {
        val intent = pendingIntent ?: return@LaunchedEffect
        val openTab = intent.getIntExtra(ReminderNotificationHelper.EXTRA_OPEN_TAB, -1)
        if (openTab in 0..3) {
            selectedTab = openTab
        }
        val ruleId = intent.getStringExtra(ReminderNotificationHelper.EXTRA_REMINDER_RULE_ID)
        if (!ruleId.isNullOrBlank()) {
            val mode = intent.getStringExtra(ReminderNotificationHelper.EXTRA_REMINDER_MODE)
            val isOtherTime = mode == ReminderNotificationHelper.MODE_OTHER_TIME
            viewModel.openReminderConfirmation(ruleId = ruleId, isOtherTimeMode = isOtherTime)
        }
        onConsumeIntent()
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = "Hoy") },
                    label = { Text("Hoy") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.TrackChanges, contentDescription = "Rotación") },
                    label = { Text("Rotación") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Medication, contentDescription = "Insulinas") },
                    label = { Text("Insulinas") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Assessment, contentDescription = "Reportes") },
                    label = { Text("Reportes") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> DashboardScreen(
                    uiState = uiState,
                    onPreviousDay = viewModel::selectPreviousDay,
                    onNextDay = viewModel::selectNextDay,
                    onSaveManual = viewModel::saveManualEntry,
                    onDeleteEntry = viewModel::deleteEntry,
                    onSyncBleNow = viewModel::syncPairedMeterNow,
                    onOpenBleSetup = { selectedTab = 3 },
                    onOpenVoiceCapture = viewModel::openVoiceCapture,
                    onOpenVoiceDraft = viewModel::openPendingVoiceDraft,
                    onRetryPendingDrafts = viewModel::syncPendingVoiceDraftsNow,
                    onCloseVoiceCapture = viewModel::closeVoiceCapture,
                    onToggleMic = viewModel::toggleMicListening,
                    onTranscriptChange = viewModel::updateVoiceTranscript,
                    onAnalyzeVoice = viewModel::analyzeVoiceWithGemini,
                    onSaveVoiceOffline = viewModel::saveVoiceDraftOffline,
                    onStartEditByVoice = viewModel::startEditByVoice,
                    onConfirmVoiceEntry = viewModel::confirmAndSaveVoiceEntry
                )
                1 -> RotationScreen(
                    uiState = uiState,
                    onSelectInsulin = viewModel::selectRotationInsulin
                )
                2 -> InsulinsScreen(
                    uiState = uiState,
                    onOpenNewPen = viewModel::openNewPen,
                    onToggleReminder = viewModel::toggleReminderEnabled,
                    onUpdateReminderTime = viewModel::updateReminderTime,
                    onCreateReminder = viewModel::createReminder,
                    onDeleteReminder = viewModel::deleteReminder,
                    onTestReminderNow = viewModel::testReminderNotificationNow
                )
                else -> ReportsAndSettingsScreen(
                    uiState = uiState,
                    onSelectReportPeriod = viewModel::updateReportPeriod,
                    onSelectCustomDates = viewModel::updateReportCustomDates,
                    onSelectReportInsulin = viewModel::updateReportInsulinFilter,
                    onSelectReportExercise = viewModel::updateReportExerciseFilter,
                    onSelectReportSleep = viewModel::updateReportSleepFilter,
                    onUpdateReportMoodQuery = viewModel::updateReportMoodQuery,
                    onClearReportFilters = viewModel::clearReportFilters,
                    onExportPdf = viewModel::exportReportPdf,
                    onExportCsv = viewModel::exportReportCsv,
                    onExportJson = viewModel::exportReportJson,
                    onStartScan = viewModel::startBleScan,
                    onStopScan = viewModel::stopBleScan,
                    onPairDevice = viewModel::pairAndSyncDevice,
                    onSyncNow = viewModel::syncPairedMeterNow,
                    onUnpair = viewModel::unpairMeter,
                    onToggleBleNotification = viewModel::setNotifyOnBleReading,
                    onSaveApiKey = viewModel::saveGeminiApiKey,
                    onClearApiKey = viewModel::clearGeminiApiKey,
                    onSelectGeminiModel = viewModel::selectGeminiModel,
                    onTestGeminiConnection = viewModel::testGeminiConnection
                )
            }
        }
    }

    uiState.pendingReminderConfirm?.let { pending ->
        ReminderConfirmationDialog(
            pending = pending,
            onDismiss = viewModel::dismissReminderConfirmation,
            onConfirm = { units, site, meal, administeredAt ->
                viewModel.confirmReminderDose(
                    ruleId = pending.ruleId,
                    insulinId = pending.insulinId,
                    units = units,
                    injectionSite = site,
                    mealRelation = meal,
                    administeredAt = administeredAt
                )
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderConfirmationDialog(
    pending: PendingReminderConfirm,
    onDismiss: () -> Unit,
    onConfirm: (units: Float, site: InjectionSite, meal: MealRelation, administeredAt: Long) -> Unit
) {
    var unitsText by remember(pending.ruleId) {
        mutableStateOf(
            if (pending.defaultUnits % 1f == 0f) pending.defaultUnits.toInt().toString()
            else pending.defaultUnits.toString()
        )
    }
    var selectedSite by remember(pending.ruleId) { mutableStateOf(pending.suggestedSite) }
    var selectedMeal by remember(pending.ruleId) { mutableStateOf(MealRelation.NONE) }
    var showTimeEditor by remember(pending.ruleId) { mutableStateOf(pending.isOtherTimeMode) }
    var chosenTimestampMs by remember(pending.ruleId) { mutableLongStateOf(pending.initialTimestampMs) }

    val zoneId = ZoneId.systemDefault()
    val chosenZdt = remember(chosenTimestampMs) {
        Instant.ofEpochMilli(chosenTimestampMs).atZone(zoneId)
    }
    var customHourText by remember(chosenTimestampMs) {
        mutableStateOf(String.format(Locale.getDefault(), "%02d", chosenZdt.hour))
    }
    var customMinuteText by remember(chosenTimestampMs) {
        mutableStateOf(String.format(Locale.getDefault(), "%02d", chosenZdt.minute))
    }
    val timeLabel = chosenZdt.format(DateTimeFormatter.ofPattern("HH:mm"))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confirmar ${pending.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Insulina: ${pending.insulinBrand} · Hora: $timeLabel hrs",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = unitsText,
                    onValueChange = { input ->
                        unitsText = input.filter { it.isDigit() || it == '.' }
                    },
                    label = { Text("Unidades (U)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Sitio de inyección (★ sugerido):", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    pending.allowedSites.forEach { site ->
                        val isSuggested = site == pending.suggestedSite
                        FilterChip(
                            selected = selectedSite == site,
                            onClick = { selectedSite = site },
                            label = {
                                Text(if (isSuggested) "★ ${site.shortLabel}" else site.shortLabel)
                            }
                        )
                    }
                }
                Text("Relación con comida:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MealRelation.entries.forEach { relation ->
                        FilterChip(
                            selected = selectedMeal == relation,
                            onClick = { selectedMeal = relation },
                            label = { Text(relation.label) }
                        )
                    }
                }
                if (showTimeEditor) {
                    Text("Hora real de aplicación:", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(-30L, -15L, 0L).forEach { deltaMin ->
                            val label = if (deltaMin == 0L) "Ahora" else "${deltaMin} min"
                            FilterChip(
                                selected = false,
                                onClick = {
                                    chosenTimestampMs = System.currentTimeMillis() + deltaMin * 60_000L
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customHourText,
                            onValueChange = {
                                val filtered = it.filter(Char::isDigit).take(2)
                                customHourText = filtered
                                val h = filtered.toIntOrNull()
                                val m = customMinuteText.toIntOrNull()
                                if (h != null && h in 0..23 && m != null && m in 0..59) {
                                    chosenTimestampMs = chosenZdt.toLocalDate()
                                        .atTime(h, m)
                                        .atZone(zoneId)
                                        .toInstant()
                                        .toEpochMilli()
                                }
                            },
                            label = { Text("Hora") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customMinuteText,
                            onValueChange = {
                                val filtered = it.filter(Char::isDigit).take(2)
                                customMinuteText = filtered
                                val h = customHourText.toIntOrNull()
                                val m = filtered.toIntOrNull()
                                if (h != null && h in 0..23 && m != null && m in 0..59) {
                                    chosenTimestampMs = chosenZdt.toLocalDate()
                                        .atTime(h, m)
                                        .atZone(zoneId)
                                        .toInstant()
                                        .toEpochMilli()
                                }
                            },
                            label = { Text("Min") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    TextButton(onClick = { showTimeEditor = true }) {
                        Text("Me inyecté a otra hora")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val units = unitsText.toFloatOrNull()?.takeIf { it > 0f } ?: pending.defaultUnits
                onConfirm(units, selectedSite, selectedMeal, chosenTimestampMs)
            }) {
                Text("Confirmar dosis")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

package com.sugarcheck.app.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sugarcheck.app.data.alarm.ReminderAlarmScheduler
import com.sugarcheck.app.data.alarm.ReminderNotificationHelper
import com.sugarcheck.app.data.ble.AccuChekBleManager
import com.sugarcheck.app.data.ble.BlePreferences
import com.sugarcheck.app.data.ble.BleSyncResult
import com.sugarcheck.app.data.ble.DiscoveredBleDevice
import com.sugarcheck.app.data.ble.PairedMeterInfo
import com.sugarcheck.app.data.export.ReportExporter
import com.sugarcheck.app.data.local.entity.InsulinPenEntity
import com.sugarcheck.app.data.local.entity.LogEntryEntity
import com.sugarcheck.app.data.local.entity.LogEntryWithDetails
import com.sugarcheck.app.data.local.entity.ReminderRuleEntity
import com.sugarcheck.app.data.local.entity.SavedLocationEntity
import com.sugarcheck.app.data.local.entity.UserEntity
import com.sugarcheck.app.data.local.entity.UserInsulinEntity
import com.sugarcheck.app.data.local.prefs.SecureAiPreferences
import com.sugarcheck.app.data.remote.gemini.GeminiCallResult
import com.sugarcheck.app.data.remote.gemini.GeminiVoiceClient
import com.sugarcheck.app.data.remote.gemini.VoiceExtractionResult
import com.sugarcheck.app.data.remote.gemini.VoiceJsonParser
import com.sugarcheck.app.data.repository.ManualEntryDraft
import com.sugarcheck.app.data.repository.SugarCheckRepository
import com.sugarcheck.app.data.voice.SpeechCaptureHelper
import com.sugarcheck.app.data.voice.SpeechCaptureState
import com.sugarcheck.app.data.worker.PenExpiryCheckWorker
import com.sugarcheck.app.data.worker.PendingVoiceSyncWorker
import com.sugarcheck.app.domain.model.AiSyncStatus
import com.sugarcheck.app.domain.model.ClinicalMetrics
import com.sugarcheck.app.domain.model.ExerciseFilter
import com.sugarcheck.app.domain.model.ExercisePhase
import com.sugarcheck.app.domain.model.InjectionSite
import com.sugarcheck.app.domain.model.MealRelation
import com.sugarcheck.app.domain.model.ReportAnalytics
import com.sugarcheck.app.domain.model.ReportFilter
import com.sugarcheck.app.domain.model.ReportPeriod
import com.sugarcheck.app.domain.model.ReportSummary
import com.sugarcheck.app.domain.model.SleepFilter
import com.sugarcheck.app.domain.model.SleepQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ceil

data class DayInjectionSummary(
    val totalCount: Int = 0,
    val lantusCount: Int = 0,
    val lantusUnits: Float = 0f,
    val humalogCount: Int = 0,
    val humalogUnits: Float = 0f
)

data class ActivePenUi(
    val pen: InsulinPenEntity,
    val brandName: String,
    val genericName: String,
    val daysRemaining: Int,
    val progressFraction: Float
)

data class BleUiState(
    val pairedMeter: PairedMeterInfo? = null,
    val isScanning: Boolean = false,
    val discoveredDevices: List<DiscoveredBleDevice> = emptyList(),
    val isSyncing: Boolean = false,
    val statusMessage: String? = null
)

data class VoiceUiState(
    val isSheetOpen: Boolean = false,
    val activeDraftId: String? = null,
    val speech: SpeechCaptureState = SpeechCaptureState(),
    val isProcessingAi: Boolean = false,
    val isEditByVoiceMode: Boolean = false,
    val extraction: VoiceExtractionResult? = null,
    val aiError: String? = null,
    val canSaveOffline: Boolean = false,
    val hasApiKey: Boolean = false,
    val maskedApiKey: String? = null,
    val selectedModel: String = SecureAiPreferences.DEFAULT_MODEL,
    val availableFlashModels: List<String> = SecureAiPreferences.SUGGESTED_FLASH_MODELS,
    val isTestingApi: Boolean = false,
    val apiTestMessage: String? = null
)

data class PendingReminderConfirm(
    val ruleId: String,
    val title: String,
    val insulinId: String,
    val insulinBrand: String,
    val defaultUnits: Float,
    val allowedSites: List<InjectionSite>,
    val suggestedSite: InjectionSite,
    val isOtherTimeMode: Boolean,
    val initialTimestampMs: Long
)

data class ReportUiState(
    val filter: ReportFilter = ReportFilter(),
    val startDate: LocalDate = LocalDate.now().minusDays(6),
    val endDate: LocalDate = LocalDate.now(),
    val filteredEntries: List<LogEntryWithDetails> = emptyList(),
    val summary: ReportSummary = ReportSummary(),
    val isExporting: Boolean = false,
    val exportMessage: String? = null
)

data class SugarCheckUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val user: UserEntity? = null,
    val dayEntries: List<LogEntryWithDetails> = emptyList(),
    val pendingVoiceDrafts: List<LogEntryEntity> = emptyList(),
    val dayAverageMgDl: Int? = null,
    val estimatedHbA1c: Double? = null,
    val recentReadingsCount: Int = 0,
    val insulins: List<UserInsulinEntity> = emptyList(),
    val activePens: List<ActivePenUi> = emptyList(),
    val savedLocations: List<SavedLocationEntity> = emptyList(),
    val reminders: List<ReminderRuleEntity> = emptyList(),
    val dayInjectionSummary: DayInjectionSummary = DayInjectionSummary(),
    val selectedRotationInsulinId: String = ClinicalMetrics.LANTUS_ID,
    val lastUsedBySiteForSelected: Map<InjectionSite, Long> = emptyMap(),
    val suggestedSiteForSelected: InjectionSite? = null,
    val ble: BleUiState = BleUiState(),
    val voice: VoiceUiState = VoiceUiState(),
    val pendingReminderConfirm: PendingReminderConfirm? = null,
    val report: ReportUiState = ReportUiState()
)

@OptIn(ExperimentalCoroutinesApi::class)
class SugarCheckViewModel(
    private val application: Application,
    private val repository: SugarCheckRepository,
    private val bleManager: AccuChekBleManager,
    private val blePreferences: BlePreferences,
    private val aiPreferences: SecureAiPreferences,
    private val geminiClient: GeminiVoiceClient,
    private val speechHelper: SpeechCaptureHelper
) : ViewModel() {

    private val selectedDate = MutableStateFlow(LocalDate.now())
    private val selectedRotationInsulinId = MutableStateFlow(ClinicalMetrics.LANTUS_ID)
    private val bleUiState = MutableStateFlow(BleUiState(pairedMeter = blePreferences.getPairedMeter()))
    private val voiceUiState = MutableStateFlow(initialVoiceUiState())
    private val pendingReminderConfirmState = MutableStateFlow<PendingReminderConfirm?>(null)
    private val reportFilterState = MutableStateFlow(ReportFilter())
    private val reportExportStatus = MutableStateFlow<Pair<Boolean, String?>>(false to null)
    private val zoneId = ZoneId.systemDefault()
    private var scanJob: Job? = null

    init {
        viewModelScope.launch {
            speechHelper.state.collect { speechState ->
                voiceUiState.value = voiceUiState.value.copy(speech = speechState)
            }
        }
    }

    private fun initialVoiceUiState(): VoiceUiState {
        val key = aiPreferences.getApiKey()
        return VoiceUiState(
            hasApiKey = key != null,
            maskedApiKey = key?.let(::maskKey),
            selectedModel = aiPreferences.getModel()
        )
    }

    private val dayEntriesFlow = selectedDate.flatMapLatest { date ->
        val start = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        repository.observeDayEntries(start, end)
    }

    private val lastUsedBySiteFlow = selectedRotationInsulinId.flatMapLatest { insulinId ->
        repository.observeLastUsedBySite(insulinId)
    }

    private val baseDataFlow = combine(
        repository.observeUser(),
        repository.observeActiveInsulins(),
        repository.observeActivePens(),
        repository.observeLocations(),
        repository.observeReminders()
    ) { user, insulins, pens, locations, reminders ->
        BaseDataTuple(user, insulins, pens, locations, reminders)
    }

    private val metricsFlow = combine(
        selectedDate,
        dayEntriesFlow,
        repository.observeRecentGlucoseValues(daysBack = 90),
        repository.observePendingVoiceDrafts()
    ) { date, entries, recentValues, drafts ->
        MetricsTuple(date, entries, recentValues, drafts)
    }

    private val reportRawEntriesFlow = reportFilterState.flatMapLatest { filter ->
        val (startMs, endMs) = ReportAnalytics.resolveEpochBounds(filter, zoneId = zoneId)
        repository.observeDayEntries(startMs, endMs)
    }

    private val reportStateFlow = combine(
        reportFilterState,
        reportRawEntriesFlow,
        repository.observeUser(),
        reportExportStatus
    ) { filter, rawEntries, user, exportStatus ->
        val (startDate, endDate) = ReportAnalytics.resolveDateRange(filter)
        val filtered = ReportAnalytics.filterEntries(rawEntries, filter)
        val summary = ReportAnalytics.computeSummary(filtered, startDate, endDate, user)
        ReportUiState(
            filter = filter,
            startDate = startDate,
            endDate = endDate,
            filteredEntries = filtered,
            summary = summary,
            isExporting = exportStatus.first,
            exportMessage = exportStatus.second
        )
    }

    private val extrasFlow = combine(
        bleUiState,
        voiceUiState,
        pendingReminderConfirmState,
        reportStateFlow
    ) { ble, voice, pendingReminder, report ->
        ExtrasTuple(ble, voice, pendingReminder, report)
    }

    val uiState: StateFlow<SugarCheckUiState> = combine(
        baseDataFlow,
        metricsFlow,
        selectedRotationInsulinId,
        lastUsedBySiteFlow,
        extrasFlow
    ) { base, metrics, rotationInsulinId, lastUsedBySite, extras ->
        val confirmedEntries = metrics.entries.filter {
            it.entry.aiStatus != AiSyncStatus.PENDING_PARSE.dbValue &&
                it.entry.aiStatus != AiSyncStatus.NEEDS_CONFIRMATION.dbValue
        }
        val dayReadings = confirmedEntries.mapNotNull { it.glucose?.valueMgDl }
        val dayAvg = if (dayReadings.isNotEmpty()) dayReadings.average().toInt() else null

        val allDoses = confirmedEntries.flatMap { it.doses }
        val lantusDoses = allDoses.filter { it.insulinId == ClinicalMetrics.LANTUS_ID }
        val humalogDoses = allDoses.filter { it.insulinId == ClinicalMetrics.HUMALOG_ID }
        val injectionSummary = DayInjectionSummary(
            totalCount = allDoses.size,
            lantusCount = lantusDoses.size,
            lantusUnits = lantusDoses.sumOf { it.units.toDouble() }.toFloat(),
            humalogCount = humalogDoses.size,
            humalogUnits = humalogDoses.sumOf { it.units.toDouble() }.toFloat()
        )

        val now = System.currentTimeMillis()
        val insulinById = base.insulins.associateBy { it.id }
        val pensUi = base.pens.map { pen ->
            val info = insulinById[pen.insulinId]
            val remainingMs = (pen.expiresAt - now).coerceAtLeast(0L)
            val daysLeft = ceil(remainingMs.toDouble() / SugarCheckRepository.DAY_MS).toInt()
            val elapsedFraction = ((now - pen.openedAt).toFloat() / (pen.shelfLifeDays * SugarCheckRepository.DAY_MS).toFloat())
                .coerceIn(0f, 1f)
            ActivePenUi(
                pen = pen,
                brandName = info?.brandName ?: "Insulina",
                genericName = info?.genericName ?: "",
                daysRemaining = daysLeft,
                progressFraction = elapsedFraction
            )
        }

        val selectedInsulin = insulinById[rotationInsulinId]
        val allowedSites = selectedInsulin?.let { InjectionSite.parseCsv(it.allowedSitesCsv) }
            ?: InjectionSite.entries
        val suggested = ClinicalMetrics.suggestNextSite(allowedSites, lastUsedBySite)

        SugarCheckUiState(
            selectedDate = metrics.date,
            user = base.user,
            dayEntries = confirmedEntries,
            pendingVoiceDrafts = metrics.drafts,
            dayAverageMgDl = dayAvg,
            estimatedHbA1c = ClinicalMetrics.estimateHbA1c(metrics.recentValues),
            recentReadingsCount = metrics.recentValues.size,
            insulins = base.insulins,
            activePens = pensUi,
            savedLocations = base.locations,
            reminders = base.reminders,
            dayInjectionSummary = injectionSummary,
            selectedRotationInsulinId = rotationInsulinId,
            lastUsedBySiteForSelected = lastUsedBySite,
            suggestedSiteForSelected = suggested,
            ble = extras.ble,
            voice = extras.voice,
            pendingReminderConfirm = extras.pendingReminder,
            report = extras.report
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SugarCheckUiState()
    )

    fun selectPreviousDay() {
        selectedDate.value = selectedDate.value.minusDays(1)
    }

    fun selectNextDay() {
        val next = selectedDate.value.plusDays(1)
        if (!next.isAfter(LocalDate.now())) {
            selectedDate.value = next
        }
    }

    fun selectRotationInsulin(insulinId: String) {
        selectedRotationInsulinId.value = insulinId
    }

    fun saveManualEntry(draft: ManualEntryDraft) {
        viewModelScope.launch {
            repository.saveManualEntry(draft)
        }
    }

    fun deleteEntry(entryId: String) {
        viewModelScope.launch {
            repository.deleteEntry(entryId)
        }
    }

    fun openNewPen(insulinId: String, shelfLifeDays: Int = 30) {
        viewModelScope.launch {
            repository.openNewPen(insulinId, shelfLifeDays)
            PenExpiryCheckWorker.enqueueImmediate(application)
        }
    }

    // --- Reminder Alarms & 1-Tap Confirmation (Slice 4) ---

    fun openReminderConfirmation(ruleId: String, isOtherTimeMode: Boolean) {
        viewModelScope.launch {
            val rule = repository.getReminderById(ruleId) ?: return@launch
            val insulins = repository.getActiveInsulinsList()
            val targetInsulin = rule.insulinId?.let { id -> insulins.firstOrNull { it.id == id } }
                ?: insulins.firstOrNull { it.id == ClinicalMetrics.LANTUS_ID }
                ?: insulins.firstOrNull()
                ?: return@launch
            val allowed = InjectionSite.parseCsv(targetInsulin.allowedSitesCsv).ifEmpty { InjectionSite.entries }
            val suggested = repository.getSuggestedSiteForInsulin(targetInsulin.id)
            pendingReminderConfirmState.value = PendingReminderConfirm(
                ruleId = rule.id,
                title = rule.title,
                insulinId = targetInsulin.id,
                insulinBrand = targetInsulin.brandName,
                defaultUnits = targetInsulin.defaultUnits ?: 10f,
                allowedSites = allowed,
                suggestedSite = suggested,
                isOtherTimeMode = isOtherTimeMode,
                initialTimestampMs = System.currentTimeMillis()
            )
        }
    }

    fun dismissReminderConfirmation() {
        pendingReminderConfirmState.value = null
    }

    fun confirmReminderDose(
        ruleId: String,
        insulinId: String,
        units: Float,
        injectionSite: InjectionSite,
        mealRelation: MealRelation,
        administeredAt: Long
    ) {
        viewModelScope.launch {
            repository.confirmReminderDose(
                ruleId = ruleId,
                insulinId = insulinId,
                units = units,
                injectionSite = injectionSite,
                mealRelation = mealRelation,
                administeredAt = administeredAt
            )
            ReminderNotificationHelper.cancelReminderNotification(application, ruleId)
            val rule = repository.getReminderById(ruleId)
            if (rule != null) {
                ReminderAlarmScheduler.scheduleRule(application, rule)
            }
            pendingReminderConfirmState.value = null
        }
    }

    fun toggleReminderEnabled(ruleId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setReminderEnabled(ruleId, enabled)
            val updated = repository.getReminderById(ruleId)
            if (updated != null && updated.isEnabled) {
                ReminderAlarmScheduler.scheduleRule(application, updated)
            } else {
                ReminderAlarmScheduler.cancelRule(application, ruleId)
            }
        }
    }

    fun updateReminderTime(ruleId: String, hour: Int, minute: Int) {
        viewModelScope.launch {
            repository.updateReminderTime(ruleId, hour, minute)
            val updated = repository.getReminderById(ruleId)
            if (updated != null && updated.isEnabled) {
                ReminderAlarmScheduler.scheduleRule(application, updated)
            }
        }
    }

    fun createReminder(insulinId: String?, title: String, hour: Int, minute: Int) {
        viewModelScope.launch {
            val cleanTitle = title.trim().ifEmpty { "Recordatorio de insulina" }
            val created = repository.saveNewReminder(insulinId, cleanTitle, hour, minute)
            ReminderAlarmScheduler.scheduleRule(application, created)
        }
    }

    fun deleteReminder(ruleId: String) {
        viewModelScope.launch {
            ReminderAlarmScheduler.cancelRule(application, ruleId)
            ReminderNotificationHelper.cancelReminderNotification(application, ruleId)
            repository.deleteReminder(ruleId)
        }
    }

    fun testReminderNotificationNow(ruleId: String) {
        viewModelScope.launch {
            val rule = repository.getReminderById(ruleId) ?: return@launch
            val insulin = rule.insulinId?.let { id ->
                repository.getActiveInsulinsList().firstOrNull { it.id == id }
            }
            val suggested = rule.insulinId?.let { id ->
                repository.getSuggestedSiteForInsulin(id)
            }
            ReminderNotificationHelper.showInsulinReminderNotification(
                context = application,
                rule = rule,
                insulin = insulin,
                suggestedSite = suggested
            )
        }
    }

    // --- Voice & Gemini Flash Actions (Slice 3) ---

    fun openVoiceCapture(autoStartMic: Boolean = true) {
        speechHelper.reset()
        voiceUiState.value = voiceUiState.value.copy(
            isSheetOpen = true,
            activeDraftId = null,
            isProcessingAi = false,
            isEditByVoiceMode = false,
            extraction = null,
            aiError = null,
            canSaveOffline = false
        )
        if (autoStartMic) {
            speechHelper.startListening()
        }
    }

    fun openPendingVoiceDraft(draft: LogEntryEntity) {
        speechHelper.reset()
        val transcript = draft.rawVoiceTranscript.orEmpty()
        speechHelper.updateTranscript(transcript)
        val parsed = if (draft.aiStatus == AiSyncStatus.NEEDS_CONFIRMATION.dbValue && !draft.notes.isNullOrBlank()) {
            VoiceJsonParser.parse(draft.notes)
        } else {
            null
        }
        voiceUiState.value = voiceUiState.value.copy(
            isSheetOpen = true,
            activeDraftId = draft.id,
            isProcessingAi = false,
            isEditByVoiceMode = false,
            extraction = parsed,
            aiError = null,
            canSaveOffline = false
        )
    }

    fun closeVoiceCapture() {
        speechHelper.stopAndRelease()
        voiceUiState.value = voiceUiState.value.copy(
            isSheetOpen = false,
            activeDraftId = null,
            isProcessingAi = false,
            isEditByVoiceMode = false,
            extraction = null,
            aiError = null,
            canSaveOffline = false
        )
    }

    fun toggleMicListening() {
        if (voiceUiState.value.speech.isListening) {
            speechHelper.stopListening()
        } else {
            val prefix = if (voiceUiState.value.isEditByVoiceMode) "" else voiceUiState.value.speech.transcript
            speechHelper.startListening(initialPrefix = prefix)
        }
    }

    fun updateVoiceTranscript(text: String) {
        speechHelper.updateTranscript(text)
    }

    fun startEditByVoice() {
        speechHelper.updateTranscript("")
        voiceUiState.value = voiceUiState.value.copy(
            isEditByVoiceMode = true,
            aiError = null
        )
        speechHelper.startListening()
    }

    fun analyzeVoiceWithGemini() {
        val transcript = voiceUiState.value.speech.transcript.trim()
        if (transcript.isEmpty()) {
            voiceUiState.value = voiceUiState.value.copy(aiError = "Dicta o escribe tu registro primero.")
            return
        }
        speechHelper.stopListening()

        val apiKey = aiPreferences.getApiKey()
        if (apiKey == null) {
            voiceUiState.value = voiceUiState.value.copy(
                aiError = "No hay API Key de Gemini configurada en Ajustes. Puedes guardar como borrador offline.",
                canSaveOffline = true
            )
            return
        }

        val previousJson = if (voiceUiState.value.isEditByVoiceMode) {
            voiceUiState.value.extraction?.toJsonString()
        } else {
            null
        }

        viewModelScope.launch {
            voiceUiState.value = voiceUiState.value.copy(
                isProcessingAi = true,
                aiError = null,
                canSaveOffline = false
            )
            val locations = repository.getSavedLocationLabels()
            val model = aiPreferences.getModel()
            var result = geminiClient.extractFromTranscript(apiKey, model, transcript, locations, previousJson)

            // If a non-default model timed out or 404'd, retry once with the default Flash-Lite model
            if (result is GeminiCallResult.Error && model != SecureAiPreferences.DEFAULT_MODEL) {
                val fallbackModel = SecureAiPreferences.DEFAULT_MODEL
                val retry = geminiClient.extractFromTranscript(apiKey, fallbackModel, transcript, locations, previousJson)
                if (retry is GeminiCallResult.Success) {
                    aiPreferences.saveModel(fallbackModel)
                    voiceUiState.value = voiceUiState.value.copy(selectedModel = fallbackModel)
                    result = retry
                }
            }

            when (val res = result) {
                is GeminiCallResult.Success -> {
                    voiceUiState.value = voiceUiState.value.copy(
                        isProcessingAi = false,
                        isEditByVoiceMode = false,
                        extraction = res.extraction,
                        aiError = null,
                        canSaveOffline = false
                    )
                }
                is GeminiCallResult.Error -> {
                    voiceUiState.value = voiceUiState.value.copy(
                        isProcessingAi = false,
                        aiError = res.message,
                        canSaveOffline = res.isNetworkError || previousJson == null
                    )
                }
            }
        }
    }

    fun saveVoiceDraftOffline() {
        val transcript = voiceUiState.value.speech.transcript.trim()
        if (transcript.isEmpty()) return
        viewModelScope.launch {
            val activeId = voiceUiState.value.activeDraftId
            if (activeId == null) {
                repository.savePendingVoiceDraft(transcript = transcript)
            }
            PendingVoiceSyncWorker.enqueueWhenOnline(application)
            closeVoiceCapture()
        }
    }

    fun syncPendingVoiceDraftsNow() {
        val apiKey = aiPreferences.getApiKey() ?: return
        val model = aiPreferences.getModel()
        viewModelScope.launch {
            val pending = repository.getPendingParseDrafts()
            if (pending.isEmpty()) return@launch
            val locations = repository.getSavedLocationLabels()
            for (draft in pending) {
                val transcript = draft.rawVoiceTranscript ?: continue
                when (val res = geminiClient.extractFromTranscript(apiKey, model, transcript, locations)) {
                    is GeminiCallResult.Success -> repository.markVoiceDraftReady(draft.id, res.extraction)
                    is GeminiCallResult.Error -> { /* keep PENDING_PARSE for next retry */ }
                }
            }
        }
    }

    fun confirmAndSaveVoiceEntry(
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
    ) {
        val transcript = voiceUiState.value.speech.transcript
        val draftId = voiceUiState.value.activeDraftId
        viewModelScope.launch {
            repository.saveConfirmedVoiceEntry(
                existingDraftId = draftId,
                transcript = transcript,
                occurredAt = occurredAt,
                glucoseMgDl = glucoseMgDl,
                insulinId = insulinId,
                insulinUnits = insulinUnits,
                mealRelation = mealRelation,
                injectionSite = injectionSite,
                openedPenBrand = openedPenBrand,
                openedPenDaysAgo = openedPenDaysAgo,
                mealDescription = mealDescription,
                carbsMinG = carbsMinG,
                carbsMaxG = carbsMaxG,
                carbsConfirmedG = carbsConfirmedG,
                carbsBreakdownJson = carbsBreakdownJson,
                wakeUp = wakeUp,
                sleepQuality = sleepQuality,
                exercisePhase = exercisePhase,
                exerciseNotes = exerciseNotes,
                feelingText = feelingText,
                moodTags = moodTags,
                locationLabel = locationLabel
            )
            closeVoiceCapture()
        }
    }

    fun saveGeminiApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        if (cleaned.isEmpty()) return
        aiPreferences.saveApiKey(cleaned)
        voiceUiState.value = voiceUiState.value.copy(
            hasApiKey = true,
            maskedApiKey = maskKey(cleaned),
            apiTestMessage = "API Key guardada de forma cifrada."
        )
    }

    fun clearGeminiApiKey() {
        aiPreferences.clearApiKey()
        voiceUiState.value = voiceUiState.value.copy(
            hasApiKey = false,
            maskedApiKey = null,
            apiTestMessage = "API Key eliminada."
        )
    }

    fun selectGeminiModel(model: String) {
        aiPreferences.saveModel(model)
        voiceUiState.value = voiceUiState.value.copy(
            selectedModel = aiPreferences.getModel(),
            apiTestMessage = "Modelo activo: ${aiPreferences.getModel()}"
        )
    }

    fun testGeminiConnection() {
        val apiKey = aiPreferences.getApiKey()
        if (apiKey == null) {
            voiceUiState.value = voiceUiState.value.copy(apiTestMessage = "Primero guarda tu API Key.")
            return
        }
        viewModelScope.launch {
            voiceUiState.value = voiceUiState.value.copy(
                isTestingApi = true,
                apiTestMessage = "Verificando clave y probando generateContent..."
            )
            val listResult = geminiClient.listAvailableFlashModels(apiKey)
            listResult.onSuccess { models ->
                val current = aiPreferences.getModel()
                val candidates = (SecureAiPreferences.SUGGESTED_FLASH_MODELS + models + listOf(current)).distinct()
                var workingModel: String? = null
                var lastError: String? = null

                for (candidate in candidates.take(5)) {
                    val ping = geminiClient.verifyGenerateContent(apiKey, candidate)
                    if (ping.isSuccess) {
                        workingModel = candidate
                        break
                    } else {
                        lastError = ping.exceptionOrNull()?.message
                    }
                }

                val merged = (models + SecureAiPreferences.SUGGESTED_FLASH_MODELS).distinct()
                if (workingModel != null) {
                    aiPreferences.saveModel(workingModel)
                    voiceUiState.value = voiceUiState.value.copy(
                        isTestingApi = false,
                        availableFlashModels = merged,
                        selectedModel = workingModel,
                        apiTestMessage = "Conexión verificada con '$workingModel'. Modelos: ${models.take(4).joinToString(", ")}"
                    )
                } else {
                    voiceUiState.value = voiceUiState.value.copy(
                        isTestingApi = false,
                        availableFlashModels = merged,
                        apiTestMessage = "Listó modelos (${models.take(3).joinToString(", ")}), pero generateContent falló: $lastError"
                    )
                }
            }.onFailure { err ->
                voiceUiState.value = voiceUiState.value.copy(
                    isTestingApi = false,
                    apiTestMessage = "Error al probar API Key: ${err.message}"
                )
            }
        }
    }

    // --- BLE Actions (Slice 2) ---

    fun startBleScan() {
        if (!bleManager.isBluetoothEnabled()) {
            bleUiState.value = bleUiState.value.copy(
                statusMessage = "Activa Bluetooth en el teléfono antes de buscar el medidor."
            )
            return
        }
        scanJob?.cancel()
        bleUiState.value = bleUiState.value.copy(
            isScanning = true,
            discoveredDevices = emptyList(),
            statusMessage = "Buscando dispositivos con Glucose Service (0x1808)..."
        )
        scanJob = viewModelScope.launch {
            bleManager.scanForGlucoseMeters()
                .catch { e ->
                    bleUiState.value = bleUiState.value.copy(
                        isScanning = false,
                        statusMessage = e.message ?: "Error durante el escaneo BLE."
                    )
                }
                .collect { devices ->
                    bleUiState.value = bleUiState.value.copy(discoveredDevices = devices)
                }
        }
    }

    fun stopBleScan() {
        scanJob?.cancel()
        scanJob = null
        bleUiState.value = bleUiState.value.copy(isScanning = false)
    }

    fun pairAndSyncDevice(address: String, name: String) {
        stopBleScan()
        viewModelScope.launch {
            bleUiState.value = bleUiState.value.copy(
                isSyncing = true,
                statusMessage = "Conectando e iniciando enlace PIN de 6 dígitos..."
            )
            when (val res = bleManager.pairAndSync(address, name)) {
                is BleSyncResult.Success -> {
                    bleUiState.value = bleUiState.value.copy(
                        pairedMeter = blePreferences.getPairedMeter(),
                        isSyncing = false,
                        statusMessage = "Emparejado. ${res.newlySaved} lecturas nuevas guardadas (${res.totalReceived} recibidas)."
                    )
                }
                is BleSyncResult.PartialPaired -> {
                    bleUiState.value = bleUiState.value.copy(
                        pairedMeter = blePreferences.getPairedMeter(),
                        isSyncing = false,
                        statusMessage = res.message
                    )
                }
                is BleSyncResult.Error -> {
                    bleUiState.value = bleUiState.value.copy(
                        pairedMeter = blePreferences.getPairedMeter(),
                        isSyncing = false,
                        statusMessage = res.message
                    )
                }
            }
        }
    }

    fun syncPairedMeterNow() {
        viewModelScope.launch {
            bleUiState.value = bleUiState.value.copy(
                isSyncing = true,
                statusMessage = "Sincronizando con glucómetro..."
            )
            when (val res = bleManager.syncPairedMeter()) {
                is BleSyncResult.Success -> {
                    bleManager.registerPassiveBackgroundScan()
                    bleUiState.value = bleUiState.value.copy(
                        pairedMeter = blePreferences.getPairedMeter(),
                        isSyncing = false,
                        statusMessage = if (res.newlySaved > 0) {
                            "${res.newlySaved} lecturas nuevas sincronizadas."
                        } else {
                            "Al día (${res.totalReceived} revisadas, sin lecturas nuevas)."
                        }
                    )
                }
                is BleSyncResult.PartialPaired -> {
                    bleUiState.value = bleUiState.value.copy(
                        isSyncing = false,
                        statusMessage = res.message
                    )
                }
                is BleSyncResult.Error -> {
                    bleUiState.value = bleUiState.value.copy(
                        isSyncing = false,
                        statusMessage = res.message
                    )
                }
            }
        }
    }

    fun unpairMeter() {
        bleManager.stopPassiveBackgroundScan()
        blePreferences.clearPairedMeter()
        bleUiState.value = bleUiState.value.copy(
            pairedMeter = null,
            statusMessage = "Glucómetro desvinculado de la app."
        )
    }

    fun setNotifyOnBleReading(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateNotifyOnBleReading(enabled)
        }
    }

    // --- Reports, Filters & Export (Slice 5) ---

    fun updateReportPeriod(period: ReportPeriod) {
        reportFilterState.value = reportFilterState.value.copy(period = period)
        reportExportStatus.value = false to null
    }

    fun updateReportCustomDates(startDate: LocalDate, endDate: LocalDate) {
        reportFilterState.value = reportFilterState.value.copy(
            period = ReportPeriod.CUSTOM,
            customStartDate = startDate,
            customEndDate = endDate
        )
        reportExportStatus.value = false to null
    }

    fun updateReportInsulinFilter(insulinId: String?) {
        reportFilterState.value = reportFilterState.value.copy(insulinId = insulinId)
    }

    fun updateReportExerciseFilter(exerciseFilter: ExerciseFilter) {
        reportFilterState.value = reportFilterState.value.copy(exerciseFilter = exerciseFilter)
    }

    fun updateReportSleepFilter(sleepFilter: SleepFilter) {
        reportFilterState.value = reportFilterState.value.copy(sleepFilter = sleepFilter)
    }

    fun updateReportMoodQuery(query: String) {
        reportFilterState.value = reportFilterState.value.copy(moodOrNoteQuery = query)
    }

    fun clearReportFilters() {
        reportFilterState.value = reportFilterState.value.copy(
            insulinId = null,
            exerciseFilter = ExerciseFilter.ALL,
            sleepFilter = SleepFilter.ALL,
            moodOrNoteQuery = ""
        )
    }

    fun exportReportPdf() {
        val current = uiState.value
        val rep = current.report
        viewModelScope.launch {
            reportExportStatus.value = true to "Generando reporte PDF médico..."
            runCatching {
                withContext(Dispatchers.IO) {
                    ReportExporter.exportMedicalPdf(
                        context = application,
                        user = current.user,
                        summary = rep.summary,
                        filter = rep.filter,
                        startDate = rep.startDate,
                        endDate = rep.endDate,
                        activePens = current.activePens.map { it.pen },
                        entries = rep.filteredEntries,
                        insulins = current.insulins,
                        zoneId = zoneId
                    )
                }
            }.onSuccess { file ->
                reportExportStatus.value = false to "PDF generado: ${file.name}"
                ReportExporter.shareExportedFile(
                    context = application,
                    file = file,
                    mimeType = "application/pdf",
                    chooserTitle = "Compartir reporte médico Sugar Check"
                )
            }.onFailure { err ->
                reportExportStatus.value = false to "Error al generar PDF: ${err.message ?: "desconocido"}"
            }
        }
    }

    fun exportReportCsv() {
        val current = uiState.value
        val rep = current.report
        viewModelScope.launch {
            reportExportStatus.value = true to "Exportando CSV..."
            runCatching {
                withContext(Dispatchers.IO) {
                    ReportExporter.exportCsvFile(
                        context = application,
                        entries = rep.filteredEntries,
                        insulins = current.insulins,
                        startDate = rep.startDate,
                        endDate = rep.endDate
                    )
                }
            }.onSuccess { file ->
                reportExportStatus.value = false to "CSV generado: ${file.name}"
                ReportExporter.shareExportedFile(
                    context = application,
                    file = file,
                    mimeType = "text/csv",
                    chooserTitle = "Compartir respaldo CSV Sugar Check"
                )
            }.onFailure { err ->
                reportExportStatus.value = false to "Error al exportar CSV: ${err.message ?: "desconocido"}"
            }
        }
    }

    fun exportReportJson() {
        val current = uiState.value
        val rep = current.report
        viewModelScope.launch {
            reportExportStatus.value = true to "Exportando respaldo JSON..."
            runCatching {
                withContext(Dispatchers.IO) {
                    ReportExporter.exportJsonFile(
                        context = application,
                        user = current.user,
                        summary = rep.summary,
                        filter = rep.filter,
                        startDate = rep.startDate,
                        endDate = rep.endDate,
                        activePens = current.activePens.map { it.pen },
                        entries = rep.filteredEntries,
                        insulins = current.insulins
                    )
                }
            }.onSuccess { file ->
                reportExportStatus.value = false to "JSON generado: ${file.name}"
                ReportExporter.shareExportedFile(
                    context = application,
                    file = file,
                    mimeType = "application/json",
                    chooserTitle = "Compartir respaldo JSON Sugar Check"
                )
            }.onFailure { err ->
                reportExportStatus.value = false to "Error al exportar JSON: ${err.message ?: "desconocido"}"
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        speechHelper.stopAndRelease()
    }

    private fun maskKey(key: String): String {
        return if (key.length <= 8) "****" else "${key.take(4)}...${key.takeLast(4)}"
    }

    private data class BaseDataTuple(
        val user: UserEntity?,
        val insulins: List<UserInsulinEntity>,
        val pens: List<InsulinPenEntity>,
        val locations: List<SavedLocationEntity>,
        val reminders: List<ReminderRuleEntity>
    )

    private data class MetricsTuple(
        val date: LocalDate,
        val entries: List<LogEntryWithDetails>,
        val recentValues: List<Int>,
        val drafts: List<LogEntryEntity>
    )

    private data class ExtrasTuple(
        val ble: BleUiState,
        val voice: VoiceUiState,
        val pendingReminder: PendingReminderConfirm?,
        val report: ReportUiState
    )

    class Factory(
        private val application: Application,
        private val repository: SugarCheckRepository,
        private val bleManager: AccuChekBleManager,
        private val blePreferences: BlePreferences,
        private val aiPreferences: SecureAiPreferences,
        private val geminiClient: GeminiVoiceClient
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SugarCheckViewModel(
                application = application,
                repository = repository,
                bleManager = bleManager,
                blePreferences = blePreferences,
                aiPreferences = aiPreferences,
                geminiClient = geminiClient,
                speechHelper = SpeechCaptureHelper(application)
            ) as T
        }
    }
}

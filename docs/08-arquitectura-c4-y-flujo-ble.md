# 08 — Arquitectura de Módulos (C4) y Flujo BLE en Segundo Plano

> **Nota maestra en Obsidian:** `D:\Armando\Documents\Proyectos Personales\Sugar Check Vault\Referencias\Arquitectura C4 y Flujo BLE.md`

## 1. Capas (`com.sugarcheck.app`)
Arquitectura **Clean Architecture ligera + MVVM** (`StateFlow` + Coroutines + Hilt):
- **`ui/` (Compose Material 3 + ViewModels):** `dashboard/`, `voice/`, `insulins/`, `reminders/`, `settings/`, `navigation/`, `theme/`.
- **`domain/` (Kotlin puro):** Modelos e interfaces (`LogRepository`, `BleRepository`, `VoiceRepository`, `ExportRepository`) + casos de uso (`RecordLogEntryUseCase`, `SuggestInjectionSiteUseCase`, `ManageInsulinPensUseCase`, `ParseVoiceEntryUseCase`, `CalculateStatsAndPdfUseCase`).
- **`data/` (Room, Hardware, Red y Workers):**
  - `local/`: `SugarCheckDatabase` (9 tablas), `LogEntryWithDetails` (`@Relation`), `SecureSettingsStore` (`EncryptedSharedPreferences` / Keystore).
  - `remote/gemini/`: `GeminiApiClient` (OkHttp), `VoiceSchemaDto`, `SystemPromptBuilder`.
  - `ble/`: `AccuChekBleManager` (`BluetoothGatt` con cola secuencial), `Ieee11073Parser`, `RacpCommandBuilder`, `BleScanReceiver`.
  - `export/`: `MedicalPdfGenerator` (`PdfDocument`), `JsonBackupSerializer`.
  - `worker/`: `BleSyncWorker`, `PendingVoiceSyncWorker`, `PenExpiryCheckWorker`, `ReminderAlarmReceiver`.

## 2. Flujo BLE en Segundo Plano (`Accu-Chek Guide 0x1808`)
1. **Escaneo pasivo (`PendingIntent`):** `BluetoothLeScanner` despierta `BleScanReceiver` al detectar el medidor emparejado (`0x1808`) sin drenar batería.
2. **Descarga incremental (`RACP`):** `BleSyncWorker` verifica `BOND_BONDED`, habilita CCCD `0x2A18` (Notify) y `0x2A52` (Indicate), y solicita lecturas mayores a `lastSeq`.
3. **Deduplicación y alerta:** `INSERT OR IGNORE` en `glucose_readings` con índice único `(user_id, meter_mac_address, meter_sequence_number)`. Si entra una lectura nueva y `notify_on_ble_reading == 1`, dispara notificación discreta para agregar contexto opcional.
4. **Respaldo en apertura:** Al abrir el Dashboard o pulsar sincronizar manualmente se ejecuta la misma descarga incremental RACP.

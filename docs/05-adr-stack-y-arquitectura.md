# 05 — Decisiones de Arquitectura y Stack Tecnológico (Fase 2)

> **Fuente de verdad maestra:** `D:\Armando\Documents\Proyectos Personales\Sugar Check Vault\00 - Sugar Check (Brain Maestro).md`

## 1. Stack Seleccionado (ADR-001)
- **Plataforma objetivo:** Android exclusivo (Google Pixel 8 Pro).
- **Lenguaje y UI:** **Kotlin Nativo + Jetpack Compose (Material 3)**.
- **Arquitectura:** Clean Architecture ligera + MVVM (`StateFlow` + Coroutines).
- **Bluetooth BLE (`Accu-Chek Guide`):** API nativa `BluetoothGatt` + `ACTION_BOND_STATE_CHANGED` para el emparejamiento con PIN de 6 dígitos (`0x1808`, `0x2A18`, `0x2A52`).
- **Notificaciones y Alarmas:** `AlarmManager` + `NotificationCompat.Action` + `WorkManager`.
- **Gráficas y PDF:** Compose `Canvas` / Vico + `android.graphics.pdf.PdfDocument`.
- **Voz e IA:** Speech/Audio Android + Gemini Flash API (JSON Schema estricto + confirmación editable).

## 2. Almacenamiento Local-First (ADR-002)
- **Base de datos:** **Room (SQLite)** local en el teléfono como única fuente de verdad del MVP (`$0/mes`, operación 100% offline).
- **Respaldo:** Exportación manual/programable a **JSON / CSV** y **PDF médico**.

## 3. Entorno de Desarrollo en PC
- **Java existente:** `D:\Programas\Java\jdk-21`
- **Android Studio / Android SDK (por instalar en Fase 3):** Se ubicará en `D:\Programas\` respetando las reglas de disco (`C:` prohibido).

## 4. Próximos Entregables de Fase 2
1. Esquema relacional exacto en **Room (SQLite)**.
2. **ADR-003:** Contrato JSON de Gemini Flash y pipeline de voz.
3. Diagrama de arquitectura (C4) y wireframes de pantallas principales.

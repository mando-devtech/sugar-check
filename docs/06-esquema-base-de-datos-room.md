# 06 — Esquema de Base de Datos (Room SQLite v1)

> **Nota maestra en Obsidian:** `D:\Armando\Documents\Proyectos Personales\Sugar Check Vault\Referencias\Esquema de Base de Datos (Room SQLite).md`

## 1. Resumen de Tablas (`sugar_check.db` — Versión 1)

1. **`users`**: Entidad raíz (perfil, unidad `mg/dL`, rangos `rojo < 70 | verde 70-180 | naranja 181-250 | rojo > 250`, preferencia `notify_on_ble_reading`).
2. **`user_insulins`**: Catálogo por usuario (`Lantus` / Glargina basal `30.0 U`, `Humalog` / Lispro rápida, vida útil `30` días, `allowed_sites_csv`).
3. **`insulin_pens`**: Plumas/frascos abiertos (`opened_at`, `expires_at`, `status`, marcas `alerted_7_days_at` y `alerted_expiry_at`).
4. **`saved_locations`**: Lugares frecuentes (`Casa`, `Trabajo`, `Gimnasio`, coordenadas GPS y radio).
5. **`log_entries`**: Tabla central cronológica (`occurred_at`, `entry_source`, sueño `wake_up`/`sleep_quality`, ejercicio `GOING/BEFORE/AFTER`, `feeling_text`, ubicación, transcripción de voz y `ai_status` para borradores offline `PENDING_PARSE` / `NEEDS_CONFIRMATION` / `CONFIRMED`).
6. **`glucose_readings`**: Relación `1:1` opcional con `log_entries`, índice único `(user_id, meter_mac_address, meter_sequence_number)` para deduplicar lecturas BLE del **Accu-Chek Guide**.
7. **`insulin_doses`**: Relación `N:1` con `log_entries` (`units`, `meal_relation`, `injection_site` entre las 6 zonas, `pen_id`).
8. **`meal_logs`**: Relación `N:1` con `log_entries` (`description`, `carbs_min_g`, `carbs_max_g`, `carbs_confirmed_g`, `carbs_breakdown_json`).
9. **`reminder_rules`**: Horarios de recordatorio (`hour`, `minute`, `days_of_week_mask`, `last_confirmed_at`, `snooze_until`).

## 2. Reglas de Migración en Room

- `exportSchema = true` guardando snapshots `schemas/<version>.json` en Git.
- Prohibido `fallbackToDestructiveMigration()` para proteger datos clínicos del usuario.
- Cambios simples con `@AutoMigration`; cambios estructurales con `Migration(from, to)` validados mediante `MigrationTestHelper`.
- Seed inicial en `onCreate` con perfil base, `Lantus` (`30 U`) y `Humalog`.

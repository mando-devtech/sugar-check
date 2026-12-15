# Sugar Check

Aplicación personal (con potencial comercial) para el registro y trazabilidad inteligente de diabetes mediante **comandos de voz e IA (Gemini)**, sincronización Bluetooth con **Accu-Chek Guide**, control de rotación de sitios de inyección, recordatorios accionables y visualización estilo **mySugr**.

## Estado del Proyecto

- **Fase actual:** Fase 3 **Completada (Slices 1 a 5 / `US-01` a `US-09`)** — Base Room v1 + UI Compose + BLE Accu-Chek Guide (`0x1808`) + Asistente de Voz (`es-MX` + Gemini Flash + cola offline) + AlarmManager accionable (`US-08`) y Worker de caducidad plumas 30d (`US-06`) + **Historial filtrado y exportación PDF / CSV / JSON (`US-09`)** (`15/15` tests unitarios OK, `app-debug.apk` compilado). **Siguiente:** validación final en Pixel y mejoras de backlog post-MVP.
- **Stack tecnológico:** Kotlin Nativo, Jetpack Compose (Material 3), Room (SQLite Local-First), Android BLE (`0x1808`), AlarmManager/WorkManager, Gemini Flash API.
- **Second Brain (Obsidian Vault):** `D:\Armando\Documents\Proyectos Personales\Sugar Check Vault`

## Estructura del Repositorio

```text
sugar-check/
├── README.md                                          # Visión general y estado del proyecto
└── docs/
    ├── 01-investigacion-mercado.md                    # Análisis de competencia, voz, precios y regulación
    ├── 02-metodologia-y-plantilla-requerimientos.md   # Metodología recomendada y guía de trabajo
    ├── 03-prd-requerimientos.md                       # PRD v1.0: RF, RNF, Dominio y Roadmap V2/V3
    ├── 04-user-stories-mvp.md                         # User Stories detalladas, UX y criterios de aceptación
    ├── 05-adr-stack-y-arquitectura.md                 # Decisión de Stack (Kotlin/Compose/Room) y Fase 2
    ├── 06-esquema-base-de-datos-room.md               # Modelo relacional SQLite (9 tablas) y migraciones
    ├── 07-adr-003-voz-y-gemini-json.md                # ADR-003: Pipeline de voz, offline y JSON Schema
    ├── 08-arquitectura-c4-y-flujo-ble.md               # Capas Kotlin (C4) y secuencia BLE en 2º plano
    └── 09-wireframes-mvp.md                           # Navegación y 5 pantallas core Compose Material 3
```

## Convenciones de Ingeniería

- **Metodología:** Ágil ligero orientado a producto (*PRD + MoSCoW + ADRs + C4 + Vertical Slices*).
- **Identidad Git:** Cuenta personal `@mando-devtech` (`gonzalez.dev.tech@gmail.com`).

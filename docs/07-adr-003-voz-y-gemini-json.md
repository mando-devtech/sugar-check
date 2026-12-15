# 07 — ADR-003: Pipeline de Voz y Contrato JSON (Gemini Flash)

> **Nota maestra en Obsidian:** `D:\Armando\Documents\Proyectos Personales\Sugar Check Vault\ADRs\ADR-003 - Pipeline de Voz y Contrato JSON Gemini Flash.md`

## 1. Decisiones Clave
1. **Captura de voz:** `Android SpeechRecognizer` (transcripción en vivo `es-MX`) $\rightarrow$ Gemini Flash REST (`responseMimeType = "application/json"`, `responseSchema`, `temperature = 0.1`).
2. **Offline (`RNF-01`):** Si no hay red o API key, se guarda borrador en `log_entries` (`ai_status = "PENDING_PARSE"`). `WorkManager` lo procesa al recuperar conexión pasando a `"NEEDS_CONFIRMATION"` y notificando al usuario para confirmación manual obligatoria (o edición manual directa en cualquier momento).
3. **API Key:** Configurable en Ajustes (almacenamiento cifrado vía Android Keystore / `EncryptedSharedPreferences`) con fallback opcional en `local.properties` para build personal (nunca en Git).
4. **Guardrail SaMD:** El System Prompt prohíbe calcular o recomendar dosis de insulina; solo extrae registros realizados y estima rangos orientativos de carbohidratos.

## 2. Contrato JSON (`VoiceExtractionResult` v1)

```json
{
  "occurredAtOffsetMinutes": -15,
  "occurredAtExplicitIso": null,
  "glucoseMgDl": null,
  "insulinDoses": [
    {
      "brand": "HUMALOG",
      "units": 6.0,
      "mealRelation": "BEFORE_MEAL",
      "injectionSite": "ABDOMEN_LEFT"
    }
  ],
  "openedPen": {
    "brand": "LANTUS",
    "daysAgo": 0
  },
  "meal": {
    "description": "2 huevos revueltos con 2 tortillas de maíz y café sin azúcar",
    "carbsMinG": 24,
    "carbsMaxG": 28,
    "breakdown": [
      { "item": "2 huevos revueltos", "minG": 0, "maxG": 1 },
      { "item": "2 tortillas de maíz", "minG": 24, "maxG": 27 },
      { "item": "Café sin azúcar", "minG": 0, "maxG": 0 }
    ]
  },
  "sleep": { "wakeUp": true, "quality": "GOOD" },
  "exercise": { "phase": null, "notes": null },
  "wellbeing": { "feelingText": "Con energía", "moodTags": ["ENERGIA"] },
  "locationHint": "Casa",
  "ambiguities": [],
  "needsClarificationFields": []
}
```

### Enums Alineados con Room SQLite
- `brand`: `"LANTUS"` | `"HUMALOG"` | `"UNKNOWN"`
- `mealRelation`: `"BEFORE_MEAL"` | `"AFTER_MEAL"` | `"NONE"`
- `injectionSite`: `"ABDOMEN_LEFT"` | `"ABDOMEN_RIGHT"` | `"ARM_LEFT"` | `"ARM_RIGHT"` | `"LEG_LEFT"` | `"LEG_RIGHT"` | `null`
- `sleep.quality`: `"GOOD"` | `"BAD"` | `null`
- `exercise.phase`: `"GOING"` | `"BEFORE"` | `"AFTER"` | `null`

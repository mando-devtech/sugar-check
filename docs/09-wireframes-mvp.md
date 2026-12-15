# 09 — Wireframes MVP (Jetpack Compose Material 3)

> **Nota maestra en Obsidian:** `D:\Armando\Documents\Proyectos Personales\Sugar Check Vault\Referencias\Wireframes Pantallas MVP.md`

## 1. Navegación Principal (Bottom Navigation — 4 Pestañas + FAB Voz)
1. **Hoy (Dashboard):** Cabecera con selector de día, promedio, eHbA1c orientativa, días de pluma (`L`/`H`) y estado BLE; gráfica diaria estilo mySugr (4 bandas `<70`, `70–180`, `181–250`, `>250`), Logbook cronológico y FAB **Micrófono** + **`+ Manual`**.
2. **Modal Voz & Confirmación (`ADR-003`):** Transcripción en vivo (`SpeechRecognizer`), tarjeta editable de chips (`Hora`, `Insulina/Unidades/Relación`, `Sitio`, `Comida + rango carbos ~g` con aviso permanente, `Contexto/Ubicación`), modo **"Editar por voz"** y guardado offline (`PENDING_PARSE`).
3. **Rotación (6 Sitios):** Selector `Lantus` vs `Humalog`, conteo diario de aplicaciones/unidades y mapa de 6 zonas (Abdomen Izq/Der, Brazo Izq/Der, Pierna Izq/Der; sin glúteos) destacando zona `[Sugerido]`.
4. **Insulinas & Recordatorios:** Progreso de caducidad a 30 días (alerta preventiva `-7d`), botón `+ Abrir pluma`, horarios por insulina y notificación accionable (`Ya me inyecté (ahora)`, `A otra hora`, `Posponer 20 min`).
5. **Reportes & Ajustes:** Filtros por periodo/etiqueta, vista previa clínica, exportación **PDF médico** y respaldo **JSON/CSV**, más asistente BLE (PIN 6 dígitos) y configuración cifrada de API Key Gemini.

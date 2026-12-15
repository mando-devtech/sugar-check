# 03 — PRD y Especificación de Requerimientos (Sugar Check)

**Versión:** 1.0 (Borrador Fase 1)  
**Fecha:** 2026-12-06  
**Usuario objetivo inicial:** Armando (Diabetes Tipo 1) — Google Pixel 8 Pro (Android) + Glucómetro **Accu-Chek Guide** (Bluetooth) + Insulinas **Lantus (Glargina)** y **Humalog (Lispro)**.

---

## 1. Alcance y Objetivos del Producto

Construir una aplicación móvil para Android (con potencial comercial futuro) que reduzca al mínimo la fricción del control diario de la diabetes mediante **registro por voz en lenguaje natural (Gemini)**, **sincronización automática por Bluetooth con Accu-Chek Guide**, **control anatómico de rotación de inyecciones**, **recordatorios accionables** y una **interfaz gráfica inspirada en mySugr** (curva/puntos conectados por color de rango + línea de tiempo + eHbA1c + reportes desde el teléfono).

### Principio Regulatorio (Visión Comercial)
- El MVP y las primeras versiones comerciales se mantienen estrictamente dentro de la categoría **Registro y Bienestar (*Logging & Wellness*)**: muestran estadísticas, recordatorios, rotación e historial para apoyar al paciente y su médico, **sin calcular ni recomendar dosis automáticas de insulina** (evitando clasificación SaMD Clase II).

---

## 2. Perfil Terapéutico Base (Dominio)

### A. Insulinas Soportadas (Configurables por usuario en V2)
1. **Basal (Acción lenta / prolongada):**
   - Principio activo: **Glargina**
   - Marca: **Lantus**
2. **Bolo (Acción rápida):**
   - Principio activo: **Lispro**
   - Marca: **Humalog**

### B. Sitios Anatómicos de Inyección (Mapa de Rotación)
1. **Abdomen izquierdo**
2. **Abdomen derecho**
3. **Brazo izquierdo**
4. **Brazo derecho**
5. **Pierna izquierda** (muslo izquierdo)
6. **Pierna derecha** (muslo derecho)

*(Nota: El perfil permite asociar zonas preferidas por tipo de insulina, por ejemplo **Lantus (30 U habituales)** en abdomen izquierdo/derecho y opcionalmente piernas para ampliar rotación, y **Humalog** en las 6 zonas).*

### C. Eventos y Contextos Diarios
- **Glucosa capilar:** 3 a 5 mediciones diarias (manual, por voz o vía Bluetooth desde **Accu-Chek Guide**).
- **Momento respecto a comida / sueño:**
  - Al despertar (*"cuando me levanto"*)
  - Calidad de sueño (*"dormí bien"* / *"dormí mal"*)
  - Inyección **antes de comer** (pre-prandial) vs **después de comer** (post-prandial)
- **Actividad física:**
  - *Ir a hacer ejercicio* (inicio/intención)
  - *Antes de hacer ejercicio*
  - *Después de hacer ejercicio*
- **Estado físico / ánimo:** Texto estructurado + etiquetas (*"cómo me siento"*: bien, cansado, mareado, estrés, síntomas de hipo/hiper, etc.).
- **Ubicación:** Coordenadas/lugar automático del teléfono o etiqueta rápida (*Casa, Trabajo, Gimnasio, Restaurante*).

---

## 3. Requerimientos Funcionales (RF)

### Módulo 1: Captura Inteligente por Voz e IA (Core Diferenciador)
- **RF-01 — Dictado en lenguaje natural:** El usuario puede presionar un botón de micrófono y hablar libremente (ej. *"Me acabo de levantar, dormí bien, me puse 18 de Lantus en el abdomen izquierdo antes de desayunar huevos con dos tortillas, estoy en casa"* o *"Hoy abrí una nueva pluma de Lantus"*).
- **RF-02 — Extracción estructurada con Gemini:** El sistema interpreta el audio/texto y separa automáticamente: fecha/hora (actual o relativa, ej. *"hace 15 minutos"*), glucosa (si se dictó), insulina (marca/tipo y unidades), apertura de nueva pluma, relación con comida (antes/después), sitio de inyección, comida + desglose orientativo de carbohidratos, contexto de ejercicio/sueño, estado físico y ubicación.
- **RF-03 — Pantalla de confirmación rápida y estimación segura de carbohidratos:** Antes de guardar, la app muestra tarjetas limpias con los valores extraídos para confirmar en 1 toque o editar. Cuando el usuario menciona alimentos, muestra un **aproximado desglosado de carbohidratos por ingrediente** (con rango orientativo y aviso explícito de que es solo una guía aproximada para evitar errores de conteo), editable manualmente.
- **RF-04 — Registro manual rápido:** Todos los campos pueden registrarse o editarse manualmente sin depender de conexión a internet/voz.

### Módulo 2: Integración Bluetooth con Glucómetro (Accu-Chek Guide)
- **RF-05 — Emparejamiento BLE seguro:** Conectar con **Accu-Chek Guide** mediante perfil estándar Bluetooth SIG Glucose Service (`0x1808`), manejando correctamente el enlace (*bonding*) con el PIN de 6 dígitos en Android.
- **RF-06 — Sincronización automática de lecturas:** Cada vez que el usuario se mide la glucosa con su **Accu-Chek Guide**, las lecturas nuevas (`0x2A18` y RACP `0x2A52`) deben sincronizarse automáticamente hacia la línea de tiempo (idealmente sin interacción manual repetitiva y con deduplicación por marca de tiempo/secuencia del medidor).
- **RF-07 — Enriquecimiento post-lectura:** Al recibir una lectura nueva del glucómetro, ofrecer una notificación o acceso rápido (por voz o toque) por si el usuario desea agregar contexto (*al despertar, antes/después de ejercicio, cómo me siento*), aunque su flujo principal sea interactuar por voz principalmente para registrar sus inyecciones y comidas.

### Módulo 3: Control de Insulina, Caducidad y Rotación de Sitios
- **RF-08 — Conteo y métricas de inyecciones:** Registrar cuántas veces al día se inyecta el usuario y el total de unidades acumuladas desglosadas por **Lantus (basal)** y **Humalog (rápida)**.
- **RF-09 — Sugerencia y mapa de rotación:** Mostrar visualmente cuál fue la última zona utilizada, cuánto tiempo/días lleva descansando cada zona y sugerir la siguiente zona recomendada para evitar lipohipertrofia.
- **RF-10 — Control de caducidad de insulinas abiertas (MVP Día 1):**
  - Permitir registrar (por voz: *"Hoy abrí una nueva pluma de Lantus"* o botón rápido) la fecha de apertura de cada pluma/frasco activo (**Lantus** y **Humalog** de forma independiente), con vida útil configurable (**30 días por defecto**, editable a 28 días si se desea).
  - Mostrar días restantes de vida útil en pantalla y enviar **alerta preventiva 7 días antes del vencimiento** (*"Tu insulina Lantus vence en 7 días, te recomendamos reemplazarla"*) y alerta el día del vencimiento.

### Módulo 4: Notificaciones y Recordatorios Accionables (DT1)
- **RF-11 — Programación de horarios habituales por insulina:** Permitir configurar a qué hora suele aplicarse cada insulina (ej. basal **Lantus** a las 7:00 PM) para emitir recordatorios personalizados (*"Son las 7:00 PM, ¿ya te inyectaste tu insulina de base?"*).
- **RF-12 — Confirmación directa (*"Ya me inyecté"*):** La notificación permite acciones rápidas:
  - *"Ya me inyecté ahora"* (registra hora actual).
  - *"Me inyecté a tal hora"* (abre diálogo rápido para ajustar hora, unidades y sitio o dictarlo por voz).
- **RF-13 — Pospuesto inteligente:** Si no responde, permitir posponer (*snooze*) 15/30 min para evitar olvidos críticos de insulina basal.

### Módulo 5: Visualización estilo mySugr y Reportes Móviles
- **RF-14 — Gráfica diaria con puntos conectados (Estilo mySugr):**
  - Puntos de glucosa conectados por línea continua a lo largo del día (optimizada para 3–5 mediciones diarias).
  - Bandas visuales y código de color por rango objetivo: **Verde** (en rango), **Naranja/Amarillo** (moderado), **Rojo** (fuera de rango / hipo o hiper).
  - Marcadores/íconos sobre la línea de tiempo indicando dosis de insulina (Lantus/Humalog), comidas, ejercicio y estado de sueño/ánimo.
- **RF-15 — Indicador de HbA1c estimada (eHbA1c):** Cálculo orientativo visible en el tablero superior tras acumular suficientes mediciones (con aviso claro de que es estimación y no sustituye laboratorio).
- **RF-16 — Línea de tiempo (*Logbook*):** Historial deslizable cronológicamente con filtros por fecha, tipo de evento, insulina, sitio, ejercicio o etiqueta.
- **RF-17 — Reportes exportables desde el teléfono:** Generación directa en el celular de **PDF** (resumen clínico para el endocrinólogo con promedios, dosis, gráficas y notas) y **CSV/JSON** (respaldo completo).

---

## 4. Requerimientos No Funcionales (RNF)

- **RNF-01 — Offline-First:** La app debe abrir, registrar manualmente, recibir lecturas Bluetooth y mostrar gráficas/reportes sin conexión a internet; la sincronización en la nube (si se activa) o el procesamiento Gemini se degradan elegantemente offline (ej. guardando audio en cola o permitiendo captura manual).
- **RNF-02 — Latencia de captura:** El flujo completo de abrir $\rightarrow$ dictar $\rightarrow$ confirmar debe tomar menos de 10–15 segundos.
- **RNF-03 — Privacidad y Seguridad:** Los datos de salud pertenecen al usuario. En almacenamiento local y respaldos se protegerán credenciales/API keys y se permitirá exportar o borrar todo el historial en cualquier momento.
- **RNF-04 — Compatibilidad Android:** Optimizado para **Google Pixel 8 Pro** (Android moderno, permisos BLE `BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT`, notificaciones exactas y modo oscuro/claro).
- **RNF-05 — Costo operativo personal \$0:** Arquitectura pensada para operar sin suscripciones obligatorias para uso individual.

---

## 5. Modelo de Dominio Conceptual (Entidades Principales)

- `UserProfile`: rangos objetivo (`< 70` rojo bajo, `70–180` verde, `181–250` naranja, `> 250` rojo alto), insulinas activas (`Lantus` con dosis basal habitual `30 U` y zonas configurables, `Humalog`), horarios de recordatorio.
- `LogEntry` (Registro unificado en línea de tiempo):
  - `id`, `timestamp`, `source` (`voice_ai`, `manual`, `ble_accu_chek`, `notification_action`)
  - `glucose`: `{ valueMgDl, meterSeqId?, timingContext }`
  - `insulinDoses[]`: `{ brand: "Lantus"|"Humalog", type: "basal"|"rapid", units, mealRelation?: "before_meal"|"after_meal"|"none", injectionSite }`
  - `meal`: `{ description, estimatedCarbsRangeG?, carbsBreakdown[], mealType? }`
  - `activity`: `{ phase: "going"|"before"|"after", description?, durationMin? }`
  - `sleep`: `{ wakeUp?: boolean, quality?: "good"|"bad" }`
  - `wellbeing`: `{ feelingText, moodTags[] }`
  - `location`: `{ label?, lat?, lng? }`
- `InsulinPenInventory`: `brand` (`Lantus` | `Humalog`), `openedAt`, `shelfLifeDays` (`30` por defecto | `28`), `expiresAt`, `status` (`active` | `expired` | `discarded`), `alerted7DaysBefore`.
- `ReminderRule`: hora programada, insulina asociada (`Lantus` | `Humalog`), mensaje personalizado, estado de confirmación diaria.

---

## 6. Ideas de Competencia para el Roadmap Futuro (V2 / V3 — No MVP)

Funcionalidades destacadas detectadas en el mercado (*Gluroo, DiabTrend, mySugr, Diabetes:M, Sugarmate, MeAgain*) documentadas para fases posteriores:

### Prioridad V2 (Alto impacto para usuario de pluma y tiras)
1. **Cámara IA para Carbohidratos (inspirado en *DiabTrend* y *Gluroo*):**
   - Tomar foto al plato con la cámara del Pixel 8 Pro y que Gemini Vision identifique alimentos y estime carbohidratos.
   - *Requisito de seguridad pendiente para V2:* Dado que la IA visual puede equivocarse en porciones/ingredientes ocultos, deberá incluir nivel de confianza, desglose editable y advertencia visible de verificación humana.
2. **Copiloto Conversacional Contextual (inspirado en *Gluroo "Ask Roo"*):**
   - Chat para preguntarle a tu historial: *"¿Cómo me fue la semana pasada los días que dormí mal?"*, *"¿Cuánto subo después de cenar tacos?"*, *"¿Cuántas unidades de Humalog promedié en los últimos 14 días?"*.
3. **Correlación Inteligente de Hábitos (Diferenciador Sugar Check):**
   - Cruce automático entre **calidad de sueño + ejercicio + sitio de inyección + estado de ánimo** vs niveles de glucosa (ej. detección de patrones en días de *"dormí mal"* o *"después de hacer ejercicio"*).
4. **Widgets rápidos y Wear OS (inspirado en *Gluroo*):**
   - Widget en pantalla de inicio de Android para lanzar grabación por voz en 1 toque y visualización rápida de última glucosa + última insulina activa.

### Prioridad V3 (Expansión y Comercialización)
5. **Modo Cuidadores / Familia (*"GluCrew"* de *Gluroo*):**
   - Compartir lecturas y confirmaciones de inyección en tiempo real con un familiar (ej. padres, pareja) con alertas configurables.
6. **Compatibilidad con Sensores CGM y Nightscout:**
   - Importar datos de CGM (Dexcom / FreeStyle Libre / Accu-Chek SmartGuide) o sincronizar con Nightscout para usuarios que migren de tiras a sensor continuo.
7. **Predicción de tendencia a 2–4 horas (inspirado en *DiabTrend* / *SmartGuide*):**
   - Modelo predictivo visual basado en historial personal *(sujeto a evaluación regulatoria antes de lanzamiento comercial)*.
8. **Escaneo de inventario de tiras reactivas, lancetas y agujas (inspirado en *Gluroo*):**
   - Control de stock de insumos consumibles y recordatorio de reabastecimiento (complementando el control de caducidad de insulinas ya incluido en el MVP).

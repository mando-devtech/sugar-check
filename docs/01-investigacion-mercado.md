# 01 — Investigación de Mercado y Competencia Directa

Fecha de investigación: 2026-12-06  
Contexto: Evaluación de aplicaciones móviles de control de diabetes (Android/iOS), capacidades de voz con IA, seguimiento de sitios de inyección, modelos de monetización y barreras regulatorias para una eventual comercialización.

---

## 1. Resumen Ejecutivo

El mercado de apps de diabetes está altamente poblado en dos extremos:
1. **Diarios tradicionales centrados en entrada manual o Bluetooth del glucómetro** (*mySugr*, *Glucose Buddy*, *Diabetes:M*).
2. **Ecosistemas avanzados centrados en sensores continuos (CGM) y bombas** (*Nightscout*, *xDrip+*, *Gluroo*, *Sugarmate*).

**Oportunidad detectada para Sugar Check:**  
Casi ninguna app resuelve de forma unificada, fluida y **voice-first (lenguaje natural completo)** el flujo diario de quien usa **plumas/jeringas de insulina + glucómetro capilar (tiras)**:
- Dictar en una sola frase natural: glucosa + dosis + **sitio anatómico de inyección** (con rotación real) + comida detallada + **ubicación** + **cómo me siento**.
- Muchas apps cobran entre **\$4 USD y \$15 USD/mes** por funciones de IA, predicción o reportes avanzados, pero siguen dejando al usuario llenando formularios largos o sin control anatómico de inyecciones.

---

## 2. Competidores Directos Analizados

### A. Gluroo (El competidor más cercano en IA y chat/voz)
- **Enfoque:** Registro colaborativo estilo chat grupal ("GluCrew") para pacientes y cuidadores, compatible también como backend tipo Nightscout.
- **Voz e IA:**
  - Análisis de comidas por **foto y descripción verbal** (estima carbohidratos, calorías, grasas, proteína, fibra).
  - Asistente conversacional **"Ask Roo"** (`@Roo`) consciente del contexto (glucosa actual, insulina activa).
  - Reconocimiento rápido de texto/voz para comandos cortos (ej. *"dosed 5u"*).
- **Integraciones:** CGM (Dexcom, FreeStyle Libre), bombas (Omnipod 5 / Loop), Wear OS / Apple Watch.
- **Modelo de precio:** Gratuito en su núcleo (con productos complementarios separados como FlashSnack/GotCGM con suscripción opcional).
- **Brecha frente a Sugar Check:** Muy enfocado a CGM/cuidadores; interfaz densa tipo chat técnico; no está centrado en rotación visual de inyecciones ni diario estructurado de síntomas/ubicación para usuarios de tiras.

### B. DiabTrend (IA predictiva + voz + cámara)
- **Enfoque:** App comercial con fuerte apuesta en IA para estimar carbohidratos y predecir curvas.
- **Voz e IA:**
  - Reconocimiento de voz integrado para registrar glucosa, dosis de medicamento y fechas.
  - Cámara IA para reconocer >1,000 alimentos y estimar carbohidratos (incluso offline).
  - Predicción de curva glucémica a 4 horas.
- **Integraciones:** Glucómetros selectos, Apple Health, Google Fit, FreeStyle Libre 1.
- **Modelo de precio:** Freemium. Suscripción *DiaPremium* (~**\$7.99/mes**, **\$5.99/mes** trimestral o **\$4.16/mes** anual tras prueba de 7 días).
- **Brecha frente a Sugar Check:** Funciones IA tras muro de pago; sin enfoque en rotación anatómica de sitios de inyección ni contexto geográfico/emocional en una sola frase natural.

### C. mySugr (Roche / Accu-Chek)
- **Enfoque:** Líder en usabilidad gamificada y sincronización directa con glucómetros **Accu-Chek**.
- **Voz e IA:** Sin soporte nativo conversacional por voz (ni Siri/Gemini para dictado completo); IA enfocada solo a su sensor *Accu-Chek SmartGuide*.
- **Campos:** Glucosa, bolo comida/corrección, carbs, descripción de comida, ubicación (GPS/guardada), etiquetas visuales de ánimo/contexto. *Sitio de inyección* no tiene campo anatómico estándar dedicado (va en notas).
- **Modelo de precio:** Freemium (Pro para fotos de comida, exportación PDF/Excel avanzada, calculadora según país).
- **Brecha:** Ecosistema cerrado sin API pública ni entrada por voz natural.

### D. Diabetes:M (El más completo para "power users" analíticos)
- **Enfoque:** Diario clínico muy detallado orientado a métricas, matemáticas y calculadoras de bolo.
- **Voz e IA:** No tiene asistente de voz con IA propio (depende del dictado del teclado del SO en campos de texto).
- **Diferenciador clave:** **Sí incluye registro de sitios de inyección** en su logbook además de glucosa, carbohidratos, medicamentos y reportes extensos.
- **Modelo de precio:** Freemium (funciones avanzadas/reportes extendidos bajo suscripción; plan clínico *Monitor* desde ~€29/mes).
- **Brecha:** Interfaz densa, abrumadora y poco amigable en el día a día; captura manual lenta.

### E. Glucose Buddy
- **Enfoque:** Simplicidad tradicional, registro manual básico, base de datos/fotos de alimentos ("Meal IQ") y cálculo de A1C estimada.
- **Voz e IA:** Muy limitado en voz conversacional; enfoque clásico de formularios y escaneo de códigos de barras.
- **Modelo de precio:** Freemium con suscripción *Glucose Buddy+* (~**\$14.99/mes**), más paquetes con insumos físicos (\$26.99–\$59.99/mes).

### F. Sugarmate (Tandem Diabetes Care)
- **Enfoque:** Compañero de CGM (Dexcom/Nightscout) con alertas críticas (llamadas/SMS nocturnas).
- **Voz:** Integración fuerte con **Siri Shortcuts** y **Amazon Alexa** (*"What's my sugar?"*, dictado de comida/insulina).
- **Modelo de precio:** Gratuito.
- **Brecha:** Orientado a ecosistema Dexcom/CGM e iOS/Alexa; no es un diario centrado en tiras + rotación de inyecciones + Android/Gemini.

### G. Apps especializadas en rotación de inyecciones (Competencia adyacente)
- **MeAgain (Android/iOS):** Enfrentada a terapias inyectables (GLP-1/insulina), destaca por **mapa corporal visual de rotación de sitios**, seguimiento de síntomas/efectos y registro multimodal incluyendo voz.
- **OmniSite Tracker / SiteTrackr / Peptide Library:** Mapas corporales de rotación con historial y recordatorios de descanso por zona (hasta 30 días), pero desconectadas de un diario completo de diabetes (glucosa, carbs, reportes endocrinológicos).

---

## 3. Matriz Comparativa

| App | Entrada por Voz IA | Mapa de Rotación de Inyección | Ubicación GPS / Lugar | Estado de Ánimo / Síntomas | Lectura Glucómetro / CGM | Precio Referencia |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **mySugr** | No | No (solo en notas) | Sí | Sí (etiquetas) | Accu-Chek BLE / SmartGuide | Freemium / Pro |
| **Gluroo** | Parcial/Chat IA | No (solo notas/QR sitio) | No | En chat libre | CGM + Nightscout | Gratis |
| **DiabTrend** | Sí (básica) + Cámara IA | No | No | Notas | Limitado por región | \$4.16–\$7.99/mes |
| **Diabetes:M** | No | Sí (registro en logbook) | No | Notas | Varios / manual | Freemium / Pro |
| **Glucose Buddy** | No | No | No | Etiquetas Pro | Dexcom / Apple Health | ~\$14.99/mes (Plus) |
| **Sugarmate** | Sí (Siri/Alexa) | No | No | Notas | Dexcom / Nightscout | Gratis |
| **MeAgain** | Sí (multimodal) | Sí (mapa corporal) | No | Sí (síntomas) | No (no es diario glucémico) | Freemium / Sub |
| **Sugar Check (Propuesta)** | **Sí (Voz natural completa con Gemini)** | **Sí (visual + sugerencia de rotación)** | **Sí (auto + etiquetas)** | **Sí (estructurado)** | Manual / voz / *opcional BLE* | **\$0 personal** (Freemium si se comercializa) |

---

## 4. Punto Crítico para Comercialización Futura (Regulación SaMD)

Si en el futuro **Sugar Check** se ofrece al público o se vende en Google Play / App Store, existe una línea legal estricta (FDA en EE. UU., MDR en Europa, COFEPRIS en México):

1. **App de Registro y Bienestar (*Logging & Wellness*):**
   - Registrar glucosa, dosis *que el usuario ya decidió/se aplicó*, comidas, carbohidratos estimados, sitios de inyección, ubicación, síntomas y exportar reportes PDF para el médico.
   - **Ventaja:** Con un aviso legal claro (*"Herramienta informativa y de registro; no sustituye criterio médico ni calcula dosis"*), **no requiere certificación SaMD (510(k))**, permitiendo publicarla y comercializarla con bajo riesgo regulatorio.
2. **Calculadora de Bolo / Recomendación de Dosis (*SaMD Clase II*):**
   - En el momento en que una app **recomienda cuántas unidades de insulina inyectarse**, pasa a ser **Software como Dispositivo Médico (SaMD)**, requiere aprobación regulatoria (costosa y de meses/años), validación clínica y prescripción médica; un "disclaimer" de bienestar **no exime** de esta responsabilidad y Apple/Google suelen rechazarla sin certificación.

**Conclusión estratégica:** Mantener Sugar Check enfocado en **captura sin fricción (voz + IA), trazabilidad, rotación de sitios, correlación de hábitos y reportes clínicos**, evitando recomendar dosis de insulina en la fase comercial inicial.

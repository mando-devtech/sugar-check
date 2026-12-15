# 02 — Metodología y Guía para Levantamiento de Requerimientos

## 1. Metodología Recomendada para Sugar Check

Al tratarse de un proyecto de ingeniería liderado por una persona (asistida por agentes de IA) con objetivo dual —**uso real inmediato** + **potencial producto comercial**—, una metodología pesada tradicional (ej. RUP completo, documentación en cascada de 100 páginas) frenaría el avance sin aportar valor. A la inversa, programar sin requerimientos generaría deuda técnica y retrabajo.

Se recomienda un **enfoque híbrido ágil ligero en 4 fases ordenadas**:

1. **Fase 1 — Descubrimiento y Especificación Ligera (PRD + MoSCoW):**
   - Definir alcance del **MVP** (*Minimum Viable Product*) frente a versiones futuras (V2/Comercial).
   - Levantar Requisitos Funcionales (RF), No Funcionales (RNF), Modelo de Datos del dominio y Flujos críticos (especialmente el flujo de voz).
2. **Fase 2 — Arquitectura y Decisiones Técnicas (ADRs + Modelo C4):**
   - Elegir stack (PWA vs Android nativo vs Bot + Web), almacenamiento (local-first vs nube), estrategia de IA/Voz y seguridad/privacidad.
   - Documentar cada decisión clave en **ADRs** (*Architecture Decision Records*) cortos para no perder el "por qué".
3. **Fase 3 — Construcción Incremental por Cortes Verticales (Slices):**
   - Construir por entregas funcionales verificables de punta a punta (ej. *Slice 1:* Base + registro manual/datos $\rightarrow$ *Slice 2:* Voz + Gemini $\rightarrow$ *Slice 3:* Rotación de sitios + GPS $\rightarrow$ *Slice 4:* Reportes PDF/Export).
4. **Fase 4 — Uso Real (Dogfooding) y Validación:**
   - Probarlo en tu propio Google Pixel 8 Pro durante 2–4 semanas en la vida real antes de pensar en multitenancy o publicación en tiendas.

---

## 2. Plantilla de Levantamiento de Requerimientos (Pendiente de llenar en sesión)

### A. Problema y Visión del Producto
- **Usuario objetivo MVP:** Armando (Android / Google Pixel 8 Pro, uso de tiras reactivas Accu-Chek + insulina inyectada).
- **Problema central:** Registrar manualmente en apps actuales toma demasiados clics, no integra voz natural real y fragmenta datos (insulina, sitio de inyección, comida, lugar y síntomas).
- **Propuesta de valor:** *"Di una frase natural en 5 segundos y deja que la app registre todo estructurado, cuide tu rotación de inyecciones y prepare tus reportes médicos."*

### B. Matriz de Priorización (MoSCoW) — *A validar contigo*
- **Must Have (Imprescindible para MVP):**
  - Captura por voz en lenguaje natural con IA (extracción estructurada).
  - Confirmación/edición rápida antes de guardar (seguridad de datos médicos).
  - Registro de fecha/hora (actual o relativa: *"hace 20 minutos"*).
  - Registro de glucosa capilar (`mg/dL`).
  - Registro de insulina (unidades + tipo: rápida/basal/corrección).
  - Registro de sitio de inyección + historial/sugerencia de rotación.
  - Registro de comida (descripción + estimación opcional de carbohidratos).
  - Registro de ubicación (GPS / lugar etiquetado: casa, trabajo, etc.).
  - Registro de estado físico / ánimo (*"cómo me siento"*).
  - Exportación / respaldo de datos y reporte legible para médico.
- **Should Have (Muy deseable pronto):**
  - Gráficas de tendencia diaria y promedios por franja horaria.
  - Etiquetas rápidas o favoritos de comidas frecuentes.
- **Could Have (V2):**
  - Integración Bluetooth con glucómetros Accu-Chek compatibles (BLE GATT `0x1808`).
  - Foto del plato para estimar carbohidratos con visión de Gemini.
  - Puente opcional hacia Nightscout.
- **Won't Have (Fuera de alcance inicial / Riesgo regulatorio):**
  - Calculadora automática de dosis de insulina o recomendaciones de tratamiento médico (SaMD).

### C. Preguntas Abiertas para Cerrar Fase 1
1. ¿Qué tipos de insulina usas (ej. solo basal, solo rápida, ambas) y necesitas distinguir unidades por tipo?
2. ¿Qué zonas de inyección utilizas (abdomen izq/der, brazos, muslos, glúteos) y con qué granularidad (cuadrantes o solo lado)?
3. ¿Qué eventos diarios quieres registrar además de las inyecciones (ej. mediciones de glucosa sueltas, comidas sin insulina, ejercicio, hipoglucemias/síntomas)?
4. ¿Necesitas consultar los datos desde la PC o únicamente desde tu Pixel 8 Pro?
5. ¿Planeas conectar el glucómetro Accu-Chek por Bluetooth en V2 o prefieres dictar el número por voz?

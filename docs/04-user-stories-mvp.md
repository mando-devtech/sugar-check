# 04 — User Stories del MVP (Especificación Detallada de Uso y UI)

**Objetivo de este documento:** Especificación cerrada del MVP (Fase 1 aprobada): **cómo se muestra y cómo se usa** cada funcionalidad, criterios de aceptación y decisiones UX confirmadas para pasar a Arquitectura (Fase 2).

---

## Épica 1: Pantalla Principal, Gráfica Estilo mySugr y Línea de Tiempo

### US-01: Visualizar el día en una gráfica conectada por colores y línea de tiempo
- **Como** paciente con Diabetes Tipo 1,
- **Quiero** ver mis mediciones del glucómetro conectadas en una gráfica diaria con colores de rango (verde/naranja/rojo) e íconos de mis eventos (insulina, comidas, ejercicio, sueño, ánimo),
- **Para** entender de un vistazo cómo se comportó mi azúcar durante el día.

**Cómo se muestra y se usa (UI/UX):**
1. **Cabecera fija superior:**
   - Fecha seleccionada (hoy por defecto, deslizable `< Ayer | Hoy >`), promedio del día y tarjeta de **eHbA1c estimada** (verde/naranja/rojo según valor).
   - Pastilla compacta de estado de plumas activas (ej. `Lantus: 19d rest.` · `Humalog: 12d rest.`) y estado de conexión Bluetooth del **Accu-Chek Guide**.
2. **Gráfica diaria (mitad superior):**
   - Eje X: 00:00 a 23:59 (con zoom o scroll entre días).
   - Eje Y: `mg/dL` con bandas de fondo suaves:
     - **Rojo bajo** (< 70 mg/dL — hipoglucemia)
     - **Verde** (70–180 mg/dL — rango objetivo, configurable)
     - **Naranja** (181–250 mg/dL — elevado moderado)
     - **Rojo alto** (> 250 mg/dL — muy alto)
   - Puntos de glucosa capilar (3–5 al día) conectados por línea continua, cada punto coloreado según la banda donde cayó y mostrando el número exacto al tocarlo.
   - Íconos anclados debajo o sobre la curva en su hora exacta: jeringa azul (`Lantus`), jeringa morada (`Humalog`), cubiertos (comida/carbs), pesa/tenis (ejercicio), luna/sol (sueño/despertar), cara (cómo me siento).
3. **Línea de tiempo inferior (*Logbook*):**
   - Lista cronológica inversa debajo de la gráfica. Tocar un ícono en la gráfica resalta su tarjeta en la lista (y viceversa).
4. **Botón flotante principal (FAB) de Micrófono:**
   - Siempre accesible en la parte inferior derecha (con un botón secundario `+` para captura manual rápida).

**Criterios de Aceptación:**
- *Dado* que tengo al menos 2 lecturas en el día, *cuando* abro la pantalla principal, *entonces* veo los puntos conectados cronológicamente con el color correspondiente a mi rango configurado.
- *Dado* que toco cualquier punto o evento en la gráfica, *entonces* veo el detalle completo (hora, unidades, sitio, comida, ubicación, estado físico).

**Rangos de color confirmados:**
- **Rojo bajo:** `< 70 mg/dL` | **Verde:** `70–180 mg/dL` | **Naranja:** `181–250 mg/dL` | **Rojo alto:** `> 250 mg/dL` *(editables en Ajustes).*

---

## Épica 2: Glucómetro Automático (`Accu-Chek Guide`)

### US-02: Emparejar mi Accu-Chek Guide una sola vez
- **Como** usuario de Accu-Chek Guide,
- **Quiero** vincular mi glucómetro por Bluetooth con la app siguiendo un asistente guiado,
- **Para** no volver a capturar manualmente mis mediciones de glucosa.

**Cómo se muestra y se usa (UI/UX):**
- En `Ajustes > Glucómetro`, un asistente paso a paso:
  1. Enciende Bluetooth y pon el medidor en *Configuración → Inalámbrico → Emparejar*.
  2. Toca *"Buscar Accu-Chek Guide"*.
  3. Ingresa el **PIN de 6 dígitos** que aparece en la pantalla del medidor cuando Android lo solicite.
  4. Al completar el enlace (*bond*), descarga las últimas mediciones y muestra estado `"Conectado / Listo"`.

### US-03: Sincronización automática cada vez que me checo el azúcar
- **Como** usuario que se mide 3–5 veces al día,
- **Quiero** que al hacerme una prueba en el glucómetro la lectura aparezca automáticamente en Sugar Check sin abrir formularios,
- **Para** interactuar con la app solo cuando necesite registrar mis inyecciones o comidas.

**Cómo se muestra y se usa (UI/UX):**
- Al terminar una medición en el Accu-Chek Guide (cuando el teléfono está cerca con Bluetooth activo), la app sincroniza la lectura en segundo plano (o al abrir la app si estuvo fuera de alcance) sin duplicar lecturas previas.
- Lanza una **notificación discreta** confirmada para avisar al usuario: *"Nueva glucosa registrada: 114 mg/dL (08:15 AM) — Toca si quieres agregar contexto (ej. al despertar / ejercicio)"*.

---

## Épica 3: Asistente de Voz con Gemini y Estimador de Carbohidratos

### US-04: Registrar inyección, sitio, comida, ejercicio y estado físico en una frase de voz
- **Como** usuario en movimiento,
- **Quiero** presionar el micrófono y decir con mis propias palabras lo que acabo de hacer o cómo me siento,
- **Para** registrar múltiples datos en menos de 10 segundos.

**Cómo se muestra y se usa (UI/UX):**
1. Presionas el botón de **Micrófono** (o mantienes presionado / modo manos libres).
2. Ves la transcripción en pantalla y, tras 1–2 segundos, aparece una **Tarjeta de Confirmación** estructurada con chips editables:
   - **Hora:** `Hoy, 08:20 AM` *(tocable para ajustar si dijiste "hace 20 minutos")*
   - **Insulina:** `Humalog (Rápida)` · `6 U` · `Antes de comer`
   - **Sitio de inyección:** `Abdomen izquierdo` *(con aviso si repite la misma zona del último registro)*
   - **Comida:** `2 huevos revueltos con 2 tortillas de maíz y café sin azúcar`
   - **Carbohidratos (aprox.):** `~26–30 g` *(ver US-05)*
   - **Contexto / Estado:** `Al despertar` · `Dormí bien` · `Me siento con energía`
   - **Ubicación:** `Casa` *(detectada por GPS / lugar guardado)*
3. Botones claros al pie: **`Guardar`** (principal) | **`Editar por voz`** (*"Cámbialo a 5 unidades"*) | **`Cancelar`**.

**Criterios de Aceptación:**
- *Dado* que menciono una hora relativa (*"me inyecté a las 7:15"* o *"hace media hora"*), *cuando* Gemini procesa la frase, *entonces* la hora del registro refleja ese horario y no el momento actual.
- *Dado* que hay ambigüedad (ej. dije *"me puse 6 unidades"* sin decir si fue Lantus o Humalog), *entonces* la tarjeta resalta el campo faltante para que lo elija en 1 toque (o deduce por horario habitual marcándolo para confirmar).

### US-05: Estimación orientativa de carbohidratos sin riesgo de falsa precisión
- **Como** persona a la que se le dificulta contar carbohidratos,
- **Quiero** obtener un aproximado desglosado de los carbohidratos de lo que como al describirlo por voz o texto,
- **Para** tener mejor trazabilidad de cómo afectan las comidas a mi glucosa sin depender de cálculos complejos.

**Cómo se muestra y se usa (UI/UX):**
- Dentro de la tarjeta de comida (ya sea desde voz o desde una calculadora rápida manual *"¿Cuántos carbs tiene esto?"*), se muestra:
  - **Desglose por alimento:** ej. `2 tortillas de maíz: ~24–28 g` + `1/2 taza frijoles: ~15–20 g`.
  - **Total estimado:** `~39–48 g de carbohidratos` (campo editable si quieres ajustar el número final).
  - **Etiqueta permanente de seguridad:** *"Referencia aproximada por IA. Verifica porciones reales antes de tomar decisiones médicas."*

**Formato confirmado:** Rango aproximado + desglose editable por ingrediente (ej. `~39–48 g`), con etiqueta permanente de seguridad.

---

## Épica 4: Control de Insulinas, Caducidad (28–30 días) y Rotación de Sitios

### US-06: Registrar apertura de una nueva pluma/frasco y recibir alertas de caducidad
- **Como** usuario de Lantus y Humalog,
- **Quiero** avisarle a la app cuando abro una nueva insulina y ver cuántos días le quedan,
- **Para** recibir una alerta 7 días antes de que caduque (**30 días por defecto**) y evitar usar insulina que ya perdió potencia.

**Cómo se muestra y se usa (UI/UX):**
1. **Registro por voz o botón:**
   - Por voz: *"Hoy abrí una nueva pluma de Lantus"* (o *"Abrí Humalog ayer"*).
   - Manual: en la pestaña/tarjeta **Mis Insulinas**, botón `+ Abrir nueva pluma` para **Lantus** o **Humalog** (con vida útil fijada en **`30 días`** por defecto, editable a `28 días` si se desea).
2. **Vista de estado en tiempo real:**
   - Tarjeta visual por cada insulina activa con barra de progreso:
     - `Lantus (Glargina)`: Abierta el 01 Dic · **Quedan 24 días** (vence 31 Dic) — *Verde*
     - `Humalog (Lispro)`: Abierta el 13 Nov · **Quedan 7 días** (vence 13 Dic) — *Naranja*
3. **Notificaciones automáticas:**
   - **7 días antes:** *"Tu insulina Humalog vence en 7 días (13 Dic). Te recomendamos preparar un repuesto y cambiarla a tiempo."*
   - **El día del vencimiento (día 30):** *"Hoy vence tu pluma actual de Humalog. Si ya abriste una nueva, dime para reiniciar el contador."*

### US-07: Rotación guiada de sitios de inyección y conteo de dosis
- **Como** usuario que se inyecta múltiples veces al día,
- **Quiero** ver un mapa simple con mis 6 zonas (**abdomen izquierdo, abdomen derecho, brazo izquierdo, brazo derecho, pierna izquierda y pierna derecha**), saber dónde me inyecté la última vez y cuántas inyecciones/unidades llevo hoy,
- **Para** rotar correctamente y cuidar mis tejidos.

**Cómo se muestra y se usa (UI/UX):**
- En la pestaña **Inyecciones / Rotación**:
  - **Resumen del día:** ej. `Hoy: 4 inyecciones · Lantus: 30 U (1x) · Humalog: 16 U (3x)`.
  - **Mapa visual simple** con las 6 zonas mostrando hace cuánto se usó cada una (*ej. Abdomen Izq: hace 4h · Brazo Der: ayer · Pierna Izq: hace 2 días [Sugerido]*).
  - **Reglas configurables por insulina:** El usuario puede definir qué zonas usa para cada insulina (por ejemplo, **Lantus** rotando entre *Abdomen izquierdo/derecho* y opcionalmente *Piernas izquierda/derecha*; **Humalog** entre *Abdomen, Brazos y Piernas*) para que la sugerencia automática de rotación sea coherente con su rutina real.
  - Cuando dictas por voz sin especificar sitio, la app sugiere: *"¿Fue en Abdomen derecho? (fue tu zona menos reciente para Lantus)"*.

---

## Épica 5: Recordatorios Horarios Accionables (Basal / Comidas)

### US-08: Recordatorio de insulina base (y rápidas) con respuesta directa
- **Como** persona con Diabetes Tipo 1 que debe aplicarse su insulina basal a una hora fija,
- **Quiero** configurar mi horario habitual (ej. 7:00 PM para Lantus) y recibir una notificación que me pregunte si ya me la inyecté,
- **Para** nunca olvidar mi dosis base y registrarla en 1 toque.

**Cómo se muestra y se usa (UI/UX):**
1. **Configuración (`Ajustes > Recordatorios`):**
   - Activar recordatorio por insulina: *"Lantus (Basal) · Todos los días a las 19:00"* (y opcionalmente horarios para Humalog si se desea).
2. **Notificación push en Pixel 8 Pro a las 19:00:**
   - Título: *"Recordatorio de Lantus (19:00)"*
   - Texto: *"Son las 7:00 PM, ¿ya te inyectaste tu insulina de base (30 U)?"*
   - **3 botones de acción directa en la notificación:**
     1. **`Ya me inyecté (ahora)`** $\rightarrow$ Abre mini-diálogo prellenado con la dosis habitual configurada (**Lantus: 30 U**), la hora actual y el sitio sugerido de rotación (ej. *Abdomen derecho*) para confirmar en 1 toque (y editable si cambió la dosis).
     2. **`Me inyecté a otra hora`** $\rightarrow$ Abre directo el selector de hora (o micrófono: *"Me la puse a las 6:40, 30 unidades en pierna derecha"*).
     3. **`Posponer 20 min`** $\rightarrow$ Reprograma la alerta automáticamente.

---

## Épica 6: Historial, Filtros y Reportes desde el Teléfono

### US-09: Consultar historial filtrado y generar reporte PDF para el médico
- **Como** paciente que va a consulta con su médico/endocrinólogo,
- **Quiero** filtrar mi historial (ej. días que hice ejercicio o dormí mal) y generar un reporte PDF limpio directamente desde mi teléfono,
- **Para** compartir mi trazabilidad completa sin necesitar una computadora.

**Cómo se muestra y se usa (UI/UX):**
- Desde el menú **Reportes** en el Pixel 8 Pro:
  - Selector de periodo: `Últimos 7 días`, `14 días`, `30 días`, `90 días` o rango personalizado.
  - Filtros opcionales: insulina, ejercicio, calidad de sueño, estado de ánimo.
  - Vista previa y botón **`Exportar PDF`** (compartir directo por WhatsApp/correo/Drive usando la hoja nativa de Android) y **`Exportar CSV/JSON`** (respaldo completo de datos).
- **Contenido del PDF:** Resumen (promedio glucosa, % en verde/naranja/rojo, eHbA1c orientativa, promedio diario de Lantus y Humalog, estado de plumas), gráfica diaria y tabla cronológica con comidas, sitios y notas (*"dormí mal / antes de ejercicio"*).

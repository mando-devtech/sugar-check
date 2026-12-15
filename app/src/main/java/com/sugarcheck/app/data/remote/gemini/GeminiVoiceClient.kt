package com.sugarcheck.app.data.remote.gemini

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

sealed class GeminiCallResult {
    data class Success(val extraction: VoiceExtractionResult) : GeminiCallResult()
    data class Error(val message: String, val isNetworkError: Boolean = false) : GeminiCallResult()
}

private object Ipv4PreferredDns : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = Dns.SYSTEM.lookup(hostname)
        // Prefer IPv4 first to avoid stalled IPv6 routes on mobile carriers and dual-stack Wi-Fi routers.
        return addresses.sortedBy { if (it is Inet4Address) 0 else 1 }
    }
}

private class TimingEventListener : EventListener() {
    private val startNs = System.nanoTime()
    private fun elapsedMs(): Long = (System.nanoTime() - startNs) / 1_000_000L

    override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<InetAddress>) {
        Log.d("SugarCheckGemini", "[${elapsedMs()}ms] dnsEnd $domainName -> ${inetAddressList.firstOrNull()?.hostAddress}")
    }

    override fun connectEnd(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy, protocol: Protocol?) {
        Log.d("SugarCheckGemini", "[${elapsedMs()}ms] connectEnd $inetSocketAddress proto=$protocol")
    }

    override fun responseHeadersStart(call: Call) {
        Log.d("SugarCheckGemini", "[${elapsedMs()}ms] responseHeadersStart")
    }

    override fun callFailed(call: Call, ioe: IOException) {
        Log.e("SugarCheckGemini", "[${elapsedMs()}ms] callFailed: ${ioe.javaClass.simpleName}: ${ioe.message}")
    }
}

class GeminiVoiceClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dns(Ipv4PreferredDns)
        .protocols(listOf(Protocol.HTTP_1_1))
        .eventListenerFactory { TimingEventListener() }
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
) {

    suspend fun extractFromTranscript(
        apiKey: String,
        model: String,
        transcript: String,
        savedLocations: List<String>,
        previousJson: String? = null
    ): GeminiCallResult = withContext(Dispatchers.IO) {
        val nowIso = ZonedDateTime.now(ZoneId.systemDefault()).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val timezone = ZoneId.systemDefault().id

        val userPrompt = buildString {
            appendLine("Fecha y hora local actual: $nowIso (zona: $timezone)")
            if (savedLocations.isNotEmpty()) {
                appendLine("Lugares frecuentes guardados del usuario: ${savedLocations.joinToString(", ")}")
            }
            if (previousJson != null) {
                appendLine("JSON previo extraído que el usuario quiere corregir:")
                appendLine(previousJson)
                appendLine("Instrucción de corrección por voz del usuario:")
            } else {
                appendLine("Frase dictada por el usuario:")
            }
            append(transcript)
        }

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT)))
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.1)
                    put("response_mime_type", "application/json")
                    put("response_schema", buildResponseSchema())
                }
            )
        }

        val cleanModel = model.trim().removePrefix("models/")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return@withContext try {
            Log.d(TAG, "POST generateContent model=$cleanModel")
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errDetail = runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message")
                    }.getOrNull()
                    Log.e(TAG, "HTTP ${response.code} model=$cleanModel detail=$errDetail")
                    val msg = when (response.code) {
                        400, 403 -> "API Key o petición rechazada (${response.code}): ${errDetail ?: "revisa tu clave en Ajustes."}"
                        404 -> "Modelo '$cleanModel' no disponible (404): ${errDetail ?: "prueba otro modelo Flash en Ajustes."}"
                        429 -> "Límite gratuito alcanzado temporalmente (429). Intenta de nuevo en unos segundos."
                        else -> "Error Gemini HTTP ${response.code}: ${errDetail ?: "sin detalle"}"
                    }
                    return@use GeminiCallResult.Error(msg, isNetworkError = false)
                }

                val root = JSONObject(body)
                val text = root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")

                if (text.isNullOrBlank()) {
                    return@use GeminiCallResult.Error("Gemini no devolvió contenido JSON válido.")
                }

                val parsed = VoiceJsonParser.parse(text)
                    ?: return@use GeminiCallResult.Error("No se pudo interpretar el JSON devuelto por Gemini.")

                GeminiCallResult.Success(parsed)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Network failure model=$cleanModel", t)
            GeminiCallResult.Error(
                message = "Sin conexión o error de red ($cleanModel): ${t.javaClass.simpleName} - ${t.message ?: "revisa tu internet"}",
                isNetworkError = true
            )
        }
    }

    suspend fun listAvailableFlashModels(apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models")
            .addHeader("x-goog-api-key", apiKey)
            .get()
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errDetail = runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message")
                    }.getOrNull()
                    error("HTTP ${response.code}: ${errDetail ?: "Clave inválida o bloqueada"}")
                }
                val modelsArr = JSONObject(body).optJSONArray("models") ?: JSONArray()
                val names = mutableListOf<String>()
                for (i in 0 until modelsArr.length()) {
                    val m = modelsArr.optJSONObject(i) ?: continue
                    val name = m.optString("name").removePrefix("models/")
                    val methods = m.optJSONArray("supportedGenerationMethods")?.toString().orEmpty()
                    if (
                        name.contains("flash", ignoreCase = true) &&
                        !name.contains("image", ignoreCase = true) &&
                        !name.contains("tts", ignoreCase = true) &&
                        !name.contains("audio", ignoreCase = true) &&
                        methods.contains("generateContent")
                    ) {
                        names += name
                    }
                }
                names.sorted()
            }
        }
    }

    suspend fun verifyGenerateContent(apiKey: String, model: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanModel = model.trim().removePrefix("models/")
        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", "Responde solo OK")))
                )
            )
            put("generationConfig", JSONObject().put("maxOutputTokens", 8))
        }
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent")
            .addHeader("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errDetail = runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message")
                    }.getOrNull()
                    error("HTTP ${response.code}: ${errDetail ?: body.take(160)}")
                }
            }
        }
    }

    private fun buildResponseSchema(): JSONObject = JSONObject(
        """
        {
          "type": "OBJECT",
          "properties": {
            "occurredAtOffsetMinutes": { "type": "INTEGER", "nullable": true },
            "occurredAtExplicitIso": { "type": "STRING", "nullable": true },
            "glucoseMgDl": { "type": "INTEGER", "nullable": true },
            "insulinDoses": {
              "type": "ARRAY",
              "items": {
                "type": "OBJECT",
                "properties": {
                  "brand": { "type": "STRING", "enum": ["LANTUS", "HUMALOG", "UNKNOWN"] },
                  "units": { "type": "NUMBER", "nullable": true },
                  "mealRelation": { "type": "STRING", "enum": ["BEFORE_MEAL", "AFTER_MEAL", "NONE"] },
                  "injectionSite": {
                    "type": "STRING",
                    "nullable": true,
                    "enum": ["ABDOMEN_LEFT", "ABDOMEN_RIGHT", "ARM_LEFT", "ARM_RIGHT", "LEG_LEFT", "LEG_RIGHT"]
                  }
                },
                "required": ["brand", "mealRelation"]
              }
            },
            "openedPen": {
              "type": "OBJECT",
              "nullable": true,
              "properties": {
                "brand": { "type": "STRING", "enum": ["LANTUS", "HUMALOG"] },
                "daysAgo": { "type": "INTEGER" }
              },
              "required": ["brand", "daysAgo"]
            },
            "meal": {
              "type": "OBJECT",
              "nullable": true,
              "properties": {
                "description": { "type": "STRING" },
                "carbsMinG": { "type": "INTEGER", "nullable": true },
                "carbsMaxG": { "type": "INTEGER", "nullable": true },
                "breakdown": {
                  "type": "ARRAY",
                  "items": {
                    "type": "OBJECT",
                    "properties": {
                      "item": { "type": "STRING" },
                      "minG": { "type": "INTEGER" },
                      "maxG": { "type": "INTEGER" }
                    },
                    "required": ["item", "minG", "maxG"]
                  }
                }
              },
              "required": ["description", "breakdown"]
            },
            "sleep": {
              "type": "OBJECT",
              "properties": {
                "wakeUp": { "type": "BOOLEAN" },
                "quality": { "type": "STRING", "nullable": true, "enum": ["GOOD", "BAD"] }
              },
              "required": ["wakeUp"]
            },
            "exercise": {
              "type": "OBJECT",
              "properties": {
                "phase": { "type": "STRING", "nullable": true, "enum": ["GOING", "BEFORE", "AFTER"] },
                "notes": { "type": "STRING", "nullable": true }
              }
            },
            "wellbeing": {
              "type": "OBJECT",
              "properties": {
                "feelingText": { "type": "STRING", "nullable": true },
                "moodTags": { "type": "ARRAY", "items": { "type": "STRING" } }
              }
            },
            "locationHint": { "type": "STRING", "nullable": true },
            "ambiguities": { "type": "ARRAY", "items": { "type": "STRING" } },
            "needsClarificationFields": {
              "type": "ARRAY",
              "items": {
                "type": "STRING",
                "enum": ["insulin_brand", "insulin_units", "injection_site", "meal_portion"]
              }
            }
          },
          "required": ["insulinDoses", "sleep", "exercise", "wellbeing", "ambiguities", "needsClarificationFields"]
        }
        """.trimIndent()
    )

    companion object {
        private const val TAG = "SugarCheckGemini"
        private val SYSTEM_PROMPT = """
            Eres el extractor estructurado de registros diarios de Sugar Check (aplicación de registro personal de diabetes Tipo 1).
            REGLAS OBLIGATORIAS:
            1. PROHIBICIÓN MÉDICA (SaMD): NUNCA calcules, sugieras ni recomiendes cuántas unidades de insulina inyectarse. Solo extrae dosis YA aplicadas o eventos reportados por el usuario.
            2. NORMALIZACIÓN FONÉTICA (errores de dictado en español):
               - "lantos", "lanto", "glargina" -> brand = "LANTUS"
               - "jumalog", "humalok", "umalog", "lispro" -> brand = "HUMALOG"
               - Sitios válidos (solo 6): ABDOMEN_LEFT, ABDOMEN_RIGHT, ARM_LEFT, ARM_RIGHT, LEG_LEFT, LEG_RIGHT. Nunca inventes glúteos ni sitios no mencionados.
            3. TIEMPO RELATIVO:
               - Usa la fecha y hora local provistas. Si dice "hace 20 minutos", pon occurredAtOffsetMinutes = -20 y occurredAtExplicitIso = null.
               - Si dice una hora exacta ("a las 7:15", "ayer a las 8 de la noche"), calcula occurredAtExplicitIso en formato ISO-8601 con el offset de la zona horaria.
               - Si es ahora mismo, pon occurredAtOffsetMinutes = 0 y occurredAtExplicitIso = null.
            4. CARBOHIDRATOS ORIENTATIVOS:
               - Si menciona alimentos, desglosa por ingrediente en breakdown con un rango conservador (minG..maxG) y suma carbsMinG..carbsMaxG.
               - Si la porción es vaga ("comí pasta", "unos tacos"), agrega una nota breve en ambiguities y añade "meal_portion" a needsClarificationFields.
            5. CERO ALUCINACIONES:
               - Si no dijo marca de insulina, usa brand = "UNKNOWN" y agrega "insulin_brand" a needsClarificationFields.
               - Si no dijo unidades, units = null y agrega "insulin_units".
               - Si aplicó insulina y no dijo sitio, injectionSite = null y agrega "injection_site".
            6. APERTURA DE PLUMA:
               - Si dice "hoy abrí una nueva pluma de Lantus" o "ayer abrí Humalog", llena openedPen { brand, daysAgo }.
        """.trimIndent()
    }
}

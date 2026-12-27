package com.jarbas.tamagotchi

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.min
import kotlin.random.Random

class JarbasUniversalClient(private val shield: JarbasNetworkShield) {

    fun converseWithFailover(
        prompt: String,
        offlineFallbackText: String,
        maxRetriesPerSlot: Int = 2
    ): NetworkCallResult {
        val now = System.currentTimeMillis()
        val slots = shield.loadSlots().filter { it.enabled && now >= it.quarantineUntilMs }

        if (slots.isEmpty()) {
            shield.recordIncident("NO_ACTIVE_SLOTS", null, "Nenhum slot ativo fora de quarentena.", 503)
            return NetworkCallResult(false, offlineFallbackText, offlineFallback = true)
        }

        for (slot in slots) {
            if (!shield.isCompatible(slot)) {
                shield.quarantineSlot(slot.id, 400, 10 * 60_000L)
                shield.recordIncident("DIALECT_MISMATCH", slot, "Chave incompatível com rota/host.", 400)
                continue
            }

            var attempt = 0
            while (attempt <= maxRetriesPerSlot) {
                try {
                    val res = executeSingleCall(slot, prompt)
                    if (res.ok) return res

                    when (res.httpCode) {
                        401, 403 -> {
                            shield.quarantineSlot(slot.id, res.httpCode, 30 * 60_000L)
                            shield.recordIncident("AUTH_BLOCK", slot, res.text, res.httpCode)
                            break
                        }
                        400 -> {
                            shield.saveRuntimeRule("disable_response_format_${slot.id}", true)
                            shield.quarantineSlot(slot.id, 400, 5 * 60_000L)
                            shield.recordIncident("BAD_REQUEST", slot, res.text, 400)
                            break
                        }
                        404, 410 -> {
                            shield.quarantineSlot(slot.id, res.httpCode, 15 * 60_000L)
                            shield.recordIncident("MODEL_GONE", slot, res.text, res.httpCode)
                            break
                        }
                        429, 500, 502, 503, 504 -> {
                            val backoff = min(12_000L, (1_000L shl attempt)) + Random.nextLong(120L, 480L)
                            shield.recordIncident("RETRYABLE_HTTP", slot, res.text, res.httpCode)
                            Thread.sleep(backoff)
                            attempt++
                        }
                        else -> {
                            shield.quarantineSlot(slot.id, res.httpCode, 2 * 60_000L)
                            break
                        }
                    }
                } catch (ex: Exception) {
                    val fb = shield.handleException(slot, ex, offlineFallbackText)
                    if (attempt >= maxRetriesPerSlot) break
                    attempt++
                    if (fb.httpCode == 503) break
                }
            }
        }

        return NetworkCallResult(false, offlineFallbackText, httpCode = 503, offlineFallback = true)
    }

    private fun executeSingleCall(slot: ApiSlot, prompt: String): NetworkCallResult {
        val endpoint = shield.normalizeEndpoint(slot)
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")

            when (slot.dialect) {
                ApiDialect.GEMINI -> setRequestProperty("x-goog-api-key", slot.apiKey.trim())
                ApiDialect.ANTHROPIC -> {
                    setRequestProperty("x-api-key", slot.apiKey.trim())
                    setRequestProperty("anthropic-version", "2023-06-01")
                }
                ApiDialect.OPENAI_COMPAT, ApiDialect.AUTO ->
                    setRequestProperty("Authorization", "Bearer ${slot.apiKey.trim()}")
            }
        }

        val payload = when (slot.dialect) {
            ApiDialect.GEMINI -> JSONObject().apply {
                put("model", slot.model)
                put("input", prompt)
            }
            ApiDialect.ANTHROPIC -> JSONObject().apply {
                put("model", slot.model)
                put("max_tokens", 300)
                put("messages", JSONArray().put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                }))
            }
            ApiDialect.OPENAI_COMPAT, ApiDialect.AUTO -> JSONObject().apply {
                put("model", slot.model)
                put("messages", JSONArray().put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                }))
            }
        }.toString()

        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.let { BufferedReader(InputStreamReader(it)).use { r -> r.readText() } }.orEmpty()
        conn.disconnect()

        if (code !in 200..299) {
            return NetworkCallResult(false, body.ifBlank { "HTTP $code" }, slot.id, code)
        }

        val parsed = extractText(body)
        return NetworkCallResult(true, parsed.ifBlank { body }, slot.id, code)
    }

    private fun extractText(raw: String): String = runCatching {
        val obj = JSONObject(raw)
        obj.optJSONArray("outputs")?.optJSONObject(0)?.optString("text")
            ?: obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content")
            ?: obj.optJSONArray("content")?.optJSONObject(0)?.optString("text")
            ?: raw
    }.getOrDefault(raw)
}

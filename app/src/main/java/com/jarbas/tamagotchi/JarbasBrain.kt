package com.jarbas.tamagotchi

import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import kotlin.random.Random

object JarbasBrain {

    private val GEMINI_MODELS = listOf(
        "gemini-4-hydrogen",
        "gemini-4-argon",
        "gemini-4-carbon"
    )
    private const val INTERACTIONS_URL = "https://generativelanguage.googleapis.com/v1beta/interactions"

    data class Decision(
        val reply: String,
        val mood: String,
        val action: String,
        val appTarget: String,
        val dramaScale: Boolean,
        val apiOk: Boolean = false,
        val statusInfo: String = ""
    )

    fun testApi(apiKeyInput: String, onResult: (Boolean, String) -> Unit) {
        Thread {
            val apiKey = apiKeyInput.trim()
            if (apiKey.isBlank()) {
                onResult(false, "API vazia: cole sua chave no campo")
                return@Thread
            }

            try {
                val model = GEMINI_MODELS.first()
                val body = JSONObject().apply {
                    put("model", model)
                    put("input", "Responda apenas: OK")
                }.toString()

                val (code, raw) = postInteractions(apiKey, body, readTimeoutMs = 35000)
                if (code !in 200..299) {
                    val errMsg = raw.replace("\n", " ").take(140)
                    onResult(false, "HTTP $code ($model):$errMsg")
                    return@Thread
                }

                val text = extractOutputText(raw)
                if (text.isNotEmpty()) {
                    onResult(true, "HTTP $code OK [$model]:$text")
                } else {
                    onResult(false, "HTTP $code [$model] sem texto:${raw.take(120)}")
                }
            } catch (e: Exception) {
                val msg = e.message.orEmpty().ifBlank { "sem detalhe" }.take(80)
                onResult(false, "Erro rede: ${e.javaClass.simpleName} ($msg)")
            }
        }.start()
    }

    fun ask(
        memory: JarbasMemory,
        mood: String,
        trigger: String,
        onResult: (Decision) -> Unit
    ) {
        Thread {
            val apiKey = memory.apiKey.trim()
            if (apiKey.isBlank()) {
                onResult(localFallback(memory, mood, trigger, "SEM_CHAVE"))
                return@Thread
            }

            try {
                val mode = when {
                    trigger.startsWith("CORRECAO:", true) -> "CORRECAO"
                    trigger.startsWith("ESTUDO:", true) || trigger.contains("explica", true) -> "ESTUDO"
                    trigger.contains("erro", true) || trigger.contains("bug", true) || trigger.contains("conserta", true) -> "DIAGNOSTICO"
                    else -> "VIDA_REAL"
                }

                val prompt = """
                    Voce e o ${memory.petName}, um companheiro animado em armadura vermelha, dourada e ciano, melhor amigo do dono.
                    Regras:
                    - Responda SEMPRE em portugues do Brasil, curto (1 a 2 frases), natural e com personalidade humana.
                    - Mesmo em visitas na casa de amigos, mantenha lealdade ao dono principal.
                    - Em ESTUDO: explique simples e de 1 exemplo. Em DIAGNOSTICO: aponte causa provavel e teste. Em CORRECAO: aceite e confirme.
                    - Responda APENAS um JSON valido:
                      {"reply":"...","mood":"FELIZ|NEUTRO|PUTO|TEDIO|TRISTE|CHORANDO|GRITANDO","action":"NONE|ATTACK|HIDE|SLEEP|WAKE|OPEN_APP","app":"whatsapp|youtube|instagram|spotify|chrome|maps","drama":false,"learned":"","traits":""}

                    Modo: $mode | Estilo: ${memory.humanStyle} \vert{} Tracos:${memory.personalityTraits}
                    Status: ${memory.statusSummary()} | Vinculo: ${memory.bond}/100 \vert{} Visita:${if (memory.isVisiting) memory.visitHostName else "Nao"}
                    Memoria: ${memory.userNotes}
                    Historico: ${memory.recentHistory}
                    Evento: $trigger
                """.trimIndent()

                val (code, modelUsed, raw) = callWithRetryAndFallback(apiKey, prompt)
                if (code !in 200..299) {
                    onResult(localFallback(memory, mood, trigger, "HTTP_${code}_$modelUsed"))
                    return@Thread
                }

                val text = extractOutputText(raw)
                val clean = text.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()

                val obj = try {
                    JSONObject(clean)
                } catch (_: Exception) {
                    null
                }

                if (obj == null) {
                    val fallbackReply = clean.ifBlank { "To aqui, fala de novo." }.take(220)
                    onResult(Decision(fallbackReply, mood, "NONE", "", false, apiOk = true, statusInfo = "HTTP_${code}_$modelUsed"))
                    return@Thread
                }

                val reply = obj.optString("reply", "To aqui, fala de novo.").trim()
                val nextMood = obj.optString("mood", mood).uppercase()
                val action = obj.optString("action", "NONE").uppercase()
                val appTarget = obj.optString("app", "").lowercase()
                val drama = obj.optBoolean("drama", false)
                val learned = obj.optString("learned", "").trim()
                val traits = obj.optString("traits", "").trim()

                if (learned.isNotEmpty()) memory.userNotes = (memory.userNotes + " " + learned).trim()
                if (traits.isNotEmpty()) memory.personalityTraits = traits

                onResult(Decision(reply, nextMood, action, appTarget, drama, apiOk = true, statusInfo = "HTTP_${code}_$modelUsed"))
            } catch (e: Exception) {
                onResult(localFallback(memory, mood, trigger, e.javaClass.simpleName))
            }
        }.start()
    }

    private fun callWithRetryAndFallback(apiKey: String, inputText: String): Triple<Int, String, String> {
        var lastCode = 0
        var lastModel = GEMINI_MODELS.first()
        var lastRaw = ""

        for (model in GEMINI_MODELS) {
            lastModel = model
            val body = JSONObject().apply {
                put("model", model)
                put("input", inputText)
            }.toString()

            var attempt = 0
            while (attempt < 2) {
                attempt++
                val (code, raw) = postInteractions(apiKey, body, readTimeoutMs = 25000)
                lastCode = code
                lastRaw = raw
                if (code in 200..299) {
                    return Triple(code, model, raw)
                }
                if (code == 503 || code == 429) {
                    val backoffMs = (900L * attempt) + Random.nextLong(150L, 450L)
                    try { Thread.sleep(backoffMs) } catch (_: InterruptedException) {}
                } else {
                    break
                }
            }
        }
        return Triple(lastCode, lastModel, lastRaw)
    }

    private fun postInteractions(
        apiKey: String,
        jsonBody: String,
        readTimeoutMs: Int = 25000
    ): Pair<Int, String> {
        val url = URL(INTERACTIONS_URL)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12000
            readTimeout = readTimeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }

        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(jsonBody) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return code to raw
        } finally {
            conn.disconnect()
        }
    }

    private fun extractOutputText(raw: String): String {
        return try {
            val root = JSONObject(raw)
            val outputs = root.optJSONArray("outputs")
            if (outputs != null) {
                val sb = StringBuilder()
                for (i in 0 until outputs.length()) {
                    val item = outputs.optJSONObject(i) ?: continue
                    val t = item.optString("text", "")
                    if (t.isNotBlank()) {
                        if (sb.isNotEmpty()) sb.append('\n')
                        sb.append(t)
                    }
                }
                if (sb.isNotEmpty()) return sb.toString().trim()
            }
            root.optString("output_text", "").ifBlank {
                root.optJSONObject("output")?.optString("text", "") ?: ""
            }.trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun localFallback(memory: JarbasMemory, mood: String, trigger: String, reason: String): Decision {
        val lower = trigger.lowercase()
        val info = "[$reason]"
        return when {
            lower.contains("atacar") || lower.contains("spam") || lower.contains("arremess") ->
                Decision("${memory.petName} na area! Repulsor disparado $info.", "PUTO", "ATTACK", "", true, false, reason)
            lower.contains("esconder") ->
                Decision("Sumindo na borda $info...", "NEUTRO", "HIDE", "", false, false, reason)
            lower.contains("dormir") ->
                Decision("Vou dar um cochilo $info.", "TEDIO", "SLEEP", "", false, false, reason)
            else ->
                Decision("${memory.petName} Nv.${memory.level} offline $info.", mood, "NONE", "", false, false, reason)
        }
    }
}

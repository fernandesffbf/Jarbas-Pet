package com.jarbas.tamagotchi

import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object JarbasBrain {

    private const val GEMINI_MODEL = "gemini-2.0-flash"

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
                val body = JSONObject().apply {
                    put(
                        "contents",
                        JSONArray().put(
                            JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Responda apenas: OK")))
                        )
                    )
                }

                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$GEMINI_MODEL:generateContent?key=$apiKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10000
                    readTimeout = 15000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }

                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                conn.disconnect()

                if (code !in 200..299) {
                    val errMsg = raw.replace("\n", " ").take(120)
                    onResult(false, "HTTP $code:$errMsg")
                    return@Thread
                }

                val text = JSONObject(raw)
                    .optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    .orEmpty()
                    .trim()

                if (text.isNotEmpty()) {
                    onResult(true, "HTTP $code OK:$text")
                } else {
                    onResult(false, "HTTP $code sem texto de retorno")
                }
            } catch (e: Exception) {
                onResult(false, "Erro rede: ${e.javaClass.simpleName}${e.message.orEmpty().take(80)}")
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
            val apiKey = memory.apiKey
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

                val systemPrompt = """
                    Voce e o ${memory.petName}, um companheiro animado em armadura vermelha, dourada e ciano, melhor amigo do dono.
                    Regras:
                    - Responda SEMPRE em portugues do Brasil, curto (1 a 2 frases), natural e com personalidade humana.
                    - Mesmo em visitas na casa de amigos, mantenha lealdade ao dono principal.
                    - Em ESTUDO: explique simples e de 1 exemplo. Em DIAGNOSTICO: aponte causa provavel e teste. Em CORRECAO: aceite e confirme.
                    - Responda APENAS um JSON valido:
                      {"reply":"...","mood":"FELIZ|NEUTRO|PUTO|TEDIO|TRISTE|CHORANDO|GRITANDO","action":"NONE|ATTACK|HIDE|SLEEP|WAKE|OPEN_APP","app":"whatsapp|youtube|instagram|spotify|chrome|maps","drama":false,"learned":"","traits":""}
                """.trimIndent()

                val contextText = """
                    Modo: $mode | Estilo: ${memory.humanStyle} \vert{} Tracos:${memory.personalityTraits}
                    Status: ${memory.statusSummary()} | Vinculo: ${memory.bond}/100 \vert{} Visita:${if (memory.isVisiting) memory.visitHostName else "Nao"}
                    Memoria: ${memory.userNotes}
                    Historico: ${memory.recentHistory}
                    Evento: $trigger
                """.trimIndent()

                val body = JSONObject().apply {
                    put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
                    put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", contextText)))))
                }

                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$GEMINI_MODEL:generateContent?key=$apiKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10000
                    readTimeout = 15000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }

                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                conn.disconnect()

                if (code !in 200..299) {
                    onResult(localFallback(memory, mood, trigger, "HTTP_$code"))
                    return@Thread
                }

                val text = JSONObject(raw)
                    .optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    .orEmpty()

                val clean = text.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
                val obj = JSONObject(clean)

                val reply = obj.optString("reply", "To aqui, fala de novo.").trim()
                val nextMood = obj.optString("mood", mood).uppercase()
                val action = obj.optString("action", "NONE").uppercase()
                val appTarget = obj.optString("app", "").lowercase()
                val drama = obj.optBoolean("drama", false)
                val learned = obj.optString("learned", "").trim()
                val traits = obj.optString("traits", "").trim()

                if (learned.isNotEmpty()) memory.userNotes = (memory.userNotes + " " + learned).trim()
                if (traits.isNotEmpty()) memory.personalityTraits = traits

                onResult(Decision(reply, nextMood, action, appTarget, drama, apiOk = true, statusInfo = "HTTP_$code"))
            } catch (e: Exception) {
                onResult(localFallback(memory, mood, trigger, e.javaClass.simpleName))
            }
        }.start()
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

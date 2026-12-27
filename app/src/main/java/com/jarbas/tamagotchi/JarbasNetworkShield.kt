package com.jarbas.tamagotchi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.UnknownHostException
import java.security.MessageDigest

enum class ApiDialect { AUTO, OPENAI_COMPAT, GEMINI, ANTHROPIC }

data class ApiSlot(
    val id: String, val label: String, val dialect: ApiDialect,
    val baseUrl: String, val model: String, val apiKey: String,
    val enabled: Boolean = true, val quarantineUntilMs: Long = 0L, val lastErrorCode: Int = 0
)

data class NetworkCallResult(
    val ok: Boolean, val text: String, val usedSlotId: String? = null,
    val httpCode: Int = 0, val offlineFallback: Boolean = false
)

class JarbasNetworkShield(private val context: Context) {
    private val slotsFile get() = File(context.filesDir, "jarbas_api_slots.json")
    private val rulesFile get() = File(context.filesDir, "jarbas_runtime_rules.json")
    private val diagDir get() = File(context.filesDir, "diagnostics")

    fun maskKey(key: String) = if (key.length <= 8) "****" else "${key.take(4)}...${key.takeLast(4)}"
    fun fingerprint(key: String) = MessageDigest.getInstance("SHA-256")
        .digest(key.toByteArray(Charsets.UTF_8)).take(4).joinToString("") { "%02x".format(it) }

    fun loadSlots(): MutableList<ApiSlot> = try {
        if (!slotsFile.exists()) mutableListOf() else {
            val arr = JSONArray(slotsFile.readText(Charsets.UTF_8))
            MutableList(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                ApiSlot(
                    o.optString("id"), o.optString("label"),
                    runCatching { ApiDialect.valueOf(o.optString("dialect")) }.getOrDefault(ApiDialect.AUTO),
                    o.optString("baseUrl"), o.optString("model"), o.optString("apiKey"),
                    o.optBoolean("enabled", true), o.optLong("quarantineUntilMs", 0L), o.optInt("lastErrorCode", 0)
                )
            }
        }
    } catch (_: Exception) { mutableListOf() }

    fun saveSlots(slots: List<ApiSlot>) {
        val arr = JSONArray()
        slots.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id); put("label", s.label); put("dialect", s.dialect.name)
                put("baseUrl", s.baseUrl); put("model", s.model); put("apiKey", s.apiKey)
                put("enabled", s.enabled); put("quarantineUntilMs", s.quarantineUntilMs); put("lastErrorCode", s.lastErrorCode)
            })
        }
        slotsFile.writeText(arr.toString(2), Charsets.UTF_8)
    }

    fun isCompatible(slot: ApiSlot): Boolean {
        val key = slot.apiKey.trim()
        if (key.isEmpty()) return false
        if (key.startsWith("sk-or-") && slot.baseUrl.contains("generativelanguage.googleapis.com", true)) return false
        return true
    }

    fun normalizeEndpoint(slot: ApiSlot): String {
        val clean = slot.baseUrl.trimEnd('/')
        return when (slot.dialect) {
            ApiDialect.GEMINI -> if (clean.contains(":interactions") || clean.contains("v1beta")) clean
            else "https://generativelanguage.googleapis.com/v1beta/interactions"
            ApiDialect.OPENAI_COMPAT -> if (clean.endsWith("/chat/completions")) clean else "$clean/chat/completions"
            ApiDialect.ANTHROPIC -> if (clean.endsWith("/messages")) clean else "$clean/messages"
            ApiDialect.AUTO -> clean
        }
    }

    fun recordIncident(tag: String, slot: ApiSlot?, detail: String, code: Int = 0) {
        try {
            diagDir.mkdirs()
            val safeSlot = slot?.let { "${it.label} (${maskKey(it.apiKey)})" } ?: "NONE"
            File(diagDir, "last_incident.json").writeText(JSONObject().apply {
                put("timestampMs", System.currentTimeMillis()); put("tag", tag)
                put("httpCode", code); put("slot", safeSlot); put("detail", detail.take(500))
            }.toString(2), Charsets.UTF_8)
            File(diagDir, "last_incident.md").writeText(
                "# Último Incidente\n- Tag: $tag\n- Código: $code\n- Slot: $safeSlot\n- Detalhe: ${detail.take(500)}\n",
                Charsets.UTF_8
            )
        } catch (_: Exception) {}
    }

    fun saveRuntimeRule(key: String, value: Any) {
        val obj = try { if (rulesFile.exists()) JSONObject(rulesFile.readText(Charsets.UTF_8)) else JSONObject() }
        catch (_: Exception) { JSONObject() }
        obj.put(key, value)
        rulesFile.writeText(obj.toString(2), Charsets.UTF_8)
    }

    fun quarantineSlot(slotId: String, code: Int, cooldownMs: Long) {
        val now = System.currentTimeMillis()
        saveSlots(loadSlots().map { if (it.id == slotId) it.copy(quarantineUntilMs = now + cooldownMs, lastErrorCode = code) else it })
    }

    fun handleException(slot: ApiSlot?, ex: Exception, fallbackText: String): NetworkCallResult {
        val code = if (ex is UnknownHostException) 503 else 0
        recordIncident("EXCEPTION", slot, ex.message ?: ex.javaClass.simpleName, code)
        if (slot != null) quarantineSlot(slot.id, code, 60_000L)
        return NetworkCallResult(false, fallbackText, slot?.id, code, offlineFallback = true)
    }
}

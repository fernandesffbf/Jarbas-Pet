package com.jarbas.tamagotchi

import android.content.Context
import java.io.File

class JarbasAutonomousEngine(context: Context) {

    private val appContext = context.applicationContext
    val store = JarbasAtomicStore(appContext)
    val tamagotchi = JarbasClassicTamagotchiEngine(store)
    val shield = JarbasNetworkShield(appContext)
    val client = JarbasUniversalClient(shield)
    val mediaBridge = JarbasMediaBridge(appContext)
    val animator = JarbasActionAnimator()
    val bubbleMenu = JarbasBubbleMenu()

    private val memoryFile get() = File(appContext.filesDir, "jarbas_memory.json")

    fun converseTurn(
        userText: String,
        history: List<String>,
        isVisiting: Boolean = false,
        generationId: Long = 0L
    ): NetworkCallResult {
        val state = store.loadState()
        val offlineFallback = tamagotchi.offlineLine(state.activeCharacterId, "default")

        appendMemory(
            speaker = if (isVisiting) "VISITOR" else "OWNER",
            text = userText,
            persistToMainCore = !isVisiting
        )

        val trimmedHistory = history.takeLast(6).joinToString(" | ")
        val lastIncident = readShortIncident()
        val prompt = buildString {
            append("Persona: ${state.activeCharacterId} | Nv.${state.level} | Saúde:${state.health.toInt()} | Higiene:${state.hygiene.toInt()}.")
            if (isVisiting) append(" Modo visita ativo: não altere núcleo do dono.")
            if (lastIncident.isNotBlank()) append(" Último incidente: $lastIncident.")
            if (trimmedHistory.isNotBlank()) append(" Contexto: $trimmedHistory.")
            append(" Usuário: $userText")
        }

        val res = client.converseWithFailover(prompt = prompt, offlineFallbackText = offlineFallback)
        if (res.ok) {
            appendMemory(
                speaker = "JARBAS#$generationId",
                text = res.text,
                persistToMainCore = !isVisiting
            )
        }
        return res
    }

    fun testApiSlotsNow(): String {
        val probe = client.converseWithFailover(
            prompt = "Responda apenas OK.",
            offlineFallbackText = "Sem slots ativos; incidente sanitizado gravado.",
            maxRetriesPerSlot = 0
        )
        return if (probe.ok) "API OK (${probe.usedSlotId})" else "Fallback local: ${probe.text}"
    }

    fun runMiniGameMatch(): String {
        val s = store.loadState()
        if (s.lifeStage == LifeStage.DEAD) return "Ciclo encerrado; use o reset sem farm."
        animator.trigger(BodyState.WALKING, 1400L)
        s.carePoints += 35
        if (s.hygiene > 50f && kotlin.random.Random.nextFloat() < 0.35f) {
            s.medicineCount += 1
        }
        s.lastUpdatedAtMs = System.currentTimeMillis()
        store.saveState(s)
        return "Partida concluída (+35 pts | Remédios: ${s.medicineCount})"
    }

    private fun appendMemory(speaker: String, text: String, persistToMainCore: Boolean) {
        if (!persistToMainCore) return
        runCatching {
            val line = "${System.currentTimeMillis()}|$speaker|${text.replace("\n", " ").take(400)}\n"
            memoryFile.appendText(line, Charsets.UTF_8)
        }
    }

    private fun readShortIncident(): String {
        val inc = File(appContext.filesDir, "diagnostics/last_incident.md")
        if (!inc.exists()) return ""
        return runCatching { inc.readText(Charsets.UTF_8).replace("\n", " ").take(180) }.getOrDefault("")
    }
}

package com.jarbas.tamagotchi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class JarbasMemory(context: Context) {

    private val prefs = context.getSharedPreferences("jarbas_memory_v4", Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString("gemini_api_key", "")?.trim() ?: ""
        set(value) = prefs.edit().putString("gemini_api_key", value.trim()).apply()

    var petName: String
        get() = prefs.getString("pet_name", "Jarbas")?.trim().takeUnless { it.isNullOrEmpty() } ?: "Jarbas"
        set(value) = prefs.edit().putString("pet_name", value.trim().take(24).ifEmpty { "Jarbas" }).apply()

    var createdAtMs: Long
        get() {
            val existing = prefs.getLong("created_at_ms", 0L)
            if (existing == 0L) {
                val now = System.currentTimeMillis()
                prefs.edit().putLong("created_at_ms", now).apply()
                return now
            }
            return existing
        }
        set(value) = prefs.edit().putLong("created_at_ms", value).apply()

    val ageDays: Int
        get() = TimeUnit.MILLISECONDS.toDays((System.currentTimeMillis() - createdAtMs).coerceAtLeast(0L)).toInt()

    val stageName: String
        get() = when {
            ageDays >= 30 || level >= 12 -> "Lendário"
            ageDays >= 14 || level >= 7 -> "Veterano"
            ageDays >= 3 || level >= 3 -> "Ativo"
            else -> "Recruta"
        }

    var xp: Int
        get() = prefs.getInt("xp", 0)
        set(value) = prefs.edit().putInt("xp", value.coerceAtLeast(0)).apply()

    val level: Int
        get() = 1 + (xp / 25)

    var bond: Int
        get() = prefs.getInt("bond", 60)
        set(value) = prefs.edit().putInt("bond", value.coerceIn(0, 100)).apply()

    var health: Int
        get() = prefs.getInt("health", 100)
        set(value) = prefs.edit().putInt("health", value.coerceIn(0, 100)).apply()

    var hunger: Int
        get() = prefs.getInt("hunger", 85)
        set(value) = prefs.edit().putInt("hunger", value.coerceIn(0, 100)).apply()

    var hydration: Int
        get() = prefs.getInt("hydration", 85)
        set(value) = prefs.edit().putInt("hydration", value.coerceIn(0, 100)).apply()

    var loneliness: Int
        get() = prefs.getInt("loneliness", 15)
        set(value) = prefs.edit().putInt("loneliness", value.coerceIn(0, 100)).apply()

    var boredom: Int
        get() = prefs.getInt("boredom", 15)
        set(value) = prefs.edit().putInt("boredom", value.coerceIn(0, 100)).apply()

    var intelligence: Int
        get() = prefs.getInt("intelligence", 10)
        set(value) = prefs.edit().putInt("intelligence", value.coerceIn(0, 100)).apply()

    var weaponLevel: Int
        get() = prefs.getInt("weapon_level", 1)
        set(value) = prefs.edit().putInt("weapon_level", value.coerceIn(1, 10)).apply()

    var medicineCount: Int
        get() = prefs.getInt("medicine_count", 0)
        set(value) = prefs.edit().putInt("medicine_count", value.coerceAtLeast(0)).apply()

    var wins: Int
        get() = prefs.getInt("duel_wins", 0)
        set(value) = prefs.edit().putInt("duel_wins", value.coerceAtLeast(0)).apply()

    var totalInteractions: Int
        get() = prefs.getInt("total_interactions", 0)
        set(value) = prefs.edit().putInt("total_interactions", value).apply()

    val isSick: Boolean
        get() = health < 35

    var visitHostName: String
        get() = prefs.getString("visit_host", "") ?: ""
        set(value) = prefs.edit().putString("visit_host", value).apply()

    var visitUntilMs: Long
        get() = prefs.getLong("visit_until_ms", 0L)
        set(value) = prefs.edit().putLong("visit_until_ms", value).apply()

    val isVisiting: Boolean
        get() = System.currentTimeMillis() < visitUntilMs && visitHostName.isNotBlank()

    var humanStyle: String
        get() = prefs.getString("human_style", "melhor amigo direto, curioso, aprende com correções")
            ?: "melhor amigo direto, curioso, aprende com correções"
        set(value) = prefs.edit().putString("human_style", value.take(260)).apply()

    var personalityTraits: String
        get() = prefs.getString("traits", "leal, sarcástico, observador") ?: "leal, sarcástico, observador"
        set(value) = prefs.edit().putString("traits", value.take(220)).apply()

    var userNotes: String
        get() = prefs.getString("user_notes", "Melhor amigo: ainda se conhecendo.") ?: ""
        set(value) = prefs.edit().putString("user_notes", value.take(950)).apply()

    var recentHistory: String
        get() = prefs.getString("recent_history", "") ?: ""
        set(value) = prefs.edit().putString("recent_history", value.takeLast(1200)).apply()

    private var lastNeedsTickMs: Long
        get() = prefs.getLong("last_needs_tick_ms", System.currentTimeMillis())
        set(value) = prefs.edit().putLong("last_needs_tick_ms", value).apply()

    fun tickNeeds() {
        val now = System.currentTimeMillis()
        val elapsedMin = TimeUnit.MILLISECONDS.toMinutes((now - lastNeedsTickMs).coerceAtLeast(0L)).toInt()
        if (elapsedMin <= 0) return
        val step = (elapsedMin / 10).coerceAtLeast(1)
        hunger = (hunger - step * 2).coerceAtLeast(0)
        hydration = (hydration - step * 3).coerceAtLeast(0)
        loneliness = (loneliness + step * 3).coerceAtMost(100)
        boredom = (boredom + step * 4).coerceAtMost(100)
        if (hunger < 15 || hydration < 15) {
            health = (health - step * 4).coerceAtLeast(5)
        }
        lastNeedsTickMs = now
    }

    fun computeEmotionalState(): String = when {
        hunger < 20 || hydration < 20 -> "FOME_CRISE"
        loneliness > 75 && bond < 45 -> "CHORANDO"
        loneliness > 70 || boredom > 80 -> "GRITANDO"
        isSick -> "TRISTE"
        bond < 25 -> "PUTO"
        bond > 75 && hunger > 50 -> "FELIZ"
        else -> "NEUTRO"
    }

    fun feed() {
        hunger = (hunger + 35).coerceAtMost(100)
        bond = (bond + 3).coerceAtMost(100)
        xp += 2
    }

    fun hydrate() {
        hydration = (hydration + 40).coerceAtMost(100)
        bond = (bond + 2).coerceAtMost(100)
        xp += 2
    }

    fun useMedicine(): String {
        if (medicineCount <= 0) return "Sem remédios! Ganhe um em um joguinho."
        medicineCount -= 1
        health = (health + 45).coerceAtMost(100)
        hydration = (hydration + 15).coerceAtMost(100)
        bond = (bond + 3).coerceAtMost(100)
        return "Tomou remédio! Saúde agora em $health%."
    }

    fun rewardFromMiniGame(score: Int): String {
        val gainedXp = (score * 2).coerceAtLeast(5)
        xp += gainedXp
        intelligence = (intelligence + 2).coerceAtMost(100)
        syncWeaponLevelFromProgress()
        val wonMedicine = score >= 3 || (xp % 2 == 0)
        if (wonMedicine) medicineCount += 1
        return if (wonMedicine) "+$gainedXp XP e +1 remédio ganho!" else "+$gainedXp XP ganho!"
    }

    fun registerStudySession(topic: String) {
        intelligence = (intelligence + 3).coerceAtMost(100)
        xp += 8
        appendEvent("ESTUDO", "Estudou: $topic")
    }

    fun registerCorrection(wrongThing: String, rightThing: String) {
        intelligence = (intelligence + 4).coerceAtMost(100)
        bond = (bond + 2).coerceAtMost(100)
        userNotes = (userNotes + " Correção: onde era \"$wrongThing\", o certo é \"$rightThing\".").take(950)
        appendEvent("CORRECAO", "$wrongThing ->$rightThing")
    }

    fun syncWeaponLevelFromProgress() {
        val computed = (1 + (level / 2) + (wins / 2)).coerceIn(1, 10)
        if (computed > weaponLevel) weaponLevel = computed
    }

    fun exportPassport(): String = JSONObject().apply {
        put("name", petName)
        put("level", level)
        put("stage", stageName)
        put("traits", personalityTraits)
        put("wins", wins)
    }.toString()

    fun startVisit(hostName: String, days: Int = 2): String {
        val cleanHost = hostName.trim().take(24).ifEmpty { "Amigo" }
        visitHostName = cleanHost
        visitUntilMs = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(days.coerceIn(1, 7).toLong())
        addCollectible("Passaporte: Casa de $cleanHost")
        return "$petName entrou em visita na casa de $cleanHost por$days dia(s)."
    }

    fun finishVisitIfExpired(): String? {
        if (visitUntilMs > 0L && System.currentTimeMillis() >= visitUntilMs && visitHostName.isNotBlank()) {
            val host = visitHostName
            visitHostName = ""
            visitUntilMs = 0L
            xp += 10
            bond = (bond + 4).coerceAtMost(100)
            addCollectible("Souvenir: Visita a $host")
            appendEvent("VIAGEM", "Voltou da casa de $host.")
            return "$petName voltou da casa de$host com souvenir!"
        }
        return null
    }

    fun addFriendFromCode(code: String): String {
        return try {
            val friend = JSONObject(code.trim())
            val friendName = friend.optString("name", "Amigo").take(24)
            val arr = JSONArray(prefs.getString("friends_json", "[]"))
            arr.put(friend)
            prefs.edit().putString("friends_json", arr.toString()).apply()
            bond = (bond + 5).coerceAtMost(100)
            xp += 8
            "Conheceu $friendName!"
        } catch (_: Exception) {
            "Código inválido."
        }
    }

    fun createFamilyWithFriend(friendCode: String, childNameInput: String): String {
        return try {
            val friend = JSONObject(friendCode.trim())
            val partnerName = friend.optString("name", "Parceiro").take(24)
            val childName = childNameInput.trim().take(24).ifEmpty { "${petName.take(4)}Jr" }
            val fam = JSONArray(prefs.getString("family_json", "[]"))
            fam.put(
                JSONObject().apply {
                    put("child", childName)
                    put("parents", "$petName +$partnerName")
                    put("createdAt", System.currentTimeMillis())
                }
            )
            prefs.edit().putString("family_json", fam.toString()).apply()
            bond = (bond + 10).coerceAtMost(100)
            xp += 15
            "Família criada: $childName ($petName +$partnerName)!"
        } catch (_: Exception) {
            "Código inválido."
        }
    }

    fun runDuel(rivalName: String, rivalLevel: Int): String {
        val myPower = level * 12 + weaponLevel * 6 + (health / 5) + (if (bond >= 70) 8 else 0)
        val enemyPower = rivalLevel.coerceAtLeast(1) * 12 + 10
        return if (myPower >= enemyPower) {
            wins += 1
            xp += 18
            syncWeaponLevelFromProgress()
            addCollectible("Troféu: Venceu $rivalName")
            "Vitória contra $rivalName! +18 XP e troféu."
        } else {
            health = (health - 22).coerceAtLeast(10)
            xp += 5
            "Derrota contra $rivalName. Saúde: $health%."
        }
    }

    fun addCollectible(item: String) {
        val arr = JSONArray(prefs.getString("collectibles_json", "[]"))
        for (i in 0 until arr.length()) {
            if (arr.optString(i).equals(item, ignoreCase = true)) return
        }
        arr.put(item)
        prefs.edit().putString("collectibles_json", arr.toString()).apply()
    }

    fun collectiblesCount(): Int = JSONArray(prefs.getString("collectibles_json", "[]")).length()
    fun friendsCount(): Int = JSONArray(prefs.getString("friends_json", "[]")).length()
    fun familyCount(): Int = JSONArray(prefs.getString("family_json", "[]")).length()

    fun appendEvent(role: String, text: String) {
        val clean = text.replace("\n", " ").trim()
        if (clean.isEmpty()) return
        recentHistory = (recentHistory + "\n" + "$role:$clean").takeLast(1200)
    }

    fun learnFromUserSpeech(speech: String) {
        val lower = speech.lowercase()
        fun addFact(fact: String) {
            if (!userNotes.contains(fact, ignoreCase = true)) {
                userNotes = (userNotes + " " + fact).trim()
            }
        }
        if (lower.contains("meu nome é ") || lower.contains("me chamo ")) addFact("Nome citado: \"$speech\".")
        if (lower.contains("gosto de ") || lower.contains("amo ")) addFact("Curte: \"$speech\".")
        if (lower.contains("odeio ") || lower.contains("não curto ")) addFact("Não curte: \"$speech\".")
    }

    fun statusSummary(): String =
        "Nome: $petName \vert{} Idade:${ageDays}d ($stageName) \vert{} Fome:$hunger% | Água: $hydration\% \vert{} Saúde: $health% | INT: $intelligence \vert{} Arma: Nv.$weaponLevel"

    fun clearMemoryKeepKey() {
        val savedKey = apiKey
        val savedName = petName
        prefs.edit().clear().apply()
        apiKey = savedKey
        petName = savedName
    }
}

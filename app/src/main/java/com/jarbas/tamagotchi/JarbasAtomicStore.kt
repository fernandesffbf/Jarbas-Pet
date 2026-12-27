package com.jarbas.tamagotchi

import android.content.Context
import org.json.JSONObject
import java.io.File

class JarbasAtomicStore(private val context: Context) {

    private val baseDir get() = context.filesDir.apply { mkdirs() }
    private val stateFile get() = File(baseDir, "jarbas_vital_state.json")
    private val backupFile get() = File(baseDir, "jarbas_vital_state.bak")
    private val tempFile get() = File(baseDir, "jarbas_vital_state.tmp")

    @Synchronized
    fun loadState(): JarbasVitalState {
        readFromFile(stateFile)?.let { return it }
        readFromFile(backupFile)?.let {
            saveState(it)
            return it
        }
        val fresh = JarbasVitalState()
        saveState(fresh)
        return fresh
    }

    @Synchronized
    fun saveState(state: JarbasVitalState): Boolean = try {
        val payload = toJson(state).toString(2)
        tempFile.writeText(payload, Charsets.UTF_8)
        if (stateFile.exists()) {
            stateFile.copyTo(backupFile, overwrite = true)
        }
        if (tempFile.renameTo(stateFile)) {
            true
        } else {
            tempFile.copyTo(stateFile, overwrite = true)
            tempFile.delete()
            true
        }
    } catch (_: Exception) {
        false
    }

    private fun readFromFile(file: File): JarbasVitalState? {
        if (!file.exists() || !file.canRead()) return null
        return try {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) null else fromJson(JSONObject(raw))
        } catch (_: Exception) {
            null
        }
    }

    private fun toJson(s: JarbasVitalState): JSONObject {
        val friendsObj = JSONObject()
        for ((k, f) in s.friends) {
            friendsObj.put(k, JSONObject().apply {
                put("characterId", f.characterId)
                put("unlocked", f.unlocked)
                put("level", f.level)
                put("carePoints", f.carePoints)
                put("bondMinutes", f.bondMinutes)
                put("affinity", f.affinity)
                put("neglectStrikes", f.neglectStrikes)
                put("inactive", f.inactive)
                put("lastLineHash", f.lastLineHash)
                put("lastSpokenAtMs", f.lastSpokenAtMs)
            })
        }
        return JSONObject().apply {
            put("ownerName", s.ownerName)
            put("voicePersona", s.voicePersona)
            put("activeCharacterId", s.activeCharacterId)
            put("lifeStage", s.lifeStage.name)
            put("level", s.level)
            put("carePoints", s.carePoints)
            put("bondMinutes", s.bondMinutes)
            put("cycleDeaths", s.cycleDeaths)
            put("cycleResets", s.cycleResets)
            put("streakCleanDays", s.streakCleanDays)
            put("hunger", s.hunger.toDouble())
            put("thirst", s.thirst.toDouble())
            put("health", s.health.toDouble())
            put("hygiene", s.hygiene.toDouble())
            put("mood", s.mood.toDouble())
            put("overfeedLoad", s.overfeedLoad.toDouble())
            put("overhydrationLoad", s.overhydrationLoad.toDouble())
            put("peeMinutes", s.peeMinutes.toDouble())
            put("poopMinutes", s.poopMinutes.toDouble())
            put("vomitMinutes", s.vomitMinutes.toDouble())
            put("peeCount", s.peeCount)
            put("poopCount", s.poopCount)
            put("vomitCount", s.vomitCount)
            put("screenSplatterCount", s.screenSplatterCount)
            put("pendingCleanPasses", s.pendingCleanPasses)
            put("medicineCount", s.medicineCount)
            put("lastTickAtMs", s.lastTickAtMs)
            put("lastUpdatedAtMs", s.lastUpdatedAtMs)
            put("friends", friendsObj)
        }
    }

    private fun fromJson(o: JSONObject): JarbasVitalState {
        val friendsMap = linkedMapOf<String, FriendProgress>()
        val friendsObj = o.optJSONObject("friends")
        if (friendsObj != null) {
            val keys = friendsObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val f = friendsObj.optJSONObject(key) ?: continue
                friendsMap[key] = FriendProgress(
                    characterId = f.optString("characterId", key),
                    unlocked = f.optBoolean("unlocked", false),
                    level = f.optInt("level", 1),
                    carePoints = f.optInt("carePoints", 0),
                    bondMinutes = f.optLong("bondMinutes", 0L),
                    affinity = f.optInt("affinity", 50),
                    neglectStrikes = f.optInt("neglectStrikes", 0),
                    inactive = f.optBoolean("inactive", false),
                    lastLineHash = f.optInt("lastLineHash", 0),
                    lastSpokenAtMs = f.optLong("lastSpokenAtMs", 0L)
                )
            }
        }
        val stage = runCatching { LifeStage.valueOf(o.optString("lifeStage", LifeStage.ACTIVE.name)) }
            .getOrDefault(LifeStage.ACTIVE)
        return JarbasVitalState(
            ownerName = o.optString("ownerName", "Dono"),
            voicePersona = o.optString("voicePersona", "MASCULINA"),
            activeCharacterId = o.optString("activeCharacterId", "jarbas_core"),
            lifeStage = stage,
            level = o.optInt("level", 1).coerceAtLeast(1),
            carePoints = o.optInt("carePoints", 0).coerceAtLeast(0),
            bondMinutes = o.optLong("bondMinutes", 0L).coerceAtLeast(0L),
            cycleDeaths = o.optInt("cycleDeaths", 0).coerceAtLeast(0),
            cycleResets = o.optInt("cycleResets", 0).coerceAtLeast(0),
            streakCleanDays = o.optInt("streakCleanDays", 0).coerceAtLeast(0),
            hunger = o.optDouble("hunger", 80.0).toFloat(),
            thirst = o.optDouble("thirst", 80.0).toFloat(),
            health = o.optDouble("health", 100.0).toFloat(),
            hygiene = o.optDouble("hygiene", 100.0).toFloat(),
            mood = o.optDouble("mood", 75.0).toFloat(),
            overfeedLoad = o.optDouble("overfeedLoad", 0.0).toFloat(),
            overhydrationLoad = o.optDouble("overhydrationLoad", 0.0).toFloat(),
            peeMinutes = o.optDouble("peeMinutes", 0.0).toFloat(),
            poopMinutes = o.optDouble("poopMinutes", 0.0).toFloat(),
            vomitMinutes = o.optDouble("vomitMinutes", 0.0).toFloat(),
            peeCount = o.optInt("peeCount", 0),
            poopCount = o.optInt("poopCount", 0),
            vomitCount = o.optInt("vomitCount", 0),
            screenSplatterCount = o.optInt("screenSplatterCount", 0),
            pendingCleanPasses = o.optInt("pendingCleanPasses", 0),
            medicineCount = o.optInt("medicineCount", 1),
            lastTickAtMs = o.optLong("lastTickAtMs", System.currentTimeMillis()),
            lastUpdatedAtMs = o.optLong("lastUpdatedAtMs", System.currentTimeMillis()),
            friends = friendsMap
        )
    }
}

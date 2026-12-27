package com.jarbas.tamagotchi

import kotlin.math.max
import kotlin.math.min

class JarbasClassicTamagotchiEngine(private val store: JarbasAtomicStore) {

    data class TickEvent(
        val expression: FaceExpression,
        val triggeredVomitFromPee: Boolean = false,
        val triggeredScreenThrowFromPoop: Boolean = false,
        val diedThisTick: Boolean = false,
        val newlyUnlockedIds: List<String> = emptyList()
    )

    fun tick(nowMs: Long = System.currentTimeMillis()): Pair<JarbasVitalState, TickEvent> {
        val s = store.loadState()
        if (s.lifeStage == LifeStage.DEAD) return s to TickEvent(FaceExpression.TRISTE)

        val elapsedMinutes = max(0L, nowMs - s.lastTickAtMs) / 60_000f
        if (elapsedMinutes < 0.05f) return s to TickEvent(resolveExpression(s))

        val elapsedHours = elapsedMinutes / 60f
        val persona = JarbasOfflinePersonaBank.byId(s.activeCharacterId)
        val dirtTol = persona?.dirtTolerance ?: 1.0f
        val overSens = persona?.overfeedSensitivity ?: 1.0f

        s.hunger = clamp(s.hunger - (persona?.hungerRatePerHour ?: 1.0f) * 3.8f * elapsedHours)
        s.thirst = clamp(s.thirst - (persona?.thirstRatePerHour ?: 1.0f) * 4.6f * elapsedHours)
        s.overfeedLoad = max(0f, s.overfeedLoad - 14f * elapsedHours)
        s.overhydrationLoad = max(0f, s.overhydrationLoad - 16f * elapsedHours)

        s.peeMinutes += elapsedMinutes * (persona?.peeRatePerHour ?: 1.0f) * 0.9f
        s.poopMinutes += elapsedMinutes * (persona?.poopRatePerHour ?: 1.0f) * 0.65f

        var vomitTriggered = false
        var throwTriggered = false

        if (s.peeMinutes >= 35f) {
            s.peeCount += 1
            s.peeMinutes = 0f
            s.hygiene = clamp(s.hygiene - 12f / dirtTol)
            s.pendingCleanPasses += 1
        }
        if (s.peeCount > 0) {
            s.vomitMinutes += elapsedMinutes * (1f + s.peeCount * 0.35f)
            if (s.vomitMinutes >= 25f) {
                s.vomitCount += 1
                s.vomitMinutes = 0f
                s.hygiene = clamp(s.hygiene - 18f / dirtTol)
                s.health = clamp(s.health - 7f)
                s.pendingCleanPasses += 2
                vomitTriggered = true
            }
        }
        if (s.poopMinutes >= 55f) {
            s.poopCount += 1
            s.poopMinutes = 0f
            s.hygiene = clamp(s.hygiene - 18f / dirtTol)
            s.pendingCleanPasses += 2
        }
        if (s.poopCount >= 2 && elapsedMinutes >= 1f && s.screenSplatterCount < 6) {
            s.screenSplatterCount += 1
            s.mood = clamp(s.mood - 12f)
            s.pendingCleanPasses += 2
            throwTriggered = true
        }

        var healthDrain = 0f
        if (s.hunger <= 5f) healthDrain += 5.5f * elapsedHours
        if (s.thirst <= 5f) healthDrain += 7.5f * elapsedHours
        if (s.hygiene <= 15f) healthDrain += 4.5f * elapsedHours
        if (s.overfeedLoad >= 100f * (1.2f / overSens)) healthDrain += 12f * elapsedHours
        if (s.overhydrationLoad >= 100f) healthDrain += 12f * elapsedHours
        s.health = clamp(s.health - healthDrain)

        val isWellCared = s.hunger >= 35f && s.thirst >= 35f && s.hygiene >= 35f && s.health >= 45f
        s.bondMinutes += elapsedMinutes.toLong()
        if (isWellCared) {
            s.carePoints += max(1, (elapsedMinutes * 0.4f).toInt())
            s.level = max(1, 1 + s.carePoints / 500)
        } else {
            s.mood = clamp(s.mood - 3.5f * elapsedHours)
        }

        val newlyUnlocked = mutableListOf<String>()
        for (arch in JarbasOfflinePersonaBank.characters) {
            val f = s.friends.getOrPut(arch.id) { FriendProgress(characterId = arch.id) }
            if (f.unlocked && !f.inactive) {
                f.bondMinutes += (elapsedMinutes * 0.5f).toLong()
                if (isWellCared) {
                    f.carePoints += max(0, (elapsedMinutes * 0.25f).toInt())
                    f.affinity = min(100, f.affinity + 1)
                    f.level = max(1, 1 + f.carePoints / 600)
                } else {
                    f.affinity = max(0, f.affinity - 2)
                    if (f.affinity <= 10 && ++f.neglectStrikes >= 5) f.inactive = true
                }
            } else if (!f.unlocked && s.cycleDeaths == 0 &&
                s.carePoints >= arch.unlockCarePointsRequired &&
                s.bondMinutes >= arch.unlockBondMinutesRequired && isWellCared
            ) {
                f.unlocked = true
                f.affinity = 65
                newlyUnlocked += arch.id
            }
        }

        var died = false
        s.lifeStage = when {
            s.health <= 0f -> { s.cycleDeaths += 1; died = true; LifeStage.DEAD }
            s.health <= 25f -> LifeStage.CRITICAL
            s.hygiene <= 25f || s.hunger <= 15f || s.thirst <= 15f -> LifeStage.SICK
            else -> LifeStage.ACTIVE
        }

        s.lastTickAtMs = nowMs
        s.lastUpdatedAtMs = nowMs
        store.saveState(s)
        return s to TickEvent(resolveExpression(s), vomitTriggered, throwTriggered, died, newlyUnlocked)
    }

    fun feed(portions: Int = 1): JarbasVitalState = store.loadState().apply {
        if (lifeStage == LifeStage.DEAD) return@apply
        val sens = JarbasOfflinePersonaBank.byId(activeCharacterId)?.overfeedSensitivity ?: 1.0f
        hunger = clamp(hunger + 22f * portions)
        overfeedLoad += 28f * portions * sens
        peeMinutes += 6f * portions
        poopMinutes += 10f * portions
        carePoints += 12 * portions
        level = max(1, 1 + carePoints / 500)
        lastUpdatedAtMs = System.currentTimeMillis()
        store.saveState(this)
    }

    fun hydrate(sips: Int = 1): JarbasVitalState = store.loadState().apply {
        if (lifeStage == LifeStage.DEAD) return@apply
        thirst = clamp(thirst + 26f * sips)
        overhydrationLoad += 26f * sips
        peeMinutes += 14f * sips
        carePoints += 10 * sips
        level = max(1, 1 + carePoints / 500)
        lastUpdatedAtMs = System.currentTimeMillis()
        store.saveState(this)
    }

    fun cleanPass(): JarbasVitalState = store.loadState().apply {
        if (pendingCleanPasses > 0) {
            pendingCleanPasses -= 1
            hygiene = clamp(hygiene + 16f)
            if (screenSplatterCount > 0 && pendingCleanPasses % 2 == 0) screenSplatterCount -= 1
            else if (vomitCount > 0 && pendingCleanPasses == 0) vomitCount = 0
            else if (poopCount > 0 && pendingCleanPasses == 0) poopCount = 0
            else if (peeCount > 0 && pendingCleanPasses == 0) peeCount = 0
            carePoints += 8
            level = max(1, 1 + carePoints / 500)
        } else {
            hygiene = clamp(hygiene + 10f)
        }
        lastUpdatedAtMs = System.currentTimeMillis()
        store.saveState(this)
    }

    fun useMedicine(): JarbasVitalState = store.loadState().apply {
        if (lifeStage == LifeStage.DEAD || medicineCount <= 0) return@apply
        medicineCount -= 1
        health = clamp(health + 35f)
        lifeStage = LifeStage.ACTIVE
        lastUpdatedAtMs = System.currentTimeMillis()
        store.saveState(this)
    }

    fun resetCycleWithoutFarm(): JarbasVitalState {
        val prev = store.loadState()
        val preserved = prev.friends.mapValues { (_, f) ->
            f.copy(level = max(1, f.level / 2), carePoints = f.carePoints / 2, neglectStrikes = f.neglectStrikes + 1)
        }.toMutableMap()
        val fresh = JarbasVitalState(
            ownerName = prev.ownerName,
            voicePersona = prev.voicePersona,
            activeCharacterId = "jarbas_core",
            lifeStage = LifeStage.ACTIVE,
            level = 1,
            carePoints = prev.carePoints / 3,
            bondMinutes = prev.bondMinutes / 2,
            cycleDeaths = prev.cycleDeaths,
            cycleResets = prev.cycleResets + 1,
            medicineCount = 1,
            friends = preserved
        )
        store.saveState(fresh)
        return fresh
    }

    fun offlineLine(characterId: String, intent: String = "default"): String {
        val s = store.loadState()
        val arch = JarbasOfflinePersonaBank.byId(characterId)
        val pool = (if (arch?.defaultRegister == SpeechRegister.FORMAL) arch.linesFormal else arch?.linesInformal)
            ?.get(intent) ?: listOf("Sistemas locais operacionais.")
        val f = s.friends[characterId]
        val line = pool[((f?.lastLineHash ?: 0) + 1).mod(pool.size)]
        if (f != null) {
            s.friends[characterId] = f.copy(lastLineHash = line.hashCode(), lastSpokenAtMs = System.currentTimeMillis())
            store.saveState(s)
        }
        return line
    }

    private fun resolveExpression(s: JarbasVitalState): FaceExpression = when {
        s.lifeStage == LifeStage.DEAD -> FaceExpression.TRISTE
        s.screenSplatterCount > 0 || s.vomitCount > 0 -> FaceExpression.GRITANDO
        s.lifeStage == LifeStage.CRITICAL -> FaceExpression.CHORANDO
        s.hygiene < 30f -> FaceExpression.PUTO
        s.mood < 35f -> FaceExpression.TEDIO
        s.health > 75f && s.hunger > 60f && s.thirst > 60f -> FaceExpression.FELIZ
        else -> FaceExpression.NEUTRO
    }

    private fun clamp(v: Float): Float = max(0f, min(100f, v))
}

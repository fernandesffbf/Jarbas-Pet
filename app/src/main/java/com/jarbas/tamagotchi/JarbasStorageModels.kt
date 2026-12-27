package com.jarbas.tamagotchi

enum class SpeechRegister { FORMAL, INFORMAL }
enum class FaceExpression { NEUTRO, FELIZ, PUTO, TEDIO, TRISTE, CHORANDO, GRITANDO }
enum class LifeStage { ACTIVE, SICK, CRITICAL, DEAD }

data class CharacterArchetype(
    val id: String,
    val inspiredName: String,
    val referenceTag: String,
    val defaultRegister: SpeechRegister,
    val primaryColorHex: Long,
    val secondaryColorHex: Long,
    val accentColorHex: Long,
    val accessoryTag: String,
    val hungerRatePerHour: Float,
    val thirstRatePerHour: Float,
    val peeRatePerHour: Float,
    val poopRatePerHour: Float,
    val overfeedSensitivity: Float,
    val dirtTolerance: Float,
    val bathSensitivity: Float,
    val unlockCarePointsRequired: Int,
    val unlockBondMinutesRequired: Long,
    val linesFormal: Map<String, List<String>>,
    val linesInformal: Map<String, List<String>>
)

data class FriendProgress(
    val characterId: String,
    val unlocked: Boolean = false,
    val level: Int = 1,
    val carePoints: Int = 0,
    val bondMinutes: Long = 0L,
    val affinity: Int = 50,
    val neglectStrikes: Int = 0,
    val inactive: Boolean = false,
    val lastLineHash: Int = 0,
    val lastSpokenAtMs: Long = 0L
)

data class JarbasVitalState(
    val ownerName: String = "Dono",
    val voicePersona: String = "MASCULINA",
    val activeCharacterId: String = "jarbas_core",
    val lifeStage: LifeStage = LifeStage.ACTIVE,
    val level: Int = 1,
    val carePoints: Int = 0,
    val bondMinutes: Long = 0L,
    val cycleDeaths: Int = 0,
    val cycleResets: Int = 0,
    val streakCleanDays: Int = 0,
    val hunger: Float = 80f,
    val thirst: Float = 80f,
    val health: Float = 100f,
    val hygiene: Float = 100f,
    val mood: Float = 75f,
    val overfeedLoad: Float = 0f,
    val overhydrationLoad: Float = 0f,
    val peeMinutes: Float = 0f,
    val poopMinutes: Float = 0f,
    val vomitMinutes: Float = 0f,
    val peeCount: Int = 0,
    val poopCount: Int = 0,
    val vomitCount: Int = 0,
    val screenSplatterCount: Int = 0,
    val pendingCleanPasses: Int = 0,
    val medicineCount: Int = 1,
    val lastTickAtMs: Long = System.currentTimeMillis(),
    val lastUpdatedAtMs: Long = System.currentTimeMillis(),
    val friends: MutableMap<String, FriendProgress> = linkedMapOf()
)

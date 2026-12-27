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
    var unlocked: Boolean = false,
    var level: Int = 1,
    var carePoints: Int = 0,
    var bondMinutes: Long = 0L,
    var affinity: Int = 50,
    var neglectStrikes: Int = 0,
    var inactive: Boolean = false,
    var lastLineHash: Int = 0,
    var lastSpokenAtMs: Long = 0L
)

data class JarbasVitalState(
    var ownerName: String = "Dono",
    var voicePersona: String = "MASCULINA",
    var activeCharacterId: String = "jarbas_core",
    var lifeStage: LifeStage = LifeStage.ACTIVE,
    var level: Int = 1,
    var carePoints: Int = 0,
    var bondMinutes: Long = 0L,
    var cycleDeaths: Int = 0,
    var cycleResets: Int = 0,
    var streakCleanDays: Int = 0,
    var hunger: Float = 80f,
    var thirst: Float = 80f,
    var health: Float = 100f,
    var hygiene: Float = 100f,
    var mood: Float = 75f,
    var overfeedLoad: Float = 0f,
    var overhydrationLoad: Float = 0f,
    var peeMinutes: Float = 0f,
    var poopMinutes: Float = 0f,
    var vomitMinutes: Float = 0f,
    var peeCount: Int = 0,
    var poopCount: Int = 0,
    var vomitCount: Int = 0,
    var screenSplatterCount: Int = 0,
    var pendingCleanPasses: Int = 0,
    var medicineCount: Int = 1,
    var lastTickAtMs: Long = System.currentTimeMillis(),
    var lastUpdatedAtMs: Long = System.currentTimeMillis(),
    val friends: MutableMap<String, FriendProgress> = linkedMapOf()
)

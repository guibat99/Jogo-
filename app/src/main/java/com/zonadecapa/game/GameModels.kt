package com.zonadecapa.game

import androidx.compose.runtime.Immutable

enum class GameScreenMode {
    LOBBY,
    LOADING,
    PLAYING,
    PAUSED,
    RESULT
}

enum class GamePlayMode(val label: String, val shortLabel: String) {
    BATTLE_ROYALE("BATTLE ROYALE", "BR"),
    CLASH_SQUAD("CS 4v4", "CS"),
    GLADIATORS_X1("X1 GLADIADORES", "X1"),
    TRAINING("TREINO DE CAPA", "TREINO"),
    LAN_BR("SALA LOCAL", "LAN")
}

enum class MatchPhase {
    WAITING_ISLAND,
    AIRPLANE,
    FREEFALL,
    PARACHUTING,
    CS_BUY,
    COMBAT,
    ROUND_END
}

enum class TeamSide {
    NONE,
    BLUE,
    RED
}

enum class AimLockState {
    NONE,
    BODY,
    HEAD
}

enum class LanRole {
    OFFLINE,
    HOST,
    CLIENT
}

enum class CharacterSkin(val assetPath: String, val label: String) {
    SOLDIER("models/player_soldier.glb", "Soldado"),
    RIVAL("models/player_rival.glb", "Atiradora")
}

@Immutable
data class SkinStyle(
    val id: String,
    val name: String,
    val priceGold: Int,
    val requiredLevel: Int,
    val tintR: Float,
    val tintG: Float,
    val tintB: Float,
    val isOriginal: Boolean = false
)

object SkinCatalog {
    val all: List<SkinStyle> = listOf(
        SkinStyle("classic", "Clássico", 0, 1, 1.0f, 1.0f, 1.0f, isOriginal = true),
        SkinStyle("crimson_cloak", "Manto Carmesim", 150, 1, 1.35f, 0.36f, 0.38f),
        SkinStyle("cyan_ghost", "Fantasma Ciano", 300, 2, 0.42f, 1.15f, 1.35f),
        SkinStyle("imperial_gold", "Ouro Imperial", 600, 3, 1.38f, 1.08f, 0.35f),
        SkinStyle("toxic_neon", "Neon Tóxico", 900, 4, 0.48f, 1.38f, 0.56f)
    )

    fun byId(id: String): SkinStyle = all.firstOrNull { it.id == id } ?: all.first()
}

enum class AnimState {
    IDLE,
    WALK,
    JOG,
    CROUCH,
    JUMP,
    DEATH
}

enum class WeaponType(
    val displayName: String,
    val shortTag: String,
    val category: String,
    val bodyDamage: Int,
    val headshotMultiplier: Float,
    val fireRateRps: Float,
    val magazineSize: Int,
    val reloadSeconds: Float,
    val rangeMeters: Float,
    val baseSpreadDeg: Float,
    val capaPullFactor: Float,
    val recoilKickDeg: Float,
    val gunLengthScale: Float,
    val gunHeightScale: Float,
    val gunColorR: Float,
    val gunColorG: Float,
    val gunColorB: Float,
    val pellets: Int = 1,
    val startReserveAmmo: Int = 90,
    val csCost: Int = 800
) {
    MP40(
        displayName = "MP40",
        shortTag = "SMG",
        category = "Curta",
        bodyDamage = 18,
        headshotMultiplier = 3.8f,
        fireRateRps = 10.5f,
        magazineSize = 28,
        reloadSeconds = 1.6f,
        rangeMeters = 46f,
        baseSpreadDeg = 2.4f,
        capaPullFactor = 1.28f,
        recoilKickDeg = 0.55f,
        gunLengthScale = 0.55f,
        gunHeightScale = 0.16f,
        gunColorR = 0.18f, gunColorG = 0.22f, gunColorB = 0.26f,
        pellets = 1,
        startReserveAmmo = 112,
        csCost = 1400
    ),
    M1887(
        displayName = "M1887",
        shortTag = "SG",
        category = "12 Dois Tiros",
        bodyDamage = 24,
        headshotMultiplier = 3.3f,
        fireRateRps = 1.35f,
        magazineSize = 2,
        reloadSeconds = 1.85f,
        rangeMeters = 24f,
        baseSpreadDeg = 4.0f,
        capaPullFactor = 1.48f,
        recoilKickDeg = 2.1f,
        gunLengthScale = 0.88f,
        gunHeightScale = 0.14f,
        gunColorR = 0.48f, gunColorG = 0.30f, gunColorB = 0.18f,
        pellets = 5,
        startReserveAmmo = 20,
        csCost = 1700
    ),
    DESERT(
        displayName = "Desert Eagle",
        shortTag = "HG",
        category = "Pistola",
        bodyDamage = 44,
        headshotMultiplier = 4.1f,
        fireRateRps = 2.2f,
        magazineSize = 7,
        reloadSeconds = 1.45f,
        rangeMeters = 62f,
        baseSpreadDeg = 1.0f,
        capaPullFactor = 1.38f,
        recoilKickDeg = 1.5f,
        gunLengthScale = 0.34f,
        gunHeightScale = 0.15f,
        gunColorR = 0.78f, gunColorG = 0.80f, gunColorB = 0.84f,
        pellets = 1,
        startReserveAmmo = 35,
        csCost = 500
    ),
    SCAR(
        displayName = "SCAR",
        shortTag = "AR",
        category = "Rifle",
        bodyDamage = 27,
        headshotMultiplier = 3.5f,
        fireRateRps = 6.4f,
        magazineSize = 30,
        reloadSeconds = 1.85f,
        rangeMeters = 96f,
        baseSpreadDeg = 1.2f,
        capaPullFactor = 1.18f,
        recoilKickDeg = 0.68f,
        gunLengthScale = 0.78f,
        gunHeightScale = 0.18f,
        gunColorR = 0.88f, gunColorG = 0.62f, gunColorB = 0.18f,
        pellets = 1,
        startReserveAmmo = 120,
        csCost = 1600
    )
}

@Immutable
data class WeaponSlot(
    val type: WeaponType,
    val ammoInMag: Int = type.magazineSize,
    val reserveAmmo: Int = type.startReserveAmmo
)

data class Combatant(
    val id: Int,
    val name: String,
    val isPlayer: Boolean,
    val skin: CharacterSkin,
    var skinStyleId: String = "classic",
    var team: TeamSide = TeamSide.NONE,
    var x: Float,
    var y: Float,
    var z: Float,
    var yawDeg: Float,
    var pitchDeg: Float = 0f,
    var vy: Float = 0f,
    var isGrounded: Boolean = true,
    var isCrouching: Boolean = false,
    var isMoving: Boolean = false,
    var isSprinting: Boolean = false,
    var inPlane: Boolean = false,
    var isFreefalling: Boolean = false,
    var isParachuting: Boolean = false,
    var hp: Int = 200,
    var maxHp: Int = 200,
    var armor: Int = 50,
    var maxArmor: Int = 100,
    var alive: Boolean = true,
    var deathTimer: Float = 0f,
    var animState: AnimState = AnimState.IDLE,
    var activeSlotIndex: Int = 0,
    val slots: MutableList<WeaponSlot> = mutableListOf(),
    var glooWalls: Int = 4,
    var medkits: Int = 2,
    var reloadTimer: Float = 0f,
    var healTimer: Float = 0f,
    var fireCooldown: Float = 0f,
    var muzzleFlashTimer: Float = 0f,
    var hitFlashTimer: Float = 0f,
    var lastFireTime: Float = -10f,
    var aiTargetX: Float = 0f,
    var aiTargetZ: Float = 0f,
    var aiDecisionTimer: Float = 0f,
    var aiStrafeDir: Float = 1f,
    var aiTargetEnemyId: Int = -1,
    var aiBurstTimer: Float = 0f,
    var aiGlooCooldown: Float = 0f,
    var aiJumpTime: Float = 0f,
    var aiSkill: Float = 0.5f,
    var kills: Int = 0,
    var headshots: Int = 0,
    var damageDealt: Int = 0,
    var recoilVisual: Float = 0f,
    var reloadAnimProgress: Float = 0f,
    var pingMs: Int = 0,
    var isRemotePlayer: Boolean = false,
    var smoothTargetX: Float = x,
    var smoothTargetY: Float = y,
    var smoothTargetZ: Float = z,
    var smoothTargetYaw: Float = yawDeg,
    var spawnX: Float = 0f,
    var spawnZ: Float = 0f
) {
    val activeWeapon: WeaponSlot get() = slots[activeSlotIndex.coerceIn(0, slots.lastIndex)]
    val eyeHeight: Float get() = if (isCrouching) 1.05f else 1.54f
    val headCenterY: Float get() = y + if (isCrouching) 1.12f else 1.60f
    val headRadius: Float get() = 0.30f
    val bodyRadius: Float get() = 0.44f
    val bodyHeight: Float get() = if (isCrouching) 1.15f else 1.54f
}

data class GlooWallInstance(
    val id: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val yawDeg: Float,
    var hp: Int = 120,
    val maxHp: Int = 120,
    val width: Float = 3.8f,
    val height: Float = 2.35f,
    val thickness: Float = 0.72f
)

enum class LootKind { WEAPON, GLOO, MEDKIT, ARMOR, AMMO }

data class LootItem(
    val kind: LootKind,
    val label: String,
    val weaponType: WeaponType? = null,
    val amount: Int = 1
)

data class LootCrate(
    val id: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val isDeathDrop: Boolean,
    val items: MutableList<LootItem>
)

@Immutable
data class PlaneFlightState(
    val active: Boolean = false,
    val startX: Float = -1800f,
    val startZ: Float = -1200f,
    val endX: Float = 1800f,
    val endZ: Float = 1200f,
    val altitudeY: Float = 165f,
    val progress: Float = 0f,
    val x: Float = 0f,
    val z: Float = 0f,
    val yawDeg: Float = 45f
)

data class SafeZoneState(
    val phase: Int = 1,
    val currentX: Float = 0f,
    val currentZ: Float = 0f,
    val currentRadius: Float = 1950f,
    val nextX: Float = 0f,
    val nextZ: Float = 0f,
    val nextRadius: Float = 1200f,
    val isShrinking: Boolean = false,
    val timeRemaining: Float = 30f,
    val damagePerSecond: Float = 3f
)

@Immutable
data class CsShopOffer(
    val id: String,
    val label: String,
    val subtitle: String,
    val cost: Int,
    val weaponType: WeaponType? = null,
    val kind: String = "WEAPON" // WEAPON, ARMOR, GLOO, MEDKIT
)

object CsShopCatalog {
    val offers: List<CsShopOffer> = listOf(
        CsShopOffer("desert", "Desert Eagle", "Pistola • Capa Letal", 500, WeaponType.DESERT, "WEAPON"),
        CsShopOffer("mp40", "MP40", "SMG • Cadência Alta", 1400, WeaponType.MP40, "WEAPON"),
        CsShopOffer("scar", "SCAR", "Rifle • Precisão", 1600, WeaponType.SCAR, "WEAPON"),
        CsShopOffer("m1887", "M1887", "12 Dois Tiros", 1700, WeaponType.M1887, "WEAPON"),
        CsShopOffer("armor", "Colete Nvl 3", "+100 Blindagem", 600, null, "ARMOR"),
        CsShopOffer("gloo", "Parede de Gel x2", "Cobertura Instantânea", 300, null, "GLOO"),
        CsShopOffer("medkit", "Kit Médico x2", "Recupera HP", 250, null, "MEDKIT")
    )
}

@Immutable
data class FloatingDamage(
    val id: Long,
    val text: String,
    val isHeadshot: Boolean,
    val screenX: Float,
    val screenY: Float,
    val alpha: Float,
    val scale: Float
)

@Immutable
data class DamageIndicator(
    val id: Long,
    val angleDeg: Float,
    val alpha: Float
)

@Immutable
data class TracerLine(
    val id: Long,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val isHeadshot: Boolean,
    val isEnemy: Boolean,
    val alpha: Float
)

@Immutable
data class KillFeedEntry(
    val id: Long,
    val killer: String,
    val victim: String,
    val weapon: String,
    val isHeadshot: Boolean,
    val isPlayerInvolved: Boolean
)

@Immutable
data class MinimapDot(
    val relX: Float,
    val relZ: Float,
    val kind: String // "enemy_fire", "loot", "gloo", "training_bot", "ally", "enemy"
)

@Immutable
data class PlayerSettings(
    val sensitivityGeneral: Float = 0.55f,
    val sensitivityAds: Float = 0.42f,
    val sensitivityCapa: Float = 0.68f,
    val audioVolume: Float = 0.85f,
    val invertPitch: Boolean = false,
    val vibrationEnabled: Boolean = true,
    val aimAssistEnabled: Boolean = true,
    val selectedSkin: CharacterSkin = CharacterSkin.SOLDIER
)

@Immutable
data class PlayerProfile(
    val nickname: String = "CapaBR",
    val level: Int = 1,
    val xp: Int = 0,
    val gold: Int = 180,
    val unlockedSkinIds: Set<String> = setOf("classic"),
    val equippedSkinId: String = "classic",
    val totalBooyahs: Int = 0,
    val bestKills: Int = 0,
    val bestCapaStreak: Int = 0,
    val totalMatches: Int = 0,
    val brRankPoints: Int = 0,
    val csRankPoints: Int = 0,
    val csWins: Int = 0,
    val x1Wins: Int = 0
) {
    val xpForNextLevel: Int get() = 120 + (level - 1) * 80
    val xpProgress: Float get() = (xp.toFloat() / xpForNextLevel.toFloat()).coerceIn(0f, 1f)
    val brRankTier: RankTier get() = RankTier.fromPoints(brRankPoints)
    val csRankTier: RankTier get() = RankTier.fromPoints(csRankPoints)
}

@Immutable
data class LanRoomEntry(
    val roomCode: String,
    val hostIp: String,
    val hostName: String,
    val playerCount: Int,
    val maxPlayers: Int = 4,
    val inMatch: Boolean = false
)

@Immutable
data class LanPeerInfo(
    val playerId: Int,
    val nickname: String,
    val skin: CharacterSkin,
    val skinStyleId: String,
    val pingMs: Int = 0,
    val isHost: Boolean = false,
    val isReady: Boolean = true
)

@Immutable
data class ScoreboardRow(
    val id: Int,
    val nickname: String,
    val kills: Int,
    val headshots: Int,
    val damage: Int,
    val pingMs: Int,
    val alive: Boolean,
    val isLocal: Boolean,
    val isHuman: Boolean,
    val team: TeamSide = TeamSide.NONE
)

@Immutable
data class LanRoomState(
    val role: LanRole = LanRole.OFFLINE,
    val roomCode: String = "",
    val localIp: String = "",
    val statusText: String = "",
    val errorText: String? = null,
    val peers: List<LanPeerInfo> = emptyList(),
    val discoveredRooms: List<LanRoomEntry> = emptyList(),
    val inMatch: Boolean = false
)

@Immutable
data class SparkBurst(
    val id: Long,
    val x: Float,
    val y: Float,
    val z: Float,
    val isHeadshot: Boolean,
    val isGloo: Boolean,
    val age: Float,
    val lifetime: Float
)

@Immutable
data class TrainingStats(
    val hits: Int = 0,
    val headshots: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0
) {
    val ratePercent: Int
        get() = if (hits <= 0) 0 else ((headshots.toFloat() / hits.toFloat()) * 100f).toInt().coerceIn(0, 100)
}

@Immutable
data class MatchSummary(
    val isBooyah: Boolean,
    val titleText: String = if (isBooyah) "BOOYAH!" else "ELIMINADO",
    val playMode: GamePlayMode = GamePlayMode.BATTLE_ROYALE,
    val isRanked: Boolean = false,
    val rank: Int,
    val totalPlayers: Int,
    val kills: Int,
    val hits: Int,
    val headshots: Int,
    val damageDealt: Int,
    val timeAliveSeconds: Int,
    val killedBy: String,
    val earnedGold: Int,
    val earnedXp: Int,
    val leveledUp: Boolean,
    val rankPointsDelta: Int = 0,
    val newRankPoints: Int = 0,
    val rankTierBefore: RankTier = RankTier.TERRA,
    val rankTierAfter: RankTier = RankTier.TERRA,
    val csBlueScore: Int = 0,
    val csRedScore: Int = 0,
    val scoreboard: List<ScoreboardRow> = emptyList()
) {
    val headshotRatePercent: Int
        get() = if (hits <= 0) 0 else ((headshots.toFloat() / hits.toFloat()) * 100f).toInt().coerceIn(0, 100)
}

@Immutable
data class GameUiState(
    val mode: GameScreenMode = GameScreenMode.LOBBY,
    val playMode: GamePlayMode = GamePlayMode.BATTLE_ROYALE,
    val isRanked: Boolean = true,
    val matchPhase: MatchPhase = MatchPhase.COMBAT,
    val phaseTimer: Float = 0f,
    val altitudeMeters: Float = 0f,
    val currentSectorName: String = "Torre do Relógio",
    val plane: PlaneFlightState = PlaneFlightState(),
    val csBlueScore: Int = 0,
    val csRedScore: Int = 0,
    val csRoundNumber: Int = 1,
    val csCoins: Int = 800,
    val csShopOpen: Boolean = false,
    val csAliveBlue: Int = 4,
    val csAliveRed: Int = 4,
    val roundBannerText: String = "",
    val roundBannerAlpha: Float = 0f,
    val x1WeaponChoiceOpen: Boolean = false,
    val settingsOpen: Boolean = false,
    val vaultOpen: Boolean = false,
    val rankRoadmapOpen: Boolean = false,
    val lanRoomOpen: Boolean = false,
    val scoreboardOpen: Boolean = false,
    val settings: PlayerSettings = PlayerSettings(),
    val profile: PlayerProfile = PlayerProfile(),
    val lanRoom: LanRoomState = LanRoomState(),
    val hp: Int = 200,
    val maxHp: Int = 200,
    val armor: Int = 50,
    val maxArmor: Int = 100,
    val aliveCount: Int = 50,
    val totalCount: Int = 50,
    val kills: Int = 0,
    val pingMs: Int = 0,
    val activeSlotIndex: Int = 0,
    val slot0: WeaponSlot = WeaponSlot(WeaponType.SCAR),
    val slot1: WeaponSlot = WeaponSlot(WeaponType.MP40),
    val glooWalls: Int = 4,
    val medkits: Int = 2,
    val isAds: Boolean = false,
    val isCrouching: Boolean = false,
    val isAutoRunning: Boolean = false,
    val isReloading: Boolean = false,
    val reloadProgress: Float = 0f,
    val isHealing: Boolean = false,
    val healProgress: Float = 0f,
    val isFiring: Boolean = false,
    val capaPullIntensity: Float = 0f,
    val crosshairSpread: Float = 1f,
    val hitmarkerAlpha: Float = 0f,
    val hitmarkerHeadshot: Boolean = false,
    val headLockActive: Boolean = false,
    val aimLockState: AimLockState = AimLockState.NONE,
    val damageVignetteAlpha: Float = 0f,
    val outsideZone: Boolean = false,
    val capaBannerAlpha: Float = 0f,
    val safeZone: SafeZoneState = SafeZoneState(),
    val playerX: Float = 0f,
    val playerZ: Float = 0f,
    val playerYawDeg: Float = 0f,
    val nearbyLootId: Int = -1,
    val nearbyLootItems: List<LootItem> = emptyList(),
    val floatingDamages: List<FloatingDamage> = emptyList(),
    val damageIndicators: List<DamageIndicator> = emptyList(),
    val tracers: List<TracerLine> = emptyList(),
    val killFeed: List<KillFeedEntry> = emptyList(),
    val minimapDots: List<MinimapDot> = emptyList(),
    val scoreboard: List<ScoreboardRow> = emptyList(),
    val trainingStats: TrainingStats = TrainingStats(),
    val summary: MatchSummary? = null,
    val worldReady: Boolean = false,
    val userEmail: String? = null,
    val cloudSyncStatus: String = "Local",
    val errorMessage: String? = null
)

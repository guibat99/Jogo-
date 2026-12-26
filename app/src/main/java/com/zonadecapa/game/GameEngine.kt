package com.zonadecapa.game

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

data class CameraPose(
    val eyeX: Float, val eyeY: Float, val eyeZ: Float,
    val lookX: Float, val lookY: Float, val lookZ: Float,
    val fovDeg: Float
)

data class WorldTracer(
    val id: Long,
    val sx: Float, val sy: Float, val sz: Float,
    val ex: Float, val ey: Float, val ez: Float,
    val isHeadshot: Boolean,
    val isEnemy: Boolean,
    var age: Float,
    val lifetime: Float
)

private data class ActiveDamage(
    val id: Long,
    val text: String,
    val isHeadshot: Boolean,
    val worldX: Float,
    val worldY: Float,
    val worldZ: Float,
    var age: Float,
    val lifetime: Float
)

private data class ActiveDamageIndicator(
    val id: Long,
    val sourceX: Float,
    val sourceZ: Float,
    var age: Float,
    val lifetime: Float = 1.25f
)

class GameEngine(
    private val prefs: PreferencesStore,
    private val sound: SoundEngine,
    private val haptics: HapticEngine
) : LanEventListener {
    private val _uiState = MutableStateFlow(
        GameUiState(
            settings = prefs.loadSettings(),
            profile = prefs.loadProfile()
        )
    )
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    val lanManager = LanMultiplayerManager(this)

    var terrain: TerrainMap? = null
        private set

    val combatants = ArrayList<Combatant>(52)
    val glooWalls = ArrayList<GlooWallInstance>(32)
    val lootCrates = ArrayList<LootCrate>(80)

    var safeZone = SafeZoneState()
        private set

    @Volatile var cameraPose = CameraPose(0f, 3f, 8f, 0f, 1.4f, 0f, 60f)
        private set
    @Volatile var lobbyYawDeg = 0f
        private set
    @Volatile var planeState = PlaneFlightState()
        private set
    @Volatile var matchPhase = MatchPhase.COMBAT
        private set
    @Volatile var activeWorldTracers: List<WorldTracer> = emptyList()
        private set
    @Volatile var activeWorldSparks: List<SparkBurst> = emptyList()
        private set

    @Volatile var moveInputX = 0f
    @Volatile var moveInputY = 0f
    @Volatile var isFiringInput = false
    @Volatile var isAdsInput = false
    @Volatile var isAutoRunning = false

    var onProfileChanged: ((PlayerProfile) -> Unit)? = null

    private var pendingLookYaw = 0f
    private var pendingLookPitch = 0f
    private var pendingCapaPull = 0f
    private var capaPullVisual = 0f
    private var capaPullEnergy = 0f
    private var aimLockState = AimLockState.NONE
    private var bloomSpreadAccum = 0f
    private var recoilCameraPunch = 0f
    private var zoomPunch = 0f
    private var localPlayerId = 0

    private var screenAspect = 16f / 9f
    private var matchTime = 0f
    private var phaseTimer = 0f
    private var lastBeepSecond = -1
    private var footstepAccum = 0f
    private var csBlueScore = 0
    private var csRedScore = 0
    private var csRoundNumber = 1
    private var csCoins = 800
    private var csShopOpen = false
    private var csArenaCenterX = 0f
    private var csArenaCenterZ = 0f
    private var roundBannerText = ""
    private var roundBannerAlpha = 0f
    private var x1WeaponChoiceOpen = false
    private var remoteSkirmishAccum = 0f

    private var playerHits = 0
    private var playerHeadshots = 0
    private var playerDamage = 0
    private var trainingStreak = 0
    private var trainingBestStreak = 0
    private var lastKillerName = ""
    private var hitstopTimer = 0f
    private var shakeIntensity = 0f
    private var hitmarkerAlpha = 0f
    private var hitmarkerHeadshot = false
    private var damageVignetteAlpha = 0f
    private var capaBannerAlpha = 0f
    private var zoneTickAccum = 0f
    private var netSnapAccum = 0f
    private var clientSendAccum = 0f
    private var nextId = 1L
    private var nextCrateId = 1
    private var nextGlooId = 1
    private var uiPublishAccum = 0f

    private val activeDamages = ArrayList<ActiveDamage>(24)
    private val activeDamageIndicators = ArrayList<ActiveDamageIndicator>(8)
    private val activeTracers = ArrayList<WorldTracer>(28)
    private val activeSparks = ArrayList<SparkBurst>(28)
    private val killFeed = ArrayDeque<KillFeedEntry>(5)

    // Thread-safe queues from UDP network threads -> drained on frame tick
    private val clientInputQueue = ConcurrentLinkedQueue<ClientNetInput>()
    private val clientFireQueue = ConcurrentLinkedQueue<ClientFireEvent>()
    private val clientGlooQueue = ConcurrentLinkedQueue<ClientGlooEvent>()
    @Volatile private var pendingHostSnapshot: RemoteMatchSnapshot? = null
    @Volatile private var pendingLanStart: Pair<Int, List<LanPeerInfo>>? = null
    @Volatile private var pendingHostClosedReason: String? = null

    private val botNames = listOf(
        "ViperBR", "NobruBot", "CapaPro", "RafaX", "LoboSol", "Kobra", "Sombra", "Trovão",
        "Furia_10", "GeloSeco", "ZikaFPS", "MitoRJ", "BraboSP", "NatanFF", "Tubarão",
        "Relampago", "Coruja", "BalaTorta", "SniperZ", "Caveira", "MestreBR", "ZeroLag",
        "Gavião", "Fênix", "Tornado", "Predador", "Vingador", "Fantasma", "Dragão", "Pantera",
        "Coringa", "LendaFF", "Titã", "Ciclone", "Mamba", "AlvoX", "Raptor", "Kauan77",
        "BielCapa", "Davi_FF", "CaioX1", "LucasPro", "PedroBR", "Matheus", "Gusta_99",
        "Vini_HS", "LuanGel", "Thierry", "IgorPro"
    )

    init {
        val s = _uiState.value.settings
        sound.volume = s.audioVolume
        haptics.enabled = s.vibrationEnabled
        trainingBestStreak = _uiState.value.profile.bestCapaStreak
    }

    fun setTerrain(map: TerrainMap) {
        terrain = map
        _uiState.value = _uiState.value.copy(worldReady = true)
    }

    fun setViewportSize(width: Int, height: Int) {
        if (width > 0 && height > 0) {
            screenAspect = width.toFloat() / height.toFloat()
        }
    }

    fun selectPlayMode(playMode: GamePlayMode) {
        _uiState.value = _uiState.value.copy(playMode = playMode)
    }

    fun setRanked(ranked: Boolean) {
        _uiState.value = _uiState.value.copy(isRanked = ranked)
    }

    fun setUserIdentity(email: String?, syncStatus: String) {
        _uiState.value = _uiState.value.copy(userEmail = email, cloudSyncStatus = syncStatus)
    }

    fun applyCloudProfile(cloudProfile: PlayerProfile) {
        prefs.saveProfile(cloudProfile)
        trainingBestStreak = cloudProfile.bestCapaStreak
        _uiState.value = _uiState.value.copy(
            profile = cloudProfile,
            cloudSyncStatus = "Sincronizado"
        )
    }

    fun saveNickname(raw: String) {
        val updated = prefs.saveNickname(raw)
        val s = _uiState.value.settings
        _uiState.value = _uiState.value.copy(profile = updated)
        lanManager.updateIdentity(updated.nickname, s.selectedSkin, updated.equippedSkinId)
        onProfileChanged?.invoke(updated)
    }

    fun updateSettings(settings: PlayerSettings) {
        prefs.saveSettings(settings)
        sound.volume = settings.audioVolume
        sound.updatePlaneVolume()
        haptics.enabled = settings.vibrationEnabled
        _uiState.value = _uiState.value.copy(settings = settings)
        lanManager.updateIdentity(_uiState.value.profile.nickname, settings.selectedSkin, _uiState.value.profile.equippedSkinId)
    }

    fun toggleSettings(open: Boolean) {
        _uiState.value = _uiState.value.copy(settingsOpen = open, vaultOpen = false, rankRoadmapOpen = false)
    }

    fun toggleVault(open: Boolean) {
        _uiState.value = _uiState.value.copy(vaultOpen = open, settingsOpen = false, rankRoadmapOpen = false)
    }

    fun toggleRankRoadmap(open: Boolean) {
        _uiState.value = _uiState.value.copy(rankRoadmapOpen = open, settingsOpen = false, vaultOpen = false)
    }

    fun toggleScoreboard(open: Boolean) {
        _uiState.value = _uiState.value.copy(scoreboardOpen = open)
    }

    fun toggleCsShop(open: Boolean) {
        if (matchPhase == MatchPhase.CS_BUY) {
            csShopOpen = open
            _uiState.value = _uiState.value.copy(csShopOpen = open)
        }
    }

    fun openLanRoom() {
        val p = _uiState.value.profile
        val s = _uiState.value.settings
        _uiState.value = _uiState.value.copy(
            lanRoomOpen = true,
            vaultOpen = false,
            settingsOpen = false,
            playMode = GamePlayMode.LAN_BR,
            errorMessage = null
        )
        if (lanManager.role == LanRole.OFFLINE) {
            lanManager.startDiscovery(p.nickname, s.selectedSkin, p.equippedSkinId)
        }
    }

    fun closeLanRoom() {
        if (lanManager.role != LanRole.OFFLINE && _uiState.value.mode == GameScreenMode.LOBBY) {
            lanManager.leaveRoom()
        } else if (lanManager.role == LanRole.OFFLINE) {
            lanManager.stopAll()
        }
        _uiState.value = _uiState.value.copy(lanRoomOpen = false)
    }

    fun hostLanRoom() {
        val p = _uiState.value.profile
        val s = _uiState.value.settings
        lanManager.hostRoom(p.nickname, s.selectedSkin, p.equippedSkinId)
    }

    fun joinLanRoom(hostIp: String) {
        val p = _uiState.value.profile
        val s = _uiState.value.settings
        lanManager.joinRoom(hostIp, p.nickname, s.selectedSkin, p.equippedSkinId)
    }

    fun leaveLanRoom() {
        lanManager.leaveRoom()
        val p = _uiState.value.profile
        val s = _uiState.value.settings
        _uiState.value = _uiState.value.copy(
            scoreboardOpen = false,
            mode = if (_uiState.value.mode == GameScreenMode.PLAYING || _uiState.value.mode == GameScreenMode.PAUSED) GameScreenMode.LOBBY else _uiState.value.mode
        )
        if (_uiState.value.lanRoomOpen) {
            lanManager.startDiscovery(p.nickname, s.selectedSkin, p.equippedSkinId)
        }
    }

    fun startLanMatch() {
        if (lanManager.role == LanRole.HOST) {
            lanManager.startLanMatch()
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    fun unlockOrEquipSkin(style: SkinStyle) {
        val updated = prefs.unlockOrEquipSkin(style)
        _uiState.value = _uiState.value.copy(profile = updated)
        lanManager.updateIdentity(updated.nickname, _uiState.value.settings.selectedSkin, updated.equippedSkinId)
        if (style.id in updated.unlockedSkinIds) sound.playLoot()
        onProfileChanged?.invoke(updated)
    }

    fun resetTrainingStats() {
        trainingStreak = 0
        playerHits = 0
        playerHeadshots = 0
        _uiState.value = _uiState.value.copy(
            trainingStats = TrainingStats(0, 0, 0, trainingBestStreak)
        )
    }

    // --- LanEventListener callbacks (invoked on network threads) ---
    override fun onLanStateChanged(state: LanRoomState) {
        _uiState.value = _uiState.value.copy(lanRoom = state)
    }

    override fun onLanMatchStarted(myPlayerId: Int, peers: List<LanPeerInfo>) {
        pendingLanStart = Pair(myPlayerId, peers)
    }

    override fun onClientInputReceived(input: ClientNetInput) {
        clientInputQueue.add(input)
    }

    override fun onClientFireReceived(event: ClientFireEvent) {
        clientFireQueue.add(event)
    }

    override fun onClientGlooReceived(event: ClientGlooEvent) {
        clientGlooQueue.add(event)
    }

    override fun onHostSnapshotReceived(snapshot: RemoteMatchSnapshot) {
        pendingHostSnapshot = snapshot
    }

    override fun onHostClosedRoom(reason: String) {
        pendingHostClosedReason = reason
    }

    fun startNewMatch(overrideMode: GamePlayMode? = null, lanPeers: List<LanPeerInfo> = emptyList(), myId: Int = 0) {
        val map = terrain ?: return
        val mode = overrideMode ?: _uiState.value.playMode
        val settings = _uiState.value.settings
        val profile = _uiState.value.profile

        if (mode == GamePlayMode.LAN_BR && lanPeers.isEmpty() && lanManager.role == LanRole.OFFLINE) {
            openLanRoom()
            return
        }

        combatants.clear()
        glooWalls.clear()
        lootCrates.clear()
        activeDamages.clear()
        activeDamageIndicators.clear()
        activeTracers.clear()
        activeSparks.clear()
        killFeed.clear()
        clientInputQueue.clear()
        clientFireQueue.clear()
        clientGlooQueue.clear()
        pendingHostSnapshot = null

        moveInputX = 0f
        moveInputY = 0f
        isFiringInput = false
        isAdsInput = false
        isAutoRunning = false
        pendingLookYaw = 0f
        pendingLookPitch = 0f
        pendingCapaPull = 0f
        capaPullVisual = 0f
        capaPullEnergy = 0f
        aimLockState = AimLockState.NONE
        bloomSpreadAccum = 0f
        recoilCameraPunch = 0f
        zoomPunch = 0f
        localPlayerId = myId

        matchTime = 0f
        phaseTimer = 0f
        lastBeepSecond = -1
        footstepAccum = 0f
        csBlueScore = 0
        csRedScore = 0
        csRoundNumber = 1
        csCoins = 800
        csShopOpen = false
        roundBannerText = ""
        roundBannerAlpha = 0f
        x1WeaponChoiceOpen = false
        remoteSkirmishAccum = 0f
        planeState = PlaneFlightState(active = false)
        sound.setPlaneLoopActive(false)

        playerHits = 0
        playerHeadshots = 0
        playerDamage = 0
        trainingStreak = 0
        lastKillerName = ""
        hitstopTimer = 0f
        shakeIntensity = 0f
        hitmarkerAlpha = 0f
        damageVignetteAlpha = 0f
        capaBannerAlpha = 0f
        zoneTickAccum = 0f
        netSnapAccum = 0f
        clientSendAccum = 0f

        when (mode) {
            GamePlayMode.TRAINING -> {
                matchPhase = MatchPhase.COMBAT
                setupTrainingIsland(map, settings, profile)
            }
            GamePlayMode.LAN_BR -> {
                matchPhase = MatchPhase.COMBAT
                setupLanBattleRoyale(map, lanPeers, myId)
            }
            GamePlayMode.BATTLE_ROYALE -> {
                matchPhase = MatchPhase.WAITING_ISLAND
                phaseTimer = 10f
                lastBeepSecond = 10
                setupBattleRoyale50(map, settings, profile)
            }
            GamePlayMode.CLASH_SQUAD -> {
                setupClashSquadMatch(map, settings, profile)
            }
            GamePlayMode.GLADIATORS_X1 -> {
                setupGladiatorsX1Match(map, settings, profile)
            }
        }

        _uiState.value = _uiState.value.copy(
            mode = GameScreenMode.PLAYING,
            playMode = mode,
            matchPhase = matchPhase,
            phaseTimer = phaseTimer,
            csShopOpen = csShopOpen,
            x1WeaponChoiceOpen = x1WeaponChoiceOpen,
            settingsOpen = false,
            vaultOpen = false,
            rankRoadmapOpen = false,
            lanRoomOpen = false,
            scoreboardOpen = false,
            summary = null,
            killFeed = emptyList(),
            floatingDamages = emptyList(),
            damageIndicators = emptyList(),
            tracers = emptyList(),
            scoreboard = buildScoreboard(),
            trainingStats = TrainingStats(0, 0, 0, trainingBestStreak)
        )
        publishUiState()
    }

    private fun setupTrainingIsland(map: TerrainMap, settings: PlayerSettings, profile: PlayerProfile) {
        safeZone = SafeZoneState(1, 0f, 0f, 110f, 0f, 0f, 110f, false, 999f, 0f)
        localPlayerId = 0

        val pPos = findClearPoint(map, map.trainingSpawn.x, map.trainingSpawn.z, 6f)
        combatants += Combatant(
            id = 0, name = profile.nickname, isPlayer = true,
            skin = settings.selectedSkin, skinStyleId = profile.equippedSkinId,
            x = pPos.first, y = map.sampleHeight(pPos.first, pPos.second), z = pPos.second,
            yawDeg = 0f, pitchDeg = -2f, hp = 200, armor = 100, glooWalls = 99, medkits = 99,
            slots = mutableListOf(
                WeaponSlot(WeaponType.DESERT, 7, 999),
                WeaponSlot(WeaponType.M1887, 2, 999)
            )
        )

        map.trainingTargets.forEachIndexed { idx, target ->
            val pos = findClearPoint(map, target.x, target.z, 4f)
            combatants += Combatant(
                id = idx + 1, name = "Alvo ${idx + 1}", isPlayer = false,
                skin = if (idx % 2 == 0) CharacterSkin.RIVAL else CharacterSkin.SOLDIER,
                skinStyleId = if (idx % 2 == 0) "cyan_ghost" else "crimson_cloak",
                x = pos.first, y = map.sampleHeight(pos.first, pos.second), z = pos.second,
                yawDeg = 180f, hp = 200, maxHp = 200, armor = 0, glooWalls = 0, medkits = 0,
                aiSkill = 0f, aiTargetX = pos.first, aiTargetZ = pos.second,
                spawnX = pos.first, spawnZ = pos.second,
                slots = mutableListOf(WeaponSlot(WeaponType.MP40))
            )
        }

        WeaponType.entries.forEachIndexed { idx, wt ->
            val lx = pPos.first - 5.4f + idx * 3.6f
            val lz = pPos.second - 4.2f
            lootCrates += LootCrate(
                id = nextCrateId++, x = lx, y = map.sampleHeight(lx, lz), z = lz,
                isDeathDrop = false,
                items = mutableListOf(LootItem(LootKind.WEAPON, wt.displayName, weaponType = wt))
            )
        }
    }

    private fun setupBattleRoyale50(map: TerrainMap, settings: PlayerSettings, profile: PlayerProfile) {
        localPlayerId = 0
        val nextAngle = Random.nextFloat() * 2f * PI.toFloat()
        val nextDist = 180f + Random.nextFloat() * 480f
        safeZone = SafeZoneState(
            phase = 1,
            currentX = 0f,
            currentZ = 0f,
            currentRadius = 1960f,
            nextX = cos(nextAngle) * nextDist,
            nextZ = sin(nextAngle) * nextDist,
            nextRadius = 1180f,
            isShrinking = false,
            timeRemaining = 42f,
            damagePerSecond = 3f
        )

        // Waiting Island spawn: scenic Clock Tower plaza!
        val pSpawn = findClearPoint(map, 0f, 18f, 6f)
        combatants += Combatant(
            id = 0, name = profile.nickname, isPlayer = true,
            skin = settings.selectedSkin, skinStyleId = profile.equippedSkinId,
            x = pSpawn.first, y = map.sampleHeight(pSpawn.first, pSpawn.second), z = pSpawn.second,
            yawDeg = 0f, pitchDeg = -2f, hp = 200, armor = 50, glooWalls = 3, medkits = 2,
            slots = mutableListOf(WeaponSlot(WeaponType.SCAR), WeaponSlot(WeaponType.MP40))
        )

        // 49 bots (50 total combatants!)
        for (i in 0 until 49) {
            val angle = (i.toFloat() / 49f) * 2f * PI.toFloat() + Random.nextFloat() * 0.15f
            val dist = 6f + Random.nextFloat() * 14f
            val pos = findClearPoint(map, cos(angle) * dist, 12f + sin(angle) * dist, 6f)
            val botSkin = if (i % 2 == 0) CharacterSkin.RIVAL else CharacterSkin.SOLDIER
            val styleId = when (i % 5) {
                0 -> "cyan_ghost"
                1 -> "crimson_cloak"
                2 -> "imperial_gold"
                else -> "classic"
            }
            val w1 = WeaponType.entries[i % WeaponType.entries.size]
            val w2 = WeaponType.entries[(i + 2) % WeaponType.entries.size]
            combatants += Combatant(
                id = i + 1, name = botNames[i % botNames.size], isPlayer = false,
                skin = botSkin, skinStyleId = styleId,
                x = pos.first, y = map.sampleHeight(pos.first, pos.second), z = pos.second,
                yawDeg = Random.nextFloat() * 360f, hp = 185, maxHp = 185,
                armor = if (i % 3 == 0) 45 else 25,
                glooWalls = if (i % 2 == 0) 2 else 1, medkits = 1,
                aiSkill = 0.30f + Random.nextFloat() * 0.48f,
                aiTargetX = pos.first, aiTargetZ = pos.second,
                aiDecisionTimer = 0.4f + Random.nextFloat() * 1.4f,
                aiJumpTime = 0.12f + Random.nextFloat() * 0.72f,
                slots = mutableListOf(WeaponSlot(w1), WeaponSlot(w2))
            )
        }

        // Seed loot crates across all 9 sectors of the 400x island
        val lootWeapons = listOf(WeaponType.M1887, WeaponType.DESERT, WeaponType.MP40, WeaponType.SCAR)
        map.sectors.forEachIndexed { sIdx, sector ->
            val count = if (sIdx == 0) 8 else 6
            for (j in 0 until count) {
                val a = (j.toFloat() / count.toFloat()) * 2f * PI.toFloat() + Random.nextFloat() * 0.4f
                val r = 10f + Random.nextFloat() * 44f
                val pos = findClearPoint(map, sector.x + cos(a) * r, sector.z + sin(a) * r, 8f)
                val w = lootWeapons[(sIdx + j) % lootWeapons.size]
                lootCrates += LootCrate(
                    id = nextCrateId++, x = pos.first, y = map.sampleHeight(pos.first, pos.second), z = pos.second,
                    isDeathDrop = false,
                    items = mutableListOf(
                        LootItem(LootKind.WEAPON, w.displayName, weaponType = w, amount = 1),
                        LootItem(LootKind.GLOO, "Parede de Gel", amount = 2),
                        LootItem(LootKind.MEDKIT, "Kit Médico", amount = 1),
                        LootItem(LootKind.ARMOR, "Colete +40", amount = 40)
                    )
                )
            }
        }
    }

    private fun startAirplanePhase() {
        val angle = Random.nextFloat() * 2f * PI.toFloat()
        val halfSpan = 1650f
        val sx = -cos(angle) * halfSpan
        val sz = -sin(angle) * halfSpan
        val ex = cos(angle) * halfSpan
        val ez = sin(angle) * halfSpan
        val yaw = Math.toDegrees(atan2((ex - sx).toDouble(), -(ez - sz).toDouble())).toFloat()
        planeState = PlaneFlightState(
            active = true, startX = sx, startZ = sz, endX = ex, endZ = ez,
            altitudeY = 175f, progress = 0f, x = sx, z = sz, yawDeg = yaw
        )
        matchPhase = MatchPhase.AIRPLANE
        phaseTimer = 26f
        for (c in combatants) {
            c.inPlane = true
            c.isFreefalling = false
            c.isParachuting = false
            c.x = sx
            c.z = sz
            c.y = planeState.altitudeY
            c.isGrounded = false
        }
        sound.setPlaneLoopActive(true)
    }

    fun jumpFromPlane() {
        if (matchPhase != MatchPhase.AIRPLANE) return
        val p = getPlayer() ?: return
        p.inPlane = false
        p.isFreefalling = true
        p.isParachuting = false
        p.x = planeState.x
        p.z = planeState.z
        p.y = planeState.altitudeY - 4f
        p.vy = -26f
        p.isGrounded = false
        matchPhase = MatchPhase.FREEFALL
        sound.setPlaneLoopActive(false)
        sound.playJumpWhoosh()
    }

    fun openParachute() {
        if (matchPhase != MatchPhase.FREEFALL) return
        val p = getPlayer() ?: return
        p.isFreefalling = false
        p.isParachuting = true
        p.vy = -8.5f
        matchPhase = MatchPhase.PARACHUTING
        sound.playParachuteOpen()
    }

    private fun setupClashSquadMatch(map: TerrainMap, settings: PlayerSettings, profile: PlayerProfile) {
        csBlueScore = 0
        csRedScore = 0
        csRoundNumber = 1
        csCoins = 800
        startClashSquadRound(map, settings, profile)
    }

    private fun startClashSquadRound(map: TerrainMap, settings: PlayerSettings, profile: PlayerProfile) {
        glooWalls.clear()
        lootCrates.clear()
        combatants.clear()
        activeTracers.clear()
        activeSparks.clear()

        val arenaIdx = (csRoundNumber - 1) % 3
        val center = when (arenaIdx) {
            0 -> Pair(0f, 0f)       // Torre do Relógio
            1 -> Pair(0f, -680f)    // Fábrica
            else -> Pair(760f, -420f) // Pico
        }
        csArenaCenterX = center.first
        csArenaCenterZ = center.second
        safeZone = SafeZoneState(1, csArenaCenterX, csArenaCenterZ, 68f, csArenaCenterX, csArenaCenterZ, 26f, false, 35f, 8f)

        val pWeapon = _uiState.value.slot0.type.takeIf { csRoundNumber > 1 } ?: WeaponType.DESERT
        val pPos = findClearPoint(map, csArenaCenterX, csArenaCenterZ + 22f, 5f)
        combatants += Combatant(
            id = 0, name = profile.nickname, isPlayer = true, team = TeamSide.BLUE,
            skin = settings.selectedSkin, skinStyleId = profile.equippedSkinId,
            x = pPos.first, y = map.sampleHeight(pPos.first, pPos.second), z = pPos.second,
            yawDeg = 0f, hp = 200, armor = if (csRoundNumber > 1) 50 else 0,
            glooWalls = 2, medkits = 1,
            slots = mutableListOf(WeaponSlot(pWeapon), WeaponSlot(WeaponType.DESERT))
        )

        // 3 Blue allies
        for (i in 0 until 3) {
            val ax = csArenaCenterX - 9f + i * 9f
            val az = csArenaCenterZ + 24f
            val pos = findClearPoint(map, ax, az, 4f)
            combatants += Combatant(
                id = 1 + i, name = "Aliado ${i + 1}", isPlayer = false, team = TeamSide.BLUE,
                skin = CharacterSkin.SOLDIER, skinStyleId = "cyan_ghost",
                x = pos.first, y = map.sampleHeight(pos.first, pos.second), z = pos.second,
                yawDeg = 0f, hp = 200, armor = if (csRoundNumber > 1) 50 else 20, glooWalls = 2, medkits = 1,
                aiSkill = 0.52f + Random.nextFloat() * 0.25f,
                slots = mutableListOf(WeaponSlot(if (csRoundNumber >= 2) WeaponType.MP40 else WeaponType.DESERT), WeaponSlot(WeaponType.SCAR))
            )
        }

        // 4 Red enemies
        for (i in 0 until 4) {
            val ex = csArenaCenterX - 10f + i * 7f
            val ez = csArenaCenterZ - 22f
            val pos = findClearPoint(map, ex, ez, 4f)
            combatants += Combatant(
                id = 10 + i, name = botNames[i % botNames.size], isPlayer = false, team = TeamSide.RED,
                skin = CharacterSkin.RIVAL, skinStyleId = "crimson_cloak",
                x = pos.first, y = map.sampleHeight(pos.first, pos.second), z = pos.second,
                yawDeg = 180f, hp = 190, armor = if (csRoundNumber > 1) 40 else 0, glooWalls = 2, medkits = 1,
                aiSkill = 0.46f + Random.nextFloat() * 0.28f,
                slots = mutableListOf(WeaponSlot(if (csRoundNumber >= 2) WeaponType.SCAR else WeaponType.DESERT), WeaponSlot(WeaponType.MP40))
            )
        }

        matchPhase = MatchPhase.CS_BUY
        phaseTimer = 8f
        csShopOpen = true
        roundBannerText = "ROUND $csRoundNumber • COMPRA"
        roundBannerAlpha = 1f
    }

    fun buyCsOffer(offer: CsShopOffer) {
        if (matchPhase != MatchPhase.CS_BUY) return
        val p = getPlayer() ?: return
        if (csCoins < offer.cost) return
        csCoins -= offer.cost
        when (offer.kind) {
            "WEAPON" -> {
                val wt = offer.weaponType ?: return
                p.slots[p.activeSlotIndex] = WeaponSlot(wt, wt.magazineSize, wt.startReserveAmmo)
            }
            "ARMOR" -> p.armor = p.maxArmor
            "GLOO" -> p.glooWalls = min(12, p.glooWalls + 2)
            "MEDKIT" -> p.medkits = min(8, p.medkits + 2)
        }
        sound.playLoot()
        publishUiState()
    }

    private fun setupGladiatorsX1Match(map: TerrainMap, settings: PlayerSettings, profile: PlayerProfile) {
        csBlueScore = 0
        csRedScore = 0
        csRoundNumber = 1
        startGladiatorsRound(map, settings, profile, chosenWeapon = WeaponType.DESERT)
    }

    private fun startGladiatorsRound(map: TerrainMap, settings: PlayerSettings, profile: PlayerProfile, chosenWeapon: WeaponType) {
        glooWalls.clear()
        lootCrates.clear()
        combatants.clear()
        activeTracers.clear()
        activeSparks.clear()

        csArenaCenterX = 0f
        csArenaCenterZ = 0f
        safeZone = SafeZoneState(1, 0f, 0f, 38f, 0f, 0f, 18f, false, 35f, 8f)

        val pPos = findClearPoint(map, 0f, 15f, 3f)
        combatants += Combatant(
            id = 0, name = profile.nickname, isPlayer = true, team = TeamSide.BLUE,
            skin = settings.selectedSkin, skinStyleId = profile.equippedSkinId,
            x = pPos.first, y = map.sampleHeight(pPos.first, pPos.second), z = pPos.second,
            yawDeg = 0f, hp = 200, armor = 100, glooWalls = 6, medkits = 2,
            slots = mutableListOf(WeaponSlot(chosenWeapon), WeaponSlot(WeaponType.M1887))
        )
        val ePos = findClearPoint(map, 0f, -15f, 3f)
        combatants += Combatant(
            id = 10, name = "GladiadorX1", isPlayer = false, team = TeamSide.RED,
            skin = CharacterSkin.RIVAL, skinStyleId = "imperial_gold",
            x = ePos.first, y = map.sampleHeight(ePos.first, ePos.second), z = ePos.second,
            yawDeg = 180f, hp = 200, armor = 100, glooWalls = 6, medkits = 2,
            aiSkill = 0.62f,
            slots = mutableListOf(WeaponSlot(chosenWeapon), WeaponSlot(WeaponType.M1887))
        )

        matchPhase = MatchPhase.COMBAT
        x1WeaponChoiceOpen = (csRoundNumber % 2 == 1)
        roundBannerText = "X1 ROUND $csRoundNumber • ${chosenWeapon.displayName}"
        roundBannerAlpha = 1f
    }

    fun selectX1Weapon(weapon: WeaponType) {
        val map = terrain ?: return
        x1WeaponChoiceOpen = false
        for (c in combatants) {
            c.slots[0] = WeaponSlot(weapon, weapon.magazineSize, weapon.startReserveAmmo)
            c.activeSlotIndex = 0
        }
        roundBannerText = "DUELO: ${weapon.displayName}!"
        roundBannerAlpha = 1f
        sound.playLoot()
        publishUiState()
    }

    private fun setupLanBattleRoyale(map: TerrainMap, peers: List<LanPeerInfo>, myId: Int) {
        localPlayerId = myId
        val nextAngle = Random.nextFloat() * 2f * PI.toFloat()
        val nextDist = 16f + Random.nextFloat() * 22f
        safeZone = SafeZoneState(1, 0f, 0f, 98f, cos(nextAngle) * nextDist, sin(nextAngle) * nextDist, 60f, false, 24f, 4f)

        // Spread up to 4 human players symmetrically around Clock Tower plaza
        val humanSpawns = listOf(
            Pair(0f, 26f), Pair(0f, -26f), Pair(26f, 0f), Pair(-26f, 0f)
        )
        peers.sortedBy { it.playerId }.forEachIndexed { idx, peer ->
            val sp = humanSpawns[idx % humanSpawns.size]
            val pos = findClearPoint(map, sp.first, sp.second, 6f)
            val yaw = Math.toDegrees(atan2(-pos.first.toDouble(), pos.second.toDouble())).toFloat()
            val isLocal = peer.playerId == myId
            combatants += Combatant(
                id = peer.playerId,
                name = peer.nickname,
                isPlayer = isLocal,
                isRemotePlayer = !isLocal,
                skin = peer.skin,
                skinStyleId = peer.skinStyleId,
                x = pos.first, y = map.sampleHeight(pos.first, pos.second), z = pos.second,
                yawDeg = yaw, pitchDeg = -2f, hp = 200, armor = 60, glooWalls = 4, medkits = 2,
                pingMs = peer.pingMs,
                slots = mutableListOf(WeaponSlot(WeaponType.SCAR), WeaponSlot(WeaponType.MP40))
            )
        }

        // Fill remaining slots with bots up to 12 combatants total!
        val botCount = (12 - peers.size).coerceAtLeast(4)
        spawnBotsAndLoot(map, startBotId = 4, botCount = botCount, nearX = 0f, nearZ = 24f)
    }

    private fun spawnBotsAndLoot(map: TerrainMap, startBotId: Int, botCount: Int, nearX: Float, nearZ: Float) {
        for (i in 0 until botCount) {
            val angle = (i.toFloat() / botCount.toFloat()) * 2f * PI.toFloat() + Random.nextFloat() * 0.25f
            val dist = 28f + Random.nextFloat() * 54f
            val pos = findClearPoint(map, cos(angle) * dist, sin(angle) * dist, 12f)
            val botSkin = if (i % 2 == 0) CharacterSkin.RIVAL else CharacterSkin.SOLDIER
            val styleId = if (i % 3 == 0) "cyan_ghost" else "classic"
            val w1 = WeaponType.entries[i % WeaponType.entries.size]
            val w2 = WeaponType.entries[(i + 2) % WeaponType.entries.size]
            combatants += Combatant(
                id = startBotId + i, name = botNames[i % botNames.size], isPlayer = false,
                skin = botSkin, skinStyleId = styleId,
                x = pos.first, y = map.sampleHeight(pos.first, pos.second), z = pos.second,
                yawDeg = Random.nextFloat() * 360f, hp = 185, maxHp = 185,
                armor = if (i % 3 == 0) 45 else 25,
                glooWalls = if (i % 2 == 0) 2 else 1, medkits = 1,
                aiSkill = 0.34f + Random.nextFloat() * 0.44f,
                aiTargetX = pos.first, aiTargetZ = pos.second,
                aiDecisionTimer = 0.5f + Random.nextFloat() * 1.5f,
                slots = mutableListOf(WeaponSlot(w1), WeaponSlot(w2))
            )
        }

        val lootWeapons = listOf(WeaponType.M1887, WeaponType.DESERT, WeaponType.MP40, WeaponType.SCAR)
        for (i in 0 until 24) {
            val pos = when (i) {
                0 -> findClearPoint(map, nearX + 6f, nearZ - 6f, 4f)
                1 -> findClearPoint(map, nearX - 7f, nearZ - 4f, 4f)
                else -> {
                    val a = Random.nextFloat() * 2f * PI.toFloat()
                    val r = 10f + Random.nextFloat() * 76f
                    findClearPoint(map, cos(a) * r, sin(a) * r, 8f)
                }
            }
            val w = lootWeapons[i % lootWeapons.size]
            val items = mutableListOf(
                LootItem(LootKind.WEAPON, w.displayName, weaponType = w, amount = 1),
                LootItem(LootKind.GLOO, "Parede de Gel", amount = 2),
                LootItem(LootKind.MEDKIT, "Kit Médico", amount = 1)
            )
            if (i % 2 == 0) items += LootItem(LootKind.ARMOR, "Colete +40", amount = 40)
            lootCrates += LootCrate(
                id = nextCrateId++, x = pos.first, y = map.sampleHeight(pos.first, pos.second), z = pos.second,
                isDeathDrop = false, items = items
            )
        }
    }

    fun pauseGame() {
        if (_uiState.value.mode == GameScreenMode.PLAYING) {
            isFiringInput = false
            isAdsInput = false
            _uiState.value = _uiState.value.copy(mode = GameScreenMode.PAUSED)
        }
    }

    fun resumeGame() {
        if (_uiState.value.mode == GameScreenMode.PAUSED) {
            _uiState.value = _uiState.value.copy(mode = GameScreenMode.PLAYING, settingsOpen = false)
        }
    }

    fun returnToLobby() {
        isFiringInput = false
        isAdsInput = false
        isAutoRunning = false
        sound.setPlaneLoopActive(false)
        planeState = PlaneFlightState(active = false)
        matchPhase = MatchPhase.COMBAT
        csShopOpen = false
        x1WeaponChoiceOpen = false
        if (lanManager.role != LanRole.OFFLINE) {
            lanManager.leaveRoom()
        }
        _uiState.value = _uiState.value.copy(
            mode = GameScreenMode.LOBBY,
            matchPhase = MatchPhase.COMBAT,
            csShopOpen = false,
            x1WeaponChoiceOpen = false,
            settingsOpen = false,
            vaultOpen = false,
            rankRoadmapOpen = false,
            lanRoomOpen = false,
            scoreboardOpen = false,
            summary = null,
            profile = prefs.loadProfile()
        )
    }

    fun onLookDrag(deltaX: Float, deltaY: Float) {
        val settings = _uiState.value.settings
        val sens = if (isAdsInput) settings.sensitivityAds else settings.sensitivityGeneral
        val scale = 0.085f + sens * 0.28f
        val inv = if (settings.invertPitch) -1f else 1f
        pendingLookYaw += deltaX * scale
        pendingLookPitch += -deltaY * scale * inv
    }

    /**
     * Free Fire-inspired dynamic drag-up capa input:
     * Measures vertical drag speed & intensity to smoothly break chest lock
     * and pull upward straight toward the moving enemy's head!
     */
    fun onFireButtonDrag(deltaX: Float, deltaY: Float) {
        val settings = _uiState.value.settings
        val player = getPlayer() ?: return
        val capaScale = (0.16f + settings.sensitivityCapa * 0.44f) * player.activeWeapon.type.capaPullFactor
        val horScale = 0.055f + settings.sensitivityGeneral * 0.14f
        pendingLookYaw += deltaX * horScale
        if (deltaY < 0f) {
            val rawUp = -deltaY
            val lift = rawUp * capaScale
            pendingCapaPull += lift
            capaPullEnergy = min(1.8f, capaPullEnergy + rawUp * 0.065f)
            capaPullVisual = min(1f, capaPullVisual + rawUp * 0.032f)
        } else if (deltaY > 0f) {
            pendingLookPitch -= deltaY * (0.05f + settings.sensitivityGeneral * 0.1f)
            capaPullEnergy = max(0f, capaPullEnergy - deltaY * 0.05f)
        }
    }

    fun toggleAds() {
        if (_uiState.value.mode == GameScreenMode.PLAYING) isAdsInput = !isAdsInput
    }

    fun toggleCrouch() {
        val p = getPlayer() ?: return
        if (p.alive) p.isCrouching = !p.isCrouching
    }

    fun toggleAutoRun() {
        isAutoRunning = !isAutoRunning
    }

    fun triggerJump() {
        val p = getPlayer() ?: return
        if (p.alive && p.isGrounded) {
            p.vy = 6.5f
            p.isGrounded = false
            p.isCrouching = false
        }
    }

    fun triggerReload() {
        val p = getPlayer() ?: return
        startReload(p)
    }

    fun selectWeaponSlot(slotIndex: Int) {
        val p = getPlayer() ?: return
        if (slotIndex in p.slots.indices && slotIndex != p.activeSlotIndex) {
            p.activeSlotIndex = slotIndex
            p.reloadTimer = 0f
            p.reloadAnimProgress = 0f
            p.healTimer = 0f
            sound.playReload()
        }
    }

    fun deployGlooWall() {
        val p = getPlayer() ?: return
        if (!p.alive || p.glooWalls <= 0) return
        val rad = Math.toRadians(p.yawDeg.toDouble())
        val map = terrain ?: return
        val clamped = map.clampToIsland(p.x + sin(rad).toFloat() * 3.2f, p.z - cos(rad).toFloat() * 3.2f)
        if (lanManager.role == LanRole.CLIENT) {
            p.glooWalls--
            lanManager.sendClientGloo(clamped.first, clamped.second, p.yawDeg)
        } else {
            deployGlooFor(p)
            if (_uiState.value.playMode == GamePlayMode.TRAINING) p.glooWalls = 99
        }
        sound.playGlooDeploy()
        haptics.onGlooDeploy()
    }

    fun startMedkit() {
        val p = getPlayer() ?: return
        if (!p.alive || p.medkits <= 0 || p.hp >= p.maxHp || p.healTimer > 0f) return
        p.healTimer = 2.6f
        p.reloadTimer = 0f
        sound.playMedkit()
    }

    fun pickupNearbyLoot() {
        val p = getPlayer() ?: return
        val crate = findNearestLootCrate(p, 4.4f) ?: return
        if (crate.items.isEmpty()) return

        for (item in crate.items.toList()) {
            when (item.kind) {
                LootKind.WEAPON -> {
                    val wt = item.weaponType ?: continue
                    val existingIdx = p.slots.indexOfFirst { it.type == wt }
                    if (existingIdx >= 0) {
                        val cur = p.slots[existingIdx]
                        p.slots[existingIdx] = cur.copy(reserveAmmo = cur.reserveAmmo + wt.magazineSize * 2)
                    } else {
                        p.slots[p.activeSlotIndex] = WeaponSlot(wt, wt.magazineSize, if (_uiState.value.playMode == GamePlayMode.TRAINING) 999 else wt.startReserveAmmo)
                    }
                }
                LootKind.GLOO -> p.glooWalls = min(12, p.glooWalls + item.amount)
                LootKind.MEDKIT -> p.medkits = min(8, p.medkits + item.amount)
                LootKind.ARMOR -> p.armor = min(p.maxArmor, p.armor + item.amount)
                LootKind.AMMO -> {
                    val cur = p.slots[p.activeSlotIndex]
                    p.slots[p.activeSlotIndex] = cur.copy(reserveAmmo = cur.reserveAmmo + item.amount)
                }
            }
        }
        if (_uiState.value.playMode != GamePlayMode.TRAINING || crate.isDeathDrop) {
            crate.items.clear()
            lootCrates.remove(crate)
        }
        sound.playLoot()
    }

    fun step(rawDt: Float) {
        val dt = rawDt.coerceIn(0.001f, 0.05f)

        // Drain LAN lifecycle events cleanly on main/render thread
        pendingLanStart?.let { (myId, peers) ->
            pendingLanStart = null
            startNewMatch(GamePlayMode.LAN_BR, peers, myId)
            return
        }
        pendingHostClosedReason?.let { reason ->
            pendingHostClosedReason = null
            isFiringInput = false
            isAdsInput = false
            _uiState.value = _uiState.value.copy(
                mode = GameScreenMode.LOBBY,
                lanRoomOpen = true,
                scoreboardOpen = false,
                errorMessage = reason
            )
            return
        }

        val mode = _uiState.value.mode
        if (mode == GameScreenMode.LOBBY || mode == GameScreenMode.LOADING) {
            lobbyYawDeg = (lobbyYawDeg + dt * 16f) % 360f
            return
        }
        if (mode != GameScreenMode.PLAYING) return

        val simDt = if (hitstopTimer > 0f) {
            hitstopTimer = max(0f, hitstopTimer - dt)
            dt * 0.24f
        } else dt

        matchTime += simDt
        hitmarkerAlpha = max(0f, hitmarkerAlpha - dt * 4.2f)
        damageVignetteAlpha = max(0f, damageVignetteAlpha - dt * 2.2f)
        capaBannerAlpha = max(0f, capaBannerAlpha - dt * 2.2f)
        capaPullVisual = max(0f, capaPullVisual - dt * 2.8f)
        capaPullEnergy = max(0f, capaPullEnergy - dt * 3.6f)
        bloomSpreadAccum = max(0f, bloomSpreadAccum - dt * 2.4f)
        recoilCameraPunch = max(0f, recoilCameraPunch - dt * 11.5f)
        zoomPunch = max(0f, zoomPunch - dt * 18.0f)
        shakeIntensity = max(0f, shakeIntensity - dt * 7.2f)

        val map = terrain ?: return
        val player = getPlayer() ?: return
        val isLanClient = lanManager.role == LanRole.CLIENT
        val playMode = _uiState.value.playMode
        roundBannerAlpha = max(0f, roundBannerAlpha - dt * 0.75f)

        if (isLanClient) {
            applyClientSnapshot(map, dt)
            updatePlayer(player, map, simDt, isLanClient = true)
            updateCamera(player, map)
            updateEffects(dt)
            clientSendAccum += dt
            if (clientSendAccum >= 0.04f) {
                clientSendAccum = 0f
                lanManager.sendClientState(player)
            }
        } else {
            if (lanManager.role == LanRole.HOST) {
                drainHostNetworkQueues(map)
            }

            when (matchPhase) {
                MatchPhase.WAITING_ISLAND -> {
                    phaseTimer -= simDt
                    val sec = kotlin.math.ceil(phaseTimer).toInt()
                    if (sec != lastBeepSecond && sec in 1..5) {
                        lastBeepSecond = sec
                        sound.playCountdownBeep(finalSecond = sec == 1)
                    }
                    updatePlayer(player, map, simDt, isLanClient = false, allowCombat = false)
                    // Idle/jogging bots on waiting island
                    for (b in combatants) {
                        if (b.isPlayer) continue
                        b.aiDecisionTimer -= simDt
                        if (b.aiDecisionTimer <= 0f) {
                            b.aiDecisionTimer = 1.4f + Random.nextFloat() * 1.6f
                            b.yawDeg = Random.nextFloat() * 360f
                        }
                        b.animState = if (b.id % 3 == 0) AnimState.JOG else AnimState.IDLE
                    }
                    updateCamera(player, map)
                    if (phaseTimer <= 0f) {
                        startAirplanePhase()
                    }
                }
                MatchPhase.AIRPLANE -> {
                    val dur = 26f
                    val prog = (planeState.progress + simDt / dur).coerceIn(0f, 1f)
                    val px = planeState.startX + (planeState.endX - planeState.startX) * prog
                    val pz = planeState.startZ + (planeState.endZ - planeState.startZ) * prog
                    planeState = planeState.copy(progress = prog, x = px, z = pz)
                    player.x = px; player.z = pz; player.y = planeState.altitudeY
                    // Bots jump along flight path
                    for (b in combatants) {
                        if (!b.isPlayer && b.inPlane && prog >= b.aiJumpTime) {
                            b.inPlane = false
                            b.isParachuting = true
                            b.x = px + (Random.nextFloat() - 0.5f) * 18f
                            b.z = pz + (Random.nextFloat() - 0.5f) * 18f
                            b.y = planeState.altitudeY - 6f
                        }
                    }
                    updateAirplaneCamera()
                    if (prog >= 0.96f) {
                        jumpFromPlane()
                    }
                }
                MatchPhase.FREEFALL, MatchPhase.PARACHUTING -> {
                    updateDropPhase(player, map, simDt)
                    updateDroppingBots(map, simDt)
                    updateCamera(player, map)
                }
                MatchPhase.CS_BUY -> {
                    phaseTimer -= simDt
                    updatePlayer(player, map, simDt, isLanClient = false, allowCombat = false)
                    updateCamera(player, map)
                    if (phaseTimer <= 0f) {
                        csShopOpen = false
                        matchPhase = MatchPhase.COMBAT
                        roundBannerText = "ROUND $csRoundNumber • LUTE!"
                        roundBannerAlpha = 1f
                    }
                }
                MatchPhase.ROUND_END -> {
                    phaseTimer -= simDt
                    updateCamera(player, map)
                    updateEffects(dt)
                    if (phaseTimer <= 0f) {
                        val settings = _uiState.value.settings
                        val profile = _uiState.value.profile
                        if (playMode == GamePlayMode.CLASH_SQUAD) {
                            csRoundNumber++
                            csCoins += 1300
                            startClashSquadRound(map, settings, profile)
                        } else if (playMode == GamePlayMode.GLADIATORS_X1) {
                            csRoundNumber++
                            val w = WeaponType.entries[(csRoundNumber - 1) % WeaponType.entries.size]
                            startGladiatorsRound(map, settings, profile, w)
                        }
                    }
                }
                MatchPhase.COMBAT -> {
                    if (playMode != GamePlayMode.TRAINING) {
                        updateSafeZone(simDt)
                    }
                    updateDroppingBots(map, simDt)
                    updatePlayer(player, map, simDt, isLanClient = false, allowCombat = true)
                    updateBots(map, simDt)
                    updateCamera(player, map)
                    updateEffects(dt)

                    for (c in combatants) {
                        c.recoilVisual = max(0f, c.recoilVisual - dt * 7.8f)
                        c.reloadAnimProgress = if (c.reloadTimer > 0f) {
                            (1f - (c.reloadTimer / c.activeWeapon.type.reloadSeconds)).coerceIn(0f, 1f)
                        } else 0f
                    }

                    if (playMode == GamePlayMode.CLASH_SQUAD || playMode == GamePlayMode.GLADIATORS_X1) {
                        val aliveBlue = combatants.count { it.alive && it.team == TeamSide.BLUE }
                        val aliveRed = combatants.count { it.alive && it.team == TeamSide.RED }
                        val targetWins = if (playMode == GamePlayMode.CLASH_SQUAD) 4 else 3
                        if (aliveBlue == 0 || aliveRed == 0) {
                            val blueWonRound = aliveRed == 0
                            if (blueWonRound) csBlueScore++ else csRedScore++
                            if (csBlueScore >= targetWins || csRedScore >= targetWins) {
                                finishMatch(isBooyah = csBlueScore >= targetWins, rank = if (csBlueScore >= targetWins) 1 else 2)
                                return
                            } else {
                                matchPhase = MatchPhase.ROUND_END
                                phaseTimer = 2.6f
                                roundBannerText = if (blueWonRound) "VITÓRIA NO ROUND!" else "DERROTA NO ROUND"
                                roundBannerAlpha = 1f
                                if (blueWonRound) sound.playKill()
                            }
                        }
                    } else if (playMode != GamePlayMode.TRAINING) {
                        val aliveList = combatants.filter { it.alive }
                        val matchEnded = aliveList.size <= 1
                        if (lanManager.role == LanRole.HOST) {
                            netSnapAccum += dt
                            if (netSnapAccum >= 0.05f || matchEnded) {
                                netSnapAccum = 0f
                                lanManager.sendHostSnapshot(
                                    combatants, glooWalls, safeZone, killFeed.toList(),
                                    matchEnded, winnerId = aliveList.firstOrNull()?.id ?: -1
                                )
                            }
                        }
                        if (!player.alive) {
                            finishMatch(isBooyah = false, rank = aliveList.size + 1)
                            return
                        }
                        if (matchEnded) {
                            finishMatch(isBooyah = true, rank = 1)
                            return
                        }
                    }
                }
            }
        }

        // Expose live 3D tracers & sparks directly to FilamentGameRenderer!
        activeWorldTracers = activeTracers.toList()
        activeWorldSparks = activeSparks.toList()

        uiPublishAccum += dt
        if (uiPublishAccum >= 0.033f) {
            uiPublishAccum = 0f
            publishUiState()
        }
    }

    private fun drainHostNetworkQueues(map: TerrainMap) {
        while (true) {
            val inp = clientInputQueue.poll() ?: break
            val c = combatants.firstOrNull { it.id == inp.playerId && it.isRemotePlayer } ?: continue
            if (!c.alive) continue
            c.x = inp.x; c.y = inp.y; c.z = inp.z
            c.yawDeg = inp.yawDeg; c.pitchDeg = inp.pitchDeg
            c.isCrouching = inp.isCrouching
            c.isMoving = inp.isMoving
            c.isSprinting = inp.isSprinting
            val wt = WeaponType.entries.firstOrNull { it.name == inp.weaponName } ?: c.activeWeapon.type
            if (c.activeWeapon.type != wt) {
                c.slots[c.activeSlotIndex] = WeaponSlot(wt, wt.magazineSize, wt.startReserveAmmo)
            }
            c.reloadTimer = if (inp.isReloading) 0.5f else 0f
            c.animState = resolveAnimState(c)
        }
        while (true) {
            val fe = clientFireQueue.poll() ?: break
            val c = combatants.firstOrNull { it.id == fe.playerId && it.isRemotePlayer } ?: continue
            if (!c.alive) continue
            c.yawDeg = fe.yawDeg; c.pitchDeg = fe.pitchDeg
            c.fireCooldown = 0f
            tryFireWeapon(c, map, overrideOrigin = Triple(fe.ox, fe.oy, fe.oz))
        }
        while (true) {
            val ge = clientGlooQueue.poll() ?: break
            val c = combatants.firstOrNull { it.id == ge.playerId && it.isRemotePlayer } ?: continue
            if (!c.alive || c.glooWalls <= 0) continue
            c.glooWalls--
            glooWalls += GlooWallInstance(
                id = nextGlooId++, x = ge.x, y = map.sampleHeight(ge.x, ge.z), z = ge.z, yawDeg = ge.yawDeg
            )
            if (glooWalls.size > 20) glooWalls.removeAt(0)
        }
    }

    private fun applyClientSnapshot(map: TerrainMap, dt: Float) {
        val snap = pendingHostSnapshot
        if (snap != null) {
            pendingHostSnapshot = null
            safeZone = snap.safeZone
            glooWalls.clear()
            glooWalls.addAll(snap.glooWalls)
            killFeed.clear()
            snap.killFeed.forEach { killFeed.addLast(it) }

            snap.combatants.forEach { rc ->
                val existing = combatants.firstOrNull { it.id == rc.id }
                val skin = CharacterSkin.entries.firstOrNull { it.name == rc.skinName } ?: CharacterSkin.SOLDIER
                val wt = WeaponType.entries.firstOrNull { it.name == rc.weaponName } ?: WeaponType.SCAR
                val an = AnimState.entries.firstOrNull { it.name == rc.animName } ?: AnimState.IDLE
                if (existing != null) {
                    if (existing.isPlayer) {
                        if (rc.hp < existing.hp) {
                            damageVignetteAlpha = min(1f, damageVignetteAlpha + 0.55f)
                            shakeIntensity = min(1f, shakeIntensity + 0.35f)
                            haptics.onDamageTaken()
                        }
                        existing.hp = rc.hp
                        existing.armor = rc.armor
                        existing.alive = rc.alive
                        existing.kills = rc.kills
                        existing.headshots = rc.headshots
                        existing.damageDealt = rc.damageDealt
                        existing.pingMs = lanManager.currentPingMs
                    } else {
                        existing.smoothTargetX = rc.x
                        existing.smoothTargetY = rc.y
                        existing.smoothTargetZ = rc.z
                        existing.smoothTargetYaw = rc.yawDeg
                        existing.hp = rc.hp
                        existing.armor = rc.armor
                        existing.alive = rc.alive
                        existing.animState = an
                        existing.isRemotePlayer = rc.isHuman
                        existing.kills = rc.kills
                        existing.headshots = rc.headshots
                        existing.damageDealt = rc.damageDealt
                        existing.pingMs = rc.pingMs
                        if (rc.isFiring) existing.muzzleFlashTimer = 0.08f
                        existing.reloadAnimProgress = if (rc.isReloading) 0.5f else 0f
                        if (existing.activeWeapon.type != wt) {
                            existing.slots[existing.activeSlotIndex] = WeaponSlot(wt)
                        }
                    }
                } else {
                    val isMe = rc.id == localPlayerId
                    combatants += Combatant(
                        id = rc.id, name = rc.name, isPlayer = isMe, isRemotePlayer = !isMe && rc.isHuman,
                        skin = skin, skinStyleId = rc.styleId,
                        x = rc.x, y = rc.y, z = rc.z, yawDeg = rc.yawDeg,
                        hp = rc.hp, armor = rc.armor, alive = rc.alive, animState = an,
                        kills = rc.kills, headshots = rc.headshots, damageDealt = rc.damageDealt,
                        pingMs = rc.pingMs, slots = mutableListOf(WeaponSlot(wt), WeaponSlot(WeaponType.MP40))
                    )
                }
            }

            if (snap.matchEnded) {
                val aliveList = combatants.filter { it.alive }
                val me = getPlayer()
                finishMatch(isBooyah = snap.winnerId == localPlayerId, rank = if (me?.alive == true) 1 else (aliveList.size + 1))
                return
            }
        }

        // Smooth interpolation for remote combatants
        val interp = (dt * 12f).coerceIn(0f, 1f)
        for (c in combatants) {
            if (c.isPlayer) {
                c.recoilVisual = max(0f, c.recoilVisual - dt * 7.8f)
                c.reloadAnimProgress = if (c.reloadTimer > 0f) {
                    (1f - (c.reloadTimer / c.activeWeapon.type.reloadSeconds)).coerceIn(0f, 1f)
                } else 0f
                continue
            }
            c.x += (c.smoothTargetX - c.x) * interp
            c.y += (c.smoothTargetY - c.y) * interp
            c.z += (c.smoothTargetZ - c.z) * interp
            c.yawDeg = lerpAngle(c.yawDeg, c.smoothTargetYaw, interp)
            if (c.muzzleFlashTimer > 0f) c.muzzleFlashTimer = max(0f, c.muzzleFlashTimer - dt)
            if (!c.alive) {
                c.deathTimer += dt
                c.animState = AnimState.DEATH
            }
        }
    }

    private fun updateAirplaneCamera() {
        val rad = Math.toRadians(planeState.yawDeg.toDouble())
        val fx = sin(rad).toFloat()
        val fz = -cos(rad).toFloat()
        val eyeX = planeState.x - fx * 26f + (-fz) * 9f
        val eyeZ = planeState.z - fz * 26f + fx * 9f
        val eyeY = planeState.altitudeY + 12f
        cameraPose = CameraPose(
            eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
            lookX = planeState.x + fx * 12f, lookY = planeState.altitudeY - 2f, lookZ = planeState.z + fz * 12f,
            fovDeg = 68f
        )
    }

    private fun updateDropPhase(p: Combatant, map: TerrainMap, dt: Float) {
        p.yawDeg = (p.yawDeg + pendingLookYaw) % 360f
        pendingLookYaw = 0f
        p.pitchDeg = (p.pitchDeg + pendingLookPitch).coerceIn(-68f, 22f)
        pendingLookPitch = 0f

        val glideSpeed = if (p.isParachuting) 24f else 44f
        val effectiveY = if (moveInputY > 0.08f || moveInputX != 0f) moveInputY else 0.72f
        val rad = Math.toRadians(p.yawDeg.toDouble())
        val fx = sin(rad).toFloat(); val fz = -cos(rad).toFloat()
        val rx = cos(rad).toFloat(); val rz = sin(rad).toFloat()
        val clamped = map.clampToIsland(
            p.x + (fx * effectiveY + rx * moveInputX) * glideSpeed * dt,
            p.z + (fz * effectiveY + rz * moveInputX) * glideSpeed * dt
        )
        p.x = clamped.first
        p.z = clamped.second

        val sinkRate = if (p.isParachuting) 10.5f else 28f
        p.y -= sinkRate * dt
        val groundY = map.sampleHeight(p.x, p.z)
        val altAboveGround = (p.y - groundY).coerceAtLeast(0f)

        // Auto-deploy parachute at 48m above ground
        if (matchPhase == MatchPhase.FREEFALL && altAboveGround <= 48f) {
            openParachute()
        }

        if (p.y <= groundY) {
            p.y = groundY
            p.vy = 0f
            p.isGrounded = true
            p.isFreefalling = false
            p.isParachuting = false
            matchPhase = MatchPhase.COMBAT
            roundBannerText = map.sectorNameAt(p.x, p.z).uppercase()
            roundBannerAlpha = 1f
        }
        p.animState = AnimState.JUMP
    }

    private fun updateDroppingBots(map: TerrainMap, dt: Float) {
        for (b in combatants) {
            if (b.isPlayer || (!b.inPlane && !b.isFreefalling && !b.isParachuting)) continue
            if (b.inPlane) {
                b.x = planeState.x
                b.z = planeState.z
                b.y = planeState.altitudeY
                continue
            }
            val groundY = map.sampleHeight(b.x, b.z)
            b.y -= 14f * dt
            if (b.y <= groundY) {
                b.y = groundY
                b.isGrounded = true
                b.isFreefalling = false
                b.isParachuting = false
                b.aiTargetX = b.x
                b.aiTargetZ = b.z
            }
        }
    }

    private fun updatePlayer(p: Combatant, map: TerrainMap, dt: Float, isLanClient: Boolean, allowCombat: Boolean = true) {
        if (!p.alive) return

        p.yawDeg = (p.yawDeg + pendingLookYaw) % 360f
        pendingLookYaw = 0f
        p.pitchDeg = (p.pitchDeg + pendingLookPitch).coerceIn(-48f, 52f)
        pendingLookPitch = 0f

        val assistEnabled = allowCombat && _uiState.value.settings.aimAssistEnabled
        val lockTarget = if (assistEnabled) findAimAssistTarget(p) else null

        if (lockTarget != null) {
            val eyeY = p.y + p.eyeHeight
            val dx = lockTarget.x - p.x
            val dz = lockTarget.z - p.z
            val hDist = hypot(dx, dz).coerceAtLeast(0.1f)
            val targetYaw = Math.toDegrees(atan2(dx.toDouble(), -dz.toDouble())).toFloat()
            val chestPitch = Math.toDegrees(atan2(((lockTarget.y + lockTarget.bodyHeight * 0.68f) - eyeY).toDouble(), hDist.toDouble())).toFloat()
            val headPitch = Math.toDegrees(atan2((lockTarget.headCenterY - eyeY).toDouble(), hDist.toDouble())).toFloat()

            if (pendingCapaPull > 0f || (isFiringInput && capaPullEnergy > 0.28f)) {
                val pullFactor = (0.38f + capaPullEnergy * 0.42f).coerceIn(0.35f, 1.0f)
                val pullStep = max(pendingCapaPull, 18f * dt * pullFactor)
                p.yawDeg = lerpAngle(p.yawDeg, targetYaw, (dt * 14f).coerceAtMost(1f))
                val deltaToHead = headPitch - p.pitchDeg
                if (deltaToHead > -1.5f) {
                    p.pitchDeg = (p.pitchDeg + min(deltaToHead, pullStep * 0.92f).coerceAtLeast(-2f)).coerceIn(-48f, 52f)
                }
                aimLockState = if (abs(headPitch - p.pitchDeg) < 3.4f) AimLockState.HEAD else AimLockState.BODY
                pendingCapaPull = 0f
            } else {
                val stickStrength = when {
                    isFiringInput -> 11.5f
                    isAdsInput -> 9.0f
                    else -> 5.2f
                }
                p.yawDeg = lerpAngle(p.yawDeg, targetYaw, (dt * stickStrength).coerceAtMost(1f))
                p.pitchDeg += (chestPitch - p.pitchDeg) * (dt * (stickStrength * 0.72f)).coerceAtMost(1f)
                aimLockState = if (abs(headPitch - p.pitchDeg) < 2.2f) AimLockState.HEAD else AimLockState.BODY
            }
        } else {
            aimLockState = AimLockState.NONE
            if (pendingCapaPull > 0f) {
                p.pitchDeg = (p.pitchDeg + pendingCapaPull).coerceIn(-48f, 52f)
                pendingCapaPull = 0f
            }
        }

        val effectiveMoveY = if (isAutoRunning && abs(moveInputY) < 0.1f) 1f else moveInputY
        val mag = sqrt(moveInputX * moveInputX + effectiveMoveY * effectiveMoveY).coerceAtMost(1f)
        p.isMoving = mag > 0.08f
        p.isSprinting = p.isMoving && effectiveMoveY > 0.65f && !p.isCrouching && !isAdsInput && !isFiringInput

        if (p.isMoving) {
            val speed = when {
                p.isCrouching -> 3.9f
                isAdsInput -> 4.6f
                p.isSprinting -> 10.5f // faster sprint fits 400x world nicely
                else -> 6.8f
            }
            val yawRad = Math.toRadians(p.yawDeg.toDouble())
            val fx = sin(yawRad).toFloat(); val fz = -cos(yawRad).toFloat()
            val rx = cos(yawRad).toFloat(); val rz = sin(yawRad).toFloat()
            val dx = (fx * effectiveMoveY + rx * moveInputX) * speed * dt
            val dz = (fz * effectiveMoveY + rz * moveInputX) * speed * dt
            val resolved = map.resolveMovement(p.x + dx, p.z + dz, p.bodyRadius, glooWalls)
            p.x = resolved.first; p.z = resolved.second
            if (p.isSprinting) p.healTimer = 0f

            if (p.isGrounded) {
                footstepAccum += dt
                val interval = if (p.isSprinting) 0.28f else 0.42f
                if (footstepAccum >= interval) {
                    footstepAccum = 0f
                    sound.playFootstep(p.isSprinting)
                }
            }
        } else {
            footstepAccum = 0.2f
        }

        applyGravityAndGround(p, map, dt)
        updateTimers(p, dt)

        if (allowCombat && isFiringInput) {
            p.healTimer = 0f
            tryFireWeapon(p, map, sendLanIfClient = isLanClient)
        }

        if (allowCombat && !isLanClient) {
            val closeDrop = findNearestLootCrate(p, 1.6f)
            if (closeDrop != null && closeDrop.isDeathDrop) pickupNearbyLoot()

            if (_uiState.value.playMode != GamePlayMode.TRAINING) {
                val distZone = hypot(p.x - safeZone.currentX, p.z - safeZone.currentZ)
                if (distZone > safeZone.currentRadius) {
                    zoneTickAccum += dt
                    if (zoneTickAccum >= 1f) {
                        zoneTickAccum = 0f
                        p.hp = max(0, p.hp - safeZone.damagePerSecond.toInt())
                        damageVignetteAlpha = 0.72f
                        sound.playZoneTick()
                        haptics.onDamageTaken()
                        if (p.hp <= 0) eliminateCombatant(p, null, "Gás da Zona", false)
                    }
                }
            }
        }

        p.animState = resolveAnimState(p)
    }

    private fun findAimAssistTarget(player: Combatant): Combatant? {
        val eyeY = player.y + player.eyeHeight
        val forward = dirFromAngles(player.yawDeg, player.pitchDeg)
        val minDot = if (isAdsInput) 0.945f else if (isFiringInput) 0.915f else 0.955f
        var best: Combatant? = null
        var bestScore = -1f
        for (e in combatants) {
            if (!e.alive || e.isPlayer || e.inPlane) continue
            if (player.team != TeamSide.NONE && e.team == player.team) continue
            val tx = e.x - player.x
            val tz = e.z - player.z
            val hDist = hypot(tx, tz)
            if (hDist > player.activeWeapon.type.rangeMeters + 8f || hDist < 1.2f) continue
            val ty = (e.y + e.bodyHeight * 0.72f) - eyeY
            val len = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(0.01f)
            val dot = (forward.first * tx + forward.second * ty + forward.third * tz) / len
            if (dot < minDot) continue
            val score = dot - hDist * 0.0008f
            if (score > bestScore) {
                bestScore = score
                best = e
            }
        }
        return best
    }

    private fun updateBots(map: TerrainMap, dt: Float) {
        val isTraining = _uiState.value.playMode == GamePlayMode.TRAINING
        val p = getPlayer()

        // Lightweight background skirmish sim for distant bots in 50-player BR
        if (_uiState.value.playMode == GamePlayMode.BATTLE_ROYALE) {
            remoteSkirmishAccum += dt
            if (remoteSkirmishAccum >= 3.2f && p != null) {
                remoteSkirmishAccum = 0f
                val farBots = combatants.filter {
                    !it.isPlayer && it.alive && !it.inPlane && !it.isFreefalling && !it.isParachuting &&
                        hypot(it.x - p.x, it.z - p.z) > 160f
                }
                if (farBots.size >= 2) {
                    val killer = farBots.random()
                    val victim = farBots.firstOrNull { it.id != killer.id }
                    if (victim != null) {
                        eliminateCombatant(victim, killer, killer.activeWeapon.type.displayName, Random.nextFloat() < 0.25f)
                    }
                }
            }
        }

        for (i in combatants.indices) {
            val b = combatants[i]
            if (b.isPlayer || b.isRemotePlayer || b.inPlane || b.isFreefalling || b.isParachuting) {
                if (b.isRemotePlayer) updateTimers(b, dt)
                continue
            }
            if (!b.alive) {
                b.deathTimer += dt
                b.animState = AnimState.DEATH
                if (isTraining && b.deathTimer >= 1.6f) {
                    b.alive = true; b.deathTimer = 0f; b.hp = b.maxHp
                    b.x = b.spawnX; b.z = b.spawnZ; b.y = map.sampleHeight(b.x, b.z)
                }
                continue
            }

            if (isTraining) {
                b.aiDecisionTimer += dt
                val offset = sin(b.aiDecisionTimer * (0.9f + (b.id % 3) * 0.35f) + b.id) * 6.5f
                val targetX = b.spawnX + offset
                val dx = targetX - b.x
                if (abs(dx) > 0.1f) {
                    b.x += dx.coerceIn(-4.2f * dt, 4.2f * dt)
                    b.yawDeg = if (dx > 0f) 90f else -90f
                    b.isMoving = true
                } else b.isMoving = false
                applyGravityAndGround(b, map, dt)
                b.animState = if (b.isMoving) AnimState.WALK else AnimState.IDLE
                continue
            }

            b.aiDecisionTimer -= dt
            b.aiGlooCooldown = max(0f, b.aiGlooCooldown - dt)
            updateTimers(b, dt)

            val distZone = hypot(b.x - safeZone.currentX, b.z - safeZone.currentZ)
            if (distZone > safeZone.currentRadius) {
                b.hp -= (safeZone.damagePerSecond * dt).toInt().coerceAtLeast(if (Random.nextFloat() < dt * 2f) 1 else 0)
                if (b.hp <= 0) {
                    eliminateCombatant(b, null, "Gás da Zona", false)
                    continue
                }
            }

            val distToPlayer = if (p != null) hypot(b.x - p.x, b.z - p.z) else 0f
            // Fast path for distant bots in the 400x world: just walk toward next safe zone
            if (distToPlayer > 175f) {
                val dxz = safeZone.nextX - b.x; val dzz = safeZone.nextZ - b.z
                val dZone = hypot(dxz, dzz).coerceAtLeast(0.1f)
                b.x += (dxz / dZone) * 7.2f * dt
                b.z += (dzz / dZone) * 7.2f * dt
                b.y = map.sampleHeight(b.x, b.z)
                continue
            }

            val target = findClosestEnemy(b, 62f)
            val hasLos = target != null && map.hasLineOfSight(b.x, b.y + b.eyeHeight, b.z, target.x, target.y + target.eyeHeight, target.z)
            b.aiTargetEnemyId = target?.id ?: -1

            if (target != null && hasLos && b.hp < 95 && b.glooWalls > 0 && b.aiGlooCooldown <= 0f) {
                b.yawDeg = Math.toDegrees(atan2((target.x - b.x).toDouble(), -(target.z - b.z).toDouble())).toFloat()
                deployGlooFor(b)
                b.aiGlooCooldown = 8.5f
            }

            if (target != null && hasLos) {
                val dx = target.x - b.x; val dz = target.z - b.z
                val dist = hypot(dx, dz).coerceAtLeast(0.01f)
                val targetYaw = Math.toDegrees(atan2(dx.toDouble(), -dz.toDouble())).toFloat()
                b.yawDeg = lerpAngle(b.yawDeg, targetYaw, dt * 7f)
                val aimY = (target.y + 1.25f) - (b.y + b.eyeHeight)
                b.pitchDeg = Math.toDegrees(atan2(aimY.toDouble(), dist.toDouble())).toFloat()

                if (b.aiDecisionTimer <= 0f) {
                    b.aiStrafeDir = if (Random.nextBoolean()) 1f else -1f
                    b.aiDecisionTimer = 0.8f + Random.nextFloat() * 1.4f
                }
                val moveDirX = (-dz / dist) * b.aiStrafeDir + (if (dist > 28f) dx / dist else if (dist < 9f) -dx / dist else 0f) * 0.65f
                val moveDirZ = (dx / dist) * b.aiStrafeDir + (if (dist > 28f) dz / dist else if (dist < 9f) -dz / dist else 0f) * 0.65f
                val moveLen = hypot(moveDirX, moveDirZ).coerceAtLeast(0.01f)
                val res = map.resolveMovement(b.x + (moveDirX / moveLen) * 4.5f * dt, b.z + (moveDirZ / moveLen) * 4.5f * dt, b.bodyRadius, glooWalls)
                b.x = res.first; b.z = res.second
                b.isMoving = true; b.isSprinting = false

                b.aiBurstTimer -= dt
                if (b.aiBurstTimer <= 0f && dist < 52f) {
                    tryFireWeapon(b, map)
                    b.aiBurstTimer = (0.35f + Random.nextFloat() * 0.50f) * (1.2f - b.aiSkill * 0.45f)
                }
            } else {
                val needZone = distZone > safeZone.nextRadius * 0.9f
                if (b.aiDecisionTimer <= 0f || hypot(b.aiTargetX - b.x, b.aiTargetZ - b.z) < 4f) {
                    if (needZone) {
                        val a = Random.nextFloat() * 2f * PI.toFloat()
                        val r = Random.nextFloat() * safeZone.nextRadius * 0.65f
                        b.aiTargetX = safeZone.nextX + cos(a) * r
                        b.aiTargetZ = safeZone.nextZ + sin(a) * r
                    } else if (target != null) {
                        b.aiTargetX = target.x + (Random.nextFloat() - 0.5f) * 14f
                        b.aiTargetZ = target.z + (Random.nextFloat() - 0.5f) * 14f
                    } else {
                        val a = Random.nextFloat() * 2f * PI.toFloat()
                        val r = 12f + Random.nextFloat() * 28f
                        val clamped = map.clampToIsland(b.x + cos(a) * r, b.z + sin(a) * r)
                        b.aiTargetX = clamped.first; b.aiTargetZ = clamped.second
                    }
                    b.aiDecisionTimer = 2.2f + Random.nextFloat() * 2.4f
                }

                val dx = b.aiTargetX - b.x; val dz = b.aiTargetZ - b.z
                val dist = hypot(dx, dz)
                if (dist > 0.5f) {
                    val targetYaw = Math.toDegrees(atan2(dx.toDouble(), -dz.toDouble())).toFloat()
                    b.yawDeg = lerpAngle(b.yawDeg, targetYaw, dt * 4.8f)
                    val speed = if (needZone) 6.2f else 4.6f
                    val res = map.resolveMovement(b.x + (dx / dist) * speed * dt, b.z + (dz / dist) * speed * dt, b.bodyRadius, glooWalls)
                    b.x = res.first; b.z = res.second
                    b.isMoving = true; b.isSprinting = needZone
                } else {
                    b.isMoving = false; b.isSprinting = false
                }
            }

            applyGravityAndGround(b, map, dt)
            b.animState = resolveAnimState(b)
        }
    }

    private fun tryFireWeapon(
        shooter: Combatant,
        map: TerrainMap,
        sendLanIfClient: Boolean = false,
        overrideOrigin: Triple<Float, Float, Float>? = null
    ) {
        if (shooter.fireCooldown > 0f || shooter.reloadTimer > 0f) return
        val slot = shooter.activeWeapon
        val weapon = slot.type
        if (slot.ammoInMag <= 0) {
            startReload(shooter)
            return
        }

        val isTrainingPlayer = shooter.isPlayer && _uiState.value.playMode == GamePlayMode.TRAINING
        shooter.slots[shooter.activeSlotIndex] = slot.copy(
            ammoInMag = slot.ammoInMag - 1,
            reserveAmmo = if (isTrainingPlayer) 999 else slot.reserveAmmo
        )
        shooter.fireCooldown = 1f / weapon.fireRateRps
        shooter.muzzleFlashTimer = 0.085f
        shooter.recoilVisual = 1.0f
        shooter.lastFireTime = matchTime

        val distGain = if (shooter.isPlayer) 1f else {
            val p = getPlayer()
            val d = if (p != null) hypot(shooter.x - p.x, shooter.z - p.z) else 60f
            (1f - d / 75f).coerceIn(0.08f, 0.55f)
        }
        sound.playWeaponShot(weapon, distGain)

        val ox = overrideOrigin?.first ?: shooter.x
        val oy = overrideOrigin?.second ?: (shooter.y + shooter.eyeHeight)
        val oz = overrideOrigin?.third ?: shooter.z

        if (shooter.isPlayer) {
            haptics.onWeaponShot(weapon)
            shakeIntensity = min(1f, shakeIntensity + weapon.recoilKickDeg * 0.24f)
            recoilCameraPunch = min(2.8f, recoilCameraPunch + weapon.recoilKickDeg * 0.72f)
            bloomSpreadAccum = min(1.5f, bloomSpreadAccum + weapon.recoilKickDeg * 0.28f)
            shooter.pitchDeg = (shooter.pitchDeg + weapon.recoilKickDeg * 0.34f).coerceIn(-48f, 52f)
            if (sendLanIfClient) {
                lanManager.sendClientFire(ox, oy, oz, shooter.yawDeg, shooter.pitchDeg, weapon)
            }
        }

        var spread = weapon.baseSpreadDeg + (if (shooter.isPlayer) bloomSpreadAccum * 0.8f else 0f)
        if (shooter.isPlayer && isAdsInput) spread *= 0.32f
        if (shooter.isCrouching) spread *= 0.65f
        if (!shooter.isPlayer && !shooter.isRemotePlayer) spread *= (2.2f - shooter.aiSkill * 1.1f)

        var anyHeadshot = false
        var anyHit = false

        repeat(weapon.pellets) {
            val sy = shooter.yawDeg + (Random.nextFloat() * 2f - 1f) * spread
            val sp = shooter.pitchDeg + (Random.nextFloat() * 2f - 1f) * spread
            val dir = dirFromAngles(sy, sp)

            var maxDist = map.raycastBlocking(ox, oy, oz, dir.first, dir.second, dir.third, weapon.rangeMeters)
            var hitGloo: GlooWallInstance? = null
            for (g in glooWalls) {
                val t = intersectRayGloo(ox, oy, oz, dir.first, dir.second, dir.third, g, maxDist)
                if (t != null && t < maxDist) {
                    maxDist = t
                    hitGloo = g
                }
            }

            var hitEnemy: Combatant? = null
            var hitIsHead = false
            for (c in combatants) {
                if (!c.alive || c.id == shooter.id || c.inPlane) continue
                if (shooter.team != TeamSide.NONE && c.team == shooter.team) continue
                val headMult = if (shooter.isPlayer || shooter.isRemotePlayer) 1.32f else 0.68f
                val tHead = intersectRaySphere(
                    ox, oy, oz, dir.first, dir.second, dir.third,
                    c.x, c.headCenterY, c.z, c.headRadius * headMult, maxDist
                )
                if (tHead != null && tHead < maxDist) {
                    maxDist = tHead; hitEnemy = c; hitIsHead = true; continue
                }
                val tBody = intersectRayCylinder(
                    ox, oy, oz, dir.first, dir.second, dir.third,
                    c.x, c.y, c.y + c.bodyHeight, c.z, c.bodyRadius, maxDist
                )
                if (tBody != null && tBody < maxDist) {
                    maxDist = tBody; hitEnemy = c; hitIsHead = false
                }
            }

            val endX = ox + dir.first * maxDist
            val endY = oy + dir.second * maxDist
            val endZ = oz + dir.third * maxDist

            val yawRad = Math.toRadians(shooter.yawDeg.toDouble())
            val mx = ox + cos(yawRad).toFloat() * 0.42f + sin(yawRad).toFloat() * 0.65f
            val mz = oz + sin(yawRad).toFloat() * 0.42f - cos(yawRad).toFloat() * 0.65f
            activeTracers += WorldTracer(
                id = nextId++,
                sx = mx, sy = oy - 0.14f, sz = mz,
                ex = endX, ey = endY, ez = endZ,
                isHeadshot = hitIsHead && shooter.isPlayer,
                isEnemy = !shooter.isPlayer,
                age = 0f,
                lifetime = if (hitIsHead) 0.14f else 0.09f
            )
            // 3D Spark burst at impact point!
            activeSparks += SparkBurst(
                id = nextId++,
                x = endX, y = endY, z = endZ,
                isHeadshot = hitIsHead && shooter.isPlayer,
                isGloo = hitGloo != null,
                age = 0f,
                lifetime = if (hitIsHead) 0.24f else 0.16f
            )

            if (hitEnemy != null) {
                anyHit = true
                if (hitIsHead) anyHeadshot = true
                if (!sendLanIfClient) {
                    applyWeaponDamage(shooter, hitEnemy, weapon, hitIsHead, endX, endY, endZ)
                }
            } else if (hitGloo != null && !sendLanIfClient) {
                hitGloo.hp -= (weapon.bodyDamage * 0.75f).toInt().coerceAtLeast(8)
                if (hitGloo.hp <= 0) glooWalls.remove(hitGloo)
            }
        }

        if (shooter.isPlayer && anyHit) {
            hitmarkerAlpha = 1f
            hitmarkerHeadshot = anyHeadshot
            sound.playHit(anyHeadshot)
            if (anyHeadshot) {
                haptics.onHeadshotCapa()
                hitstopTimer = 0.06f
                zoomPunch = 4.2f
                capaBannerAlpha = 1f
            } else {
                haptics.onBodyHit()
            }
        }

        if (shooter.activeWeapon.ammoInMag <= 0) startReload(shooter)
    }

    private fun applyWeaponDamage(
        attacker: Combatant, victim: Combatant, weapon: WeaponType,
        isHeadshot: Boolean, hitX: Float, hitY: Float, hitZ: Float
    ) {
        var rawDmg = if (isHeadshot) (weapon.bodyDamage * weapon.headshotMultiplier).toInt() else weapon.bodyDamage
        if (!attacker.isPlayer && !attacker.isRemotePlayer) {
            rawDmg = (rawDmg * (0.40f + attacker.aiSkill * 0.25f)).toInt().coerceAtLeast(4)
        }
        if (!isHeadshot && victim.armor > 0) {
            val absorbed = min(victim.armor, (rawDmg * 0.35f).toInt())
            victim.armor -= absorbed
            rawDmg -= absorbed / 2
        }

        victim.hp = max(0, victim.hp - rawDmg)
        victim.hitFlashTimer = 0.14f
        attacker.damageDealt += rawDmg
        if (isHeadshot) attacker.headshots++

        if (attacker.isPlayer) {
            playerHits++
            playerDamage += rawDmg
            if (isHeadshot) {
                playerHeadshots++
                if (_uiState.value.playMode == GamePlayMode.TRAINING) {
                    trainingStreak++
                    if (trainingStreak > trainingBestStreak) trainingBestStreak = trainingStreak
                    val (updated, _) = prefs.addRewards(goldEarned = 5, xpEarned = 10, bestStreakUpdate = trainingBestStreak)
                    _uiState.value = _uiState.value.copy(profile = updated)
                }
            } else if (_uiState.value.playMode == GamePlayMode.TRAINING) {
                trainingStreak = 0
            }

            activeDamages += ActiveDamage(
                id = nextId++,
                text = if (isHeadshot) "$rawDmg!" else "$rawDmg",
                isHeadshot = isHeadshot,
                worldX = hitX + (Random.nextFloat() - 0.5f) * 0.25f,
                worldY = hitY + 0.15f,
                worldZ = hitZ + (Random.nextFloat() - 0.5f) * 0.25f,
                age = 0f,
                lifetime = if (isHeadshot) 1.0f else 0.72f
            )
        }

        if (victim.isPlayer) {
            damageVignetteAlpha = min(1f, damageVignetteAlpha + 0.52f)
            shakeIntensity = min(1f, shakeIntensity + 0.35f)
            haptics.onDamageTaken()
            activeDamageIndicators += ActiveDamageIndicator(nextId++, attacker.x, attacker.z, 0f)
        }

        if (victim.hp <= 0) {
            eliminateCombatant(victim, attacker, weapon.displayName, isHeadshot)
        }
    }

    private fun eliminateCombatant(victim: Combatant, killer: Combatant?, weaponName: String, isHeadshot: Boolean) {
        if (!victim.alive) return
        victim.alive = false
        victim.deathTimer = 0f
        victim.animState = AnimState.DEATH
        if (killer != null && killer.id != victim.id) {
            killer.kills++
            if (killer.isPlayer) {
                sound.playKill()
                haptics.onKill()
            }
        }
        if (victim.isPlayer) lastKillerName = killer?.name ?: weaponName

        if (_uiState.value.playMode != GamePlayMode.TRAINING) {
            lootCrates += LootCrate(
                id = nextCrateId++, x = victim.x, y = victim.y, z = victim.z, isDeathDrop = true,
                items = mutableListOf(
                    LootItem(LootKind.WEAPON, victim.activeWeapon.type.displayName, weaponType = victim.activeWeapon.type),
                    LootItem(LootKind.GLOO, "Parede de Gel", amount = 2),
                    LootItem(LootKind.MEDKIT, "Kit Médico", amount = 1),
                    LootItem(LootKind.ARMOR, "Colete +30", amount = 30)
                )
            )
        }

        killFeed.addFirst(
            KillFeedEntry(
                id = nextId++, killer = killer?.name ?: "ZONA", victim = victim.name,
                weapon = weaponName, isHeadshot = isHeadshot,
                isPlayerInvolved = victim.isPlayer || (killer?.isPlayer == true)
            )
        )
        while (killFeed.size > 4) killFeed.removeLast()
    }

    private fun startReload(c: Combatant) {
        val slot = c.activeWeapon
        if (c.reloadTimer > 0f || slot.ammoInMag >= slot.type.magazineSize || slot.reserveAmmo <= 0) return
        c.reloadTimer = slot.type.reloadSeconds
        c.healTimer = 0f
        if (c.isPlayer) sound.playReload()
    }

    private fun deployGlooFor(c: Combatant) {
        val map = terrain ?: return
        c.glooWalls--
        val rad = Math.toRadians(c.yawDeg.toDouble())
        val clamped = map.clampToIsland(c.x + sin(rad).toFloat() * 3.2f, c.z - cos(rad).toFloat() * 3.2f)
        glooWalls += GlooWallInstance(nextGlooId++, clamped.first, map.sampleHeight(clamped.first, clamped.second), clamped.second, c.yawDeg)
        if (glooWalls.size > 20) glooWalls.removeAt(0)
    }

    private fun updateTimers(c: Combatant, dt: Float) {
        if (c.fireCooldown > 0f) c.fireCooldown = max(0f, c.fireCooldown - dt)
        if (c.muzzleFlashTimer > 0f) c.muzzleFlashTimer = max(0f, c.muzzleFlashTimer - dt)
        if (c.hitFlashTimer > 0f) c.hitFlashTimer = max(0f, c.hitFlashTimer - dt)

        if (c.reloadTimer > 0f) {
            c.reloadTimer -= dt
            if (c.reloadTimer <= 0f) {
                c.reloadTimer = 0f
                val slot = c.activeWeapon
                val isTrainingPlayer = c.isPlayer && _uiState.value.playMode == GamePlayMode.TRAINING
                val needed = slot.type.magazineSize - slot.ammoInMag
                val taken = if (isTrainingPlayer) needed else min(needed, slot.reserveAmmo)
                c.slots[c.activeSlotIndex] = slot.copy(
                    ammoInMag = slot.ammoInMag + taken,
                    reserveAmmo = if (isTrainingPlayer) 999 else slot.reserveAmmo - taken
                )
            }
        }
        if (c.healTimer > 0f) {
            c.healTimer -= dt
            if (c.healTimer <= 0f) {
                c.healTimer = 0f
                if (c.medkits > 0) {
                    c.medkits--
                    c.hp = min(c.maxHp, c.hp + 90)
                }
            }
        }
    }

    private fun applyGravityAndGround(c: Combatant, map: TerrainMap, dt: Float) {
        val groundY = map.sampleHeight(c.x, c.z)
        if (!c.isGrounded || c.y > groundY + 0.02f) {
            c.vy -= 18.5f * dt
            c.y += c.vy * dt
            if (c.y <= groundY) {
                c.y = groundY; c.vy = 0f; c.isGrounded = true
            }
        } else {
            c.y = groundY; c.vy = 0f; c.isGrounded = true
        }
    }

    private fun updateSafeZone(dt: Float) {
        val sz = safeZone
        val t = sz.timeRemaining - dt
        if (!sz.isShrinking) {
            safeZone = if (t <= 0f) sz.copy(isShrinking = true, timeRemaining = 28f) else sz.copy(timeRemaining = t)
        } else {
            val lerp = (dt / t.coerceAtLeast(0.05f)).coerceIn(0f, 1f)
            val cx = sz.currentX + (sz.nextX - sz.currentX) * lerp
            val cz = sz.currentZ + (sz.nextZ - sz.currentZ) * lerp
            val cr = sz.currentRadius + (sz.nextRadius - sz.currentRadius) * lerp
            if (t <= 0f) {
                val nextPhase = (sz.phase + 1).coerceAtMost(6)
                val targetR = when {
                    _uiState.value.playMode == GamePlayMode.CLASH_SQUAD -> (sz.nextRadius * 0.52f).coerceAtLeast(8f)
                    _uiState.value.playMode == GamePlayMode.GLADIATORS_X1 -> (sz.nextRadius * 0.5f).coerceAtLeast(5f)
                    nextPhase == 2 -> 680f
                    nextPhase == 3 -> 340f
                    nextPhase == 4 -> 160f
                    nextPhase == 5 -> 60f
                    else -> 8f
                }
                val a = Random.nextFloat() * 2f * PI.toFloat()
                val shift = max(0f, sz.nextRadius - targetR) * 0.42f
                safeZone = SafeZoneState(
                    nextPhase, sz.nextX, sz.nextZ, sz.nextRadius,
                    sz.nextX + cos(a) * shift, sz.nextZ + sin(a) * shift, targetR,
                    false, 22f, 3f + nextPhase * 3.5f
                )
            } else {
                safeZone = sz.copy(currentX = cx, currentZ = cz, currentRadius = cr, timeRemaining = t)
            }
        }
    }

    private fun updateCamera(p: Combatant, map: TerrainMap) {
        val yawRad = Math.toRadians(p.yawDeg.toDouble())
        val pitchRad = Math.toRadians((p.pitchDeg + recoilCameraPunch).toDouble())
        val fx = (sin(yawRad) * cos(pitchRad)).toFloat()
        val fy = sin(pitchRad).toFloat()
        val fz = (-cos(yawRad) * cos(pitchRad)).toFloat()
        val rx = cos(yawRad).toFloat(); val rz = sin(yawRad).toFloat()

        val backDist = if (isAdsInput) 2.1f else 3.95f
        val shoulderOffset = if (isAdsInput) 0.56f else 0.74f
        val pivotX = p.x + rx * shoulderOffset
        val pivotY = p.y + p.eyeHeight + 0.44f
        val pivotZ = p.z + rz * shoulderOffset

        val safeDist = map.raycastBlocking(pivotX, pivotY, pivotZ, -fx, -fy, -fz, backDist)
        val clampedDist = (safeDist - 0.25f).coerceAtLeast(1.1f)
        var eyeX = pivotX - fx * clampedDist
        var eyeZ = pivotZ - fz * clampedDist
        var eyeY = max(map.sampleHeight(eyeX, eyeZ) + 0.65f, pivotY - fy * clampedDist)

        if (shakeIntensity > 0.01f) {
            eyeX += (Random.nextFloat() - 0.5f) * shakeIntensity * 0.14f
            eyeY += (Random.nextFloat() - 0.5f) * shakeIntensity * 0.14f
            eyeZ += (Random.nextFloat() - 0.5f) * shakeIntensity * 0.10f
        }

        val lookX = pivotX + fx * 40f
        val lookY = pivotY + fy * 40f - (if (isAdsInput) 0.0f else 0.8f)
        val lookZ = pivotZ + fz * 40f
        val baseFov = if (isAdsInput) 42f else 62f
        cameraPose = CameraPose(eyeX, eyeY, eyeZ, lookX, lookY, lookZ, (baseFov - zoomPunch).coerceIn(34f, 68f))
    }

    private fun updateEffects(dt: Float) {
        activeDamages.iterator().let { it ->
            while (it.hasNext()) { val d = it.next(); d.age += dt; if (d.age >= d.lifetime) it.remove() }
        }
        activeTracers.iterator().let { it ->
            while (it.hasNext()) { val t = it.next(); t.age += dt; if (t.age >= t.lifetime) it.remove() }
        }
        activeSparks.listIterator().let { it ->
            while (it.hasNext()) {
                val s = it.next()
                val next = s.copy(age = s.age + dt)
                if (next.age >= next.lifetime) it.remove() else it.set(next)
            }
        }
        activeDamageIndicators.iterator().let { it ->
            while (it.hasNext()) { val a = it.next(); a.age += dt; if (a.age >= a.lifetime) it.remove() }
        }
    }

    private fun finishMatch(isBooyah: Boolean, rank: Int) {
        isFiringInput = false; isAdsInput = false; isAutoRunning = false
        sound.setPlaneLoopActive(false)
        planeState = PlaneFlightState(active = false)
        val playMode = _uiState.value.playMode
        val isRanked = _uiState.value.isRanked
        val prevProfile = _uiState.value.profile
        val kills = getPlayer()?.kills ?: 0

        val earnedGold = kills * 25 + playerHeadshots * 15 + (if (isBooyah) 180 else 25)
        val earnedXp = kills * 40 + playerHeadshots * 25 + (if (isBooyah) 220 else 35)

        var brDelta = 0
        var csDelta = 0
        var beforeTier = prevProfile.brRankTier
        var afterPoints = prevProfile.brRankPoints
        if (isRanked && (playMode == GamePlayMode.BATTLE_ROYALE || playMode == GamePlayMode.LAN_BR)) {
            brDelta = RankTier.computeBrPointsDelta(prevProfile.brRankPoints, rank, combatants.size, kills, playerHeadshots)
            beforeTier = prevProfile.brRankTier
            afterPoints = (prevProfile.brRankPoints + brDelta).coerceIn(0, 50000)
        } else if (isRanked && playMode == GamePlayMode.CLASH_SQUAD) {
            csDelta = RankTier.computeCsPointsDelta(prevProfile.csRankPoints, isBooyah, csBlueScore, csRedScore, kills, playerHeadshots)
            beforeTier = prevProfile.csRankTier
            afterPoints = (prevProfile.csRankPoints + csDelta).coerceIn(0, 50000)
        } else if (playMode == GamePlayMode.CLASH_SQUAD) {
            beforeTier = prevProfile.csRankTier
            afterPoints = prevProfile.csRankPoints
        }

        if (isBooyah) {
            sound.playBooyah()
            haptics.onBooyah()
        }
        val (updatedProfile, leveledUp) = prefs.recordMatchResult(
            isBooyah = isBooyah && (playMode == GamePlayMode.BATTLE_ROYALE || playMode == GamePlayMode.LAN_BR),
            kills = kills,
            goldEarned = earnedGold,
            xpEarned = earnedXp,
            brRankDelta = brDelta,
            csRankDelta = csDelta,
            csWin = isBooyah && playMode == GamePlayMode.CLASH_SQUAD,
            x1Win = isBooyah && playMode == GamePlayMode.GLADIATORS_X1
        )
        onProfileChanged?.invoke(updatedProfile)

        val title = when (playMode) {
            GamePlayMode.CLASH_SQUAD -> if (isBooyah) "VITÓRIA CS 4v4!" else "DERROTA CS"
            GamePlayMode.GLADIATORS_X1 -> if (isBooyah) "VITÓRIA X1!" else "DERROTA X1"
            else -> if (isBooyah) "BOOYAH!" else "ELIMINADO"
        }
        val activeDelta = if (playMode == GamePlayMode.CLASH_SQUAD) csDelta else brDelta

        _uiState.value = _uiState.value.copy(
            mode = GameScreenMode.RESULT,
            scoreboardOpen = false,
            csShopOpen = false,
            x1WeaponChoiceOpen = false,
            profile = updatedProfile,
            summary = MatchSummary(
                isBooyah = isBooyah,
                titleText = title,
                playMode = playMode,
                isRanked = isRanked && (playMode == GamePlayMode.BATTLE_ROYALE || playMode == GamePlayMode.CLASH_SQUAD || playMode == GamePlayMode.LAN_BR),
                rank = rank,
                totalPlayers = combatants.size,
                kills = kills,
                hits = playerHits,
                headshots = playerHeadshots,
                damageDealt = playerDamage,
                timeAliveSeconds = matchTime.toInt(),
                killedBy = lastKillerName,
                earnedGold = earnedGold,
                earnedXp = earnedXp,
                leveledUp = leveledUp,
                rankPointsDelta = activeDelta,
                newRankPoints = afterPoints,
                rankTierBefore = beforeTier,
                rankTierAfter = RankTier.fromPoints(afterPoints),
                csBlueScore = csBlueScore,
                csRedScore = csRedScore,
                scoreboard = buildScoreboard()
            )
        )
    }

    private fun buildScoreboard(): List<ScoreboardRow> {
        return combatants
            .map { c ->
                ScoreboardRow(
                    id = c.id,
                    nickname = c.name,
                    kills = c.kills,
                    headshots = c.headshots,
                    damage = c.damageDealt,
                    pingMs = if (c.isPlayer) lanManager.currentPingMs else c.pingMs,
                    alive = c.alive,
                    isLocal = c.isPlayer,
                    isHuman = c.isPlayer || c.isRemotePlayer,
                    team = c.team
                )
            }
            .sortedWith(compareByDescending<ScoreboardRow> { it.isHuman }.thenByDescending { it.kills }.thenByDescending { it.damage })
    }

    private fun publishUiState() {
        val p = getPlayer() ?: return
        val cam = cameraPose
        val isTraining = _uiState.value.playMode == GamePlayMode.TRAINING

        val projectedDamages = activeDamages.mapNotNull { d ->
            val rise = d.age * (if (d.isHeadshot) 1.45f else 0.85f)
            val proj = projectToScreen(d.worldX, d.worldY + rise, d.worldZ, cam) ?: return@mapNotNull null
            val frac = (d.age / d.lifetime).coerceIn(0f, 1f)
            FloatingDamage(d.id, d.text, d.isHeadshot, proj.first, proj.second, 1f - frac * frac, if (d.isHeadshot) 1.32f else 1f)
        }

        val indicators = activeDamageIndicators.map { ind ->
            val dx = ind.sourceX - p.x; val dz = ind.sourceZ - p.z
            val worldAngle = Math.toDegrees(atan2(dx.toDouble(), -dz.toDouble())).toFloat()
            val rel = ((worldAngle - p.yawDeg + 540f) % 360f) - 180f
            DamageIndicator(ind.id, rel, 1f - (ind.age / ind.lifetime).coerceIn(0f, 1f))
        }

        val projectedTracers = activeTracers.mapNotNull { t ->
            val p1 = projectToScreen(t.sx, t.sy, t.sz, cam) ?: return@mapNotNull null
            val p2 = projectToScreen(t.ex, t.ey, t.ez, cam) ?: return@mapNotNull null
            TracerLine(t.id, p1.first, p1.second, p2.first, p2.second, t.isHeadshot, t.isEnemy, 1f - (t.age / t.lifetime).coerceIn(0f, 1f))
        }

        val dots = mutableListOf<MinimapDot>()
        for (c in combatants) {
            if (!c.alive || c.isPlayer || c.inPlane) continue
            if (isTraining) dots += MinimapDot(c.x - p.x, c.z - p.z, "training_bot")
            else if (p.team != TeamSide.NONE && c.team == p.team) dots += MinimapDot(c.x - p.x, c.z - p.z, "ally")
            else if (matchTime - c.lastFireTime < 2.5f || hypot(c.x - p.x, c.z - p.z) < 42f || c.isRemotePlayer) {
                dots += MinimapDot(c.x - p.x, c.z - p.z, "enemy_fire")
            }
        }
        for (l in lootCrates) if (hypot(l.x - p.x, l.z - p.z) < 75f) dots += MinimapDot(l.x - p.x, l.z - p.z, "loot")
        for (g in glooWalls) if (hypot(g.x - p.x, g.z - p.z) < 60f) dots += MinimapDot(g.x - p.x, g.z - p.z, "gloo")

        val nearbyCrate = findNearestLootCrate(p, 4.4f)
        val spread = 1f + bloomSpreadAccum * 0.35f + (if (p.isMoving) 0.32f else 0f) + (if (isFiringInput) 0.38f else 0f) - (if (isAdsInput) 0.42f else 0f)
        val outsideZone = !isTraining && matchPhase == MatchPhase.COMBAT &&
            hypot(p.x - safeZone.currentX, p.z - safeZone.currentZ) > safeZone.currentRadius
        val map = terrain
        val altMeters = if (map != null) (p.y - map.sampleHeight(p.x, p.z)).coerceAtLeast(0f) else 0f
        val sectorName = map?.sectorNameAt(p.x, p.z) ?: "Torre do Relógio"

        _uiState.value = _uiState.value.copy(
            matchPhase = matchPhase,
            phaseTimer = phaseTimer,
            altitudeMeters = altMeters,
            currentSectorName = sectorName,
            plane = planeState,
            csBlueScore = csBlueScore,
            csRedScore = csRedScore,
            csRoundNumber = csRoundNumber,
            csCoins = csCoins,
            csShopOpen = csShopOpen,
            csAliveBlue = combatants.count { it.alive && it.team == TeamSide.BLUE },
            csAliveRed = combatants.count { it.alive && it.team == TeamSide.RED },
            roundBannerText = roundBannerText,
            roundBannerAlpha = roundBannerAlpha,
            x1WeaponChoiceOpen = x1WeaponChoiceOpen,
            hp = p.hp, maxHp = p.maxHp, armor = p.armor, maxArmor = p.maxArmor,
            aliveCount = combatants.count { it.alive }, totalCount = combatants.size,
            kills = p.kills, pingMs = lanManager.currentPingMs,
            activeSlotIndex = p.activeSlotIndex, slot0 = p.slots[0], slot1 = p.slots[1],
            glooWalls = p.glooWalls, medkits = p.medkits,
            isAds = isAdsInput, isCrouching = p.isCrouching, isAutoRunning = isAutoRunning,
            isReloading = p.reloadTimer > 0f,
            reloadProgress = p.reloadAnimProgress,
            isHealing = p.healTimer > 0f,
            healProgress = if (p.healTimer > 0f) 1f - (p.healTimer / 2.6f).coerceIn(0f, 1f) else 0f,
            isFiring = isFiringInput,
            capaPullIntensity = capaPullVisual,
            crosshairSpread = spread.coerceIn(0.55f, 2.0f),
            hitmarkerAlpha = hitmarkerAlpha,
            hitmarkerHeadshot = hitmarkerHeadshot,
            headLockActive = aimLockState == AimLockState.HEAD,
            aimLockState = aimLockState,
            damageVignetteAlpha = damageVignetteAlpha,
            outsideZone = outsideZone,
            capaBannerAlpha = capaBannerAlpha,
            safeZone = safeZone,
            playerX = p.x, playerZ = p.z, playerYawDeg = p.yawDeg,
            nearbyLootId = nearbyCrate?.id ?: -1,
            nearbyLootItems = nearbyCrate?.items?.toList() ?: emptyList(),
            floatingDamages = projectedDamages,
            damageIndicators = indicators,
            tracers = projectedTracers,
            killFeed = killFeed.toList(),
            minimapDots = dots,
            scoreboard = buildScoreboard(),
            trainingStats = TrainingStats(playerHits, playerHeadshots, trainingStreak, trainingBestStreak)
        )
    }

    private fun projectToScreen(wx: Float, wy: Float, wz: Float, cam: CameraPose): Pair<Float, Float>? {
        val fx = cam.lookX - cam.eyeX; val fy = cam.lookY - cam.eyeY; val fz = cam.lookZ - cam.eyeZ
        val fLen = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-5f)
        val fnx = fx / fLen; val fny = fy / fLen; val fnz = fz / fLen
        var rx = -fnz; var rz = fnx
        val rLen = sqrt(rx * rx + rz * rz).coerceAtLeast(1e-5f)
        rx /= rLen; rz /= rLen
        val ux = -rz * fny; val uy = rz * fnx - rx * fnz; val uz = rx * fny
        val vx = wx - cam.eyeX; val vy = wy - cam.eyeY; val vz = wz - cam.eyeZ
        val zCam = vx * fnx + vy * fny + vz * fnz
        if (zCam <= 0.25f) return null
        val xCam = vx * rx + vz * rz
        val yCam = vx * ux + vy * uy + vz * uz
        val tanHalf = tan(Math.toRadians((cam.fovDeg * 0.5f).toDouble())).toFloat()
        val ndcX = xCam / (zCam * tanHalf * screenAspect)
        val ndcY = yCam / (zCam * tanHalf)
        if (abs(ndcX) > 1.2f || abs(ndcY) > 1.2f) return null
        return Pair((ndcX + 1f) * 0.5f, (1f - ndcY) * 0.5f)
    }

    private fun getPlayer(): Combatant? = combatants.firstOrNull { it.isPlayer }

    private fun findClosestEnemy(source: Combatant, maxDist: Float): Combatant? {
        var best: Combatant? = null; var bestD = maxDist
        for (c in combatants) {
            if (!c.alive || c.id == source.id || c.inPlane || c.isFreefalling || c.isParachuting) continue
            if (source.team != TeamSide.NONE && c.team == source.team) continue
            val d = hypot(c.x - source.x, c.z - source.z)
            if (d < bestD) { bestD = d; best = c }
        }
        return best
    }

    private fun findNearestLootCrate(c: Combatant, maxDist: Float): LootCrate? {
        var best: LootCrate? = null; var bestD = maxDist
        for (crate in lootCrates) {
            val d = hypot(crate.x - c.x, crate.z - c.z)
            if (d < bestD) { bestD = d; best = crate }
        }
        return best
    }

    private fun findClearPoint(map: TerrainMap, targetX: Float, targetZ: Float, searchRadius: Float): Pair<Float, Float> {
        val clamped = map.clampToIsland(targetX, targetZ)
        if (map.isPointClear(clamped.first, clamped.second, 1.0f)) return clamped
        repeat(32) {
            val a = Random.nextFloat() * 2f * PI.toFloat()
            val r = 2f + Random.nextFloat() * searchRadius
            val c = map.clampToIsland(targetX + cos(a) * r, targetZ + sin(a) * r)
            if (map.isPointClear(c.first, c.second, 1.0f)) return c
        }
        return clamped
    }

    private fun resolveAnimState(c: Combatant): AnimState = when {
        !c.alive -> AnimState.DEATH
        !c.isGrounded -> AnimState.JUMP
        c.isCrouching -> AnimState.CROUCH
        c.isSprinting -> AnimState.JOG
        c.isMoving -> AnimState.WALK
        else -> AnimState.IDLE
    }

    private fun dirFromAngles(yawDeg: Float, pitchDeg: Float): Triple<Float, Float, Float> {
        val yr = Math.toRadians(yawDeg.toDouble())
        val pr = Math.toRadians(pitchDeg.toDouble())
        return Triple((sin(yr) * cos(pr)).toFloat(), sin(pr).toFloat(), (-cos(yr) * cos(pr)).toFloat())
    }

    private fun intersectRaySphere(
        ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float,
        cx: Float, cy: Float, cz: Float, r: Float, maxT: Float
    ): Float? {
        val lx = ox - cx; val ly = oy - cy; val lz = oz - cz
        val b = lx * dx + ly * dy + lz * dz
        val c = lx * lx + ly * ly + lz * lz - r * r
        val disc = b * b - c
        if (disc < 0f) return null
        val t = -b - sqrt(disc)
        return if (t in 0.1f..maxT) t else null
    }

    private fun intersectRayCylinder(
        ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float,
        cx: Float, yMin: Float, yMax: Float, cz: Float, r: Float, maxT: Float
    ): Float? {
        val lx = ox - cx; val lz = oz - cz
        val a = dx * dx + dz * dz
        if (a < 1e-6f) return null
        val b = 2f * (lx * dx + lz * dz)
        val c = lx * lx + lz * lz - r * r
        val disc = b * b - 4f * a * c
        if (disc < 0f) return null
        val t = (-b - sqrt(disc)) / (2f * a)
        if (t !in 0.1f..maxT) return null
        val hy = oy + dy * t
        return if (hy in yMin..yMax) t else null
    }

    private fun intersectRayGloo(
        ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float,
        g: GlooWallInstance, maxT: Float
    ): Float? {
        val rad = Math.toRadians(g.yawDeg.toDouble())
        val cosY = cos(rad).toFloat(); val sinY = sin(rad).toFloat()
        val lx = ox - g.x; val lz = oz - g.z
        val rox = lx * cosY - lz * sinY; val roz = lx * sinY + lz * cosY
        val rdx = dx * cosY - dz * sinY; val rdz = dx * sinY + dz * cosY
        val hw = g.width * 0.5f; val ht = g.thickness * 0.5f
        var tMin = 0.1f; var tMax = maxT
        if (abs(rdx) < 1e-6f) { if (rox < -hw || rox > hw) return null } else {
            var t1 = (-hw - rox) / rdx; var t2 = (hw - rox) / rdx
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1); tMax = min(tMax, t2); if (tMin > tMax) return null
        }
        if (abs(dy) < 1e-6f) { if (oy < g.y || oy > g.y + g.height) return null } else {
            var t1 = (g.y - oy) / dy; var t2 = (g.y + g.height - oy) / dy
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1); tMax = min(tMax, t2); if (tMin > tMax) return null
        }
        if (abs(rdz) < 1e-6f) { if (roz < -ht || roz > ht) return null } else {
            var t1 = (-ht - roz) / rdz; var t2 = (ht - roz) / rdz
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1); tMax = min(tMax, t2); if (tMin > tMax) return null
        }
        return if (tMin in 0.1f..maxT) tMin else null
    }

    private fun lerpAngle(a: Float, b: Float, t: Float): Float {
        val diff = ((b - a + 540f) % 360f) - 180f
        return (a + diff * t.coerceIn(0f, 1f)) % 360f
    }

    private fun hypot(a: Float, b: Float): Float = sqrt(a * a + b * b)
}

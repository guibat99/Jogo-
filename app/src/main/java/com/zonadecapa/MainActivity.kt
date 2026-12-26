package com.zonadecapa

import android.os.Bundle
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.zonadecapa.data.CloudProfileRepository
import com.zonadecapa.game.GameEngine
import com.zonadecapa.game.GameScreenMode
import com.zonadecapa.game.HapticEngine
import com.zonadecapa.game.PreferencesStore
import com.zonadecapa.game.SoundEngine
import com.zonadecapa.render.FilamentGameRenderer
import com.zonadecapa.ui.AuthScreen
import com.zonadecapa.ui.CombatHudOverlay
import com.zonadecapa.ui.CsShopOverlay
import com.zonadecapa.ui.LanRoomOverlay
import com.zonadecapa.ui.LobbyOverlay
import com.zonadecapa.ui.MatchResultOverlay
import com.zonadecapa.ui.PauseOverlay
import com.zonadecapa.ui.RankRoadmapOverlay
import com.zonadecapa.ui.ScoreboardOverlay
import com.zonadecapa.ui.SettingsOverlay
import com.zonadecapa.ui.VaultOverlay
import com.zonadecapa.ui.signOutGoogle
import com.zonadecapa.ui.theme.ZonaDeCapaTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var prefsStore: PreferencesStore
    private lateinit var soundEngine: SoundEngine
    private lateinit var hapticEngine: HapticEngine
    private lateinit var gameEngine: GameEngine
    private lateinit var cloudRepo: CloudProfileRepository
    private var filamentRenderer: FilamentGameRenderer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        prefsStore = PreferencesStore(applicationContext)
        soundEngine = SoundEngine(applicationContext)
        hapticEngine = HapticEngine(applicationContext)
        gameEngine = GameEngine(prefsStore, soundEngine, hapticEngine)
        cloudRepo = CloudProfileRepository(applicationContext)

        setContent {
            ZonaDeCapaTheme {
                val scope = rememberCoroutineScope()
                val credentialManager = remember { CredentialManager.create(this@MainActivity) }
                var authUser by remember { mutableStateOf(Firebase.auth.currentUser) }

                DisposableEffect(Unit) {
                    val listener = FirebaseAuth.AuthStateListener { auth ->
                        authUser = auth.currentUser
                    }
                    Firebase.auth.addAuthStateListener(listener)
                    onDispose {
                        Firebase.auth.removeAuthStateListener(listener)
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    // Always render the sunlit Clock Tower 3D showcase behind auth & lobby
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            SurfaceView(ctx).also { sv ->
                                val renderer = FilamentGameRenderer(
                                    context = ctx.applicationContext,
                                    surfaceView = sv,
                                    gameEngine = gameEngine,
                                    onWorldReady = { map ->
                                        runOnUiThread { gameEngine.setTerrain(map) }
                                    }
                                )
                                renderer.onResume()
                                filamentRenderer = renderer
                            }
                        }
                    )

                    val signedInUser = authUser
                    if (signedInUser == null) {
                        AuthScreen(
                            onAuthSuccess = {
                                authUser = Firebase.auth.currentUser
                            }
                        )
                    } else {
                        key(signedInUser.uid) {
                            val uid = signedInUser.uid
                            val userEmail = signedInUser.email

                            // Observe Firestore profile & sync local mutations back to cloud
                            LaunchedEffect(uid) {
                                gameEngine.setUserIdentity(userEmail, "Sincronizando...")
                                gameEngine.onProfileChanged = { updated ->
                                    if (Firebase.auth.currentUser?.uid == uid) {
                                        scope.launch(Dispatchers.IO) {
                                            gameEngine.setUserIdentity(userEmail, "Salvando...")
                                            val res = cloudRepo.saveProfile(updated)
                                            gameEngine.setUserIdentity(
                                                userEmail,
                                                if (res.isSuccess) "Nuvem" else "Offline"
                                            )
                                        }
                                    }
                                }

                                // Seed initial cloud document if missing, otherwise pull remote profile
                                val initialRes = cloudRepo.loadOnce(uid)
                                if (initialRes.isSuccess) {
                                    val remote = initialRes.getOrNull()
                                    if (remote != null) {
                                        gameEngine.applyCloudProfile(remote)
                                        gameEngine.setUserIdentity(userEmail, "Nuvem")
                                    } else {
                                        val local = gameEngine.uiState.value.profile
                                        val saveRes = cloudRepo.saveProfile(local)
                                        gameEngine.setUserIdentity(
                                            userEmail,
                                            if (saveRes.isSuccess) "Nuvem" else "Offline"
                                        )
                                    }
                                } else {
                                    gameEngine.setUserIdentity(userEmail, "Offline")
                                }

                                // Keep real-time listener attached while signed in
                                cloudRepo.observeProfile(uid)
                                    .catch { e ->
                                        if (e is CancellationException) throw e
                                        gameEngine.setUserIdentity(userEmail, "Offline")
                                    }
                                    .collect { remoteProfile ->
                                        if (remoteProfile != null) {
                                            gameEngine.applyCloudProfile(remoteProfile)
                                            gameEngine.setUserIdentity(userEmail, "Nuvem")
                                        }
                                    }
                            }

                            DisposableEffect(uid) {
                                onDispose {
                                    gameEngine.onProfileChanged = null
                                }
                            }

                            val uiState by gameEngine.uiState.collectAsStateWithLifecycle()

                            BackHandler(
                                enabled = uiState.settingsOpen || uiState.vaultOpen || uiState.rankRoadmapOpen ||
                                    uiState.csShopOpen || uiState.lanRoomOpen || uiState.scoreboardOpen ||
                                    uiState.mode == GameScreenMode.PLAYING || uiState.mode == GameScreenMode.PAUSED
                            ) {
                                when {
                                    uiState.settingsOpen -> gameEngine.toggleSettings(false)
                                    uiState.vaultOpen -> gameEngine.toggleVault(false)
                                    uiState.rankRoadmapOpen -> gameEngine.toggleRankRoadmap(false)
                                    uiState.csShopOpen -> gameEngine.toggleCsShop(false)
                                    uiState.lanRoomOpen -> gameEngine.closeLanRoom()
                                    uiState.scoreboardOpen -> gameEngine.toggleScoreboard(false)
                                    uiState.mode == GameScreenMode.PLAYING -> gameEngine.pauseGame()
                                    uiState.mode == GameScreenMode.PAUSED -> gameEngine.resumeGame()
                                }
                            }

                            when (uiState.mode) {
                                GameScreenMode.LOBBY, GameScreenMode.LOADING -> {
                                    LobbyOverlay(
                                        state = uiState,
                                        onPlay = { gameEngine.startNewMatch() },
                                        onSelectPlayMode = { gameEngine.selectPlayMode(it) },
                                        onToggleRanked = { gameEngine.setRanked(it) },
                                        onOpenRankRoadmap = { gameEngine.toggleRankRoadmap(true) },
                                        onOpenVault = { gameEngine.toggleVault(true) },
                                        onOpenSettings = { gameEngine.toggleSettings(true) },
                                        onSaveNickname = { gameEngine.saveNickname(it) },
                                        onSignOut = {
                                            gameEngine.onProfileChanged = null
                                            gameEngine.returnToLobby()
                                            signOutGoogle(
                                                credentialManager = credentialManager,
                                                scope = scope,
                                                onSignOutComplete = { authUser = null }
                                            )
                                        }
                                    )
                                }

                                GameScreenMode.PLAYING -> {
                                    CombatHudOverlay(
                                        state = uiState,
                                        onMove = { x, y ->
                                            gameEngine.moveInputX = x
                                            gameEngine.moveInputY = y
                                            if (y < -0.2f) gameEngine.isAutoRunning = false
                                        },
                                        onLookDrag = { dx, dy -> gameEngine.onLookDrag(dx, dy) },
                                        onFireState = { firing -> gameEngine.isFiringInput = firing },
                                        onFireDrag = { dx, dy -> gameEngine.onFireButtonDrag(dx, dy) },
                                        onToggleAds = { gameEngine.toggleAds() },
                                        onToggleCrouch = { gameEngine.toggleCrouch() },
                                        onToggleAutoRun = { gameEngine.toggleAutoRun() },
                                        onJump = { gameEngine.triggerJump() },
                                        onReload = { gameEngine.triggerReload() },
                                        onSelectSlot = { idx -> gameEngine.selectWeaponSlot(idx) },
                                        onDeployGloo = { gameEngine.deployGlooWall() },
                                        onMedkit = { gameEngine.startMedkit() },
                                        onPickupLoot = { gameEngine.pickupNearbyLoot() },
                                        onResetTraining = { gameEngine.resetTrainingStats() },
                                        onToggleScoreboard = { gameEngine.toggleScoreboard(!uiState.scoreboardOpen) },
                                        onJumpFromPlane = { gameEngine.jumpFromPlane() },
                                        onOpenParachute = { gameEngine.openParachute() },
                                        onToggleCsShop = { gameEngine.toggleCsShop(!uiState.csShopOpen) },
                                        onSelectX1Weapon = { w -> gameEngine.selectX1Weapon(w) },
                                        onPause = { gameEngine.pauseGame() }
                                    )
                                }

                                GameScreenMode.PAUSED -> {
                                    PauseOverlay(
                                        onResume = { gameEngine.resumeGame() },
                                        onSettings = { gameEngine.toggleSettings(true) },
                                        onLobby = { gameEngine.returnToLobby() }
                                    )
                                }

                                GameScreenMode.RESULT -> {
                                    uiState.summary?.let { summary ->
                                        MatchResultOverlay(
                                            summary = summary,
                                            cloudSyncStatus = uiState.cloudSyncStatus,
                                            onPlayAgain = { gameEngine.startNewMatch() },
                                            onLobby = { gameEngine.returnToLobby() }
                                        )
                                    }
                                }
                            }

                            if (uiState.csShopOpen) {
                                CsShopOverlay(
                                    coins = uiState.csCoins,
                                    roundNumber = uiState.csRoundNumber,
                                    timeLeftSeconds = uiState.phaseTimer.toInt().coerceAtLeast(0),
                                    onBuyOffer = { offer -> gameEngine.buyCsOffer(offer) },
                                    onClose = { gameEngine.toggleCsShop(false) }
                                )
                            }

                            if (uiState.rankRoadmapOpen) {
                                RankRoadmapOverlay(
                                    profile = uiState.profile,
                                    cloudSyncStatus = uiState.cloudSyncStatus,
                                    onClose = { gameEngine.toggleRankRoadmap(false) }
                                )
                            }

                            if (uiState.vaultOpen) {
                                VaultOverlay(
                                    profile = uiState.profile,
                                    selectedCharacter = uiState.settings.selectedSkin,
                                    onSelectCharacter = { skin ->
                                        gameEngine.updateSettings(uiState.settings.copy(selectedSkin = skin))
                                    },
                                    onUnlockOrEquip = { style -> gameEngine.unlockOrEquipSkin(style) },
                                    onClose = { gameEngine.toggleVault(false) }
                                )
                            }

                            if (uiState.lanRoomOpen) {
                                LanRoomOverlay(
                                    lanRoom = uiState.lanRoom,
                                    nickname = uiState.profile.nickname,
                                    errorMessage = uiState.errorMessage,
                                    onSaveNickname = { gameEngine.saveNickname(it) },
                                    onHostRoom = { gameEngine.hostLanRoom() },
                                    onJoinRoom = { ip -> gameEngine.joinLanRoom(ip) },
                                    onLeaveRoom = { gameEngine.leaveLanRoom() },
                                    onStartMatch = { gameEngine.startLanMatch() },
                                    onClose = { gameEngine.closeLanRoom() }
                                )
                            }

                            if (uiState.scoreboardOpen) {
                                ScoreboardOverlay(
                                    rows = uiState.scoreboard,
                                    onClose = { gameEngine.toggleScoreboard(false) }
                                )
                            }

                            if (uiState.settingsOpen) {
                                SettingsOverlay(
                                    settings = uiState.settings,
                                    onChange = { gameEngine.updateSettings(it) },
                                    onClose = { gameEngine.toggleSettings(false) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        filamentRenderer?.onResume()
    }

    override fun onPause() {
        super.onPause()
        gameEngine.isFiringInput = false
        soundEngine.setPlaneLoopActive(false)
        filamentRenderer?.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        gameEngine.onProfileChanged = null
        gameEngine.lanManager.stopAll()
        filamentRenderer?.onDestroy()
        filamentRenderer = null
        soundEngine.release()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

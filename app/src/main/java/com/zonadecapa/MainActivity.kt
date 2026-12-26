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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zonadecapa.game.GameEngine
import com.zonadecapa.game.GameScreenMode
import com.zonadecapa.game.HapticEngine
import com.zonadecapa.game.PreferencesStore
import com.zonadecapa.game.SoundEngine
import com.zonadecapa.render.FilamentGameRenderer
import com.zonadecapa.ui.CombatHudOverlay
import com.zonadecapa.ui.LanRoomOverlay
import com.zonadecapa.ui.LobbyOverlay
import com.zonadecapa.ui.MatchResultOverlay
import com.zonadecapa.ui.PauseOverlay
import com.zonadecapa.ui.ScoreboardOverlay
import com.zonadecapa.ui.SettingsOverlay
import com.zonadecapa.ui.VaultOverlay
import com.zonadecapa.ui.theme.ZonaDeCapaTheme

class MainActivity : ComponentActivity() {
    private lateinit var prefsStore: PreferencesStore
    private lateinit var soundEngine: SoundEngine
    private lateinit var hapticEngine: HapticEngine
    private lateinit var gameEngine: GameEngine
    private var filamentRenderer: FilamentGameRenderer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        prefsStore = PreferencesStore(applicationContext)
        soundEngine = SoundEngine()
        hapticEngine = HapticEngine(applicationContext)
        gameEngine = GameEngine(prefsStore, soundEngine, hapticEngine)

        setContent {
            ZonaDeCapaTheme {
                val uiState by gameEngine.uiState.collectAsStateWithLifecycle()

                BackHandler(
                    enabled = uiState.settingsOpen || uiState.vaultOpen || uiState.lanRoomOpen || uiState.scoreboardOpen ||
                        uiState.mode == GameScreenMode.PLAYING || uiState.mode == GameScreenMode.PAUSED
                ) {
                    when {
                        uiState.settingsOpen -> gameEngine.toggleSettings(false)
                        uiState.vaultOpen -> gameEngine.toggleVault(false)
                        uiState.lanRoomOpen -> gameEngine.closeLanRoom()
                        uiState.scoreboardOpen -> gameEngine.toggleScoreboard(false)
                        uiState.mode == GameScreenMode.PLAYING -> gameEngine.pauseGame()
                        uiState.mode == GameScreenMode.PAUSED -> gameEngine.resumeGame()
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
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

                    when (uiState.mode) {
                        GameScreenMode.LOBBY, GameScreenMode.LOADING -> {
                            LobbyOverlay(
                                state = uiState,
                                onPlay = { gameEngine.startNewMatch() },
                                onSelectPlayMode = { gameEngine.selectPlayMode(it) },
                                onOpenVault = { gameEngine.toggleVault(true) },
                                onOpenSettings = { gameEngine.toggleSettings(true) },
                                onSaveNickname = { gameEngine.saveNickname(it) }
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
                                    onPlayAgain = { gameEngine.startNewMatch() },
                                    onLobby = { gameEngine.returnToLobby() }
                                )
                            }
                        }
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

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        filamentRenderer?.onResume()
    }

    override fun onPause() {
        super.onPause()
        gameEngine.isFiringInput = false
        filamentRenderer?.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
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

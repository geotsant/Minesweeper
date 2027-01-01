package com.example.minesweeper

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.minesweeper.core.MinesweeperEngine
import com.example.minesweeper.model.AnimationPreferences
import com.example.minesweeper.model.GameDifficulty
import com.example.minesweeper.model.GameStateManager
import com.example.minesweeper.model.ThemePreferences
import com.example.minesweeper.ui.components.ChangelogDialog
import com.example.minesweeper.ui.components.UpdateDialog
import com.example.minesweeper.ui.screens.GameScreen
import com.example.minesweeper.ui.screens.MainMenuScreen
import com.example.minesweeper.ui.screens.SettingsScreen
import com.example.minesweeper.ui.theme.LocalAnimationsEnabled
import com.example.minesweeper.ui.theme.M3EMotion
import com.example.minesweeper.ui.theme.MinesweeperTheme
import com.example.minesweeper.ui.theme.rememberReducedMotion
import com.example.minesweeper.update.UpdateManager

private enum class AppScreen {
    MENU,
    SETTINGS,
    GAME
}

/**
 * Single-activity host for the Compose UI. Owns the game engine and navigation state
 * between the main menu, Settings, and game screens, persists the active game, and
 * overlays update/changelog dialogs above the current screen.
 */
class MainActivity : ComponentActivity() {
    private val engine = MinesweeperEngine()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        UpdateManager.initialize(this)
        setContent {
            val context = LocalContext.current
            var isDarkTheme by remember { mutableStateOf(ThemePreferences.isDarkTheme(context)) }
            var animationsEnabled by remember {
                mutableStateOf(AnimationPreferences.areAnimationsEnabled(context))
            }
            val updateState by UpdateManager.uiState.collectAsState()

            // Provide the Settings "Animations" toggle app-wide so every composable and the
            // board view react immediately without needing to restart or recreate screens.
            CompositionLocalProvider(LocalAnimationsEnabled provides animationsEnabled) {
                val reducedMotion = rememberReducedMotion()
                MinesweeperTheme(darkTheme = isDarkTheme) {
                    var currentScreen by remember { mutableStateOf(AppScreen.MENU) }
                    var previousScreen by remember { mutableStateOf(AppScreen.MENU) }
                    var hasActiveGame by remember { mutableStateOf(GameStateManager.hasSavedGame(context)) }
                    var sessionKey by remember { mutableIntStateOf(0) }
                    var leaderboardRefreshKey by remember { mutableIntStateOf(0) }

                    LaunchedEffect(Unit) {
                        if (GameStateManager.hasSavedGame(context)) {
                            val loaded = GameStateManager.loadGame(context, engine)
                            hasActiveGame = loaded
                            if (!loaded) {
                                engine.initGame(GameDifficulty.BOARD_ROWS, GameDifficulty.BOARD_COLS, GameDifficulty.BOARD_MINES)
                            }
                        } else {
                            engine.initGame(GameDifficulty.BOARD_ROWS, GameDifficulty.BOARD_COLS, GameDifficulty.BOARD_MINES)
                        }
                        UpdateManager.maybeAutoCheck(context)
                    }

                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        // Screen switch with fast M3 Expressive fade + subtle spatial scale.
                        AnimatedContent(
                            targetState = currentScreen,
                            transitionSpec = {
                                val fadeSpec = M3EMotion.fastEffectsFloatSpring(reducedMotion)
                                val scaleSpec = M3EMotion.fastSpatialFloatSpring(reducedMotion)
                                (fadeIn(fadeSpec) + scaleIn(
                                    scaleSpec,
                                    initialScale = if (reducedMotion) 1f else 0.96f
                                )).togetherWith(fadeOut(fadeSpec))
                            },
                            label = "screenTransition"
                        ) { screen ->
                            when (screen) {
                                AppScreen.MENU -> MainMenuScreen(
                                    hasActiveGame = hasActiveGame,
                                    hasUpdateAvailable = updateState.hasActionableUpdate,
                                    refreshKey = leaderboardRefreshKey,
                                    onResume = { currentScreen = AppScreen.GAME },
                                    onStartNew = {
                                        GameStateManager.clearSavedGame(context)
                                        engine.initGame(
                                            GameDifficulty.BOARD_ROWS,
                                            GameDifficulty.BOARD_COLS,
                                            GameDifficulty.BOARD_MINES
                                        )
                                        sessionKey++
                                        hasActiveGame = true
                                        currentScreen = AppScreen.GAME
                                    },
                                    onSettings = {
                                        previousScreen = AppScreen.MENU
                                        currentScreen = AppScreen.SETTINGS
                                    }
                                )

                                AppScreen.SETTINGS -> SettingsScreen(
                                    isDarkTheme = isDarkTheme,
                                    animationsEnabled = animationsEnabled,
                                    updateState = updateState,
                                    onDarkThemeChanged = { newDark ->
                                        isDarkTheme = newDark
                                        ThemePreferences.setDarkTheme(context, newDark)
                                    },
                                    onAnimationsChanged = { enabled ->
                                        animationsEnabled = enabled
                                        AnimationPreferences.setAnimationsEnabled(context, enabled)
                                    },
                                    onCheckForUpdates = {
                                        UpdateManager.checkForUpdates(context, manual = true)
                                    },
                                    onOpenUpdateDialog = {
                                        UpdateManager.reopenUpdateDialog()
                                    },
                                    onAutoCheckChanged = { enabled ->
                                        UpdateManager.setAutoCheckEnabled(context, enabled)
                                    },
                                    onOpenChangelog = {
                                        UpdateManager.openChangelogDialog(context)
                                    },
                                    onBack = { currentScreen = previousScreen }
                                )

                                AppScreen.GAME -> GameScreen(
                                    engine = engine,
                                    sessionKey = sessionKey,
                                    onBackToMenu = {
                                        engine.pauseGame(System.currentTimeMillis())
                                        val status = engine.getGameStatus()
                                        hasActiveGame = (status == MinesweeperEngine.STATUS_NOT_STARTED || status == MinesweeperEngine.STATUS_PLAYING)
                                        if (hasActiveGame) {
                                            GameStateManager.saveGame(context, engine)
                                        } else {
                                            GameStateManager.clearSavedGame(context)
                                        }
                                        leaderboardRefreshKey++
                                        currentScreen = AppScreen.MENU
                                    },
                                    onGameOver = {
                                        hasActiveGame = false
                                        GameStateManager.clearSavedGame(context)
                                        leaderboardRefreshKey++
                                    },
                                    onSettings = {
                                        engine.pauseGame(System.currentTimeMillis())
                                        val status = engine.getGameStatus()
                                        if (status == MinesweeperEngine.STATUS_NOT_STARTED || status == MinesweeperEngine.STATUS_PLAYING) {
                                            GameStateManager.saveGame(context, engine)
                                        }
                                        previousScreen = AppScreen.GAME
                                        currentScreen = AppScreen.SETTINGS
                                    }
                                )
                            }
                        }

                        // Update / changelog dialogs sit above navigation and survive screen switches;
                        // the update dialog blocks dismissal while a download/install is active.
                        if (updateState.release != null && !updateState.dismissed) {
                            UpdateDialog(
                                state = updateState,
                                onUpdate = { UpdateManager.startUpdateFlow(context) },
                                onCancelDownload = { UpdateManager.cancelDownload(context) },
                                onLater = { UpdateManager.dismissDialog() }
                            )
                        } else if (updateState.pendingWhatsNewEntry != null) {
                            val entry = updateState.pendingWhatsNewEntry!!
                            ChangelogDialog(
                                title = "What's new",
                                subtitle = "Updated to Minesweeper v${entry.version}",
                                entries = listOf(entry),
                                onDismiss = { UpdateManager.dismissWhatsNew(context) }
                            )
                        } else if (updateState.showChangelogDialog) {
                            ChangelogDialog(
                                title = "Changelog",
                                subtitle = "Current version: v${updateState.currentVersionName}",
                                entries = UpdateManager.getChangelogEntries(context),
                                onDismiss = { UpdateManager.closeChangelogDialog() }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        UpdateManager.onHostResume(this)
    }

    override fun onPause() {
        super.onPause()
        UpdateManager.onHostPause()
        engine.pauseGame(System.currentTimeMillis())
        GameStateManager.saveGame(this, engine)
    }

    override fun onStop() {
        super.onStop()
        engine.pauseGame(System.currentTimeMillis())
        GameStateManager.saveGame(this, engine)
    }
}

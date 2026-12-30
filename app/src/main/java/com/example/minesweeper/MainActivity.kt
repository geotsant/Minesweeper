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
import com.example.minesweeper.model.GameDifficulty
import com.example.minesweeper.model.GameStateManager
import com.example.minesweeper.model.ThemePreferences
import com.example.minesweeper.ui.components.ChangelogDialog
import com.example.minesweeper.ui.components.UpdateDialog
import com.example.minesweeper.ui.screens.GameScreen
import com.example.minesweeper.ui.screens.MainMenuScreen
import com.example.minesweeper.ui.screens.SettingsScreen
import com.example.minesweeper.ui.theme.M3EMotion
import com.example.minesweeper.ui.theme.MinesweeperTheme
import com.example.minesweeper.update.UpdateManager

enum class AppScreen {
    MENU,
    SETTINGS,
    GAME
}

class MainActivity : ComponentActivity() {
    private val engine = MinesweeperEngine()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        UpdateManager.initialize(this)
        setContent {
            val context = LocalContext.current
            val reducedMotion = remember(context) { M3EMotion.isReducedMotionEnabled(context) }
            var isDarkTheme by remember { mutableStateOf(ThemePreferences.isDarkTheme(context)) }
            val updateState by UpdateManager.uiState.collectAsState()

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
                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = {
                            val spec = M3EMotion.primarySpring<Float>(reducedMotion)
                            (fadeIn(spec) + scaleIn(spec, initialScale = if (reducedMotion) 1f else 0.96f))
                                .togetherWith(fadeOut(spec))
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
                                updateState = updateState,
                                onDarkThemeChanged = { newDark ->
                                    isDarkTheme = newDark
                                    ThemePreferences.setDarkTheme(context, newDark)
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

                    // Update dialog (survives navigation; blocks dismiss while downloading/installing)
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

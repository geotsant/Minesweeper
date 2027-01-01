package com.example.minesweeper.model

import android.content.Context

/**
 * Board configuration and gameplay timing preferences used by the menu, game screen,
 * and board view.
 */
enum class GameDifficulty {
    STANDARD;

    companion object {
        const val BOARD_ROWS = 32
        const val BOARD_COLS = 18
        const val BOARD_MINES = 150

        private const val PREFS_NAME = "minesweeper_prefs"
        private const val KEY_LONG_PRESS_MS = "long_press_ms"

        /**
         * Long-press delay used by [com.example.minesweeper.view.MinesweeperBoardView] to
         * distinguish a pan/tap from an uncover or flag gesture. Edited from Settings.
         */
        fun getLongPressDuration(context: Context): Long {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return prefs.getInt(KEY_LONG_PRESS_MS, 250).toLong()
        }

        fun setLongPressDuration(context: Context, ms: Int) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putInt(KEY_LONG_PRESS_MS, ms).apply()
        }
    }
}

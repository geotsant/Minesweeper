# Minesweeper

A modern, high-performance, **No-Guess Minesweeper** app for Android. Built in 100% pure Kotlin with Jetpack Compose, Material 3 Expressive, and a custom hardware-accelerated canvas engine.

Every generated board is **100% logically solvable** from the very first tap—no 50/50 guesses are ever required.


<p align="center">
  <img width="200" alt="mainscreen" src="https://github.com/user-attachments/assets/3ecedb0e-03e5-491f-9e48-e95b61359ef0" />
  <img width="200" alt="settings1" src="https://github.com/user-attachments/assets/93b3a9d3-f631-41ad-9770-d8cc8daef960" />
  <img width="200" alt="settings2" src="https://github.com/user-attachments/assets/ef9bca70-d169-42a7-b71a-704a36d790cb" />
</p>

<p align="center">
  <img width="200" alt="gamescreen1" src="https://github.com/user-attachments/assets/dd392845-0fb4-49f3-9f0f-3718de1ebfc1" />
  <img width="200" alt="gamescreen2" src="https://github.com/user-attachments/assets/df786c3d-d695-454e-a5aa-ea1274b885c1" />
  <img width="200" alt="updatescreen" src="https://github.com/user-attachments/assets/dfc60cb0-6abc-4bd8-ab41-b07120983d27" />
</p>

<p align="center">
    <a href="https://github.com/geotsant/Minesweeper/releases">
        <img src="https://img.shields.io/github/v/release/geotsant/Minesweeper?include_prereleases&logo=github&style=for-the-badge&label=Latest%20Release" alt="Latest Release">
    </a>
    <a href="https://github.com/geotsant/Minesweeper/releases">
        <img src="https://img.shields.io/github/downloads/geotsant/Minesweeper/total?logo=github&style=for-the-badge" alt="Total Downloads">
    </a>
    <img src="https://img.shields.io/badge/Android-11%2B-green?style=for-the-badge&logo=android" alt="Android 11+">
    <img src="https://img.shields.io/badge/Kotlin-100%25-purple?style=for-the-badge&logo=kotlin" alt="Kotlin">
</p>


## Features

- **100% Deterministic (No-Guess) Logic**: Built-in multi-tier deductive logic solver ensures that every generated puzzle can be deduced purely through logic without random guessing.
- **Ultra-Fast Board Generation**: Instant opening generation with organic opening chunk capping (never carves out huge empty chunks), with a morphing shape loader if generation takes longer than 150 ms.
- **Standard Dimensions**: 18 columns × 32 rows with 150 mines.
- **Material 3 Expressive Design**:
  - Dynamic wallpaper theming on Android 12+ (`dynamicDarkColorScheme` / `dynamicLightColorScheme`) with a sage fallback palette on older versions and a dark/light mode toggle.
  - Expressive polygon shapes, spring-physics transitions, chunky typography with tabular numerals, a floating pill toolbar, and an Expressive bottom sheet result overlay.
  - Slowly rotating decorative shape badges on the main menu hero card and the result overlay, respecting system reduced-motion settings.
- **Fluid Multi-Touch Canvas**:
  - Simultaneous 2-finger pinch zoom and fluid panning.
  - Smooth 1-finger panning and mouse-wheel zoom support.
  - Seamless cell rendering with rounded exterior block corners, matching rounded game board corners, and 15-pointed Boom-shaped mines.
- **Customizable UX**:
  - Adjustable long-press delay slider (100 ms – 600 ms) with an expressive thick-track slider.
  - Tap to flag or chord revealed numbers, and long-press to uncover cells.
  - Completely silent and distraction-free (zero haptics).
- **Offline Leaderboard**: Tracks your 5 fastest completed games with date stamps.
- **Automatic State Preservation**: Saves game progress on pause or app exit and resumes seamlessly.

---

## Tech Stack & Architecture

- **Language**: 100% Pure Kotlin (zero native C/Rust dependencies)
- **UI Toolkit**: Jetpack Compose + Material 3 Expressive
- **Game Board**: Custom Android View (`MinesweeperBoardView`) with hardware-accelerated Canvas drawing and zero-allocation frame loops
- **Deductive Solver**: `NoGuessSolver.kt` (custom multi-tier constraint propagation and 50/50 bottleneck breaker)
- **Target SDK**: API 37 (`compileSdk` 37), Min SDK: Android 7.0 (API 24)

---

## Getting Started

### Prerequisites

- [Android Studio Ladybug (or newer)](https://developer.android.com/studio)
- JDK 17 or higher
- Android SDK 37

### Clone & Build

```bash
# Clone the repository
git clone https://github.com/YOUR_USERNAME/Minesweeper.git
cd Minesweeper

# Build the debug APK
./gradlew assembleDebug

# Run unit tests
./gradlew testDebugUnitTest
```

The compiled APK will be available at:
```
app/build/outputs/apk/debug/app-debug.apk
```

### Install directly to a connected device

```bash
./gradlew installDebug
```

---

## Project Structure

```
Minesweeper/
├── app/
│   ├── src/main/java/com/example/minesweeper/
│   │   ├── core/
│   │   │   ├── MinesweeperEngine.kt   # Core game state & fast logic engine
│   │   │   └── NoGuessSolver.kt       # Multi-tier deductive solver & generator
│   │   ├── model/
│   │   │   ├── GameDifficulty.kt      # Board configuration (18x32, 150 mines) & long-press prefs
│   │   │   ├── GameStateManager.kt    # Persistent game save/restore
│   │   │   ├── LeaderboardManager.kt  # Local high score records
│   │   │   └── ThemePreferences.kt    # Dark/light theme preference storage
│   │   ├── ui/
│   │   │   ├── components/            # Expressive buttons, slider, morphing loader & badges
│   │   │   ├── screens/               # MainMenuScreen, GameScreen, SettingsScreen
│   │   │   └── theme/                 # M3E Theme, Color palettes, Motion, Shapes & Typography
│   │   ├── view/
│   │   │   └── MinesweeperBoardView.kt# Touch gestures, zoom/pan & Canvas rendering
│   │   └── MainActivity.kt            # Jetpack Compose navigation & app entry point
│   └── src/test/java/                 # Automated unit tests for solver & logic
└── build.gradle.kts
```

---

## License

This project is licensed under the [MIT License](LICENSE) — anyone is free to download, use, fork, and modify the code.

# N64 Speedchess — Hybrid Online / Offline Chess Suite

Lightweight Android chess app focused on analysis, sparring, puzzles, and training.

## Design

Modern phones are almost always online, so:

- **Default**: Online Stockfish APIs (stockfish.online + chess-api.com fallback). Strong enough for analysis and engine games.
- **Optional Offline**: Load a local Stockfish binary (ARM64) via Storage Access Framework if you want true offline play or higher depth.

No paid APIs. No cloud accounts required for core features. APK stays small.

## Features

- Hybrid engine manager (Online-first + optional local UCI)
- PGN paste → sanitization → analysis with evaluation bar + move classification
- Adaptive engine sparring (Elo-limited)
- Multi-profile local storage (Room)
- Glass / modern Compose UI
- GitHub Actions CI that produces installable debug APKs

## How to get an APK

1. Push this repo to GitHub.
2. Go to **Actions** → the "Android Build" workflow runs automatically (or trigger it manually).
3. Download the **N64Speedchess-debug** artifact and sideload it.

## Offline Engine (optional)

1. Download an Android arm64 Stockfish build.
2. In the app choose "Select Stockfish Folder" and pick the folder that contains the binary (and any `.nnue` files).
3. The app copies it into private storage and runs it via UCI.

## Project Structure

```
n64speedchess/
├── app/src/main/java/com/pixelpop25/n64speedchess/
│   ├── MainActivity.kt
│   ├── engine/EngineManager.kt      ← Online + Offline Stockfish
│   ├── chess/                       ← Board, PGN parser, models
│   ├── data/AppDatabase.kt          ← Multi-profile Room DB
│   └── ui/
├── .github/workflows/android-build.yml
└── README.md
```

Built with Kotlin + Jetpack Compose + Room.

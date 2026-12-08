# N64 Speedchess — Hybrid Online / Offline Chess Suite

Lightweight Android chess app focused on analysis, sparring, puzzles, and training.

## Design

Modern phones are almost always online, so:

- **Default**: Online-only Stockfish APIs (stockfish.online + chess-api.com fallback). Local Stockfish is not started unless you select an offline/automatic mode.
- **Optional Offline**: Load a local Stockfish binary (ARM64) via Storage Access Framework if you want true offline play or higher depth.
- Custom-rule variants use the built-in rules-aware engine because online Stockfish does not support their rules.

No paid APIs. No cloud accounts required for core features. APK stays small.

## Features

- Hybrid engine manager (Online-first + optional local UCI)
- PGN paste → sanitization → analysis with evaluation bar + move classification
- Adaptive engine sparring (Elo-limited)
- Multi-profile local storage (Room)
- Glass / modern Compose UI
  
## How to get an APK

1. Push this repo to GitHub.
2. Go to **Actions** → the "Android Build" workflow runs automatically (or trigger it manually).
3. Download the **N64Speedchess-debug** artifact and sideload it.

## Offline Engine (optional)

1. Download an Android arm64 Stockfish build.
2. In the app choose "Select Stockfish Folder" and pick the folder that contains the binary (and any `.nnue` files).
3. The app copies it into private storage and runs it via UCI.


Built with Kotlin + Jetpack Compose + Room.

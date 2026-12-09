# NexFish — Hybrid Online / Offline Chess Suite

Lightweight Android chess app focused on analysis, sparring, puzzles, and training.

## Design

Choose one engine source in Settings:

- **Auto (default)**: bundled Stockfish 19 for standard chess, works offline.
- **Offline**: Stockfish binary selected from a folder in Settings.
- **Online**: stockfish.online and chess-api.com APIs.
- Custom-rule variants use the built-in rules-aware engine because online Stockfish does not support their rules.

The bundled Stockfish 19 executable is ARM64. Other compatible local versions can be selected in Offline mode.

## Features

- Bundled Stockfish 19, selectable local UCI engine, and online APIs
- PGN paste → sanitization → analysis with evaluation bar + move classification
- Adaptive engine sparring (starts at 1800 Elo; adjustable)
- Legend-vs-legend battles using bundled game databases with Elo-matched engine fallback
- Variant-aware king-loss and no-legal-move results (Horde and Anti-Chess retain their special rules)
- Multi-profile local storage (Room)
- Glass / modern Compose UI
  
## How to get an APK

1. Push this repo to GitHub.
2. Go to **Actions** → the "Android Build" workflow runs automatically (or trigger it manually).
3. Download the **nexfish.Bundle** pre-release APK and sideload it.

## Selecting another offline engine

1. Download an Android arm64 Stockfish build.
2. In the app choose "Select Stockfish Folder" and pick the folder that contains the binary (and any `.nnue` files).
3. Choose Offline in Settings. The app copies the binary into private storage and runs it via UCI.

The bundled Stockfish 19 binary is distributed under GPL-3.0-or-later; its license is included at `app/src/main/assets/stockfish-19-Copying.txt`. The matching source is available from the [official Stockfish sf_19 release](https://github.com/official-stockfish/Stockfish/releases/tag/sf_19).


Built with Kotlin + Jetpack Compose + Room.

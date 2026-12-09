# Stockfish engine modes

NexFish ships the official Stockfish 19 Android ARM64 universal executable in
`app/src/main/jniLibs/arm64-v8a/libstockfish.so`. The large executable includes
its NNUE network and is packaged into the APK.

## Engine selection

- **Auto (default):** bundled Stockfish 19. It does not fall back to an online engine.
- **Offline:** the compatible binary installed from the folder selected in Settings.
- **Online:** stockfish.online, with chess-api.com as a fallback.

### Fairy / chaos variants

Official Stockfish only understands **standard chess** (and limited UCI variants if compiled in).  
NexFish chaos armies / atomic / antichess use the **built-in SimpleEngine** for legal move generation and play. Forcing Stockfish on those FENs produces illegal or nonsense moves.

## License and source

Stockfish is distributed under GPL-3.0-or-later. The license text is included
in `app/src/main/assets/stockfish-19-Copying.txt`; the corresponding official
source release is at https://github.com/official-stockfish/Stockfish/releases/tag/sf_19.

The bundled executable is ARM64. Selecting an external folder allows users to
install compatible Android builds of later Stockfish versions.

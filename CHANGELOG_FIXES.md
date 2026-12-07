# N64 Speedchess — pitch-ready fixes

## Completed for pitch

### Live move classification (glyphs)
- Every human / engine / suggestion move captures the pre-move eval, analyses the result, and classifies with MoveClassifier.
- Board shows !! ! ?! ? ?? badges on the destination square.
- Status line shows Brilliant!! / Blunder?? / … under the board.

### Branch mode
- Both colours can be moved in branch mode.
- Blue-white veil overlay while exploring what-ifs.

### Paste game → teach
- PGN loads at ply 0 into teaching mode (not the final position).
- Step through with opening name, classifications, accuracy panel.

### Separate sessions per tab
- Play / Academy / Puzzles / Games no longer wipe each other.

### Academy openings
- Watch (~1.5s/move) + Train with accuracy scoring.
- Expanded opening book (~40 lines).

### Puzzles tab (Lichess + cache)
- Seeds offline bank into Room, then downloads Lichess daily / theme puzzles.
- Cache grows as you solve (+2 target every 3 solves, up to 120).
- Scoring: 3 pts clean, −1 per hint.
- Offline bank expanded (~30 puzzles, beginner → advanced).

### Stockfish folder picker
- Settings → Select Stockfish folder (ARM64) restored.

### Variations
- Chaos Armies set (4 queens vs pawns, hordes, eight knights, upside-down, etc.).

### Pieces
- Lichess cburnett 256px across densities.

### Build scaffolding
- settings.gradle.kts, root build.gradle.kts, gradle.properties
- res/values/strings.xml, themes.xml, launcher icon
- Push to GitHub → Actions builds the debug APK

## How to build the APK for the pitch
1. Push this tree to GitHub (or upload the zip and let the workflow extract it).
2. Actions → Build N64 Speedchess APK → download N64Speedchess-debug.
3. Sideload on an ARM64 device. Optional: Settings → select a Stockfish ARM64 folder for offline depth.

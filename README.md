# N64 Speedchess v2.0

Online Stockfish + optional offline UCI · Solid Canvas Staunton pieces · Stale-suggestion fixes

## What's fixed / added in this build

| Item | Status |
|------|--------|
| Hollow Unicode white pieces | **Replaced** with solid Canvas-drawn Staunton pieces (`StauntonPieces.kt`) |
| "Piece takes b4" ghost suggestions | **Fixed** – cancel in-flight jobs on FEN change + validate piece exists before English label |
| Engine Move button wrapping | **Fixed** – `maxLines = 1`, `softWrap = false` |
| Check square highlight | Bright red `#DC2626` |
| Premove origin/destination | Translucent red `#88EF4444` on both squares |
| FEN evaluation cache (Room) | `AnalyzedPositionEntity` table ready |
| End-of-game accuracy utility | `GameAccuracy.kt` (White/Black report) |
| No shifting Check! banner | Kept – game-over card only |
| GitHub Actions APK build | Included |

## Board pieces

Pieces are **drawn** with Compose Canvas paths (filled + outlined Staunton silhouettes).  
Unicode glyphs are **not** used on the board. Keep Unicode only for move-classification badges (`!!` `??` etc.).

## Build APK

1. Push this folder to GitHub  
2. Actions → **Android CI – Build APKs** → download debug artifact  
3. Install on device  

Online Stockfish works immediately. Offline binary remains optional via folder picker.

## Still next (per eng spec)

- Full 10-move paced PV arrows
- Pre-game White/Black/Random overlay with auto engine turns
- Wire GameAccuracy into game-over UI with live classification
- Image/screenshot board importer
- Nuclear Bishops / Atomic / Anti-Chess full rule enforcement (WIP controller has foundations)
- Vector action icons replacing emoji control bar

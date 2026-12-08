# NexFish — cleanup + high-ROI pass

## Dead code / assets removed
- PuzzleBank.kt, PuzzleGenerator.kt, LichessPuzzles.kt
- SolidPieces.kt, StauntonPieces.kt (unused vector sets)
- chess/BoardImageParser.kt + vision/ (photo scan path)
- nexfish_splash.png (unreferenced)
- Density-duplicate piece_*.png (kept drawable-nodpi only)
- Room CachedPuzzleEntity / PuzzleDao; DB version 6, destructive fallback
- Fixed compile-breaking `puzzlesSession.close()` (session never defined)

## Photo button
- Removed "Scan board photo" button and image picker from Games tab

## Board UX
- Drag-to-move pieces (press + drag + release on target); tap-to-move still works
- Floating piece follows finger while dragging; origin square hidden

## Academy
- Opening cards show win% + difficulty stars
- Opening model extended with winPct / difficulty (mistake-book style scoring hooks)
- OpeningProgress tracks mistakes / wins / games for future mastery UI

## Still recommended (next passes)
1. Opening explorer (tree of played moves + engine % / popularity)
2. Post-game coach card (top 3 mistakes + plan after match OVER)
3. Split MainActivity into Play / Academy / Games / Settings screens + ViewModels
4. Instant eval UX (cached eval flash before full multipv)
5. Variants: full FEN-driven rules already partially present — wire more through engine path
6. PGN teaching closer to Lichess (move list clickable, auto-play, comment panels)

## Build
Push to GitHub → Actions builds debug APK (see README). Local SDK not required if CI is used.

## 2026-12-08 — Picture-in-Picture + critique notes
- **Picture-in-Picture (API 26+)**:
  - Manifest: `supportsPictureInPicture`, `resizeableActivity`, expanded `configChanges`.
  - Auto-enter PiP on Home / app switch while a live match is RUNNING.
  - Manual PiP button in the top bar during a live game.
  - In PiP mode the UI collapses to a board-only 1:1 layout (no nav/chrome).
- Kept prior Spassky legend + stronger variants engine changes.

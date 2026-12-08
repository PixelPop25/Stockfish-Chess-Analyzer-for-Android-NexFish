# Bundling Stockfish 17/19 without bloating the APK

Stockfish official releases with a full NNUE net are **40–90 MB**. That is too heavy for a sideload coach app.

## Recommended strategy (what NexFish does)

1. **Online-first** (default): stockfish.online / chess-api — zero binary size.
2. **Optional offline**: user picks a folder with an ARM64 `stockfish` binary via Storage Access Framework; app copies it into private storage.
3. **Optional build-time embed** (small): ship a **stripped** binary only.

## Minimal embed options

| Approach | Approx size | Notes |
|----------|-------------|--------|
| No binary (online only) | 0 | Default |
| User-selected binary | 0 in APK | Best UX for power users |
| Classic eval / tiny net | ~5–15 MB | Build Stockfish without large NNUE, or use a compact net |
| Full SF 17+ NNUE | 40–90 MB | Avoid in base APK; offer as Play Asset Pack / on-demand download |

### How to embed a small binary later

```
app/src/main/jniLibs/arm64-v8a/libstockfish.so   # or assets/engines/stockfish
```

- Prefer **arm64-v8a only** (almost all modern devices).
- Compress with UPX carefully (some OEMs reject modified ELF).
- Extract from assets on first launch into `context.filesDir` and `chmod +x`.
- Never put x86/x86_64 copies in production APK unless you need emulator testing.

### Fairy / chaos variants

Official Stockfish only understands **standard chess** (and limited UCI variants if compiled in).  
NexFish chaos armies / atomic / antichess use the **built-in SimpleEngine** for legal move generation and play. Forcing Stockfish on those FENs produces illegal or nonsense moves.

## Download official builds
- https://stockfishchess.org/download/
- Android ARM64 builds from community (e.g. official GitHub releases / DroidFish builds)

Keep the base APK under ~5–8 MB; treat Stockfish as optional power-up.

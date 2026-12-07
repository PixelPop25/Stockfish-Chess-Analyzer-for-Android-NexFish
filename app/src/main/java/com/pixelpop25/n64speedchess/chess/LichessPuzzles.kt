package com.pixelpop25.n64speedchess.chess

import android.content.Context
import com.pixelpop25.n64speedchess.data.AppDatabase
import com.pixelpop25.n64speedchess.data.CachedPuzzleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Fetch puzzles from Lichess (daily + next-by-theme) and cache them in Room
 * so subsequent loads are instant offline.
 *
 * API:
 *  - GET https://lichess.org/api/puzzle/daily
 *  - GET https://lichess.org/api/puzzle/next?angle={theme}
 */
object LichessPuzzles {

    private val themes = listOf(
        "mate", "mateIn1", "mateIn2", "fork", "pin", "skewer",
        "discoveredAttack", "attraction", "deflection", "endgame",
        "middlegame", "opening", "advantage", "crushing"
    )

    suspend fun ensureCache(context: Context, targetSize: Int = 40): Int = withContext(Dispatchers.IO) {
        val dao = AppDatabase.getDatabase(context).puzzleDao()

        // Always seed the offline bank first so the tab is never empty
        for (p in PuzzleBank.puzzles) {
            dao.upsert(p.toEntity().copy(source = "local"))
        }

        var count = dao.count()
        if (count >= targetSize) return@withContext count

        // Daily from Lichess (public, no auth)
        fetchDaily()?.let { dao.upsert(it.toEntity()) }

        // Theme-rotated next puzzles (works when reachable; silently skipped offline)
        var attempts = 0
        while (dao.count() < targetSize && attempts < targetSize * 2) {
            attempts++
            val angle = themes[attempts % themes.size]
            fetchNext(angle)?.let { dao.upsert(it.toEntity()) }
                ?: break // network dead — stop trying
            // be polite to the free API
            try { Thread.sleep(200) } catch (_: InterruptedException) {}
        }
        dao.count()
    }

    suspend fun randomCached(context: Context): ChessPuzzle? = withContext(Dispatchers.IO) {
        val dao = AppDatabase.getDatabase(context).puzzleDao()
        if (dao.count() == 0) ensureCache(context, 12)
        dao.random()?.toChessPuzzle()
    }

    suspend fun nextCached(context: Context, afterId: String?): ChessPuzzle? = withContext(Dispatchers.IO) {
        val dao = AppDatabase.getDatabase(context).puzzleDao()
        if (dao.count() == 0) ensureCache(context, 12)
        val all = dao.allIds()
        if (all.isEmpty()) return@withContext null
        if (afterId == null) return@withContext dao.byId(all.first())?.toChessPuzzle()
        val idx = all.indexOf(afterId)
        val nextId = all.getOrElse(if (idx < 0) 0 else idx + 1) { all.first() }
        dao.byId(nextId)?.toChessPuzzle()
    }

    private fun fetchDaily(): ChessPuzzle? = fetchUrl("https://lichess.org/api/puzzle/daily")

    private fun fetchNext(angle: String): ChessPuzzle? =
        fetchUrl("https://lichess.org/api/puzzle/next?angle=${angle}")

    private fun fetchUrl(urlStr: String): ChessPuzzle? {
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "N64Speedchess-Android/2.2")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            parsePuzzleJson(body)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Lichess puzzle JSON shape:
     * { "game": { "pgn": "..." }, "puzzle": { "id", "rating", "solution": [...], "themes": [...], "initialPly": N } }
     */
    fun parsePuzzleJson(body: String): ChessPuzzle? {
        return try {
            val root = JSONObject(body)
            val puzzle = root.getJSONObject("puzzle")
            val game = root.optJSONObject("game")
            val id = puzzle.getString("id")
            val rating = puzzle.optInt("rating", 1500)
            val themesArr = puzzle.optJSONArray("themes")
            val theme = buildString {
                append("Lichess · $rating")
                if (themesArr != null && themesArr.length() > 0) {
                    append(" · ")
                    append((0 until minOf(3, themesArr.length())).joinToString(", ") { themesArr.getString(it) })
                }
            }
            val sol = mutableListOf<String>()
            val solArr = puzzle.optJSONArray("solution")
            if (solArr != null) for (i in 0 until solArr.length()) sol.add(solArr.getString(i))

            val initialPly = puzzle.optInt("initialPly", 0)
            val pgn = game?.optString("pgn").orEmpty()
            val fen = fenFromPgn(pgn, initialPly) ?: return null

            val isMate = themesArr?.let { arr ->
                (0 until arr.length()).any { arr.getString(it).contains("mate", ignoreCase = true) }
            } ?: false

            ChessPuzzle(
                id = "lichess-$id",
                fen = fen,
                theme = theme,
                goal = if (isMate) PuzzleGoal.MATE else PuzzleGoal.WIN_MATERIAL,
                mateIn = when {
                    themesArr?.let { a -> (0 until a.length()).any { a.getString(it) == "mateIn1" } } == true -> 1
                    themesArr?.let { a -> (0 until a.length()).any { a.getString(it) == "mateIn2" } } == true -> 2
                    themesArr?.let { a -> (0 until a.length()).any { a.getString(it) == "mateIn3" } } == true -> 3
                    isMate -> 2
                    else -> 1
                },
                accept = sol
            )
        } catch (_: Exception) {
            null
        }
    }

    /** Replay PGN SANs up to [initialPly] half-moves and return FEN. */
    private fun fenFromPgn(pgn: String, initialPly: Int): String? {
        if (pgn.isBlank()) return null
        val ctrl = ChessBoardController(GameVariant.STANDARD)
        // strip tags
        var body = pgn.replace(Regex("""\[[^\]]*\]"""), " ")
        body = body.replace(Regex("""\{[^}]*\}"""), " ")
        body = body.replace(Regex("""\d+\.+"""), " ")
        body = body.replace(Regex("""[!?+#]+"""), "")
        val tokens = body.trim().split(Regex("\\s+")).filter {
            it.isNotBlank() && it !in setOf("1-0", "0-1", "1/2-1/2", "*")
        }
        var ply = 0
        for (san in tokens) {
            if (ply >= initialPly) break
            if (!ctrl.applySanMove(san)) break
            ply++
        }
        return ctrl.toFen()
    }

    private fun ChessPuzzle.toEntity() = CachedPuzzleEntity(
        id = id,
        fen = fen,
        theme = theme,
        goal = goal.name,
        mateIn = mateIn,
        acceptCsv = accept.joinToString(","),
        source = "lichess",
        updatedAt = System.currentTimeMillis()
    )

    private fun CachedPuzzleEntity.toChessPuzzle() = ChessPuzzle(
        id = id,
        fen = fen,
        theme = theme,
        goal = runCatching { PuzzleGoal.valueOf(goal) }.getOrDefault(PuzzleGoal.WIN_MATERIAL),
        mateIn = mateIn,
        accept = if (acceptCsv.isBlank()) emptyList() else acceptCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    )
}

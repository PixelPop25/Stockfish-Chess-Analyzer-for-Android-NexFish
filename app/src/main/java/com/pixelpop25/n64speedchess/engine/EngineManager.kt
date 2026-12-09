package com.pixelpop25.n64speedchess.engine

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import androidx.documentfile.provider.DocumentFile
import com.pixelpop25.n64speedchess.chess.ChessBoardController
import com.pixelpop25.n64speedchess.chess.GameResult
import com.pixelpop25.n64speedchess.chess.PieceColor
import com.pixelpop25.n64speedchess.chess.SimpleEngine
import com.pixelpop25.n64speedchess.chess.VariantEngine
import com.pixelpop25.n64speedchess.data.AnalysisDao
import com.pixelpop25.n64speedchess.data.AnalyzedPositionEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

enum class EngineMode { AUTO, OFFLINE_ONLY, ONLINE_ONLY }

data class EngineStatus(
    val label: String,
    val offlineReady: Boolean,
    val offlineName: String?,
    val mode: EngineMode,
    val message: String = ""
)

/**
 * One place for every engine the app can use. AUTO uses bundled Stockfish 19, OFFLINE_ONLY uses the
 * user-selected local engine, and ONLINE_ONLY uses the online APIs. Custom-rule variants always use
 * the built-in rules-aware engine, because neither online nor standard UCI engines understand their rules.
 *
 * All analysis functions are cancellable suspend functions and return an [EngineEval] stamped with
 * the position it belongs to, so a late answer for an old board can never be shown for a new one.
 * Callers must pass a position snapshot they own ([ChessBoardController.copyForSearch]).
 */
class EngineManager(private val context: Context, private val dao: AnalysisDao) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences("engine_prefs", Context.MODE_PRIVATE)
    private val memory = LruCache<String, EngineEval>(24000)

    private val _status = MutableStateFlow(EngineStatus("Starting…", false, null, EngineMode.AUTO))
    val status: StateFlow<EngineStatus> = _status

    @Volatile private var mode: EngineMode = runCatching {
        EngineMode.valueOf(prefs.getString("mode", EngineMode.AUTO.name) ?: EngineMode.AUTO.name)
    }.getOrDefault(EngineMode.AUTO)

    private var uci: UciEngine? = null
    private val uciStartMutex = Mutex()
    private var onlineFailures = 0
    @Volatile private var onlineBackoffUntil = 0L

    private val installedDir: File get() = File(context.filesDir, "uci_engine").apply { if (!exists()) mkdirs() }
    private val installedBin: File get() = File(installedDir, "engine_bin")
    private val bundledBin: File get() = File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")

    init {
        publish("")
        if (mode != EngineMode.ONLINE_ONLY) scope.launch { ensureOffline() }
    }

    // ------------------------------------------------------------------ status / settings

    fun setMode(m: EngineMode) {
        mode = m
        prefs.edit().putString("mode", m.name).apply()
        uci?.quit()
        uci = null
        publish("")
        if (m != EngineMode.ONLINE_ONLY) scope.launch { ensureOffline() }
    }

    fun currentMode(): EngineMode = mode

    private fun publish(message: String) {
        val off = uci?.takeIf { it.alive() }
        val name = off?.name
        val label = when {
            mode == EngineMode.ONLINE_ONLY -> "Online Stockfish"
            off != null && mode == EngineMode.OFFLINE_ONLY -> "$name (selected folder)"
            off != null -> "$name (bundled)"
            mode == EngineMode.OFFLINE_ONLY -> "Selected offline engine unavailable"
            else -> "Bundled Stockfish 19 unavailable"
        }
        _status.value = EngineStatus(label, off != null, name, mode, message)
    }

    private fun online(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    // ------------------------------------------------------------------ cache

    private suspend fun cached(key: String, depth: Int, multiPv: Int): EngineEval? {
        memory.get(key)?.let { if (it.depth >= depth && it.multiPv >= multiPv) return it }
        val row = withContext(Dispatchers.IO) { runCatching { dao.find(key) }.getOrNull() } ?: return null
        if (row.depth < depth || row.multiPv < multiPv) return null
        val lines = EngineEval.parseLines(row.linesData)
        if (lines.isEmpty()) return null
        val e = EngineEval(key, row.scoreCp, row.mateIn, lines, row.depth, row.source, row.multiPv)
        memory.put(key, e)
        return e
    }

    private suspend fun store(fen: String, variant: String, e: EngineEval) {
        val old = memory.get(e.positionKey)
        if (old != null && (old.depth > e.depth || (old.depth == e.depth && old.multiPv >= e.multiPv))) return
        memory.put(e.positionKey, e)
        withContext(NonCancellable + Dispatchers.IO) {
            runCatching {
                dao.put(
                    AnalyzedPositionEntity(
                        positionKey = e.positionKey, fen = fen, variant = variant,
                        bestMove = e.bestMove, scoreCp = e.scoreCp, mateIn = e.mateIn,
                        pvLine = e.pv.joinToString(" "), linesData = e.serializeLines(),
                        depth = e.depth, multiPv = e.multiPv, source = e.source,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    suspend fun cachedCount(): Int = withContext(Dispatchers.IO) { runCatching { dao.count() }.getOrDefault(0) }

    suspend fun clearCache() {
        memory.clear()
        withContext(Dispatchers.IO) { runCatching { dao.clear() } }
    }

    // ------------------------------------------------------------------ public API

    /** Looks only at the caches; never starts a search. */
    suspend fun peek(pos: ChessBoardController, depth: Int = 1, multiPv: Int = 1): EngineEval? =
        cached(EngineEval.keyFor(pos.variant, pos.positionKey()), depth, multiPv)

    /**
     * Evaluates [pos] (White-POV scores). Cancels cleanly: if the caller's coroutine is cancelled the
     * running search is stopped and no result is produced.
     */
    suspend fun analyze(
        pos: ChessBoardController,
        depth: Int = 12,
        multiPv: Int = 3,
        useCache: Boolean = true,
        allowOnline: Boolean = true
    ): EngineEval {
        val key = EngineEval.keyFor(pos.variant, pos.positionKey())
        val legal = pos.generateLegal()
        pos.terminalResult(legal)?.let { return terminal(key, it) }
        if (useCache) cached(key, depth, multiPv)?.let { return it.copy(fromCache = true) }

        val fen = pos.toFen()
        val whiteToMove = pos.activeColor == PieceColor.WHITE
        val mpv = multiPv.coerceIn(1, maxOf(1, legal.size))

        var result: EngineEval? = null
        if (pos.variant.standardRules) {
            if (mode != EngineMode.ONLINE_ONLY) {
                val eng = ensureOffline()
                if (eng != null) {
                    result = eng.search(
                        fen, whiteToMove, "go depth ${depth.coerceIn(1, 24)} movetime ${analysisCapMs(depth)}",
                        mpv, emptyList(), 20_000, key, "Stockfish (offline)"
                    )
                }
            }
            if (result == null && mode == EngineMode.ONLINE_ONLY && allowOnline) {
                result = onlineAnalyze(pos, fen, key, depth.coerceIn(1, 15))
            }
        }
        if (result == null && mode == EngineMode.ONLINE_ONLY && pos.variant.standardRules) {
            val message = "Online engine unavailable. Check your connection or select Auto/Offline in Settings."
            publish(message)
            throw IllegalStateException(message)
        }
        val finalResult: EngineEval = result ?: builtInAnalyze(pos, key, depth, mpv)
        store(fen, pos.variant.name, finalResult)
        return finalResult
    }

    /** Engine move for playing at roughly [elo]. Returns UCI or null if the game is over. */
    suspend fun chooseMove(pos: ChessBoardController, elo: Int, timeMs: Long): String? {
        val legal = pos.generateLegal()
        if (legal.isEmpty() || pos.terminalResult(legal) != null) return null
        if (legal.size == 1) return legal[0].uci()
        val key = EngineEval.keyFor(pos.variant, pos.positionKey())
        val fen = pos.toFen()
        val whiteToMove = pos.activeColor == PieceColor.WHITE

        if (pos.variant.standardRules) {
            // full-strength play may reuse a deep cached answer for an instant reply
            if (elo >= 2300) {
                val c = cached(key, 12, 1)
                val mv = c?.bestMove
                if (mv != null && pos.isLegalUci(mv)) return mv
            }
            if (mode != EngineMode.ONLINE_ONLY) {
                val eng = ensureOffline()
                if (eng != null) {
                    val e = eng.search(
                        fen, whiteToMove, "go movetime ${timeMs.coerceIn(100, 30_000)}", 1,
                        eloOptions(elo), timeMs + 6_000, key, "Stockfish (offline)"
                    )
                    val mv = e?.bestMove
                    if (mv != null && pos.isLegalUci(mv)) return mv
                }
            }
            if (mode == EngineMode.ONLINE_ONLY) {
                val d = when {
                    elo < 1000 -> 1
                    elo < 1300 -> 3
                    elo < 1600 -> 6
                    elo < 1900 -> 9
                    elo < 2300 -> 12
                    else -> 15
                }
                val e = onlineAnalyze(pos, fen, key, d)
                val mv = e?.bestMove
                if (mv != null && pos.isLegalUci(mv)) return mv
            }
            if (mode == EngineMode.ONLINE_ONLY) {
                publish("Online engine unavailable. Check your connection or select Auto/Offline in Settings.")
                return null
            }
        }
        return withContext(Dispatchers.Default) {
            val ctx = coroutineContext
            if (pos.variant.standardRules)
                SimpleEngine.chooseMove(pos, elo, timeMs.coerceIn(150, 5_000), shouldStop = { !ctx.isActive })
            else
                VariantEngine.chooseMove(pos, elo, timeMs.coerceIn(200, 5_000), shouldStop = { !ctx.isActive })
        }
    }

    private fun analysisCapMs(depth: Int): Long = when {
        depth <= 8 -> 350
        depth <= 12 -> 700
        depth <= 16 -> 1200
        else -> 2000
    }

    private fun terminal(key: String, r: GameResult): EngineEval {
        val cp = when (r.winner) {
            PieceColor.WHITE -> 10_000
            PieceColor.BLACK -> -10_000
            null -> 0
        }
        val mate = if (r.kind == GameResult.Kind.CHECKMATE) 0 else null
        return EngineEval(key, cp, mate, emptyList(), 0, "Rules", 1)
    }

    // ------------------------------------------------------------------ built-in engine

    private suspend fun builtInAnalyze(pos: ChessBoardController, key: String, depth: Int, mpv: Int): EngineEval =
        withContext(Dispatchers.Default) {
            val ctx = coroutineContext
            val res = if (pos.variant.standardRules) {
                val d = depth.coerceIn(2, 8)
                SimpleEngine.search(pos, d, 1_200, mpv, shouldStop = { !ctx.isActive })
            } else {
                // Dedicated offline variant search (no Stockfish) — legal under house rules
                VariantEngine.analyze(pos, depth, mpv, 1_400, shouldStop = { !ctx.isActive })
            }
            val src = if (pos.variant.standardRules) "Built-in engine" else "Variant · ${VariantEngine.profile(pos.variant).label}"
            val lines = res.lines.map { EngineLine(it.uci, it.scoreCp, it.mateIn, it.pv) }
            val best = lines.firstOrNull()
            EngineEval(key, best?.scoreCp ?: 0, best?.mateIn, lines, res.depth, src, mpv)
        }

    // ------------------------------------------------------------------ online engines

    private suspend fun onlineAnalyze(pos: ChessBoardController, fen: String, key: String, depth: Int): EngineEval? {
        if (System.currentTimeMillis() < onlineBackoffUntil) return null
        if (!online()) return null
        val r = withContext(Dispatchers.IO) { queryStockfishOnline(fen, depth) ?: queryChessApi(fen, depth) }
        if (r == null) {
            onlineFailures++
            if (onlineFailures >= 2) onlineBackoffUntil = System.currentTimeMillis() + 60_000
            return null
        }
        onlineFailures = 0
        publish("")
        var cp = r.cp
        var mate = r.mate
        // Safety net: if an API reported from the other side's point of view, a huge material
        // imbalance would disagree with the score. Flip in that (rare) case.
        val material = SimpleEngine.evalWhite(pos)
        val disagree = abs(material) >= 600 && abs(cp) >= 300 && (material > 0) != (cp > 0) && mate == null
        if (disagree) cp = -cp
        if (mate != null && abs(material) >= 600 && (material > 0) != (mate > 0)) mate = -mate

        val line = EngineLine(r.best, cp, mate, r.pv.ifEmpty { listOf(r.best) })
        return EngineEval(key, cp, mate, listOf(line), r.depth, r.source, 1)
    }

    private class OnlineResult(
        val best: String, val cp: Int, val mate: Int?, val pv: List<String>, val depth: Int, val source: String
    )

    private val moveRegex = Regex("[a-h][1-8][a-h][1-8][qrbn]?")

    private fun httpGet(url: String): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 5000
            conn.readTimeout = 9000
            conn.setRequestProperty("User-Agent", "N64Speedchess-Android/2.0")
            if (conn.responseCode in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else null
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun queryStockfishOnline(fen: String, depth: Int): OnlineResult? {
        val body = httpGet(
            "https://stockfish.online/api/s/v2.php?fen=${URLEncoder.encode(fen, "UTF-8")}&depth=${depth.coerceIn(1, 15)}"
        ) ?: return null
        return try {
            val j = JSONObject(body)
            if (!j.optBoolean("success", false)) return null
            val tokens = j.optString("bestmove", "").trim().split(Regex("\\s+"))
            val best = (if (tokens.firstOrNull() == "bestmove") tokens.getOrNull(1) else tokens.firstOrNull()).orEmpty()
            if (!moveRegex.matches(best)) return null
            val cont = j.optString("continuation", "").trim().split(Regex("\\s+")).filter { moveRegex.matches(it) }
            val mate = if (j.isNull("mate")) null else j.optString("mate", "").toIntOrNull()
            val cp = if (j.isNull("evaluation")) 0 else (j.optDouble("evaluation", 0.0) * 100.0).toInt()
            val score = if (mate != null && mate != 0) (if (mate > 0) 10_000 else -10_000) else cp
            OnlineResult(best, score, mate?.takeIf { it != 0 }, if (cont.firstOrNull() == best) cont else listOf(best) + cont, depth, "Online Stockfish")
        } catch (_: Exception) {
            null
        }
    }

    private fun queryChessApi(fen: String, depth: Int): OnlineResult? {
        val conn = URL("https://chess-api.com/v1").openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 5000
            conn.readTimeout = 9000
            conn.setRequestProperty("Content-Type", "application/json")
            val payload = JSONObject().apply { put("fen", fen); put("depth", depth.coerceIn(1, 14)) }.toString()
            conn.outputStream.use { it.write(payload.toByteArray()) }
            if (conn.responseCode !in 200..299) return null
            val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val move = j.optString("move", "")
            if (!moveRegex.matches(move)) return null
            val mate = if (j.isNull("mate")) null else j.optString("mate", "").toIntOrNull()
            val cp = (j.optDouble("eval", 0.0) * 100.0).toInt()
            val arr = j.optJSONArray("continuationArr")
            val pv = ArrayList<String>()
            if (arr != null) for (i in 0 until arr.length()) pv.add(arr.optString(i))
            val score = if (mate != null && mate != 0) (if (mate > 0) 10_000 else -10_000) else cp
            OnlineResult(move, score, mate?.takeIf { it != 0 }, if (pv.firstOrNull() == move) pv else listOf(move) + pv, j.optInt("depth", depth), "Online Chess-API")
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    // ------------------------------------------------------------------ local Stockfish (UCI)

    private fun eloOptions(elo: Int): List<String> = when {
        elo >= 3000 -> listOf("setoption name UCI_LimitStrength value false", "setoption name Skill Level value 20")
        elo >= 1320 -> listOf("setoption name UCI_LimitStrength value true", "setoption name UCI_Elo value ${elo.coerceAtMost(3190)}")
        else -> listOf("setoption name UCI_LimitStrength value false", "setoption name Skill Level value ${((elo - 600) / 140).coerceIn(0, 4)}")
    }

    private val fullStrength = listOf("setoption name UCI_LimitStrength value false", "setoption name Skill Level value 20")

    private fun offlineBinary(): File? = when (mode) {
        EngineMode.AUTO -> bundledBin.takeIf { it.exists() && it.length() > 100_000 }
        EngineMode.OFFLINE_ONLY -> installedBin.takeIf { it.exists() && it.length() > 100_000 }
        EngineMode.ONLINE_ONLY -> null
    }

    /** Starts (or returns) the local engine; null if none is installed or it will not run. */
    private suspend fun ensureOffline(): UciEngine? = uciStartMutex.withLock {
        val running = uci
        if (running != null && running.alive()) return@withLock running
        val bin = offlineBinary()
        if (bin == null) { publish(""); return@withLock null }
        if (!bin.canExecute()) bin.setExecutable(true, true)
        val e = UciEngine(bin, if (bin == installedBin) installedDir else null)
        val err = e.start()
        if (err != null) {
            publish("Local engine failed: $err")
            return@withLock null
        }
        uci = e
        publish("")
        e
    }

    private inner class UciEngine(val bin: File, val dir: File?) {
        private var proc: Process? = null
        private var writer: BufferedWriter? = null
        private val lines = Channel<String>(Channel.UNLIMITED)
        private val mutex = Mutex()
        var name: String = "Stockfish"
        private var limited = false

        fun alive(): Boolean = proc?.isAlive == true

        suspend fun start(): String? {
            try {
                val pb = ProcessBuilder(bin.absolutePath)
                if (dir != null) pb.directory(dir)
                pb.redirectErrorStream(true)
                val p = pb.start()
                proc = p
                writer = BufferedWriter(OutputStreamWriter(p.outputStream))
                scope.launch {
                    try {
                        InputStreamReader(p.inputStream).buffered().forEachLine { lines.trySend(it) }
                    } catch (_: Exception) { }
                    lines.close()
                }
            } catch (ex: Exception) {
                val m = ex.message ?: "cannot start"
                return if ("error=13" in m || "Permission denied" in m) "Android blocked running the engine" else m
            }
            send("uci")
            val ok = withTimeoutOrNull(8_000) {
                var found = false
                while (!found) {
                    val l = lines.receiveCatching().getOrNull() ?: break
                    if (l.startsWith("id name ")) name = l.removePrefix("id name ").trim().split(" ").take(2).joinToString(" ")
                    if (l == "uciok") found = true
                }
                found
            } ?: false
            if (!ok) { quit(); return "engine did not answer" }
            val cores = Runtime.getRuntime().availableProcessors()
            send("setoption name Threads value ${(cores).coerceIn(2, 8)}")
            send("setoption name Hash value 256")
            send("isready")
            if (!waitFor("readyok", 8_000)) { quit(); return "engine not ready" }
            return null
        }

        private fun send(cmd: String) {
            try { writer?.write(cmd); writer?.write("\n"); writer?.flush() } catch (_: Exception) { }
        }

        private suspend fun waitFor(prefix: String, timeoutMs: Long): Boolean =
            withTimeoutOrNull(timeoutMs) {
                var found = false
                while (!found) {
                    val l = lines.receiveCatching().getOrNull() ?: break
                    if (l.startsWith(prefix)) found = true
                }
                found
            } ?: false

        suspend fun search(
            fen: String, whiteToMove: Boolean, go: String, multiPv: Int, options: List<String>,
            hardTimeoutMs: Long, key: String, source: String
        ): EngineEval? = mutex.withLock {
            if (!alive()) return@withLock null
            while (lines.tryReceive().isSuccess) { /* drop stale output from an earlier search */ }
            if (options.isNotEmpty()) {
                options.forEach { send(it) }
                limited = true
            } else if (limited) {
                fullStrength.forEach { send(it) }
                limited = false
            }
            send("setoption name MultiPV value $multiPv")
            send("position fen $fen")
            send(go)
            val acc = UciParser.Accumulator(whiteToMove)
            try {
                val finished = withTimeoutOrNull(hardTimeoutMs) {
                    var done = false
                    while (!done) {
                        val l = lines.receiveCatching().getOrNull() ?: break
                        acc.feed(l)
                        if (l.startsWith("bestmove")) done = true
                    }
                    done
                } ?: false
                if (!finished) {
                    send("stop")
                    waitFor("bestmove", 2_000)
                    if (acc.bestMove == null && !alive()) return@withLock null
                }
            } catch (ce: CancellationException) {
                withContext(NonCancellable) {
                    send("stop")
                    waitFor("bestmove", 2_000)
                }
                throw ce
            }
            acc.toEval(key, source, multiPv)
        }

        fun quit() {
            send("quit")
            try { proc?.destroy() } catch (_: Exception) { }
            proc = null
            writer = null
        }
    }

    // ------------------------------------------------------------------ installing an external engine

    private class Candidate(val doc: DocumentFile, val score: Int)

    /** Copies an Android ARM64 Stockfish (and optional .nnue files) from a folder the person picks. */
    suspend fun installFromFolder(treeUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            try {
                context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
            val root = DocumentFile.fromTreeUri(context, treeUri)
                ?: return@withContext Result.failure(Exception("Cannot open that folder"))
            val all = ArrayList<DocumentFile>()
            collectFiles(root, 0, all)
            val nnues = all.filter { it.name?.endsWith(".nnue", ignoreCase = true) == true }
            val machines = deviceMachines()
            val candidates = ArrayList<Candidate>()
            var wrongArch: String? = null
            for (f in all) {
                val n = f.name ?: continue
                val lower = n.lowercase()
                if (f.length() < 100_000) continue
                if (lower.endsWith(".nnue") || lower.endsWith(".txt") || lower.endsWith(".md") ||
                    lower.endsWith(".zip") || lower.endsWith(".apk") || lower.endsWith(".tar")
                ) continue
                val machine = readElfMachine(f.uri) ?: continue
                if (machine !in machines) { wrongArch = n; continue }
                var score = 0
                if ("stockfish" in lower) score += 10
                if ("dotprod" in lower) score -= 3
                if ("armv8" in lower || "arm64" in lower) score += 1
                candidates.add(Candidate(f, score))
            }
            if (candidates.isEmpty()) {
                val hint = if (wrongArch != null) "Found '$wrongArch' but it is built for a different CPU. Use the arm64 (armv8) Android build."
                else "No engine executable found in that folder."
                return@withContext Result.failure(Exception(hint))
            }
            if (mode == EngineMode.OFFLINE_ONLY) {
                uci?.quit()
                uci = null
            }
            installedDir.listFiles()?.forEach { it.delete() }
            for (n in nnues) copyDoc(n, File(installedDir, n.name ?: "net.nnue"))
            var lastError = "Engine did not respond"
            for (c in candidates.sortedByDescending { it.score }) {
                copyDoc(c.doc, installedBin)
                installedBin.setExecutable(true, true)
                val e = UciEngine(installedBin, installedDir)
                val err = e.start()
                if (err == null) {
                    if (mode == EngineMode.OFFLINE_ONLY) uci = e else e.quit()
                    publish("")
                    return@withContext Result.success("${e.name} installed (${c.doc.name})")
                }
                lastError = "${c.doc.name}: $err"
                e.quit()
            }
            publish("")
            Result.failure(Exception(lastError))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun collectFiles(dir: DocumentFile, depth: Int, out: MutableList<DocumentFile>) {
        for (child in dir.listFiles()) {
            if (child.isDirectory) { if (depth < 2) collectFiles(child, depth + 1, out) }
            else if (child.isFile) out.add(child)
        }
    }

    private fun copyDoc(src: DocumentFile, dest: File) {
        context.contentResolver.openInputStream(src.uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
        } ?: throw IllegalStateException("Cannot read ${src.name}")
    }

    private fun readElfMachine(uri: Uri): Int? = try {
        context.contentResolver.openInputStream(uri)?.use { s ->
            val h = ByteArray(20)
            var n = 0
            while (n < 20) { val r = s.read(h, n, 20 - n); if (r < 0) break; n += r }
            if (n == 20 && h[0] == 0x7F.toByte() && h[1] == 'E'.code.toByte() && h[2] == 'L'.code.toByte() && h[3] == 'F'.code.toByte())
                (h[18].toInt() and 0xFF) or ((h[19].toInt() and 0xFF) shl 8) else null
        }
    } catch (_: Exception) { null }

    private fun deviceMachines(): Set<Int> {
        val s = HashSet<Int>()
        for (abi in Build.SUPPORTED_ABIS) when (abi) {
            "arm64-v8a" -> s.add(183)
            "armeabi-v7a", "armeabi" -> s.add(40)
            "x86_64" -> s.add(62)
            "x86" -> s.add(3)
        }
        return s
    }

    fun close() {
        uci?.quit()
        uci = null
    }
}

package com.pixelpop25.n64speedchess.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class EngineEval(
    val depth: Int = 0,
    val scoreCp: Int = 0,
    val mateIn: Int? = null,
    val bestMove: String = "",
    val pvLine: List<String> = emptyList(),
    /** MultiPV lines: "1. e2e4 (+0.32)" style strings for the UI */
    val multipvLines: List<String> = emptyList(),
    val sourceLabel: String = "Online Stockfish",
    /** Human-readable insight, e.g. "Mate in 4" or "White is clearly better" */
    val insight: String = ""
) {
    companion object {
        fun buildInsight(scoreCp: Int, mateIn: Int?, bestMove: String): String {
            return when {
                mateIn != null && mateIn > 0 -> "Mate in $mateIn"
                mateIn != null && mateIn < 0 -> "Mate in ${-mateIn} (against you)"
                mateIn != null && mateIn == 0 -> "Checkmate"
                scoreCp >= 500 -> "Winning advantage"
                scoreCp >= 200 -> "Clear advantage"
                scoreCp >= 80 -> "Slight edge"
                scoreCp <= -500 -> "Losing position"
                scoreCp <= -200 -> "Clear disadvantage"
                scoreCp <= -80 -> "Slightly worse"
                bestMove.isNotBlank() -> "Equal — best is $bestMove"
                else -> ""
            }
        }
    }
}

enum class EngineBackendMode {
    AUTO_ONLINE_FIRST,
    FORCE_OFFLINE_UCI
}

/**
 * Supports both an offline UCI engine loaded via Storage Access Framework folder selection
 * AND a default Online Stockfish API fallback when no offline engine is loaded (or in auto mode).
 */
class EngineManager(private val context: Context) {

    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var readerJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val writeDispatcher = Dispatchers.IO.limitedParallelism(1)

    private val prefs = context.getSharedPreferences("engine_prefs", Context.MODE_PRIVATE)

    private val _backendMode = MutableStateFlow(EngineBackendMode.AUTO_ONLINE_FIRST)
    val backendMode: StateFlow<EngineBackendMode> = _backendMode

    private val _isEngineReady = MutableStateFlow(true)
    val isEngineReady: StateFlow<Boolean> = _isEngineReady

    private val _engineName = MutableStateFlow("Online Stockfish API (Default)")
    val engineName: StateFlow<String> = _engineName

    private val _currentEval = MutableStateFlow(EngineEval(sourceLabel = "Online Stockfish"))
    val currentEval: StateFlow<EngineEval> = _currentEval

    private var currentEloTarget: Int = 1500
    private var onlineJob: Job? = null
    /** Bumped on every new search so late network responses cannot overwrite a newer board. */
    private val searchGeneration = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var expectedFen: String = ""

    private val memoryCache = object : LinkedHashMap<String, EngineEval>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, EngineEval>?): Boolean = size > 48
    }

    fun cachedEval(fen: String): EngineEval? = synchronized(memoryCache) { memoryCache[fen] }

    private fun publishEval(fen: String, gen: Int, eval: EngineEval) {
        if (gen != searchGeneration.get()) return
        if (expectedFen.isNotBlank() && fen != expectedFen) return
        val prev = _currentEval.value
        // Avoid UI thrash: ignore shallower/equal-depth spam for the same best move
        if (prev.bestMove == eval.bestMove &&
            prev.scoreCp == eval.scoreCp &&
            prev.mateIn == eval.mateIn &&
            eval.depth < prev.depth
        ) return
        _currentEval.value = eval
        synchronized(memoryCache) { memoryCache[fen] = eval }
    }

    private val engineDir: File
        get() = File(context.filesDir, "uci_engine").apply { if (!exists()) mkdirs() }

    private val engineBin: File get() = File(engineDir, "engine_bin")

    init {
        if (engineBin.exists()) {
            val savedLabel = prefs.getString("engine_label", "Installed Offline UCI Engine") ?: "Installed Offline UCI Engine"
            _engineName.value = savedLabel
            scope.launch {
                val err = startOfflineEngine()
                if (err != null) {
                    _engineName.value = "Online Stockfish API (Offline fallback: $err)"
                    _isEngineReady.value = true
                }
            }
        } else {
            _engineName.value = "Online Stockfish API (Default)"
            _isEngineReady.value = true
        }
    }

    fun setBackendMode(mode: EngineBackendMode) {
        _backendMode.value = mode
        when (mode) {
            EngineBackendMode.AUTO_ONLINE_FIRST -> {
                if (!isOfflineProcessRunning()) {
                    _engineName.value = if (engineBin.exists()) {
                        (prefs.getString("engine_label", "Offline UCI") ?: "Offline UCI") + " + Online Stockfish"
                    } else {
                        "Online Stockfish API (Default)"
                    }
                    _isEngineReady.value = true
                }
            }
            EngineBackendMode.FORCE_OFFLINE_UCI -> {
                if (!isOfflineProcessRunning()) {
                    if (engineBin.exists()) {
                        scope.launch { startOfflineEngine() }
                    } else {
                        _isEngineReady.value = false
                        _engineName.value = "Offline UCI Not Loaded"
                    }
                }
            }
        }
    }

    private fun isOfflineProcessRunning(): Boolean = process != null && _isEngineReady.value && process?.isAlive == true

    private class Candidate(val doc: DocumentFile, val machine: Int, val score: Int)

    suspend fun installFromFolder(treeUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            try {
                context.contentResolver.takePersistableUriPermission(
                    treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) { }

            val root = DocumentFile.fromTreeUri(context, treeUri)
                ?: return@withContext Result.failure(Exception("Cannot open that folder"))

            val all = mutableListOf<DocumentFile>()
            collectFiles(root, 0, all)

            val nnues = all.filter { it.name?.endsWith(".nnue", ignoreCase = true) == true }
            val deviceMachines = deviceMachines()

            val candidates = mutableListOf<Candidate>()
            var wrongArch: String? = null
            for (f in all) {
                val name = f.name ?: continue
                val lower = name.lowercase()
                if (f.length() < 100_000) continue
                if (lower.endsWith(".nnue") || lower.endsWith(".txt") || lower.endsWith(".md") ||
                    lower.endsWith(".zip") || lower.endsWith(".apk") || lower.endsWith(".so")
                ) continue
                val machine = readElfMachine(f.uri) ?: continue
                if (machine !in deviceMachines) {
                    wrongArch = name
                    continue
                }
                var score = 0
                if ("stockfish" in lower) score += 10
                if ("dotprod" in lower) score -= 3
                if ("armv8" in lower || "arm64" in lower) score += 1
                candidates += Candidate(f, machine, score)
            }

            if (candidates.isEmpty()) {
                val hint = if (wrongArch != null)
                    "Found '$wrongArch' but it is built for a different CPU. Use the arm64 (armv8) Android build."
                else
                    "No engine executable found in that folder. Pick the folder that contains the Stockfish file."
                return@withContext Result.failure(Exception(hint))
            }

            stopOfflineEngine()

            engineDir.listFiles()?.forEach { it.delete() }
            for (n in nnues) copyDoc(n, File(engineDir, n.name ?: "net.nnue"))

            var lastError = "Engine did not respond"
            for (c in candidates.sortedByDescending { it.score }) {
                copyDoc(c.doc, engineBin)
                if (!engineBin.setExecutable(true, true)) {
                    Runtime.getRuntime().exec(arrayOf("chmod", "755", engineBin.absolutePath)).waitFor()
                }
                val err = startOfflineEngine()
                if (err == null) {
                    val label = "${_engineName.value} (${c.doc.name})"
                    prefs.edit()
                        .putString("tree_uri", treeUri.toString())
                        .putString("engine_label", label)
                        .apply()
                    return@withContext Result.success(
                        label + if (nnues.isNotEmpty()) " + ${nnues.size} NNUE file(s)" else ""
                    )
                }
                lastError = "${c.doc.name}: $err"
                stopOfflineEngine()
            }
            Result.failure(Exception(lastError))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun collectFiles(dir: DocumentFile, depth: Int, out: MutableList<DocumentFile>) {
        for (child in dir.listFiles()) {
            if (child.isDirectory) {
                if (depth < 2) collectFiles(child, depth + 1, out)
            } else if (child.isFile) {
                out += child
            }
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
            while (n < 20) {
                val r = s.read(h, n, 20 - n)
                if (r < 0) break
                n += r
            }
            if (n == 20 && h[0] == 0x7F.toByte() && h[1] == 'E'.code.toByte() &&
                h[2] == 'L'.code.toByte() && h[3] == 'F'.code.toByte()
            ) (h[18].toInt() and 0xFF) or ((h[19].toInt() and 0xFF) shl 8) else null
        }
    } catch (_: Exception) { null }

    private fun deviceMachines(): Set<Int> {
        val s = mutableSetOf<Int>()
        for (abi in Build.SUPPORTED_ABIS) when (abi) {
            "arm64-v8a" -> s += 183
            "armeabi-v7a", "armeabi" -> s += 40
            "x86_64" -> s += 62
            "x86" -> s += 3
        }
        return s
    }

    suspend fun startOfflineEngine(): String? {
        if (!engineBin.exists()) return "No offline engine installed"
        stopOfflineEngine()
        try {
            val pb = ProcessBuilder(engineBin.absolutePath)
            pb.directory(engineDir)
            pb.redirectErrorStream(true)
            val p = pb.start()
            process = p
            writer = BufferedWriter(OutputStreamWriter(p.outputStream))

            readerJob = scope.launch {
                try {
                    val reader = BufferedReader(InputStreamReader(p.inputStream))
                    while (isActive) {
                        val line = reader.readLine() ?: break
                        parseUciLine(line)
                    }
                } catch (_: Exception) { }
                if (process === p) {
                    _isEngineReady.value = (_backendMode.value == EngineBackendMode.AUTO_ONLINE_FIRST)
                }
            }
            sendCommand("uci")
            sendCommand("isready")
            sendCommand("setoption name MultiPV value 5")
            sendCommand("setoption name Threads value 2")
        } catch (e: Exception) {
            _isEngineReady.value = (_backendMode.value == EngineBackendMode.AUTO_ONLINE_FIRST)
            val msg = e.message ?: "unknown error"
            return if ("error=13" in msg || "Permission denied" in msg)
                "Android blocked running the engine ($msg)"
            else msg
        }
        val ok = withTimeoutOrNull(6_000) { _isEngineReady.first { it } }
        return if (ok == true) null else "Offline engine did not answer"
    }

    /**
     * Parse a single line of UCI output from the offline engine process.
     * Handles "uciok", "readyok", "info ...", and "bestmove ...".
     */
    // Accumulator for MultiPV lines during a single search
    private val multipvBuffer = sortedMapOf<Int, String>()
    private var lastSearchDepth = 0

    private fun parseUciLine(line: String) {
        val trimmed = line.trim()
        when {
            trimmed == "uciok" || trimmed == "readyok" -> {
                _isEngineReady.value = true
                val label = prefs.getString("engine_label", "Offline UCI Engine") ?: "Offline UCI Engine"
                _engineName.value = label
            }
            trimmed.startsWith("bestmove") -> {
                val parts = trimmed.split(Regex("\\s+"))
                val move = parts.getOrNull(1)?.takeIf { it != "(none)" }.orEmpty()
                val current = _currentEval.value
                val lines = if (multipvBuffer.isNotEmpty()) multipvBuffer.values.toList() else current.multipvLines
                _currentEval.value = current.copy(
                    bestMove = move.ifBlank { current.bestMove },
                    pvLine = if (current.pvLine.isEmpty() && move.isNotEmpty()) listOf(move) else current.pvLine,
                    multipvLines = lines,
                    insight = EngineEval.buildInsight(current.scoreCp, current.mateIn, move.ifBlank { current.bestMove }),
                    sourceLabel = "Offline UCI"
                )
                multipvBuffer.clear()
            }
            trimmed.startsWith("info") && (" score " in trimmed || " pv " in trimmed) -> {
                var depth = 0
                var scoreCp = 0
                var mateIn: Int? = null
                var multipvIndex = 1
                var pv = emptyList<String>()
                val tokens = trimmed.split(Regex("\\s+"))
                var i = 0
                while (i < tokens.size) {
                    when (tokens[i]) {
                        "depth" -> depth = tokens.getOrNull(i + 1)?.toIntOrNull() ?: depth
                        "multipv" -> multipvIndex = tokens.getOrNull(i + 1)?.toIntOrNull() ?: 1
                        "score" -> {
                            val kind = tokens.getOrNull(i + 1)
                            val value = tokens.getOrNull(i + 2)?.toIntOrNull()
                            if (kind == "cp" && value != null) {
                                scoreCp = value
                                mateIn = null
                            } else if (kind == "mate" && value != null) {
                                mateIn = value
                                scoreCp = if (value > 0) 10000 else -10000
                            }
                        }
                        "pv" -> {
                            pv = tokens.drop(i + 1).filter { it.matches(Regex("[a-h][1-8][a-h][1-8][qrbn]?")) }
                            i = tokens.size
                            continue
                        }
                    }
                    i++
                }
                if (depth > 0) lastSearchDepth = depth
                if (pv.isNotEmpty()) {
                    val scoreLabel = when {
                        mateIn != null -> "M${kotlin.math.abs(mateIn)}"
                        else -> String.format("%+.2f", scoreCp / 100.0)
                    }
                    val lineStr = "$multipvIndex. ${pv.first()}  ($scoreLabel  d$depth)"
                    multipvBuffer[multipvIndex] = lineStr

                    // Primary line (multipv 1) drives the main eval
                    if (multipvIndex == 1) {
                        _currentEval.value = EngineEval(
                            depth = depth,
                            scoreCp = scoreCp,
                            mateIn = mateIn,
                            bestMove = pv.first(),
                            pvLine = pv,
                            multipvLines = multipvBuffer.values.toList(),
                            insight = EngineEval.buildInsight(scoreCp, mateIn, pv.first()),
                            sourceLabel = "Offline UCI"
                        )
                    } else {
                        val cur = _currentEval.value
                        _currentEval.value = cur.copy(multipvLines = multipvBuffer.values.toList())
                    }
                } else if (depth > 0 || scoreCp != 0 || mateIn != null) {
                    val current = _currentEval.value
                    _currentEval.value = current.copy(
                        depth = if (depth > 0) depth else current.depth,
                        scoreCp = scoreCp,
                        mateIn = mateIn,
                        insight = EngineEval.buildInsight(scoreCp, mateIn, current.bestMove),
                        sourceLabel = "Offline UCI"
                    )
                }
            }
        }
    }

    fun sendCommand(cmd: String) {
        val w = writer ?: return
        scope.launch(writeDispatcher) {
            try {
                w.write(cmd)
                w.newLine()
                w.flush()
            } catch (_: Exception) { }
        }
    }

    fun setEloStrength(elo: Int) {
        currentEloTarget = elo.coerceIn(600, 3190)
        if (isOfflineProcessRunning()) {
            if (currentEloTarget >= 1320) {
                sendCommand("setoption name UCI_LimitStrength value true")
                sendCommand("setoption name UCI_Elo value $currentEloTarget")
            } else {
                val skill = ((currentEloTarget - 600) * 10 / 720).coerceIn(0, 9)
                sendCommand("setoption name UCI_LimitStrength value false")
                sendCommand("setoption name Skill Level value $skill")
            }
        }
    }

    fun analyzeFen(fen: String, depth: Int = 12) {
        multipvBuffer.clear()
        expectedFen = fen
        val gen = searchGeneration.incrementAndGet()
        cachedEval(fen)?.let { cached ->
            if (cached.depth >= depth - 2) {
                publishEval(fen, gen, cached)
                return
            }
        }
        if (isOfflineProcessRunning()) {
            sendCommand("stop")
            sendCommand("setoption name MultiPV value 5")
            sendCommand("position fen $fen")
            sendCommand("go depth ${depth.coerceIn(6, 22)}")
            return
        }
        queryOnlineStockfish(fen, depth.coerceIn(4, 15), gen)
    }

    fun requestBestMove(fen: String, moveTimeMs: Int = 800) {
        multipvBuffer.clear()
        expectedFen = fen
        val gen = searchGeneration.incrementAndGet()
        if (isOfflineProcessRunning()) {
            sendCommand("stop")
            sendCommand("setoption name MultiPV value 3")
            sendCommand("position fen $fen")
            sendCommand("go movetime ${moveTimeMs.coerceIn(100, 30_000)}")
            return
        }
        val targetDepth = when {
            currentEloTarget < 1000 -> 4
            currentEloTarget < 1400 -> 7
            currentEloTarget < 1900 -> 10
            else -> 13
        }
        queryOnlineStockfish(fen, targetDepth, gen)
    }

    private fun queryOnlineStockfish(fen: String, depth: Int, gen: Int = searchGeneration.get()) {
        onlineJob?.cancel()
        // Keep previous eval visible until a fresh one arrives (avoids blank flicker)
        onlineJob = scope.launch {
            try {
                val encodedFen = URLEncoder.encode(fen, "UTF-8")
                val urlStr = "https://stockfish.online/api/s/v2.php?fen=$encodedFen&depth=$depth"
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12000
                    readTimeout = 15000
                    setRequestProperty("User-Agent", "N64Speedchess-Android/1.1")
                }

                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    if (json.optBoolean("success", false)) {
                        val rawBest = json.optString("bestmove", "")
                        // stockfish.online returns e.g. "bestmove e2e4 ponder e7e5"
                        val bestMove = rawBest.removePrefix("bestmove ").trim().split(" ").firstOrNull().orEmpty()
                        val continuation = json.optString("continuation", "")
                            .trim().split(" ").filter { it.isNotBlank() }
                        val mateVal = if (!json.isNull("mate")) json.optInt("mate") else null
                        val evalPawns = json.optDouble("evaluation", 0.0)
                        val scoreCp = (evalPawns * 100.0).toInt()
                        val reportedDepth = json.optInt("depth", depth)

                        _isEngineReady.value = true
                        if (gen != searchGeneration.get()) return@launch
                        val pv = if (continuation.isNotEmpty()) continuation else listOfNotNull(bestMove.ifEmpty { null })
                        val scoreLabel = when {
                            mateVal != null -> "M${kotlin.math.abs(mateVal)}"
                            else -> String.format("%+.2f", scoreCp / 100.0)
                        }
                        publishEval(fen, gen, EngineEval(
                            depth = reportedDepth,
                            scoreCp = scoreCp,
                            mateIn = mateVal,
                            bestMove = bestMove,
                            pvLine = pv,
                            multipvLines = if (bestMove.isNotBlank())
                                listOf("1. $bestMove  ($scoreLabel  d$reportedDepth)") +
                                    pv.drop(1).take(4).mapIndexed { i, m -> "${i + 2}. $m" }
                            else emptyList(),
                            insight = EngineEval.buildInsight(scoreCp, mateVal, bestMove),
                            sourceLabel = "Online Stockfish"
                        ))
                        conn.disconnect()
                        return@launch
                    }
                }
                conn.disconnect()
            } catch (_: Exception) { }

            // Fallback REST endpoint if primary returns non-200 or network hiccups
            try {
                val postUrl = URL("https://chess-api.com/v1")
                val conn = (postUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 12000
                    readTimeout = 15000
                    setRequestProperty("Content-Type", "application/json")
                }
                val payload = JSONObject().apply {
                    put("fen", fen)
                    put("depth", depth.coerceAtMost(14))
                }.toString()
                conn.outputStream.use { it.write(payload.toByteArray()) }

                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    val move = json.optString("move", "")
                    val cp = (json.optDouble("eval", 0.0) * 100.0).toInt()
                    val mate = if (!json.isNull("mate")) json.optInt("mate") else null
                    val contJson = json.optJSONArray("continuationArr")
                    val pv = mutableListOf<String>()
                    if (contJson != null) {
                        for (i in 0 until contJson.length()) {
                            pv.add(contJson.optString(i))
                        }
                    }
                    _isEngineReady.value = true
                    if (gen != searchGeneration.get()) return@launch
                    val finalPv = if (pv.isNotEmpty()) pv else listOfNotNull(move.ifEmpty { null })
                    val scoreLabel = when {
                        mate != null -> "M${kotlin.math.abs(mate)}"
                        else -> String.format("%+.2f", cp / 100.0)
                    }
                    val d = json.optInt("depth", depth)
                    publishEval(fen, gen, EngineEval(
                        depth = d,
                        scoreCp = cp,
                        mateIn = mate,
                        bestMove = move,
                        pvLine = finalPv,
                        multipvLines = if (move.isNotBlank())
                            listOf("1. $move  ($scoreLabel  d$d)") +
                                finalPv.drop(1).take(4).mapIndexed { i, m -> "${i + 2}. $m" }
                        else emptyList(),
                        insight = EngineEval.buildInsight(cp, mate, move),
                        sourceLabel = "Online Chess-API"
                    ))
                }
                conn.disconnect()
            } catch (_: Exception) { }
        }
    }

    fun stopOfflineEngine() {
        readerJob?.cancel()
        try {
            writer?.write("quit\n")
            writer?.flush()
        } catch (_: Exception) { }
        try { process?.destroy() } catch (_: Exception) { }
        process = null
        writer = null
        if (_backendMode.value == EngineBackendMode.FORCE_OFFLINE_UCI) {
            _isEngineReady.value = false
        }
    }
}

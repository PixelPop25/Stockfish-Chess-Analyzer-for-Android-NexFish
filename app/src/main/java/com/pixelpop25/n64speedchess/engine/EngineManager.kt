package com.pixelpop25.n64speedchess.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

data class EngineEval(
    val depth: Int = 0,
    val scoreCp: Int = 0,
    val mateIn: Int? = null,
    val bestMove: String = "",
    val pvLine: List<String> = emptyList()
)

class EngineManager(private val context: Context) {

    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var readerJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _isEngineReady = MutableStateFlow(false)
    val isEngineReady: StateFlow<Boolean> = _isEngineReady

    private val _engineName = MutableStateFlow("No Engine Loaded")
    val engineName: StateFlow<String> = _engineName

    private val _currentEval = MutableStateFlow(EngineEval())
    val currentEval: StateFlow<EngineEval> = _currentEval

    private val engineDir: File
        get() = File(context.filesDir, "uci_engine").apply { if (!exists()) mkdirs() }

    init {
        checkExistingEngine()
    }

    private fun checkExistingEngine() {
        val bin = File(engineDir, "chess_engine_bin")
        if (bin.exists() && bin.canExecute()) {
            _engineName.value = "Installed External Engine (${bin.length() / (1024 * 1024)} MB)"
        }
    }

    suspend fun installEngineBinary(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            stopEngine()
            val targetFile = File(engineDir, "chess_engine_bin")
            context.contentResolver.openInputStream(uri)?.use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext Result.failure(Exception("Cannot read selected file"))

            val execOk = targetFile.setExecutable(true, true)
            if (!execOk) {
                Runtime.getRuntime().exec(arrayOf("chmod", "755", targetFile.absolutePath)).waitFor()
            }

            val displayName = getFileName(uri) ?: "Custom UCI Engine"
            _engineName.value = displayName
            startEngine()
            Result.success(displayName)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun installNnueFile(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val fileName = getFileName(uri) ?: "nnue.nnue"
            val targetFile = File(engineDir, fileName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext Result.failure(Exception("Cannot read NNUE file"))

            sendCommand("setoption name EvalFile value ${targetFile.absolutePath}")
            Result.success(fileName)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun startEngine() {
        val bin = File(engineDir, "chess_engine_bin")
        if (!bin.exists()) return

        try {
            stopEngine()
            val pb = ProcessBuilder(bin.absolutePath)
            pb.directory(engineDir)
            pb.redirectErrorStream(true)
            process = pb.start()
            writer = BufferedWriter(OutputStreamWriter(process!!.outputStream))

            readerJob = scope.launch {
                val reader = BufferedReader(InputStreamReader(process!!.inputStream))
                var line: String?
                while (isActive && reader.readLine().also { line = it } != null) {
                    line?.let { parseUciLine(it) }
                }
            }
            sendCommand("uci")
        } catch (e: Exception) {
            e.printStackTrace()
            _isEngineReady.value = false
        }
    }

    fun sendCommand(cmd: String) {
        scope.launch {
            try {
                writer?.apply {
                    write(cmd)
                    newLine()
                    flush()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun setEloStrength(elo: Int) {
        val clamped = elo.coerceIn(600, 3200)
        sendCommand("setoption name UCI_LimitStrength value true")
        sendCommand("setoption name UCI_Elo value $clamped")
    }

    fun analyzeFen(fen: String, depth: Int = 16) {
        sendCommand("stop")
        sendCommand("position fen $fen")
        sendCommand("go depth $depth")
    }

    fun requestBestMove(fen: String, moveTimeMs: Int = 800) {
        sendCommand("stop")
        sendCommand("position fen $fen")
        sendCommand("go movetime $moveTimeMs")
    }

    private fun parseUciLine(line: String) {
        when {
            line.startsWith("id name ") -> {
                _engineName.value = line.removePrefix("id name ").trim()
            }
            line == "uciok" -> {
                sendCommand("isready")
            }
            line == "readyok" -> {
                _isEngineReady.value = true
            }
            line.startsWith("info ") && line.contains(" score ") -> {
                val tokens = line.split(" ")
                var depth = 0
                var cp = 0
                var mate: Int? = null
                val pv = mutableListOf<String>()

                var i = 0
                while (i < tokens.size) {
                    when (tokens[i]) {
                        "depth" -> depth = tokens.getOrNull(i + 1)?.toIntOrNull() ?: depth
                        "cp" -> cp = tokens.getOrNull(i + 1)?.toIntOrNull() ?: cp
                        "mate" -> mate = tokens.getOrNull(i + 1)?.toIntOrNull()
                        "pv" -> {
                            pv.addAll(tokens.subList(i + 1, tokens.size))
                            i = tokens.size
                        }
                    }
                    i++
                }
                if (pv.isNotEmpty()) {
                    _currentEval.value = EngineEval(
                        depth = depth,
                        scoreCp = cp,
                        mateIn = mate,
                        bestMove = pv.first(),
                        pvLine = pv
                    )
                }
            }
            line.startsWith("bestmove ") -> {
                val move = line.split(" ").getOrNull(1) ?: ""
                _currentEval.value = _currentEval.value.copy(bestMove = move)
            }
        }
    }

    fun stopEngine() {
        readerJob?.cancel()
        try {
            writer?.write("quit\n")
            writer?.flush()
            process?.destroy()
        } catch (_: Exception) {}
        process = null
        writer = null
        _isEngineReady.value = false
    }

    private fun getFileName(uri: Uri): String? {
        var result: String? = null
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) result = cursor.getString(idx)
                }
            }
        }
        return result ?: uri.path?.substringAfterLast('/')
    }
}

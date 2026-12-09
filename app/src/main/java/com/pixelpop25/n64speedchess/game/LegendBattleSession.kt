package com.pixelpop25.n64speedchess.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pixelpop25.n64speedchess.chess.ChessBoardController
import com.pixelpop25.n64speedchess.chess.GameVariant
import com.pixelpop25.n64speedchess.chess.LegendBot
import com.pixelpop25.n64speedchess.chess.LegendMoveBook
import com.pixelpop25.n64speedchess.chess.PieceColor
import com.pixelpop25.n64speedchess.engine.EngineManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class LegendBattleSession(
    private val scope: CoroutineScope,
    private val engine: EngineManager
) {
    val controller = ChessBoardController(GameVariant.STANDARD)

    var whiteBot by mutableStateOf(LegendBot.MAGNUS)
    var blackBot by mutableStateOf(LegendBot.KASPAROV)
    var version by mutableIntStateOf(0)
        private set
    var lastFrom by mutableStateOf<Pair<Int, Int>?>(null)
        private set
    var lastTo by mutableStateOf<Pair<Int, Int>?>(null)
        private set
    var running by mutableStateOf(false)
        private set
    var thinking by mutableStateOf(false)
        private set
    var status by mutableStateOf("Choose two legends and start the battle.")
        private set

    private var moveJob: Job? = null
    private var generation = 0

    fun start() {
        if (controller.isGameOver) newGame()
        running = true
        playNext(continueAfter = true)
    }

    fun pause() {
        running = false
        generation++
        moveJob?.cancel()
        moveJob = null
        thinking = false
        status = "Battle paused."
    }

    fun step() {
        if (!running && moveJob?.isActive != true && !controller.isGameOver) {
            playNext(continueAfter = false)
        }
    }

    fun newGame() {
        running = false
        generation++
        moveJob?.cancel()
        moveJob = null
        thinking = false
        controller.resetBoard(GameVariant.STANDARD)
        lastFrom = null
        lastTo = null
        version++
        status = "New battle ready."
    }

    fun close() {
        running = false
        moveJob?.cancel()
    }

    private fun playNext(continueAfter: Boolean) {
        if (moveJob?.isActive == true || controller.isGameOver) return
        val requestGeneration = generation
        moveJob = scope.launch {
            var continueBattle = false
            thinking = true
            try {
                val snapshot = controller.copyForSearch()
                val key = snapshot.positionKey()
                val bot = if (snapshot.activeColor == PieceColor.WHITE) whiteBot else blackBot
                status = "${bot.displayName} is choosing a move…"

                val bookSan = LegendMoveBook.suggestSan(bot, controller.moveHistorySan)
                val bookMove = bookSan?.let { snapshot.findMoveBySan(it) }
                val uci = if (bookMove != null && snapshot.isLegalUci(bookMove.uci())) {
                    bookMove.uci()
                } else {
                    engine.chooseMove(snapshot, bot.strength, 1_000)
                }

                if (generation != requestGeneration || controller.positionKey() != key) return@launch
                val move = uci?.let(controller::findLegalMove)
                if (move == null) {
                    running = false
                    status = "${bot.displayName} could not find a legal move."
                    return@launch
                }
                if (!controller.makeMove(move)) {
                    running = false
                    status = "${bot.displayName} returned a move that is no longer legal."
                    return@launch
                }

                lastFrom = move.fr to move.fc
                lastTo = move.tr to move.tc
                version++
                status = when {
                    controller.winner != null -> "${bot.displayName} wins."
                    controller.isGameOver -> controller.gameOverReason ?: "The battle is a draw."
                    else -> "${bot.displayName} played ${controller.moveHistorySan.lastOrNull().orEmpty()}."
                }
                if (controller.isGameOver) {
                    running = false
                } else {
                    continueBattle = continueAfter && running
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                running = false
                status = "Engine move failed: ${e.message ?: "unknown error"}"
            } finally {
                thinking = false
                if (generation == requestGeneration) moveJob = null
            }

            if (continueBattle && running) {
                delay(400)
                playNext(continueAfter = true)
            }
        }
    }
}

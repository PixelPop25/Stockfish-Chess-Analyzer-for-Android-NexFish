package com.pixelpop25.n64speedchess.review

import com.pixelpop25.n64speedchess.chess.ChessBoardController
import com.pixelpop25.n64speedchess.chess.GameVariant
import com.pixelpop25.n64speedchess.engine.EngineEval
import com.pixelpop25.n64speedchess.engine.EngineManager
import kotlinx.coroutines.delay

/** Replays a finished game position by position through the engine (cache first) and scores it. */
object ReviewRunner {

    suspend fun run(
        engine: EngineManager,
        variant: GameVariant,
        startFen: String,
        ucis: List<String>,
        sans: List<String>,
        depth: Int = 12,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): GameReviewResult {
        val ctl = ChessBoardController(variant, autoInit = false)
        require(ctl.tryLoadFen(startFen)) { "Cannot read the starting position" }
        val fens = ArrayList<String>(ucis.size + 1)
        val evals = ArrayList<EngineEval>(ucis.size + 1)
        val total = ucis.size + 1
        for (i in 0..ucis.size) {
            fens.add(ctl.toFen())
            val e = engine.analyze(ctl.copyForSearch(), depth = depth, multiPv = 2)
            evals.add(e)
            onProgress(i + 1, total)
            // be polite to the free web APIs; local engines and cache hits are not delayed
            if (e.source.startsWith("Online") && !e.fromCache) delay(250)
            if (i < ucis.size) require(ctl.applyUciMove(ucis[i])) { "Move ${i + 1} (${ucis[i]}) is not legal" }
        }
        return GameReviewer.review(variant, fens, ucis, sans, evals)
    }
}

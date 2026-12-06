package com.pixelpop25.n64speedchess.engine

import com.pixelpop25.n64speedchess.chess.GameVariant
import kotlin.math.abs

/**
 * One candidate move from an engine.
 * [scoreCp] and [mateIn] are ALWAYS from White's point of view (positive = good for White);
 * [mateIn] > 0 means White mates in N moves, < 0 means Black mates in N moves.
 */
data class EngineLine(
    val uci: String,
    val scoreCp: Int,
    val mateIn: Int?,
    val pv: List<String>
)

/**
 * Engine verdict for ONE position. [positionKey] identifies the position it belongs to, so the UI can
 * discard it if the board has moved on (this is what stops "ghost" suggestions from a previous position).
 */
data class EngineEval(
    val positionKey: String,
    val scoreCp: Int,
    val mateIn: Int?,
    val lines: List<EngineLine>,
    val depth: Int,
    val source: String,
    val multiPv: Int = lines.size.coerceAtLeast(1),
    val fromCache: Boolean = false
) {
    val best: EngineLine? get() = lines.firstOrNull()
    val bestMove: String get() = best?.uci.orEmpty()
    val pv: List<String> get() = best?.pv.orEmpty()

    fun scoreLabel(): String = EvalText.score(scoreCp, mateIn)
    fun insight(): String = EvalText.insight(scoreCp, mateIn)

    fun serializeLines(): String = lines.joinToString(";") { l ->
        "${l.uci},${l.scoreCp},${l.mateIn ?: "n"},${l.pv.joinToString(" ")}"
    }

    companion object {
        fun keyFor(variant: GameVariant, positionKey: String): String = "${variant.name}|$positionKey"

        fun parseLines(s: String): List<EngineLine> {
            if (s.isBlank()) return emptyList()
            return s.split(";").mapNotNull { part ->
                val f = part.split(",", limit = 4)
                if (f.size < 4) return@mapNotNull null
                val cp = f[1].toIntOrNull() ?: return@mapNotNull null
                EngineLine(f[0], cp, f[2].toIntOrNull(), f[3].split(" ").filter { it.isNotBlank() })
            }
        }

        /** An evaluation with no moves: the position is already decided. */
        fun terminal(positionKey: String, scoreCp: Int, mateIn: Int?): EngineEval =
            EngineEval(positionKey, scoreCp, mateIn, emptyList(), 0, "Rules", multiPv = 1)
    }
}

object EvalText {
    fun score(cp: Int, mate: Int?): String = when {
        mate != null && mate == 0 -> "Mate"
        mate != null -> "M${abs(mate)}"
        else -> String.format(java.util.Locale.US, "%+.2f", cp / 100.0)
    }

    fun insight(cp: Int, mate: Int?): String = when {
        mate != null && mate > 0 -> "White mates in $mate"
        mate != null && mate < 0 -> "Black mates in ${-mate}"
        mate != null -> "Checkmate"
        cp >= 500 -> "White is winning"
        cp >= 200 -> "White is clearly better"
        cp >= 80 -> "White has a slight edge"
        cp <= -500 -> "Black is winning"
        cp <= -200 -> "Black is clearly better"
        cp <= -80 -> "Black has a slight edge"
        else -> "Roughly equal"
    }
}

/** Parses raw UCI `info ...` lines into White-POV [EngineLine]s. */
object UciParser {
    private val moveRegex = Regex("[a-h][1-8][a-h][1-8][qrbnk]?")

    class Info(
        val depth: Int,
        val multiPv: Int,
        val scoreCp: Int,
        val mateIn: Int?,
        val pv: List<String>
    )

    /** [whiteToMove] converts the engine's side-to-move scores into White's point of view. */
    fun parseInfo(line: String, whiteToMove: Boolean): Info? {
        val t = line.trim()
        if (!t.startsWith("info ") || " pv " !in t || " score " !in t) return null
        if (" lowerbound" in t || " upperbound" in t) return null
        val tok = t.split(Regex("\\s+"))
        var depth = 0
        var mpv = 1
        var cp = 0
        var mate: Int? = null
        var pv = emptyList<String>()
        var i = 0
        val sign = if (whiteToMove) 1 else -1
        while (i < tok.size) {
            when (tok[i]) {
                "depth" -> depth = tok.getOrNull(i + 1)?.toIntOrNull() ?: depth
                "multipv" -> mpv = tok.getOrNull(i + 1)?.toIntOrNull() ?: 1
                "score" -> {
                    val kind = tok.getOrNull(i + 1)
                    val v = tok.getOrNull(i + 2)?.toIntOrNull()
                    if (kind == "cp" && v != null) { cp = v * sign; mate = null }
                    else if (kind == "mate" && v != null) {
                        mate = v * sign
                        cp = if (mate > 0) 10_000 else if (mate < 0) -10_000 else 0
                    }
                }
                "pv" -> {
                    pv = tok.drop(i + 1).filter { moveRegex.matches(it) }
                    i = tok.size
                    continue
                }
            }
            i++
        }
        if (pv.isEmpty()) return null
        return Info(depth, mpv, cp, mate, pv)
    }

    /** Collects the deepest info per MultiPV slot during one search. */
    class Accumulator(private val whiteToMove: Boolean) {
        private val best = sortedMapOf<Int, Info>()
        var depth = 0
            private set
        var bestMove: String? = null
            private set

        fun feed(line: String) {
            val t = line.trim()
            if (t.startsWith("bestmove")) {
                bestMove = t.split(Regex("\\s+")).getOrNull(1)?.takeIf { it != "(none)" && it != "0000" }
                return
            }
            val info = parseInfo(t, whiteToMove) ?: return
            val old = best[info.multiPv]
            if (old == null || info.depth >= old.depth) best[info.multiPv] = info
            if (info.multiPv == 1) depth = maxOf(depth, info.depth)
        }

        fun lines(): List<EngineLine> =
            best.values.map { EngineLine(it.pv.first(), it.scoreCp, it.mateIn, it.pv) }

        fun toEval(key: String, source: String, requestedMultiPv: Int): EngineEval? {
            val ls = lines()
            if (ls.isEmpty()) {
                val bm = bestMove ?: return null
                return EngineEval(key, 0, null, listOf(EngineLine(bm, 0, null, listOf(bm))), depth, source, requestedMultiPv)
            }
            // The bestmove token is authoritative for line 1
            val bm = bestMove
            val fixed = if (bm != null && ls[0].uci != bm) {
                listOf(EngineLine(bm, ls[0].scoreCp, ls[0].mateIn, listOf(bm))) + ls.drop(1).filter { it.uci != bm }
            } else ls
            return EngineEval(key, fixed[0].scoreCp, fixed[0].mateIn, fixed, depth, source, requestedMultiPv)
        }
    }
}

/** Small thread-safe LRU for instant (0 ms) repeat lookups. */
class LruCache<K, V>(private val maxSize: Int) {
    private val map = object : LinkedHashMap<K, V>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = size > maxSize
    }

    @Synchronized fun get(key: K): V? = map[key]
    @Synchronized fun put(key: K, value: V) { map[key] = value }
    @Synchronized fun size(): Int = map.size
    @Synchronized fun clear() = map.clear()
}

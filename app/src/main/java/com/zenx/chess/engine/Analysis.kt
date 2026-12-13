package com.zenx.chess.engine

import com.zenx.chess.chess.Move
import com.zenx.chess.chess.Position
import java.util.Locale
import kotlin.math.abs

enum class EngineStatus(val label: String) {
    INITIALIZING("Initializing"), READY("Ready"), THINKING("Thinking"), STOPPED("Stopped"), ERROR("Error")
}

data class Variation(
    val rank: Int, val depth: Int?, val cp: Int?, val mate: Boolean,
    val moves: List<String>, val nps: Long?
) {
    val score get() = when {
        cp == null -> "—"
        mate -> "${if (cp<0) "−" else "+"}M${abs(cp)}"
        else -> String.format(Locale.US,"%+.2f",cp/100.0)
    }

    companion object {
        private val space = Regex("\\s+")
        private val uciMove = Regex("[a-h][1-8][a-h][1-8][qrbn]?")
        fun parse(line: String, white: Boolean): Variation? {
            val parts = line.trim().split(space)
            if (parts.first() != "info" || parts.getOrNull(1)=="string") return null
            val pv = parts.indexOf("pv")
            if (pv < 1) return null
            val moves = parts.drop(pv+1).takeWhile { uciMove.matches(it) }
            if (moves.isEmpty()) return null
            fun field(key: String, offset: Int = 1): String? {
                val i = parts.indexOf(key)
                return if (i in 1 until pv-offset) parts[i+offset] else null
            }
            val rank = field("multipv")?.toIntOrNull() ?: 1
            if (rank !in 1..5) return null
            val kind = field("score")
            val value = if (kind=="cp" || kind=="mate") field("score",2)?.toIntOrNull() else null
            return Variation(rank, field("depth")?.toIntOrNull(), if (white) value else value?.let { -it },
                kind=="mate", moves, field("nps")?.toLongOrNull())
        }
    }
}

data class Analysis(
    val lines: List<Variation> = emptyList(), val best: String? = null,
    val status: EngineStatus = EngineStatus.STOPPED, val error: String? = null,
    val retryNotice: String? = null
) {
    val main get() = lines.firstOrNull { it.rank == 1 }
    val recommendation get() = best ?: main?.moves?.firstOrNull()

    // Resolve against legal moves, not substrings: promotion suffixes are significant.
    fun recommendations(position: Position): List<Pair<Int, Move>> {
        if (status != EngineStatus.THINKING && status != EngineStatus.READY) return emptyList()
        val legal = position.legal.associateBy { it.uci }
        return buildList {
            legal[recommendation]?.let { add(1 to it) }
            for (line in lines) if (line.rank > 1) {
                legal[line.moves.firstOrNull()]?.let { add(line.rank to it) }
            }
        }.distinctBy { it.second }
    }
}

package com.zenx.chess.chess

data class Ply(val move: Move, val san: String, val after: Position)

data class Game(
    val start: Position = Position.parse(),
    val line: List<Ply> = emptyList(),
    val cursor: Int = line.size,
    val declared: String = "*"
) {
    val position get() = line.getOrNull(cursor-1)?.after ?: start
    val last get() = line.getOrNull(cursor-1)?.move
    val prefix get() = line.take(cursor)
    val repetition by lazy {
        val key = position.key
        (if (start.key == key) 1 else 0) + prefix.count { it.after.key == key } >= 3
    }
    val outcome by lazy {
        when {
            position.legal.isEmpty() -> if (position.check) {
                if (position.white) "0-1" else "1-0"
            } else "1/2-1/2"
            position.insufficient || position.half >= 100 || repetition -> "1/2-1/2"
            cursor == line.size -> declared
            else -> "*"
        }
    }
    val status get() = when {
        position.legal.isEmpty() -> if (position.check) "Checkmate · $outcome" else "Stalemate"
        position.insufficient -> "Draw · material"
        position.half >= 100 -> "Draw · 50 moves"
        repetition -> "Draw · repetition"
        outcome != "*" -> "Result · $outcome"
        position.check -> "Check"
        position.white -> "White to move"
        else -> "Black to move"
    }
    fun play(m: Move): Game {
        val next = position.play(m)
        return Game(start, prefix + Ply(m, position.san(m,next), next))
    }
    fun label(i: Int): String {
        val n = i + if (start.white) 0 else 1
        return when {
            n%2 == 0 -> "${start.number+n/2}. "
            i == 0 -> "${start.number}... "
            else -> ""
        } + line[i].san
    }
}

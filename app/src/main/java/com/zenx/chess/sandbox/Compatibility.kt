package com.zenx.chess.sandbox

import com.zenx.chess.chess.Position
import kotlin.math.abs

// The only bridge from arbitrary cells to a standard position. A rejected board
// never becomes a UCI request. This checks structural validity, not retrograde play.
class Compatibility private constructor(val position: Position?, val reason: String?) {
    companion object {
        private fun invalid(reason: String) = Compatibility(null,reason)

        fun check(board: Layout): Compatibility {
            val cells = board.cells
            if (cells.count { it=='K' }!=1 || cells.count { it=='k' }!=1)
                return invalid("Both kings are required. Undo or reset the board to restore them.")
            if ((cells.take(8)+cells.takeLast(8)).any { it in "Pp" })
                return invalid("Replace or move pawns on the first or last rank.")
            for (white in listOf(true,false)) {
                val team = cells.indices.filter { cells[it]!='.' && cells[it].isUpperCase()==white }
                fun count(type: Char) = team.count { cells[it].uppercaseChar()==type }
                val pawns = count('P')
                if (team.size>16 || pawns>8) return invalid("At most 16 pieces and 8 pawns per side.")
                val bishops = team.filter { cells[it].uppercaseChar()=='B' }
                    .map { (it/8 + it%8)%2 }.distinct().size
                val promoted = (count('Q')-1).coerceAtLeast(0) + (count('R')-2).coerceAtLeast(0) +
                    (count('N')-2).coerceAtLeast(0) + count('B')-bishops
                if (promoted+pawns>8) return invalid("Too many promoted pieces for the remaining pawns.")
                val files = team.filter { cells[it].uppercaseChar()=='P' }.map { it%8 }
                val opponents = cells.count { it!='.' && it.isUpperCase()!=white }
                if (files.size-files.distinct().size > 16-opponents)
                    return invalid("Doubled pawns require missing opposing pieces.")
            }
            val rows = cells.chunked(8).reversed().joinToString("/") { row ->
                Regex("\\.+").replace(row) { it.value.length.toString() }
            }
            val side = if (board.white) "w" else "b"
            val p = try {
                Position.parse("$rows $side ${board.historyFields}")
            } catch (_: IllegalArgumentException) {
                return invalid("Separate the kings and check which side is to move. Only that side can be in check.")
            }
            if (p.check && impossibleCheck(cells,board.white)) return invalid("This combination of checks is impossible.")
            return Compatibility(p,null)
        }

        // At most two simultaneous checkers; only one can be a non-sliding piece.
        private fun impossibleCheck(cells: String, white: Boolean): Boolean {
            val king = cells.indexOf(if (white) 'K' else 'k')
            var direct = 0
            var sliding = 0
            for (i in cells.indices) {
                val piece = cells[i]
                if (piece=='.' || piece.isUpperCase()==white) continue
                val dx = i%8-king%8
                val dy = i/8-king/8
                when (val type = piece.uppercaseChar()) {
                    'N' -> if (abs(dx*dy)==2) direct++
                    'P' -> if (abs(dx)==1 && dy==(if (white) 1 else -1)) direct++
                    else -> {
                        val diagonal = abs(dx)==abs(dy)
                        if (type=='K' || (type=='R' && diagonal) || (type=='B' && !diagonal)) continue
                        if (!diagonal && dx!=0 && dy!=0) continue
                        val step = dx.compareTo(0)+8*dy.compareTo(0)
                        if ((1 until maxOf(abs(dx),abs(dy))).all { cells[king+it*step]=='.' }) sliding++
                    }
                }
            }
            return direct>1 || direct+sliding>2
        }
    }
}

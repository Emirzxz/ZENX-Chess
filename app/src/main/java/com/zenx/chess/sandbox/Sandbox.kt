package com.zenx.chess.sandbox

import com.zenx.chess.chess.Move
import com.zenx.chess.chess.Position

const val SPAWN_TYPES = "RNBQP"

// Deltas are in board coordinates (positive rank toward White's eighth rank),
// independent of the display orientation. Patterns are keyed by colored piece.
data class Jump(val files: Int, val ranks: Int) {
    companion object {
        fun between(from: Int, to: Int) = Jump(to%8 - from%8, to/8 - from/8)
    }
}

data class Layout(
    val cells: String,
    val white: Boolean,
    val historyFields: String = "- - 0 1",
    val patterns: Map<Char, Set<Jump>> = emptyMap()
) {
    init { require(cells.length == 64 && cells.all { it in ".KQRBNPkqrbnp" }) }

    companion object {
        fun from(position: Position, patterns: Map<Char, Set<Jump>> = emptyMap()) =
            Layout(position.board,position.white,position.fen.split(' ').drop(2).joinToString(" "),patterns)
    }

    val compatibility by lazy { Compatibility.check(this) }
    val standard get() = compatibility.position

    // A manual edit has no move history. Never carry over en passant/castling rights.
    private fun edit(i: Int, piece: Char): Layout {
        if (i !in cells.indices || cells[i] == piece) return this
        return Layout(cells.replaceRange(i,i+1,piece.toString()),white,patterns=patterns)
    }
    fun spawn(i: Int, piece: Char): Layout =
        if (piece in "RNBQPrnbqp") edit(i,piece) else this
    fun remove(i: Int) = edit(i,'.')
    fun clear() = Layout(".".repeat(64),true,patterns=patterns)
    fun reset() = from(Position.parse(),patterns)
    fun switchSide() = Layout(cells,!white,patterns=patterns)

    fun toggleJump(from: Int, to: Int): Layout {
        if (from !in cells.indices || to !in cells.indices || from==to || cells[from]=='.') return this
        val piece = cells[from]
        val jump = Jump.between(from,to)
        val old = patterns[piece].orEmpty()
        val next = if (jump in old) old-jump else old+jump
        return copy(patterns=if (next.isEmpty()) patterns-piece else patterns+(piece to next))
    }
    fun patternTargets(from: Int): Set<Int> {
        val jumps = patterns[cells.getOrNull(from)] ?: return emptySet()
        return cells.indices.filterTo(mutableSetOf()) { Jump.between(from,it) in jumps }
    }
}

// The sandbox retains snapshots, not PGN moves. Nothing here mutates a standard Game.
data class Sandbox(
    val board: Layout,
    val custom: Boolean = false,
    val illegal: Boolean = false,
    private val past: List<Layout> = emptyList(),
    private val future: List<Layout> = emptyList()
) {
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()
    fun applyEdit(next: Layout) = if (next==board) this else
        copy(board=next,past=(past+board).takeLast(512),future=emptyList())
    fun undo() = if (!canUndo) this else
        copy(board=past.last(),past=past.dropLast(1),future=future+board)
    fun redo() = if (!canRedo) this else
        copy(board=future.last(),past=past+board,future=future.dropLast(1))

    fun targets(from: Int): Set<Int> {
        val cells = board.cells
        if (from !in cells.indices || cells[from]=='.') return emptySet()
        if (illegal) return cells.indices.toSet()-from
        val targets = board.standard?.legal.orEmpty().filter { it.from==from }.mapTo(mutableSetOf()) { it.to }
        if (custom) board.patternTargets(from).filterTo(targets) {
            cells[it]=='.' || cells[it].isUpperCase()!=cells[from].isUpperCase()
        }
        return targets
    }

    fun move(from: Int, to: Int, promotion: String = "q"): Sandbox {
        if (to !in targets(from)) return this
        if (!illegal) {
            val p = board.standard
            val legal = p?.legal.orEmpty().filter { it.from==from && it.to==to }
            if (legal.isNotEmpty()) {
                val move = legal.find { it.promotion.isEmpty() || it.promotion==promotion } ?: return this
                return playStandard(move)
            }
        }
        // Free relocation never implicitly moves a second piece, removes a pawn
        // en passant or promotes. Use Spawn to replace a pawn on a back rank.
        val cells = board.cells.toCharArray()
        val piece = cells[from]
        cells[to] = piece
        cells[from] = '.'
        return applyEdit(Layout(String(cells),!piece.isUpperCase(),patterns=board.patterns))
    }

    fun playStandard(move: Move): Sandbox {
        val p = board.standard ?: return this
        if (move !in p.legal) return this
        return applyEdit(Layout.from(p.play(move),board.patterns))
    }
}

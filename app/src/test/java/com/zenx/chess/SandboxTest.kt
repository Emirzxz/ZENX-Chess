package com.zenx.chess

import com.zenx.chess.chess.*
import com.zenx.chess.sandbox.*
import org.junit.Test

class SandboxTest {
    private val start = Layout.from(Position.parse())

    @Test fun editing() {
        val empty = start.clear()
        check(empty.cells.all { it=='.' } && empty.standard==null)
        for (piece in "Kk.!") check(empty.spawn(5,piece)==empty)
        for (piece in "RNBQPrnbqp") {
            val edited = empty.spawn(25,piece)
            check(edited.cells[25]==piece && edited.remove(25)==empty)
            check(edited.spawn(25,'b').cells[25]=='b')
        }
        check(start.spawn(-1,'P')==start && start.remove(64)==start)
        val s = Sandbox(start)
        val cleared = s.applyEdit(empty)
        val spawned = cleared.applyEdit(empty.spawn(25,'N'))
        check(spawned.undo().board==empty && spawned.undo().undo().board==start)
        check(spawned.undo().redo().board==spawned.board)
        check(!spawned.undo().applyEdit(empty.spawn(4,'B')).canRedo)
        check(spawned.board.reset()==start)
    }

    @Test fun unrestricted() {
        val free = Sandbox(start,illegal=true)
        for (from in listOf(0,1,2,3,4,8,56,57,58,59,60,48)) {
            check(free.targets(from).size==63)
            for (to in 0..63) if (from!=to) {
                val moved=free.move(from,to)
                check(moved.board.cells[to]==start.cells[from] && moved.board.cells[from]=='.')
                check(moved.undo().board==start)
            }
        }
        check(free.move(0,64)==free && free.move(-1,9)==free && free.move(0,-1)==free)
        check(free.move(0,9).board.standard!=null) // Rook takes friendly pawn diagonally.
        check(free.move(3,4).board.standard==null) // King removed.
        val pinned = Layout.from(Position.parse("k3r3/8/8/8/8/8/4R3/4K3 w - - 0 1"))
        check(Sandbox(pinned).move(12,13).board==pinned)
        check(Sandbox(pinned,illegal=true).move(12,13).board.standard==null)
    }

    @Test fun patterns() {
        val s = Sandbox(start,custom=true)
        val edited = s.applyEdit(start.toggleJump(0,18))
        check(edited.board.patternTargets(0)==setOf(18))
        check(edited.board.patternTargets(7).isEmpty()) // No file wrap.
        check(edited.board.patternTargets(56).isEmpty())
        check(edited.move(0,18).board.cells[18]=='R')
        check(edited.copy(custom=false).move(0,18).board==edited.board)
        check(edited.undo().board==start && edited.board.toggleJump(0,18)==start)
        val raw=start.clear().spawn(24,'N').spawn(32,'n').toggleJump(24,27)
        check(raw.patternTargets(32).isEmpty())
        val moved=Sandbox(raw,custom=true).move(24,27)
        check(moved.board.patternTargets(27)==setOf(30))
        check(moved.move(27,30).board.cells[30]=='N')
    }

    @Test fun compatibility() {
        check(start.standard!!.fen==START)
        check(start.remove(4).standard==null && start.remove(60).standard==null)
        check(start.spawn(26,'Q').standard==null)
        check(start.spawn(1,'Q').standard==null) // promotion count
        check(start.spawn(1,'P').standard==null)
        check(start.remove(8).spawn(26,'P').standard==null) // doubled pawns, no capture possible
        val edited=Sandbox(start).applyEdit(start.remove(4))
        check(edited.board.standard==null && edited.undo().board.standard!=null)
        val ok=start.remove(8).spawn(26,'Q')
        check(ok.standard!=null && ok.standard!!.fen.endsWith(" w - - 0 1"))
        val game=Pgn.read("1.e4 a6 2.e5 d5")
        val ep=Sandbox(Layout.from(game.position)).move(index("e5"),index("d6"))
        check(ep.board.cells[index("d5")]=='.')
        check(game.position.board[index("d5")]=='p')
        val castle=Sandbox(Layout.from(Position.parse("4k3/8/8/8/8/8/8/4K2R w K - 0 1")))
        check(castle.move(4,6).board.cells[5]=='R')
        val promo=Sandbox(Layout.from(Position.parse("8/P6k/8/8/8/8/8/K7 w - - 0 1")))
        check(promo.move(48,56,"n").board.cells[56]=='N')
    }
}

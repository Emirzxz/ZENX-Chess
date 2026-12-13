package com.zenx.chess

import com.zenx.chess.chess.*
import com.zenx.chess.engine.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Test

class ChessTest {
    private fun perft(p: Position, depth: Int): Int = if (depth==1) p.legal.size else
        p.legal.sumOf { perft(p.play(it),depth-1) }

    @Test fun legalMoves() {
        check(perft(Position.parse(),4)==197281)
        val kiwi = Position.parse("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1")
        check(perft(kiwi,3)==97862)
        val ep = Position.parse("k7/8/8/4KPpr/8/8/8/8 w - g6 0 1")
        check(ep.legal.none { it.uci=="f5g6" })
        check(Position.parse("8/P6k/8/8/8/8/8/K7 w - - 0 1").legal.count { it.promotion!="" }==4)
        check(runCatching { Position.parse("8/8/8/8/8/8/8/8 w - - 0 1") }.isFailure)
    }
    @Test fun notation() {
        val g = Pgn.read("1.f3 e5 {comment} (1...d5) 2. g4 Qh4# 0-1")
        check(g.outcome=="0-1" && g.position.legal.isEmpty())
        check(Pgn.read(Pgn.write(g)).position.fen==g.position.fen)
        check(Pgn.read("1.Nf3 Nf6 2.Ng1 Ng8 3.Nf3 Nf6 4.Ng1 Ng8").repetition)
        check(Pgn.read("1.e4 a6 2.e5 d5 3.exd6").position.board[index("d5")]=='.')
        check(runCatching { Pgn.read("1.e5") }.isFailure)
        val custom = Pgn.read("""[FEN "7k/8/8/8/8/8/1p6/7K b - - 0 28"]
            28... b1=Q+ *""")
        check(custom.label(0)=="28... b1=Q+")
        check(Pgn.read(Pgn.write(custom)).position.fen==custom.position.fen)
        val opening = Pgn.read("1.e4 e5 2.Nf3 Nc6 3.Bb5 a6 4.Ba4 Nf6 5.O-O")
        check(opening.position.board.substring(4,8)==".RK.")
        val previous = opening.copy(cursor=8)
        check(previous.copy(cursor=9).position===opening.position)
        val branch = previous.play(previous.position.legal.first { it.uci=="d2d3" })
        check(branch.line.last().san=="d3" && opening.line.last().san=="O-O")
        val stale = Game(Position.parse("7k/5K2/6Q1/8/8/8/8/8 b - - 0 1"))
        check(stale.status=="Stalemate")
    }
    @Test fun realUci() {
        val path = System.getenv("STOCKFISH") ?: run {
            check(System.getenv("GITHUB_ACTIONS")!="true") { "Missing CI Stockfish executable" }
            return
        }
        Stockfish(path).use { engine ->
            for (i in 0..1) {
                val done = CountDownLatch(1)
                val g = if (i==0) Game() else Pgn.read("1. f3 e5 2. g4")
                var result = Analysis()
                engine.search(g, Limits(8,2000,2,20),false) {
                    if (it.best!=null || it.error!=null) { result=it; done.countDown() }
                }
                check(done.await(25,TimeUnit.SECONDS))
                println(result)
                check(result.lines.size==2 && g.position.legal.any { it.uci==result.best })
                if (i==1) check(result.best=="d8h4" && result.lines.first().cp == -1)
                engine.restart()
            }
        }
    }
}

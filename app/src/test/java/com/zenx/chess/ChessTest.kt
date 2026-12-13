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
    }
    @Test fun realUci() {
        val path = System.getenv("STOCKFISH") ?: return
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

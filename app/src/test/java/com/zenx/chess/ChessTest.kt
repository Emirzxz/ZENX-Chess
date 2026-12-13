package com.zenx.chess

import com.zenx.chess.chess.*
import com.zenx.chess.engine.*
import com.zenx.chess.ui.boardColumn
import com.zenx.chess.ui.boardRow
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
    @Test fun recommendations() {
        val p = Position.parse()
        val pv1 = checkNotNull(Variation.parse("info depth 12 score cp 32 nps 3000000000 pv e2e4 e7e5",true))
        check(pv1.depth==12 && pv1.rank==1 && pv1.score=="+0.32" && pv1.nps==3000000000L)
        val pv2 = checkNotNull(Variation.parse("info   multipv 2 depth 10 score mate 3 pv d2d4",false))
        check(pv2.cp == -3 && pv2.mate && pv2.nps==null)
        check(Variation.parse("info string score cp 22 pv d2d4",true)==null)
        check(Variation.parse("info depth 5 pv c2c4",true)?.score=="—")
        val a = Analysis(listOf(pv1,pv2),status=EngineStatus.THINKING)
        check(a.recommendations(p).map { it.second.uci }==listOf("e2e4","d2d4"))
        check(a.copy(best="g1f3").recommendations(p).first().second.uci=="g1f3")
        check(a.recommendations(Pgn.read("1.e4").position).isEmpty())
        check(a.copy(status=EngineStatus.STOPPED).recommendations(p).isEmpty())
        check(boardColumn(index("a1"),false)==0 && boardRow(index("a1"),false)==7)
        for (i in 0..63) {
            check(boardColumn(i,true)==7-boardColumn(i,false))
            check(boardRow(i,true)==7-boardRow(i,false))
        }
        fun arrows(pos: Position, uci: String) = Analysis(best=uci,status=EngineStatus.READY).recommendations(pos).single().second
        check(arrows(Position.parse("4k3/8/8/8/8/8/8/4K2R w K - 0 1"),"e1g1")==Move(4,6))
        check(arrows(Position.parse("8/P6k/8/8/8/8/8/K7 w - - 0 1"),"a7a8n")==Move(48,56,"n"))
        check(arrows(Pgn.read("1.e4 a6 2.e5 d5").position,"e5d6")==Move(36,43))
    }

    @Test fun unresponsive() {
        // cat echoes commands but never acknowledges UCI. No analysis data is generated.
        if (!java.io.File("/bin/cat").canExecute()) return
        val events = mutableListOf<Analysis>()
        val done = CountDownLatch(1)
        Stockfish("/bin/cat",handshakeMillis=120).use { engine ->
            engine.search(Game(),Limits(),false) {
                events.add(it)
                if (it.status==EngineStatus.ERROR) done.countDown()
            }
            check(done.await(5,TimeUnit.SECONDS))
            check(events.map { it.status }==listOf(EngineStatus.INITIALIZING,EngineStatus.INITIALIZING,EngineStatus.ERROR))
            check(events[1].retryNotice!=null && events.last().error!!.contains("timed out"))
            check(events.all { it.lines.isEmpty() && it.best==null })
        }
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
                check(result.status==EngineStatus.READY && result.recommendations(g.position).size==2)
                check(result.lines.size==2 && g.position.legal.any { it.uci==result.best })
                if (i==1) check(result.best=="d8h4" && result.lines.first().cp == -1)
                engine.restart()
            }
        }
    }
}

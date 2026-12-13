package com.zenx.chess.engine

import com.zenx.chess.chess.Game
import java.io.BufferedReader
import java.io.BufferedWriter
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

data class Limits(val depth: Int=18, val millis: Int=1500, val lines: Int=3, val skill: Int=10)
data class Variation(val rank: Int, val depth: Int, val cp: Int, val mate: Boolean, val moves: List<String>, val nps: Int) {
    val score get() = if (mate) "${if (cp<0) "−" else "+"}M${abs(cp)}" else String.format(Locale.US,"%+.2f",cp/100.0)
    companion object {
        fun parse(line: String, white: Boolean): Variation? {
            if (!line.startsWith("info depth ") || " pv " !in line) return null
            val parts = line.split(' ')
            fun value(key: String) = parts[parts.indexOf(key)+1].toIntOrNull() ?: 0
            val score = parts.indexOf("score")
            if (score<0) return null
            return Variation(value("multipv"),value("depth"),parts[score+2].toInt() * if (white) 1 else -1,
                parts[score+1]=="mate",parts.drop(parts.indexOf("pv")+1),value("nps"))
        }
    }
}
data class Analysis(val lines: List<Variation> = emptyList(), val best: String? = null, val error: String? = null)

// One owner for all streams; every search ends at bestmove before another position is sent.
class Stockfish(private val executable: String) : AutoCloseable {
    private val worker = Executors.newSingleThreadExecutor()
    private val generation = AtomicLong()
    private var child: Process? = null
    private lateinit var reader: BufferedReader
    private lateinit var writer: BufferedWriter
    private fun send(command: String) {
        writer.write(command)
        writer.newLine()
        writer.flush()
    }
    private fun until(marker: String, timeout: Int, id: Long, onLine: (String)->Unit = {}): String {
        val start = System.nanoTime()
        var stopping = false
        while (true) {
            if (marker=="bestmove" && id!=generation.get() && !stopping) {
                send("stop")
                stopping = true
            }
            check((System.nanoTime()-start)/1_000_000 < timeout) { "Engine timed out" }
            if (!reader.ready()) {
                check(child?.isAlive==true) { "Stockfish exited" }
                Thread.sleep(8)
                continue
            }
            val line = reader.readLine() ?: error("Engine disconnected")
            if (line.startsWith(marker)) return line
            if (!stopping) onLine(line)
        }
    }
    private fun connect(id: Long) {
        child = ProcessBuilder(executable).redirectErrorStream(true).start()
        reader = child!!.inputStream.bufferedReader()
        writer = child!!.outputStream.bufferedWriter()
        send("uci")
        until("uciok",15000,id)
        send("setoption name Threads value 1")
        send("setoption name Hash value 16")
        send("ucinewgame")
    }
    fun search(game: Game, limits: Limits, opponent: Boolean, update: (Analysis)->Unit) {
        val id = generation.incrementAndGet()
        worker.execute {
            if (id != generation.get()) return@execute
            try {
                if (child==null) connect(id)
                send("setoption name MultiPV value ${if (opponent) 1 else limits.lines}")
                send("setoption name Skill Level value ${if (opponent) limits.skill else 20}")
                send("isready")
                until("readyok",10000,id)
                if (id!=generation.get()) return@execute
                val moves = game.prefix.joinToString(" ") { it.move.uci }
                send("position fen ${game.start.fen}" + if (moves.isEmpty()) "" else " moves $moves")
                send("go depth ${limits.depth} movetime ${limits.millis}")
                val lines = sortedMapOf<Int,Variation>()
                var last = 0L
                val answer = until("bestmove",limits.millis+5000,id) { line ->
                    Variation.parse(line, game.position.white)?.let {
                        lines[it.rank] = it
                        val now = System.nanoTime()
                        if (now-last > 90_000_000 && id==generation.get()) {
                            update(Analysis(lines.values.toList()))
                            last = now
                        }
                    }
                }
                if (id==generation.get()) {
                    val best = answer.split(' ')[1]
                    check(game.position.legal.any { it.uci==best }) { "Invalid engine move" }
                    update(Analysis(lines.values.toList(),best))
                }
            } catch (e: Exception) {
                shutdown()
                if (id==generation.get()) update(Analysis(error=e.message ?: "Engine unavailable"))
            }
        }
    }
    fun stop() { generation.incrementAndGet() }
    fun restart() { stop(); worker.execute { shutdown() } }
    private fun shutdown() {
        child?.let { p ->
            runCatching { send("quit") }
            if (!p.waitFor(400, java.util.concurrent.TimeUnit.MILLISECONDS)) p.destroyForcibly()
            runCatching { reader.close(); writer.close() }
        }
        child=null
    }
    override fun close() { restart(); worker.shutdown() }
}

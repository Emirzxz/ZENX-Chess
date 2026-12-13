package com.zenx.chess.engine

import com.zenx.chess.chess.Game
import java.io.BufferedReader
import java.io.BufferedWriter
import java.util.concurrent.TimeoutException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong


data class Limits(val depth: Int=18, val millis: Int=1500, val lines: Int=3, val skill: Int=10)
// One owner for all streams; every search ends at bestmove before another position is sent.
class Stockfish(private val executable: String, private val handshakeMillis: Int = 15000) : AutoCloseable {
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
        val buffer = StringBuilder()
        while (true) {
            if (marker!="bestmove" && id!=generation.get()) throw InterruptedException()
            if (marker=="bestmove" && id!=generation.get() && !stopping) {
                send("stop")
                stopping = true
            }
            if ((System.nanoTime()-start)/1_000_000 >= timeout) {
                throw TimeoutException("Stockfish unresponsive: timed out waiting for $marker.")
            }
            if (!reader.ready()) {
                check(child?.isAlive==true) { "Stockfish exited" }
                Thread.sleep(8)
                continue
            }
            // readLine() could block past the deadline on a partial response.
            val ch = reader.read()
            check(ch >= 0) { "Engine disconnected" }
            if (ch != 10) {
                check(buffer.length < 65536) { "Oversized UCI response" }
                buffer.append(ch.toChar())
                continue
            }
            val line = buffer.toString().trim()
            buffer.clear()
            if (line.substringBefore(' ') == marker) return line
            if (!stopping) onLine(line)
        }
    }
    private fun connect(id: Long) {
        child = ProcessBuilder(executable).redirectErrorStream(true).start()
        reader = child!!.inputStream.bufferedReader()
        writer = child!!.outputStream.bufferedWriter()
        send("uci")
        until("uciok",handshakeMillis,id)
        send("setoption name Threads value 1")
        send("setoption name Hash value 16")
        send("ucinewgame")
    }
    fun search(game: Game, limits: Limits, opponent: Boolean, update: (Analysis)->Unit) {
        val id = generation.incrementAndGet()
        worker.execute {
            var notice: String? = null
            for (attempt in 0..1) {
                if (id != generation.get()) return@execute
                try {
                    update(Analysis(status=EngineStatus.INITIALIZING, retryNotice=notice))
                    calculate(id, game, limits, opponent) { result ->
                        if (id == generation.get()) {
                            val message = if (result.status == EngineStatus.READY && notice != null)
                                "Stockfish recovered after restarting." else notice
                            update(result.copy(retryNotice=message))
                        }
                    }
                    return@execute
                } catch (e: Exception) {
                    shutdown()
                    if (id != generation.get()) return@execute
                    val reason = e.message ?: "Stockfish failed to respond."
                    if (attempt == 0) notice = "$reason Restarting once…"
                    else update(Analysis(status=EngineStatus.ERROR, error="$reason Automatic restart failed."))
                }
            }
        }
    }

    private fun calculate(id: Long, game: Game, limits: Limits, opponent: Boolean, update: (Analysis)->Unit) {
        if (child==null) connect(id)
        send("setoption name MultiPV value ${if (opponent) 1 else limits.lines}")
        send("setoption name Skill Level value ${if (opponent) limits.skill else 20}")
        send("isready")
        until("readyok",handshakeMillis,id)
        if (id!=generation.get()) return
        val moves = game.prefix.joinToString(" ") { it.move.uci }
        send("position fen ${game.start.fen}" + if (moves.isEmpty()) "" else " moves $moves")
        send("go depth ${limits.depth} movetime ${limits.millis}")
        update(Analysis(status=EngineStatus.THINKING))
        val lines = sortedMapOf<Int,Variation>()
        val answer = until("bestmove",limits.millis+5000,id) { line ->
            Variation.parse(line,game.position.white)?.let { pv ->
                if (game.position.legal.any { it.uci==pv.moves.first() }) {
                    lines[pv.rank] = pv
                    update(Analysis(lines.values.toList(),status=EngineStatus.THINKING))
                }
            }
        }
        if (id!=generation.get()) return
        val best = answer.substringAfter("bestmove").trim().substringBefore(' ')
        check(game.position.legal.any { it.uci==best }) { "Stockfish returned no legal best move." }
        update(Analysis(lines.values.toList(),best,EngineStatus.READY))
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

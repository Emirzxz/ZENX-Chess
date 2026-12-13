package com.zenx.chess

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zenx.chess.chess.*
import com.zenx.chess.data.*
import com.zenx.chess.engine.*
import com.zenx.chess.sandbox.Layout
import com.zenx.chess.sandbox.Sandbox
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class ChessModel(app: Application) : AndroidViewModel(app) {
    private val store = GameStore(app)
    private val engine = Stockfish(File(app.applicationInfo.nativeLibraryDir,"libstockfish.so").absolutePath)
    private val messages = Channel<String>(Channel.UNLIMITED)
    val notices = messages.receiveAsFlow()
    private val disk = Dispatchers.IO.limitedParallelism(1)
    private val resolver = app.contentResolver
    var state by mutableStateOf(Session())
        private set
    var names by mutableStateOf(listOf<String>())
        private set
    var busy by mutableStateOf(true)
        private set
    var selected by mutableStateOf<Int?>(null)
        private set
    var promotion by mutableStateOf(listOf<Move>())
        private set
    var analysis by mutableStateOf(Analysis())
        private set
    var lastReply by mutableStateOf<Pair<Position,Analysis>?>(null)
        private set
    private val display = app.getSharedPreferences("display", android.content.Context.MODE_PRIVATE)
    var arrows by mutableStateOf(display.getBoolean("arrows",true))
        private set
    fun toggleArrows() {
        arrows = !arrows
        display.edit().putBoolean("arrows",arrows).apply()
    }
    var sandbox by mutableStateOf<Sandbox?>(null)
        private set
    var sandboxAnalysis by mutableStateOf(true)
        private set

    fun enterSandbox() {
        deselect()
        sandbox = Sandbox(Layout.from(state.game.position))
        sandboxAnalysis = true
        refresh()
    }
    fun exitSandbox() {
        sandbox = null
        refresh()
    }
    fun tapSandbox(square: Int) = editSandbox { tap(square) }
    fun editSandbox(action: Sandbox.() -> Sandbox) {
        val previous = sandbox ?: return
        val next = previous.action()
        sandbox = next
        // Changing tools or rules doesn't change the standard chess projection.
        if (previous.board.cells!=next.board.cells || previous.board.white!=next.board.white ||
            previous.board.historyFields!=next.board.historyFields) refresh()
    }
    fun changeSandboxAnalysis(on: Boolean) {
        sandboxAnalysis = on
        refresh()
    }
    private var active = false
    private var serial = 0
    val opponent get() = state.mode==Mode.BOT && state.humanWhite!=state.game.position.white
    val reviewing get() = state.game.cursor<state.game.line.size
    init { load("") }

    fun foreground(value: Boolean) {
        active=value
        if (!value) {
            serial++
            engine.restart()
            analysis=Analysis()
        } else refresh()
    }
    private fun refresh() {
        val id = ++serial
        engine.stop()
        analysis=Analysis()
        lastReply=null
        if (!active || busy) return
        val editor = sandbox
        val computerTurn = editor==null && opponent
        val g = if (editor!=null) {
            if (!sandboxAnalysis) return
            // Never fall back to the live game if a custom layout is incompatible.
            Game(editor.board.standard ?: return)
        } else {
            if (state.mode==Mode.LOCAL || state.mode==Mode.BOT && (!computerTurn || reviewing) ||
                state.mode==Mode.STUDY && !state.enabled) return
            state.game
        }
        if (g.outcome!="*") return
        analysis=Analysis(status=EngineStatus.INITIALIZING)
        engine.search(g,state.limits,computerTurn) { result ->
            viewModelScope.launch {
                if (serial!=id) return@launch
                analysis=result
                if (result.best!=null && computerTurn) {
                    play(g.position.legal.first { it.uci==result.best })
                    // Keep the reply for the panel only, never for the new board overlay.
                    lastReply=g.position to result
                }
            }
        }
    }
    fun restart() { engine.restart(); refresh() }
    fun change(next: Session) {
        if (state.mode!=next.mode && next.mode==Mode.LOCAL) engine.restart()
        state=next
        deselect()
        save("")
        refresh()
    }
    fun flip() { state=state.copy(flipped=!state.flipped); save("") }
    fun jump(ply: Int) {
        if (ply in 0..state.game.line.size) change(state.copy(game=state.game.copy(cursor=ply)))
    }
    fun resumePlay() = change(state.copy(game=state.game.copy(line=state.game.prefix,declared="*")))
    fun deselect() { selected=null; promotion=emptyList() }
    fun tap(i: Int) {
        if (busy || opponent || state.game.outcome!="*") return
        val p = state.game.position
        val choices = p.legal.filter { it.from==selected && it.to==i }
        when {
            choices.size>1 -> promotion=choices
            choices.size==1 -> play(choices.first())
            else -> selected=i.takeIf { i!=selected && p.board[i]!='.' && p.board[i].isUpperCase()==p.white }
        }
    }
    fun play(move: Move) = change(state.copy(game=state.game.play(move)))
    fun save(name: String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd  HH:mm:ss.SSS"))) {
        val snapshot=state
        viewModelScope.launch {
            runCatching { withContext(disk) { store.save(name,snapshot); store.names() } }
                .onSuccess { names=it; if (name!="") messages.send("Game saved") }
                .onFailure { messages.send("Could not save game") }
        }
    }
    fun delete(name: String) {
        viewModelScope.launch { names=withContext(disk) { store.delete(name); store.names() } }
    }
    fun load(name: String) = replace {
        val session = store.load(name)
        session to store.names()
    }
    private fun replace(read: ()->Pair<Session,List<String>>) {
        busy=true
        refresh()
        viewModelScope.launch {
            val result = runCatching { withContext(disk) { read() } }
            busy=false
            result.onSuccess { (s,list) -> names=list; change(s) }
                .onFailure { messages.send("Could not open game. Check the file or notation."); refresh() }
        }
    }
    fun importGame(text: String, fen: Boolean, uri: Uri? = null) = replace {
        val raw = if (uri==null) text else requireNotNull(resolver.openInputStream(uri)).bufferedReader().use { r ->
            val data = CharArray(200001)
            var count = 0
            while (count<data.size) {
                val n = r.read(data,count,data.size-count)
                if (n<0) break
                count+=n
            }
            require(count<data.size)
            String(data,0,count)
        }
        val game = if (fen) Game(Position.parse(raw)) else Pgn.read(raw.removePrefix("\uFEFF"))
        Session(game=game,limits=state.limits) to store.names()
    }
    fun export(uri: Uri, content: String) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) {
                requireNotNull(resolver.openOutputStream(uri,"wt")).bufferedWriter().use { it.write(content) }
            } }.onSuccess { messages.send("File exported") }.onFailure { messages.send("Export failed") }
        }
    }
    override fun onCleared() { serial++; engine.close() }
}

package com.zenx.chess.data

import android.content.Context
import com.zenx.chess.chess.Game
import com.zenx.chess.chess.Pgn
import com.zenx.chess.engine.Limits
import org.json.JSONObject

enum class Mode(val title: String) { STUDY("Analysis"), BOT("Play Stockfish"), LOCAL("Two players") }
data class Session(
    val game: Game = Game(), val mode: Mode = Mode.STUDY,
    val humanWhite: Boolean = true, val flipped: Boolean = false,
    val limits: Limits = Limits(), val enabled: Boolean = true
)

class GameStore(context: Context) {
    private val prefs = context.getSharedPreferences("games", Context.MODE_PRIVATE)
    fun names() = prefs.all.keys.filter { it!="" }.sortedDescending()
    fun save(name: String, session: Session) = with(session) {
        val payload = JSONObject().apply {
            put("game", Pgn.write(game.copy(cursor=game.line.size)))
            put("cursor",game.cursor)
            put("mode",mode.name)
            put("white",humanWhite)
            put("flip",flipped)
            put("enabled",enabled)
            put("depth",limits.depth)
            put("time",limits.millis)
            put("pv",limits.lines)
            put("skill",limits.skill)
        }
        check(prefs.edit().putString(name,payload.toString()).commit())
    }
    fun load(name: String): Session {
        val raw = prefs.getString(name,null) ?: return Session()
        return with(JSONObject(raw)) {
            val game = Pgn.read(getString("game"))
            Session(game.copy(cursor=getInt("cursor").coerceIn(0,game.line.size)),
                Mode.valueOf(getString("mode")),getBoolean("white"),getBoolean("flip"),
                Limits(getInt("depth"),getInt("time"),getInt("pv"),getInt("skill")),getBoolean("enabled"))
        }
    }
    fun delete(name: String) = prefs.edit().remove(name).apply()
}

package com.zenx.chess.chess

object Pgn {
    fun write(game: Game): String = with(game) {
        buildString {
            appendLine("[Event \"ZENX Chess\"]")
            appendLine("[Site \"?\"]\n[Date \"????.??.??\"]\n[Round \"?\"]\n[White \"?\"]\n[Black \"?\"]")
            appendLine("[Result \"$outcome\"]")
            if (start.fen != START) appendLine("[SetUp \"1\"]\n[FEN \"${start.fen}\"]")
            appendLine()
            var col = 0
            for (word in (0 until cursor).map { label(it) } + outcome) {
                if (col + word.length > 78) { appendLine(); col=0 }
                if (col>0) append(' ')
                append(word)
                col += word.length + 1
            }
            appendLine()
        }
    }
    private val tag = Regex("""\[(\w+)\s+"((?:[^"\\]|\\.)*+)"\s*]""")
    private val result = setOf("*","1-0","0-1","1/2-1/2")
    private fun clean(token: String) = token.trimEnd('!', '?', '+', '#').replace('0','O')

    fun read(text: String): Game {
        require(text.length in 1..200000)
        val tags = tag.findAll(text).associate { it.groupValues[1] to it.groupValues[2] }
        var game = Game(Position.parse(tags["FEN"] ?: START))
        val main = StringBuilder()
        var depth = 0
        var comment = false
        var restOfLine = false
        for (c in tag.replace(text," ")) when {
            restOfLine -> if (c=='\n') { restOfLine=false; main.append(' ') }
            comment -> if (c=='}') comment=false
            c==';' -> restOfLine=true
            c=='{' -> { comment=true; main.append(' ') }
            c=='(' -> { depth++; main.append(' ') }
            c==')' -> require(--depth>=0)
            depth==0 -> main.append(c)
        }
        require(!comment && depth==0)
        var end: String? = null
        for (raw in main.toString().replace(Regex("\\$\\d+")," ").split(Regex("\\s+"))) {
            val token = raw.replaceFirst(Regex("^\\d+\\.+"), "")
            if (token.isBlank() || token=="...") continue
            require(end==null) { "Import one game at a time" }
            if (token in result) { end=token; continue }
            require(game.cursor<2048)
            val p = game.position
            val san = clean(token)
            val move = p.legal.singleOrNull {
                // Reject unrelated destinations before calculating SAN and check status.
                (san.startsWith("O-") || square(it.to) in san) && clean(p.san(it)) == san
            }
                ?: error("Illegal move at ply ${game.cursor+1}")
            game = game.play(move)
        }
        require(game.cursor>0 || end!=null || "FEN" in tags)
        val declared = end ?: tags["Result"] ?: "*"
        require(declared in result)
        return game.copy(declared=declared)
    }
}

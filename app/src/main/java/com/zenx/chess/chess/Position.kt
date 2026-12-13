package com.zenx.chess.chess

import kotlin.math.abs

const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
fun square(i: Int) = "${'a' + i % 8}${1 + i / 8}"
fun index(s: String) = (s[1] - '1') * 8 + (s[0] - 'a')

data class Move(val from: Int, val to: Int, val promotion: String = "") {
    val uci get() = square(from) + square(to) + promotion
}

// a1 = 0. Attack detection intentionally includes pinned attackers.
class Position private constructor(
    val board: String, val white: Boolean, private val rights: String,
    private val ep: Int, val half: Int, val number: Int
) {
    companion object {
        private val rays = intArrayOf(1,-1,8,-8,7,-7,9,-9)
        private val jumps = intArrayOf(6,-6,10,-10,15,-15,17,-17)
        private val corners = mapOf(0 to 'Q', 7 to 'K', 56 to 'q', 63 to 'k')
        fun parse(fen: String = START): Position {
            require(fen.length <= 256)
            val fields = fen.trim().split(Regex("\\s+"))
            require(fields.size == 6 && fields[1] in listOf("w", "b"))
            val rows = fields[0].split('/')
            require(rows.size == 8)
            val b = rows.reversed().joinToString("") { row ->
                require(row.length in 1..8 && row.all { it in "12345678pnbrqkPNBRQK" })
                row.flatMap { if (it.isDigit()) List(it.digitToInt()) { '.' } else listOf(it) }
                    .joinToString("").also { require(it.length == 8) }
            }
            require((b.take(8) + b.takeLast(8)).none { it.lowercaseChar() == 'p' })
            for (side in listOf(true, false)) {
                val men = b.filter { it != '.' && it.isUpperCase() == side }.lowercase()
                require(men.length <= 16 && men.count { it == 'p' } <= 8 && men.count { it == 'k' } == 1)
            }
            val w = fields[1] == "w"
            val r = fields[2].takeUnless { it == "-" }.orEmpty()
            require(r == "KQkq".filter { it in r })
            for ((i,c) in corners) if (c in r) require(if (i < 8) b[i]=='R' && b[4]=='K' else b[i]=='r' && b[60]=='k')
            val e = if (fields[3] == "-") -1 else {
                require(fields[3].matches(Regex(if (w) "[a-h]6" else "[a-h]3")))
                index(fields[3]).also {
                    require(b[it]=='.' && if (w) b[it-8]=='p' && b[it+8]=='.' else b[it+8]=='P' && b[it-8]=='.')
                }
            }
            val pos = Position(b,w,r,e,fields[4].toInt(),fields[5].toInt())
            require(pos.half in 0..10000 && pos.number in 1..100000 && !pos.checked(!w))
            return pos
        }
    }

    val fen: String get() {
        val pieces = board.chunked(8).reversed().joinToString("/") { row ->
            Regex("\\.+").replace(row) { it.value.length.toString() }
        }
        return "$pieces ${if (white) "w" else "b"} ${rights.ifEmpty { "-" }} ${if (ep<0) "-" else square(ep)} $half $number"
    }
    val key: String by lazy {
        val target = ep.takeIf { it >= 0 && legal.any { m -> m.to == ep && board[m.from].lowercaseChar()=='p' } }
        "$board$white$rights$target"
    }
    private fun step(i: Int,d: Int) = i+d in 0..63 && abs(i%8-(i+d)%8) <= if (d in jumps) 2 else 1
    private fun checked(side: Boolean): Boolean = attacked(board.indexOf(if (side) 'K' else 'k'), side)
    private fun attacked(i: Int, side: Boolean): Boolean {
        for (d in jumps) if (step(i,d) && board[i+d] == (if(side) 'n' else 'N')) return true
        for (d in rays) {
            var j = i
            while (step(j,d)) {
                j += d
                val c = board[j]
                if (c == '.') continue
                if (c.isUpperCase() == side) break
                val diagonal = d % 8 != 0 && abs(d) != 1
                when (c.lowercaseChar()) {
                    'q' -> return true
                    'b' -> if (diagonal) return true
                    'r' -> if (!diagonal) return true
                    'k' -> if (j == i+d) return true
                    'p' -> if (diagonal && j == i+d && (d>0)==side) return true
                }
                break
            }
        }
        return false
    }
    val check by lazy { checked(white) }
    val legal: List<Move> by lazy {
        buildList<Move> {
            for ((i,c) in board.withIndex()) {
                if (c=='.' || c.isUpperCase()!=white) continue
                val type = c.lowercaseChar()
                if (type=='p') {
                    val d = if (white) 8 else -8
                    for (delta in d-1..d+1) {
                        val j = i+delta
                        if (!step(i,delta)) continue
                        if (delta==d) {
                            if (board[j]!='.') continue
                            if (i/8==(if(white) 1 else 6) && board[j+d]=='.') add(Move(i,j+d))
                        } else if (j!=ep && (board[j]=='.' || board[j].isUpperCase()==white)) continue
                        if (j in 8..55) add(Move(i,j)) else for (p in "qrbn") add(Move(i,j,p.toString()))
                    }
                    continue
                }
                for (d in if (type=='n') jumps else rays) {
                    val diagonal = abs(d)==7 || abs(d)==9
                    if (type=='b' && !diagonal || type=='r' && diagonal) continue
                    var j = i
                    while (step(j,d)) {
                        j += d
                        if (board[j]!='.' && board[j].isUpperCase()==white) break
                        add(Move(i,j))
                        if (board[j]!='.' || type in "kn") break
                    }
                }
                if (type=='k' && !check) for (d in listOf(-1,1)) {
                    val rook = i + if (d<0) -4 else 3
                    val right = corners[rook] ?: continue
                    if (right in rights && (1 until abs(rook-i)).all { board[i+it*d]=='.' } && !attacked(i+d,white))
                        add(Move(i,i+2*d))
                }
            }
        }.filterNot { applyUnchecked(it).checked(white) }
    }
    fun play(m: Move): Position {
        require(m in legal)
        return applyUnchecked(m)
    }
    private fun applyUnchecked(m: Move): Position {
        val (i,j,p) = m
        val b = board.toCharArray()
        val pawn = b[i].lowercaseChar()=='p'
        val king = b[i].lowercaseChar()=='k'
        if (pawn && j==ep) b[j + if (white) -8 else 8]='.'
        if (king && abs(i-j)==2) {
            val rook = i + if (j<i) -4 else 3
            b[(i+j)/2]=b[rook]
            b[rook]='.'
        }
        val r = rights.filterNot { it==corners[i] || it==corners[j] || king && it.isUpperCase()==white }
        b[j] = if (p.isEmpty()) b[i] else if (white) p[0].uppercaseChar() else p[0]
        b[i]='.'
        return Position(String(b), !white, r, if (pawn && abs(i-j)==16) (i+j)/2 else -1,
            if (pawn || board[j]!='.') 0 else half+1, number + if (white) 0 else 1)
    }
    val insufficient: Boolean get() {
        val other = board.indices.filter { board[it] !in ".Kk" }
        return other.all { board[it] in "Bb" } && other.map { (it/8+it%8)%2 }.distinct().size<=1 ||
            other.size==1 && board[other.first()] in "Nn"
    }
    fun san(m: Move, next: Position = play(m)): String = buildString {
        val c = board[m.from]
        val capture = board[m.to]!='.' || c in "pP" && m.to==ep
        if (c in "Kk" && abs(m.from-m.to)==2) append(if (m.to>m.from) "O-O" else "O-O-O")
        else {
            val source = square(m.from)
            if (c !in "Pp") {
                append(c.uppercaseChar())
                val rivals = legal.filter { it.to==m.to && it!=m && board[it.from]==c }
                if (rivals.isNotEmpty()) when {
                    rivals.none { it.from%8==m.from%8 } -> append(source[0])
                    rivals.none { it.from/8==m.from/8 } -> append(source[1])
                    else -> append(source)
                }
            } else if (capture) append(source[0])
            if (capture) append('x')
            append(square(m.to))
            if (m.promotion.isNotEmpty()) append("="+m.promotion.uppercase())
        }
        if (next.check) append(if (next.legal.isEmpty()) '#' else '+')
    }
}

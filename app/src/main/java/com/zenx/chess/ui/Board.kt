package com.zenx.chess.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import com.zenx.chess.ChessModel
import com.zenx.chess.R
import com.zenx.chess.chess.*
import com.zenx.chess.data.Mode
import kotlin.math.tanh

private val light = Color(0xffe1ead7)
private val dark = Color(0xff588373)
private val pieces = "KQRBNPkqrbnp".toList().zip(listOf(R.drawable.wk,R.drawable.wq,R.drawable.wr,R.drawable.wb,
    R.drawable.wn,R.drawable.wp,R.drawable.bk,R.drawable.bq,R.drawable.br,R.drawable.bb,R.drawable.bn,R.drawable.bp)).toMap()
private val names = "kqrbnp".toList().zip(listOf("king","queen","rook","bishop","knight","pawn")).toMap()

@Composable
fun Piece(c: Char, modifier: Modifier) {
    Image(painterResource(pieces.getValue(c)),null,modifier)
}

@Composable
fun BoardPanel(vm: ChessModel, modifier: Modifier) {
    val s = vm.state
    val g = s.game
    val p = g.position
    Column(modifier) {
        Player(vm,s.flipped)
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp))) {
            val unit = maxWidth / 8
            val targets = p.legal.filter { it.from==vm.selected }.map { it.to }
            fun x(i: Int) = boardColumn(i,s.flipped)
            fun y(i: Int) = boardRow(i,s.flipped)
            val last = g.last
            var previous by remember { mutableStateOf(g) }
            val travel = remember { Animatable(1f) }
            LaunchedEffect(g) {
                val forward = g.cursor==previous.cursor+1 && g.start===previous.start
                previous=g
                if (forward && last!=null) {
                    travel.snapTo(0f)
                    travel.animateTo(1f,tween(175))
                } else travel.snapTo(1f)
            }
            for (i in 0..63) {
                val cell = p.board[i]
                val whiteSquare = (i%8+i/8)%2==1
                val ink = if (whiteSquare) dark else light
                val color = when {
                    i==vm.selected -> Color(0xff68eaaa)
                    p.check && cell==(if(p.white) 'K' else 'k') -> Color(0xffef7168)
                    i==last?.from || i==last?.to -> if (whiteSquare) Color(0xffe6f499) else Color(0xffacc861)
                    whiteSquare -> light
                    else -> dark
                }
                val offset = Modifier.absoluteOffset(unit*x(i),unit*y(i)).size(unit)
                Box(offset.background(color).semantics {
                    contentDescription = square(i)+ if (cell=='.') " empty" else
                        " ${if (cell.isUpperCase()) "white" else "black"} ${names[cell.lowercaseChar()]}"
                }.clickable { vm.tap(i) }) {
                    if (x(i)==0) Text((1+i/8).toString(),Modifier.padding(start=2.dp),ink,fontSize=9.sp,lineHeight=10.sp)
                    if (y(i)==7) Text(square(i).take(1),Modifier.align(Alignment.BottomEnd).padding(end=2.dp),ink,fontSize=9.sp,lineHeight=10.sp)
                    if (i in targets) {
                        val hint = Color(0x620a352a)
                        Box(Modifier.align(Alignment.Center).then(if (cell=='.') Modifier.size(unit*.29f).background(hint,CircleShape)
                            else Modifier.size(unit*.94f).border(4.dp,hint,CircleShape)))
                    }
                }
                if (cell!='.') {
                    val moving = last!=null && i==last.to
                    val motion = if (moving && last!=null) Modifier.absoluteOffset {
                        val d = unit.toPx()*(1-travel.value)
                        IntOffset(((x(last.from)-x(i))*d).toInt(),((y(last.from)-y(i))*d).toInt())
                    } else Modifier
                    Piece(cell,offset.zIndex(if(moving) 2f else 1f).then(motion).padding(unit*.045f))
                }
            }
            if (vm.arrows) {
                MoveArrows(vm.analysis.recommendations(p),s.flipped,Modifier.matchParentSize().zIndex(3f))
            }
        }
        Player(vm,!s.flipped)
        if (s.mode==Mode.STUDY) {
            val v = vm.analysis.main
            val fraction = when {
                g.outcome=="1-0" -> 1f
                g.outcome=="0-1" -> 0f
                v?.cp==null -> .5f
                v.mate -> if (v.cp>0) 1f else 0f
                else -> .5f+.48f*tanh(v.cp/550f)
            }
            val amount by animateFloatAsState(fraction,label="White evaluation")
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color(0xff394442))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(amount).background(if (v?.cp==null && g.outcome=="*") Color.Transparent else light))
            }
        }
    }
}

@Composable
private fun Player(vm: ChessModel, white: Boolean) {
    val s = vm.state
    val turn = s.game.position.white==white && s.game.outcome=="*"
    val bot = s.mode==Mode.BOT && white!=s.humanWhite
    Row(Modifier.fillMaxWidth().height(42.dp),verticalAlignment=Alignment.CenterVertically) {
        Piece(if (white) 'K' else 'k',Modifier.size(26.dp).background(if (white) dark else light,RoundedCornerShape(6.dp)).padding(2.dp))
        Spacer(Modifier.width(9.dp))
        Text(when { bot -> "Stockfish 19"; s.mode==Mode.BOT -> "You"; white -> "White"; else -> "Black" },style=MaterialTheme.typography.titleSmall)
        if (bot) Text("   Lv ${s.limits.skill}",color=Muted,fontSize=12.sp)
        Spacer(Modifier.weight(1f))
        if (turn) {
            Box(Modifier.size(6.dp).background(Mint,CircleShape))
            Text("  "+if (bot) vm.analysis.status.label else s.game.status, color=Mint,fontSize=12.sp)
        } else if (!white && s.game.outcome!="*") Text(s.game.status,color=Mint,fontSize=12.sp)
        else if (s.mode==Mode.STUDY && s.game.outcome=="*") {
            val a=vm.analysis
            val move=s.game.position.legal.find { it.uci==a.recommendation }
            val summary=listOfNotNull(a.status.label,move?.let { s.game.position.san(it) },a.main?.score)
            Text(summary.joinToString("  ·  "),color=if (a.error==null) Mint else MaterialTheme.colorScheme.error,fontSize=12.sp)
        }
    }
}

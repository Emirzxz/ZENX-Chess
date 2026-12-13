package com.zenx.chess.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenx.chess.chess.square
import com.zenx.chess.engine.Analysis
import com.zenx.chess.sandbox.Layout

// The renderer reads raw cells even on kingless boards. It never generates moves.
@Composable
fun SandboxBoard(
    board: Layout, flipped: Boolean, selected: Int?, targets: Set<Int>,
    pattern: Boolean, analysis: Analysis?, onSquare: (Int)->Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))) {
        val side = maxWidth/8
        for (i in board.cells.indices) {
            val x = boardColumn(i,flipped)
            val y = boardRow(i,flipped)
            val piece = board.cells[i]
            val picked = selected==i
            val mark = if (pattern) Color(0xffffc354) else Color(0xff196a51)
            val tint = when {
                selected==i -> Mint
                pattern && i in targets -> Color(0xffffdc95)
                (x+y)%2==0 -> Color(0xffe1ead7)
                else -> Color(0xff588373)
            }
            Box(Modifier.absoluteOffset(side*x,side*y).size(side).background(tint)
                .testTag("square-${square(i)}")
                .semantics { this.selected = picked; contentDescription="${square(i)} ${if (piece=='.') "empty" else piece.toString()}" }
                .clickable { onSquare(i) },contentAlignment=Alignment.Center) {
                if (piece!='.') Piece(piece,Modifier.fillMaxSize(.9f))
                if (i in targets) {
                    if (piece=='.') Box(Modifier.size(side*.27f).background(mark,CircleShape))
                    else Box(Modifier.fillMaxSize(.94f).border(3.dp,mark,CircleShape))
                }
                val ink = if (tint==Color(0xff588373)) Color.White else Color(0xff315d4a)
                if (x==0) Text(square(i).takeLast(1),Modifier.align(Alignment.TopStart).padding(start=2.dp),ink,fontSize=9.sp)
                if (y==7) Text(square(i).take(1),Modifier.align(Alignment.BottomEnd).padding(end=2.dp),ink,fontSize=9.sp)
            }
        }
        if (analysis!=null) board.standard?.let {
            MoveArrows(analysis.recommendations(it),flipped,Modifier.matchParentSize())
        }
    }
}

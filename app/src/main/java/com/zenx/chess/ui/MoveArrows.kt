package com.zenx.chess.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import com.zenx.chess.chess.Move

private val palette = listOf(Color(0xff52ff9f), Color(0xffffc354), Color(0xff70ccff),
    Color(0xffefa0ff), Color(0xffff8676))
fun pvColor(rank: Int) = palette[rank-1]

@Composable
fun MoveArrows(moves: List<Pair<Int,Move>>, flipped: Boolean, modifier: Modifier) {
    if (moves.isEmpty()) return
    Canvas(modifier) {
        val unit = size.minDimension/8f
        fun center(i: Int) = Offset(boardColumn(i,flipped)+.5f, boardRow(i,flipped)+.5f)*unit
        // Promotions can share both endpoints. Fan those arrows within the same two cells.
        val routes = moves.groupBy { (_,m) -> m.from to m.to }
        for (entry in moves.asReversed()) {
            val (rank,m) = entry
            val group = routes.getValue(m.from to m.to)
            val primary = rank==1
            val vector = center(m.to)-center(m.from)
            val dir = vector/vector.getDistance()
            val side = Offset(-dir.y,dir.x)
            val shift = side*((group.indexOf(entry)-(group.size-1)*.5f)*unit*.21f)
            val start = center(m.from)+shift
            val tip = center(m.to)+shift
            val scale = unit * (if (primary) 1f else .73f) / (if (group.size>1) 1.9f else 1f)
            val neck = tip-dir*(scale*.39f)
            val shaft = side*(scale*.077f)
            val head = side*(scale*.22f)
            val arrow = Path().apply {
                fun point(p: Offset) = lineTo(p.x,p.y)
                moveTo(start.x+shaft.x,start.y+shaft.y)
                point(neck+shaft)
                point(neck+head)
                point(tip)
                point(neck-head)
                point(neck-shaft)
                point(start-shaft)
                close()
            }
            drawPath(arrow,Color(0xb8101e20),style=Stroke(unit*.052f,join=StrokeJoin.Round))
            drawPath(arrow,pvColor(rank),alpha=if (primary) .94f else .82f)
        }
    }
}

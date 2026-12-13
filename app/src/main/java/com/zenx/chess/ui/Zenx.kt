package com.zenx.chess.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import com.zenx.chess.ChessModel
import com.zenx.chess.R
import com.zenx.chess.chess.*
import com.zenx.chess.data.Mode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val Mint = Color(0xff65e6a3)
val Muted = Color(0xffa0b2ad)
private val panel = Color(0xff192422)
private val scheme = darkColorScheme(primary=Mint,onPrimary=Color(0xff08281b),background=Color(0xff0c1413),
    surface=panel, onSurface=Color(0xfff1f6f3), onBackground=Color(0xfff1f6f3),secondary=Mint,
    secondaryContainer=Color(0xff23543f),onSecondaryContainer=Mint,surfaceContainerHigh=Color(0xff202f2c))

enum class Sheet { GAME, ENGINE, FILES, LIBRARY, RESET, ABOUT }

@Composable
fun Zenx(vm: ChessModel) {
    MaterialTheme(colorScheme=scheme) {
        val snack = remember { SnackbarHostState() }
        LaunchedEffect(vm) { vm.notices.collect { snack.showSnackbar(it) } }
        var dialog by remember { mutableStateOf<Sheet?>(null) }
        Scaffold(snackbarHost={ SnackbarHost(snack) }) { padding ->
            if (vm.busy) Box(Modifier.fillMaxSize(), contentAlignment=Alignment.Center) { CircularProgressIndicator() }
            else if (vm.sandbox!=null) SandboxScreen(vm,Modifier.padding(padding))
            else BoxWithConstraints(Modifier.padding(padding).fillMaxSize().padding(horizontal=12.dp)) {
                val open: (Sheet)->Unit = { dialog=it }
                if (maxWidth>650.dp && maxWidth>maxHeight) {
                    val boardWidth = minOf(maxWidth*.53f,(maxHeight-98.dp).coerceAtLeast(170.dp))
                    Row(Modifier.fillMaxSize(),verticalAlignment=Alignment.CenterVertically) {
                        BoardPanel(vm,Modifier.width(boardWidth))
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                            Header(vm,open)
                            Controls(vm,open)
                        }
                    }
                } else Column(Modifier.widthIn(max=560.dp).fillMaxWidth().align(Alignment.TopCenter).verticalScroll(rememberScrollState())) {
                    Header(vm,open)
                    BoardPanel(vm,Modifier.fillMaxWidth())
                    Controls(vm,open)
                }
                Dialogs(vm,dialog) { dialog=it }
            }
        }
    }
}

@Composable
private fun Header(vm: ChessModel, open: (Sheet)->Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(56.dp),verticalAlignment=Alignment.CenterVertically) {
        Image(painterResource(R.drawable.mark),null,Modifier.size(29.dp))
        Text("  ZENX",fontWeight=FontWeight.Black,fontSize=20.sp,letterSpacing=1.sp)
        Spacer(Modifier.weight(1f))
        TextButton(onClick={ open(Sheet.GAME) },contentPadding=PaddingValues(horizontal=5.dp)) {
            Text(vm.state.mode.title)
            Icon(Icons.Rounded.ExpandMore,null)
        }
        Box {
            Tool(Icons.Rounded.MoreVert,"Game menu") { menu=true }
            DropdownMenu(menu,{ menu=false }) {
                fun action(block: ()->Unit) { menu=false; block() }
                DropdownMenuItem({Text("Custom Sandbox")},{ action { vm.enterSandbox() } })
                DropdownMenuItem({Text("New game")},{ action { open(Sheet.RESET) } })
                DropdownMenuItem({Text("Save game")},{ action { vm.save() } })
                DropdownMenuItem({Text("Saved games")},{ action { open(Sheet.LIBRARY) } })
                DropdownMenuItem({Text("Import / export")},{ action { open(Sheet.FILES) } })
                DropdownMenuItem({Text("Engine settings")},{ action { open(Sheet.ENGINE) } })
                DropdownMenuItem({Text("About & licenses")},{ action { open(Sheet.ABOUT) } })
            }
        }
    }
}

@Composable
fun Tool(icon: ImageVector, description: String, enabled: Boolean=true, click: ()->Unit) {
    IconButton(onClick=click, enabled=enabled) { Icon(icon,description) }
}

@Composable
private fun Controls(vm: ChessModel, open: (Sheet)->Unit) {
    val s = vm.state
    val g = s.game
    val history = rememberLazyListState()
    LaunchedEffect(g.cursor,g.line.size) {
        if (g.cursor>0) history.animateScrollToItem(g.cursor-1) else history.scrollToItem(0)
    }
    Row(Modifier.fillMaxWidth().height(48.dp),verticalAlignment=Alignment.CenterVertically) {
        Text("MOVES  ",color=Muted,fontWeight=FontWeight.Bold,fontSize=11.sp,letterSpacing=1.sp)
        if (g.line.isEmpty()) Text("Starting position",fontSize=14.sp,color=Muted)
        else LazyRow(state=history,horizontalArrangement=Arrangement.spacedBy(3.dp)) {
            items(g.line.size) { i ->
                val focus = i==g.cursor-1
                Text(g.label(i),Modifier.clip(RoundedCornerShape(6.dp)).background(if(focus) Mint else panel)
                    .clickable { vm.jump(i+1) }.padding(horizontal=9.dp,vertical=6.dp),
                    color=if(focus) scheme.background else Color.White,fontSize=14.sp,fontWeight=FontWeight.Medium)
            }
        }
    }
    Row(Modifier.fillMaxWidth().background(panel,RoundedCornerShape(14.dp)),horizontalArrangement=Arrangement.SpaceEvenly) {
        Tool(Icons.Rounded.SwapVert,"Flip board") { vm.flip() }
        Tool(Icons.Rounded.FirstPage,"Start",g.cursor>0) { vm.jump(0) }
        Tool(Icons.Rounded.ChevronLeft,"Undo",g.cursor>0) { vm.jump(g.cursor-1) }
        Tool(Icons.Rounded.ChevronRight,"Redo",vm.reviewing) { vm.jump(g.cursor+1) }
        Tool(Icons.Rounded.LastPage,"End",vm.reviewing) { vm.jump(g.line.size) }
        Tool(Icons.Rounded.AddBox,"New game") { open(Sheet.RESET) }
    }
    Spacer(Modifier.height(10.dp))
    if (s.mode==Mode.BOT && vm.reviewing && vm.opponent) {
        Button({vm.resumePlay()}) { Text("Resume Stockfish from here") }
    }
    if (g.outcome!="*" && g.position.legal.isNotEmpty() && !g.position.insufficient) {
        TextButton({vm.change(s.copy(game=Game(g.position),mode=Mode.STUDY,enabled=true))},
            enabled=g.position.half<100) { Text("Analyze as new position") }
    }
    if (s.mode!=Mode.LOCAL) EnginePanel(vm,open)
    else TextButton({vm.change(s.copy(mode=Mode.STUDY,enabled=true))}) { Text("Analyze position") }
    Spacer(Modifier.height(16.dp))
}

@Composable
fun EnginePanel(vm: ChessModel, open: (Sheet)->Unit) {
    val editor=vm.sandbox
    val s=vm.state
    val previous=vm.lastReply
    val a=previous?.second ?: vm.analysis
    val main=a.main
    val study=editor!=null || s.mode==Mode.STUDY
    Column(Modifier.fillMaxWidth().background(panel,RoundedCornerShape(14.dp)).padding(horizontal=12.dp,vertical=6.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Icon(Icons.Rounded.Memory,null,tint=Mint)
            Column(Modifier.padding(start=8.dp).weight(1f)) {
                Text("Stockfish 19",fontWeight=FontWeight.Bold,fontSize=15.sp)
                Text(a.status.label, fontSize=13.sp, color=if (a.error==null) Mint else scheme.error)
            }
            Tool(Icons.Rounded.Tune,"Engine settings") { open(Sheet.ENGINE) }
            if (editor!=null) Switch(vm.sandboxAnalysis,vm::changeSandboxAnalysis)
            else if (study) Switch(s.enabled,{vm.change(s.copy(enabled=it))})
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
            val metrics = listOfNotNull(main?.depth?.let { "Depth $it" }, main?.nps?.let { "%,d N/s".format(it) })
            Text(metrics.joinToString("  ·  "),Modifier.weight(1f),color=Muted,fontSize=12.sp)
            FilterChip(vm.arrows,vm::toggleArrows,{ Text("Arrows") },leadingIcon={
                Icon(Icons.Rounded.NorthEast,null,Modifier.size(16.dp))
            })
        }
        a.retryNotice?.let { Text(it,color=Muted,fontSize=13.sp) }
        if (a.error!=null) {
            Text(a.error,color=scheme.error,fontSize=13.sp)
            TextButton({vm.restart()}) { Text("Restart engine") }
        } else {
            val pos=if (editor!=null) editor.board.standard ?: return@Column else previous?.first ?: s.game.position
            val best=pos.legal.find { it.uci==a.recommendation }
            if (best!=null) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text(if (previous!=null) "Last reply" else "Best move",color=Muted,fontSize=13.sp)
                Text("  ${pos.san(best)}",color=Mint,fontWeight=FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                if (study) TextButton({
                    if (editor!=null) vm.editSandbox(editor.playStandard(best)) else vm.play(best)
                }) { Text("Play move") }
            }
            if (a.best!=null && main?.cp==null) Text("No evaluation supplied by Stockfish.",color=Muted,fontSize=12.sp)
            for (line in a.lines) key(pos,line.rank) {
                val san by produceState("",pos,line.moves) {
                    value = withContext(Dispatchers.Default) {
                        var p=pos
                        buildList {
                            for (move in line.moves.take(16)) {
                                val m=p.legal.find { it.uci==move } ?: break
                                val next=p.play(m)
                                add(p.san(m,next))
                                p=next
                            }
                        }.joinToString("  ")
                    }
                }
                Row(Modifier.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text("PV${line.rank}  ",color=pvColor(line.rank),fontSize=12.sp,fontWeight=FontWeight.Bold)
                    Text(line.score,Modifier.widthIn(min=62.dp).background(Color(0xff243a32),RoundedCornerShape(5.dp)).padding(5.dp),
                        fontSize=13.sp,color=pvColor(line.rank),fontFamily=FontFamily.Monospace)
                    Text(san,Modifier.padding(start=10.dp).horizontalScroll(rememberScrollState()),maxLines=1,fontSize=14.sp)
                }
            }
        }
    }
}

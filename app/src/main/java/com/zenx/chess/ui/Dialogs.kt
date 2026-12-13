package com.zenx.chess.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import com.zenx.chess.ChessModel
import com.zenx.chess.chess.*
import com.zenx.chess.data.*
import kotlin.math.roundToInt

@Composable
private fun DialogBox(title: String, close: ()->Unit, content: @Composable ColumnScope.()->Unit) {
    AlertDialog(onDismissRequest=close,title={ Text(title) },text={
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),content=content)
    },confirmButton={ TextButton(close) { Text("Close") } })
}

@Composable
fun Dialogs(vm: ChessModel, dialog: Sheet?, show: (Sheet?)->Unit) {
    val s=vm.state
    val close: ()->Unit = {show(null)}
    if (vm.promotion.isNotEmpty()) DialogBox("Promote pawn",vm::deselect) {
        Row {
            vm.promotion.forEach { m ->
                val c=m.promotion.first()
                IconButton({vm.play(m)}) { Piece(if (s.game.position.white) c.uppercaseChar() else c, Modifier.size(42.dp)) }
            }
        }
    }
    when (dialog) {
        Sheet.GAME, Sheet.RESET -> DialogBox(if(dialog==Sheet.RESET) "New game" else "Game mode",close) {
            if (dialog==Sheet.GAME) OutlinedButton({close();vm.enterSandbox()},Modifier.fillMaxWidth()) {
                Text("Custom Sandbox")
            }
            var mode by remember { mutableStateOf(s.mode) }
            var white by remember { mutableStateOf(s.humanWhite) }
            var skill by remember { mutableIntStateOf(s.limits.skill) }
            for (item in Mode.entries) Row(Modifier.fillMaxWidth().clickable {mode=item},verticalAlignment=Alignment.CenterVertically) {
                RadioButton(item==mode,{mode=item})
                Text(item.title)
            }
            if (mode==Mode.BOT) {
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    FilterChip(white,{white=true},{ Text("White") })
                    FilterChip(!white,{white=false},{ Text("Black") })
                }
                Setting("Skill",skill,0,20) { skill=it }
            }
            val next=s.copy(mode=mode,humanWhite=white,flipped=if(mode==Mode.BOT) !white else s.flipped,
                limits=s.limits.copy(skill=skill),enabled=true)
            if(dialog==Sheet.GAME) Button({vm.change(next);close()},Modifier.fillMaxWidth()) { Text("Use current position") }
            if(s.game.line.isNotEmpty()) Text("A new game replaces this timeline. Save first to keep it.",color=Muted)
            OutlinedButton({vm.change(next.copy(game=Game()));close()},Modifier.fillMaxWidth()) { Text("Start new game") }
        }
        Sheet.ENGINE -> DialogBox("Stockfish 19",close) {
            var l by remember { mutableStateOf(s.limits) }
            Text("ARM64  /  NNUE  /  1 thread  /  16 MB hash",color=Mint)
            Text("Search stops at the first limit reached.",Modifier.padding(vertical=12.dp))
            Setting("Depth",l.depth,1,32) { l=l.copy(depth=it) }
            Setting("Time (ms)",l.millis,250,10000,250) { l=l.copy(millis=it) }
            Setting("Analysis lines",l.lines,1,5) { l=l.copy(lines=it) }
            Setting("Opponent skill",l.skill,0,20) { l=l.copy(skill=it) }
            Button({vm.change(s.copy(limits=l));close()},Modifier.fillMaxWidth()) {Text("Apply")}
            TextButton({vm.restart();close()}) { Text("Restart engine") }
        }
        Sheet.LIBRARY -> DialogBox("Saved games",close) {
            if (vm.names.isEmpty()) Text("Use Save game in the menu to keep a snapshot.")
            vm.names.forEach { name ->
                Row(verticalAlignment=Alignment.CenterVertically) {
                    TextButton({vm.load(name);close()},Modifier.weight(1f)) { Text(name) }
                    Tool(Icons.Rounded.Delete,"Delete $name") { vm.delete(name) }
                }
            }
        }
        Sheet.ABOUT -> DialogBox("ZENX Chess",close) {
            val assets=LocalContext.current.assets
            var doc by remember { mutableStateOf("NOTICE") }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                for (file in listOf("NOTICE","LICENSE","AUTHORS")) TextButton({doc=file}) { Text(file) }
            }
            Text(remember(doc) { assets.open(doc).bufferedReader().use { it.readText() } },fontSize=12.sp)
        }
        Sheet.FILES -> Files(vm,close)
        null -> Unit
    }
}

@Composable
private fun Setting(label: String, value: Int, min: Int, max: Int, step: Int=1, change: (Int)->Unit) {
    Text("$label  ·  $value")
    Slider(value.toFloat(),{change((it/step).roundToInt()*step)},valueRange=min.toFloat()..max.toFloat(),steps=(max-min)/step-1)
}

@Composable
private fun Files(vm: ChessModel, close: ()->Unit) {
    var fen by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    val g=vm.state.game
    val content=remember(g,fen) { if(fen) g.position.fen else Pgn.write(g) }
    val save=rememberLauncherForActivityResult(CreateDocument("text/plain")) { uri ->
        if (uri!=null) {vm.export(uri,content);close()}
    }
    val open=rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri!=null) {vm.importGame("",fen,uri);close()}
    }
    DialogBox("Import / export",close) {
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            FilterChip(!fen,{fen=false},{Text("PGN")})
            FilterChip(fen,{fen=true},{Text("FEN")})
        }
        Text("Export current ${if(fen) "position" else "line"}",color=Mint)
        androidx.compose.foundation.text.selection.SelectionContainer {
            Text(content,Modifier.heightIn(max=120.dp).verticalScroll(rememberScrollState()).padding(vertical=8.dp),fontSize=13.sp)
        }
        Button({save.launch("ZENX."+if(fen) "fen" else "pgn")},Modifier.fillMaxWidth()) { Text("Save to file") }
        HorizontalDivider(Modifier.padding(vertical=14.dp))
        Text("Import replaces the active game.")
        OutlinedTextField(text,{if(it.length<=200000) text=it},label={Text(if(fen) "Paste FEN" else "Paste PGN")},maxLines=5)
        Row {
            TextButton({vm.importGame(text,fen);close()},enabled=text.isNotBlank()) {Text("Import text")}
            TextButton({open.launch(arrayOf("*/*"))}) { Text("Open file") }
        }
    }
}

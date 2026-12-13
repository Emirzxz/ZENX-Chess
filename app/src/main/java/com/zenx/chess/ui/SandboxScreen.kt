package com.zenx.chess.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenx.chess.ChessModel
import com.zenx.chess.chess.Game
import com.zenx.chess.chess.square
import com.zenx.chess.sandbox.EditTool
import com.zenx.chess.sandbox.SPAWN_TYPES

@Composable
fun SandboxScreen(vm: ChessModel, modifier: Modifier) {
    val box = vm.sandbox ?: return
    val b = box.board
    var flipped by rememberSaveable { mutableStateOf(vm.state.flipped) }
    val tool = box.tool
    val piece = box.kind
    val white = box.spawnWhite
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var leaving by remember { mutableStateOf(false) }
    fun exit() {
        if (box.canUndo || box.canRedo) leaving=true else vm.exitSandbox()
    }
    BackHandler { exit() }
    val from = box.selected
    val pattern = tool==EditTool.PATTERN
    val targets = when {
        from==null -> emptySet()
        pattern -> b.patternTargets(from)
        box.illegal -> emptySet() // Every other cell is available; don't obscure all 63.
        else -> box.targets(from)
    }
    val boardContent: @Composable ()->Unit = {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Tool(Icons.AutoMirrored.Rounded.ArrowBack,"Return to standard chess") { exit() }
            Text("Custom Sandbox",Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=18.sp)
            Tool(Icons.Rounded.SwapVert,"Flip sandbox") { flipped=!flipped }
        }
        SandboxBoard(b,flipped,from,targets,pattern,
            vm.analysis.takeIf { vm.arrows && !pattern && from==null },vm::tapSandbox)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Tool(Icons.AutoMirrored.Rounded.Undo,"Undo sandbox action",box.canUndo) {
                vm.editSandbox { undo() }
            }
            Tool(Icons.AutoMirrored.Rounded.Redo,"Redo sandbox action",box.canRedo) {
                vm.editSandbox { redo() }
            }
            Spacer(Modifier.weight(1f))
            TextButton({vm.editSandbox { applyEdit(board.switchSide()) }}) { Text((if (b.white) "White" else "Black")+" to move  ⇄") }
        }
    }
    val controls: @Composable ()->Unit = {
        val pos=b.standard
        if (pos==null) {
            Text("Custom Position - Standard Engine Analysis Unavailable",color=MaterialTheme.colorScheme.error,
                fontWeight=FontWeight.Bold)
            Hint(b.compatibility.reason.orEmpty())
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            for (t in EditTool.entries) {
                if (t==EditTool.PATTERN) continue
                FilterChip(tool==t,{ vm.editSandbox { choose(t) } },{Text(t.title)})
            }
        }
        when (tool) {
            EditTool.SPAWN -> {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("Piece color",color=Muted)
                    FilterChip(white,{vm.editSandbox { copy(spawnWhite=true) }},{Text("White")})
                    FilterChip(!white,{vm.editSandbox { copy(spawnWhite=false) }},{Text("Black")})
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                    for (kind in SPAWN_TYPES) {
                        val name=when(kind) { 'R'->"Rook"; 'B'->"Bishop"; 'N'->"Knight"; 'Q'->"Queen"; else->"Pawn" }
                        Column(Modifier.testTag("spawn-$kind").clickable {vm.editSandbox { copy(kind=kind) }}.padding(3.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                            Piece(if (white) kind else kind.lowercaseChar(), Modifier.size(44.dp)
                                .background(if (piece==kind) Mint else Color(0xff8ca49b),RoundedCornerShape(8.dp)).padding(3.dp))
                            Text(name,fontSize=12.sp,color=if (piece==kind) Mint else Muted)
                        }
                    }
                }
                Hint("Tap an empty square to spawn or an occupied square to replace. Kings cannot be spawned.")
            }
            EditTool.REMOVE -> Hint("Tap any piece to remove it. Undo or Reset Board restores removed kings.")
            EditTool.PATTERN -> {
                Hint(if (from==null) "Choose a piece on the board to edit its jumps."
                    else "From ${square(from)}, tap destinations to add or remove jumps for every matching piece of this color. Tap the origin to finish.")
                if (from!=null) {
                    val jumps=b.patterns[b.cells[from]].orEmpty()
                    Text(jumps.joinToString("  ") { "(${it.files}, ${it.ranks})" }.ifEmpty { "No jumps yet" },color=Mint)
                    TextButton({vm.editSandbox { applyEdit(board.copy(patterns=board.patterns-board.cells[from])) }},enabled=jumps.isNotEmpty()) {Text("Clear piece pattern")}
                }
                TextButton({vm.editSandbox { choose(EditTool.MOVE) }}) { Text("Done editing") }
            }
            EditTool.MOVE -> Hint(when {
                box.illegal -> "Free move: tap any piece, then any other square. Friendly captures allowed."
                box.custom -> "Standard moves plus saved jumps. Use Edit pattern to create jumps."
                b.standard==null -> "Edit the position or allow illegal moves to move pieces freely."
                else -> "Select a piece, then a highlighted legal destination."
            })
        }
        if (box.custom && !pattern) TextButton({vm.editSandbox { choose(EditTool.PATTERN) }}) {
            Text("Edit pattern  ·  ${b.patterns.values.sumOf { it.size }} saved jumps")
        }
        ToggleRow("Custom Moves",box.custom) { enabled ->
            vm.editSandbox { customMoves(enabled) }
        }
        ToggleRow("Allow Illegal Moves",box.illegal) { enabled ->
            vm.editSandbox { allowIllegal(enabled) }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            OutlinedButton({vm.editSandbox { applyEdit(board.clear()) }},Modifier.weight(1f)) { Text("Clear Board") }
            OutlinedButton({vm.editSandbox { applyEdit(board.reset()) }},Modifier.weight(1f)) { Text("Reset Board") }
        }
        Spacer(Modifier.height(10.dp))
        if (pos!=null) {
            val game=remember(pos) { Game(pos) }
            Hint(if (game.outcome!="*") game.status else "Stockfish evaluates standard moves only. Custom jumps are not included.")
            EnginePanel(vm) { sheet=it }
        }
        TextButton({exit()},Modifier.fillMaxWidth()) { Text("Return to standard chess") }
        Spacer(Modifier.height(16.dp))
    }
    BoxWithConstraints(modifier.fillMaxSize().padding(horizontal=12.dp)) {
        if (maxWidth>650.dp && maxWidth>maxHeight) {
            val width=minOf(maxWidth*.52f,(maxHeight-104.dp).coerceAtLeast(175.dp))
            Row(Modifier.fillMaxSize(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.width(width).verticalScroll(rememberScrollState())) { boardContent() }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { controls() }
            }
        } else Column(Modifier.widthIn(max=560.dp).fillMaxWidth().align(Alignment.TopCenter).verticalScroll(rememberScrollState())) {
            boardContent(); controls()
        }
    }
    Dialogs(vm,sheet) {sheet=it}
    val dest=box.promotionTarget
    if (dest!=null && from!=null) AlertDialog(onDismissRequest={vm.editSandbox { choose(EditTool.MOVE) }},title={Text("Promote pawn")},text={
        Row {
            for (kind in "qrbn") IconButton({
                vm.editSandbox { promote(kind) }
            }) { Piece(if(b.white) kind.uppercaseChar() else kind,Modifier.size(42.dp)) }
        }
    },confirmButton={TextButton({vm.editSandbox { choose(EditTool.MOVE) }}) {Text("Cancel")}})
    if (leaving) AlertDialog(onDismissRequest={leaving=false},title={Text("Leave sandbox?")},
        text={Text("Sandbox edits will be discarded. Your standard game is unchanged.")},
        confirmButton={TextButton(vm::exitSandbox) {Text("Leave")}},
        dismissButton={TextButton({leaving=false}) {Text("Keep editing")}})
}

@Composable
private fun Hint(message: String) {
    Text(message,Modifier.padding(vertical=6.dp),color=Muted,fontSize=13.sp,lineHeight=18.sp)
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, change: (Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked,role=Role.Switch,onValueChange=change),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f))
        Switch(checked,null)
    }
}

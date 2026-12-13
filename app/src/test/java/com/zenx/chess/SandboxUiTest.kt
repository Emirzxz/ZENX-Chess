package com.zenx.chess

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.zenx.chess.chess.Position
import com.zenx.chess.chess.index
import com.zenx.chess.sandbox.Sandbox
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Run the real activity, including the menu, scrolling, touch hit-testing and ViewModel.
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34], qualifiers="w412dp-h915dp-port")
class SandboxUiTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private lateinit var model: ChessModel
    private fun sandbox(): Sandbox = ui.runOnIdle { checkNotNull(model.sandbox) }
    private fun button(label: String) = ui.onNodeWithText(label).performScrollTo().performClick()
    private fun icon(label: String) = ui.onNodeWithContentDescription(label).performScrollTo().performClick()
    private fun tap(sq: String) {
        ui.onNodeWithTag("square-$sq").performScrollTo().assertIsDisplayed().performTouchInput { click() }
    }
    private fun expect(sq: String, piece: Char) {
        val actual = sandbox().board.cells[index(sq)]
        check(actual==piece) { "$sq: expected $piece, found $actual" }
        ui.onNodeWithTag("square-$sq").assertContentDescriptionEquals("$sq ${if (piece=='.') "empty" else piece.toString()}")
    }
    private fun undo() = icon("Undo sandbox action")
    private fun redo() = icon("Redo sandbox action")

    @Before fun openEditor() {
        model=ViewModelProvider(ui.activity)[ChessModel::class.java]
        ui.waitUntil(15000) { !model.busy }
        ui.onNodeWithContentDescription("Game menu").performClick()
        ui.onNodeWithText("Custom Sandbox").performClick()
        expect("e1",'K')
    }

    @Test fun spawnReplaceRemoveBothColors() {
        button("Clear Board")
        ui.onNodeWithText("Custom Position - Standard Engine Analysis Unavailable").assertExists()
        button("Spawn Piece")
        ui.onNodeWithTag("spawn-K").assertDoesNotExist()
        for (white in listOf(false,true)) {
            button(if (white) "White" else "Black")
            for ((file,kind) in "RNBQP".withIndex()) {
                val square="${'a'+file}4"
                val expected=if (white) kind else kind.lowercaseChar()
                ui.onNodeWithTag("spawn-$kind").performScrollTo().performClick()
                tap(square)
                expect(square,expected)
                undo(); expect(square,if (white) kind.lowercaseChar() else '.')
                redo(); expect(square,expected)
            }
        }
        button("Remove Piece"); tap("c4"); expect("c4",'.')
        undo(); expect("c4",'B'); redo(); expect("c4",'.')
    }

    @Test fun freeMovesAndHistory() {
        button("Allow Illegal Moves")
        check(sandbox().illegal)
        undo(); check(!sandbox().illegal); redo(); check(sandbox().illegal)
        tap("a1"); ui.onNodeWithTag("square-a1").assertIsSelected()
        tap("a4"); expect("a4",'R'); expect("a2",'P'); expect("a1",'.')
        undo(); expect("a1",'R'); redo(); expect("a4",'R')
        tap("a4"); tap("c2"); expect("c2",'R'); expect("a4",'.')
        undo(); expect("c2",'P'); redo(); expect("c2",'R')
        tap("b2"); tap("h1"); expect("h1",'P'); expect("b2",'.')
        icon("Flip sandbox"); tap("h1"); tap("a8"); expect("a8",'P')
        button("Reset Board"); button("Allow Illegal Moves")
        check(!sandbox().illegal)
        tap("a1"); tap("c3"); expect("a1",'R'); expect("c3",'.')
        tap("e2"); tap("e4"); expect("e4",'P')
        button("Clear Board"); check(sandbox().board.cells.all { it=='.' })
        undo(); expect("e4",'P'); redo(); expect("e4",'.')
        button("Reset Board"); check(sandbox().board.cells==Position.parse().board)
        undo(); expect("e1",'.'); redo(); expect("e1",'K')
    }

    @Test fun patternAndStandardGameIsolation() {
        button("Custom Moves")
        tap("a1"); tap("c3"); button("Done editing")
        tap("a1"); tap("c3"); expect("c3",'R')
        undo(); button("Custom Moves"); check(!sandbox().custom)
        tap("a1"); tap("c3"); expect("c3",'.')
        icon("Return to standard chess")
        ui.onNodeWithText("Leave").performClick()
        ui.runOnIdle {
            check(model.sandbox==null && model.state.game.position.board==Position.parse().board)
        }
    }
}

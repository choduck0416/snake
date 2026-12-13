package org.example.snake

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs

private val Bg = Color(0xFF0A0F0A)
private val Fg = Color(0xFF33FF66)
private val Dim = Color(0xFF1E7A3A)
private val Food = Color(0xFFFFCC33)
private val Danger = Color(0xFFFF5555)

private val ConsoleText = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 18.sp,
    lineHeight = 20.sp,
    color = Fg,
    shadow = Shadow(color = Fg.copy(alpha = 0.6f), blurRadius = 8f),
)

private val BootLines = listOf(
    "SNAKE-OS v1.0",
    "memory check ........ 640K OK",
    "loading snake.exe ... done",
    "",
)

@Composable
@Preview
fun App() {
    val game = remember { SnakeGame() }
    var frame by remember { mutableStateOf(0) }
    var bootShown by remember { mutableStateOf(0) }
    var cursorOn by remember { mutableStateOf(true) }
    val focus = remember { FocusRequester() }

    fun redraw() { frame++ }

    LaunchedEffect(Unit) {
        focus.requestFocus()
        while (bootShown < BootLines.size) { delay(220); bootShown++ }
    }
    LaunchedEffect(Unit) {
        while (true) { delay(500); cursorOn = !cursorOn }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(game.tickMillis)
            if (game.status == Status.RUNNING) { game.tick(); redraw() }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionUp, Key.W -> game.turn(Dir.UP)
                    Key.DirectionDown, Key.S -> game.turn(Dir.DOWN)
                    Key.DirectionLeft, Key.A -> game.turn(Dir.LEFT)
                    Key.DirectionRight, Key.D -> game.turn(Dir.RIGHT)
                    Key.Spacebar, Key.P -> game.togglePause()
                    Key.Enter, Key.R -> if (game.status == Status.OVER) game.reset()
                    else -> return@onPreviewKeyEvent false
                }
                redraw()
                true
            }
            .pointerInput(Unit) {
                var total = Offset.Zero
                detectDragGestures(
                    onDragStart = { total = Offset.Zero },
                    onDragEnd = {
                        if (game.status == Status.OVER) game.reset()
                        else if (abs(total.x) > abs(total.y)) {
                            game.turn(if (total.x > 0) Dir.RIGHT else Dir.LEFT)
                        } else {
                            game.turn(if (total.y > 0) Dir.DOWN else Dir.UP)
                        }
                        redraw()
                    },
                ) { _, drag -> total += drag }
            }
            .safeContentPadding()
            .padding(16.dp),
    ) {
        val screen = remember(frame, cursorOn, bootShown) {
            buildAnnotatedString {
                withStyle(SpanStyle(color = Dim)) {
                    append(BootLines.take(bootShown).joinToString("\n"))
                }
                if (bootShown >= BootLines.size) {
                    append("\n")
                    append(renderScreen(game, cursorOn))
                }
            }
        }
        TerminalText(screen, ConsoleText)
    }
}

private fun renderScreen(game: SnakeGame, cursorOn: Boolean) = buildAnnotatedString {
    val body = game.snake.toHashSet()
    val head = game.snake.first()
    val cursor = if (cursorOn) "█" else " "

    append("C:\\GAMES> snake.exe\n\n")
    append("  SCORE: ${game.score.toString().padStart(4, '0')}")
    append("    HIGH: ${game.highScore.toString().padStart(4, '0')}")
    append("    SPEED: ${(140 - game.tickMillis) / 2 + 1}\n")

    val edge = "+" + "-".repeat(game.width * 2) + "+\n"
    withStyle(SpanStyle(color = Dim)) { append(edge) }
    for (y in 0 until game.height) {
        withStyle(SpanStyle(color = Dim)) { append("|") }
        for (x in 0 until game.width) {
            val c = Cell(x, y)
            when {
                c == head && game.status == Status.OVER ->
                    withStyle(SpanStyle(color = Danger)) { append("XX") }
                c == head -> append("@@")
                c in body -> append("[]")
                c == game.food -> withStyle(SpanStyle(color = Food)) { append("<>") }
                else -> withStyle(SpanStyle(color = Dim.copy(alpha = 0.35f))) { append(" .") }
            }
        }
        withStyle(SpanStyle(color = Dim)) { append("|\n") }
    }
    withStyle(SpanStyle(color = Dim)) { append(edge) }
    append("\n")

    when (game.status) {
        Status.READY -> append("> PRESS ARROW / WASD TO START  $cursor")
        Status.RUNNING -> append("> MOVE: ARROWS/WASD   PAUSE: SPACE  $cursor")
        Status.PAUSED -> append("> *** PAUSED ***  SPACE TO RESUME  $cursor")
        Status.OVER -> {
            withStyle(SpanStyle(color = Danger)) { append("> GAME OVER  ") }
            append("ENTER/R TO RESTART  $cursor")
        }
    }
}

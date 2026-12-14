package org.example.snake

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private val Bg = Color(0xFF0A0F0A)
private val Fg = Color(0xFF33FF66)
private val Dim = Color(0xFF1E7A3A)
private val Food = Color(0xFFFFCC33)
private val Danger = Color(0xFFFF5555)
private val Warning = Color(0xFFFF9933)
private val Gold = Color(0xFFFFE14D)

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
		"made by Bjy .... done",
    "",
)

private val Logo = listOf(
    " ____  _   _    _    _  _______ ",
    "/ ___|| \\ | |  / \\  | |/ / ____|",
    "\\___ \\|  \\| | / _ \\ | ' /|  _|  ",
    " ___) | |\\  |/ ___ \\| . \\| |___ ",
    "|____/|_| \\_/_/   \\_\\_|\\_\\_____|",
)

private class ScreenShape {
    var portrait = false
}

private enum class Screen { MENU, GAME, DEAD, NAME, BOARD }

private enum class DeadChoice(val label: String, val plain: String) {
    SAVE("YES, SAVE", "SAVE"),
    RETRY("NO, RETRY", "RETRY"),
    MENU("NO, MENU", "MENU"),
}

private enum class Action { UP, DOWN, LEFT, RIGHT, NEXT, OK, BACK, PAUSE, RETRY }

private sealed interface BoardState {
    data object Loading : BoardState
    data object Disabled : BoardState
    data class Error(val message: String) : BoardState
    data class Loaded(val entries: List<ScoreEntry>) : BoardState
}

@Composable
@Preview
fun App() {
    val game = remember { SnakeGame() }
    val leaderboard = remember { Leaderboard() }
    val scope = rememberCoroutineScope()

    var screen by remember { mutableStateOf(Screen.MENU) }
    var menuIndex by remember { mutableStateOf(0) }
    var name by remember { mutableStateOf("") }
    var board by remember { mutableStateOf<BoardState>(BoardState.Loading) }
    var mine by remember { mutableStateOf<ScoreEntry?>(null) }
    var deadIndex by remember { mutableStateOf(0) }

    var frame by remember { mutableStateOf(0) }
    var bootShown by remember { mutableStateOf(0) }
    var cursorOn by remember { mutableStateOf(true) }
    val focus = remember { FocusRequester() }
    val nameFocus = remember { FocusRequester() }
    val shape = remember { ScreenShape() }

    fun redraw() { frame++ }

    fun openBoard(submit: ScoreEntry? = null) {
        screen = Screen.BOARD
        mine = submit
        if (!leaderboard.enabled) { board = BoardState.Disabled; return }
        board = BoardState.Loading
        scope.launch {
            board = try {
                if (submit != null) leaderboard.submit(submit)
                BoardState.Loaded(leaderboard.top())
            } catch (e: Exception) {
                BoardState.Error(e.message ?: "unknown error")
            }
        }
    }

    fun startGame() {
        if (shape.portrait) game.reset(16, 24) else game.reset(24, 16)
        screen = Screen.GAME
    }

    fun deadChoices() =
        if (game.score > 0 && leaderboard.enabled) DeadChoice.entries
        else listOf(DeadChoice.RETRY, DeadChoice.MENU)

    fun showDeath() {
        deadIndex = 0
        screen = Screen.DEAD
    }

    fun submitName() {
        val clean = Leaderboard.cleanName(name)
        if (clean.isEmpty()) return
        name = clean
        openBoard(ScoreEntry(clean, game.score))
    }

    fun onAction(a: Action) {
        when (screen) {
            Screen.MENU -> when (a) {
                Action.UP, Action.DOWN, Action.NEXT -> menuIndex = 1 - menuIndex
                Action.OK -> if (menuIndex == 0) startGame() else openBoard()
                else -> Unit
            }
            Screen.GAME -> when {
                game.status == Status.OVER -> if (a == Action.OK) showDeath()
                else -> when (a) {
                    Action.OK -> game.togglePause()
                    Action.UP -> game.turn(Dir.UP)
                    Action.DOWN -> game.turn(Dir.DOWN)
                    Action.LEFT -> game.turn(Dir.LEFT)
                    Action.RIGHT -> game.turn(Dir.RIGHT)
                    Action.PAUSE -> game.togglePause()
                    Action.BACK -> if (game.status == Status.PAUSED) screen = Screen.MENU else game.togglePause()
                    else -> Unit
                }
            }
            Screen.DEAD -> {
                val choices = deadChoices()
                when (a) {
                    Action.UP -> deadIndex = (deadIndex + choices.size - 1) % choices.size
                    Action.DOWN, Action.NEXT -> deadIndex = (deadIndex + 1) % choices.size
                    Action.RETRY -> startGame()
                    Action.BACK -> screen = Screen.MENU
                    Action.OK -> when (choices[deadIndex]) {
                        DeadChoice.SAVE -> screen = Screen.NAME
                        DeadChoice.RETRY -> startGame()
                        DeadChoice.MENU -> screen = Screen.MENU
                    }
                    else -> Unit
                }
            }
            Screen.NAME -> when (a) {
                Action.OK -> submitName()
                Action.BACK -> screen = Screen.MENU
                else -> Unit
            }
            Screen.BOARD -> when (a) {
                Action.OK, Action.BACK -> screen = Screen.MENU
                Action.RETRY -> startGame()
                else -> Unit
            }
        }
        redraw()
    }

    LaunchedEffect(Unit) {
        while (bootShown < BootLines.size) { delay(220); bootShown++ }
    }
    LaunchedEffect(Unit) {
        while (true) { delay(500); cursorOn = !cursorOn }
    }
    LaunchedEffect(screen) {
        focus.requestFocus()
        while (screen == Screen.GAME) {
            delay(game.tickMillis)
            if (game.status == Status.RUNNING) {
                game.tick()
                redraw()
                if (game.status == Status.OVER) {
                    delay(900)
                    if (screen == Screen.GAME) showDeath()
                }
            }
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
                if (e.isCtrlPressed || e.isMetaPressed || e.isAltPressed) return@onPreviewKeyEvent false
                if (screen == Screen.NAME && e.key != Key.Enter && e.key != Key.NumPadEnter && e.key != Key.Escape) {
                    name = when (e.key) {
                        Key.Backspace -> name.dropLast(1)
                        else -> Leaderboard.cleanName(name + e.utf16CodePoint.toChar())
                    }
                    return@onPreviewKeyEvent true
                }
                val action = when (e.key) {
                    Key.Enter, Key.NumPadEnter -> Action.OK
                    Key.Escape -> Action.BACK
                    else -> when (e.key) {
                        Key.DirectionUp, Key.W -> Action.UP
                        Key.DirectionDown, Key.S -> Action.DOWN
                        Key.DirectionLeft, Key.A -> Action.LEFT
                        Key.DirectionRight, Key.D -> Action.RIGHT
                        Key.Tab -> if (e.isShiftPressed) Action.UP else Action.NEXT
                        Key.Spacebar -> if (screen == Screen.GAME) Action.PAUSE else Action.OK
                        Key.P -> Action.PAUSE
                        Key.R -> Action.RETRY
                        else -> null
                    }
                } ?: return@onPreviewKeyEvent false
                onAction(action)
                true
            }
            .pointerInput(Unit) {
                detectTapGestures {
                    if (screen == Screen.NAME) nameFocus.requestFocus() else onAction(Action.OK)
                }
            }
            .pointerInput(Unit) {
                var total = Offset.Zero
                detectDragGestures(
                    onDragStart = { total = Offset.Zero },
                    onDragEnd = {
                        onAction(
                            if (abs(total.x) > abs(total.y)) {
                                if (total.x > 0) Action.RIGHT else Action.LEFT
                            } else {
                                if (total.y > 0) Action.DOWN else Action.UP
                            }
                        )
                    },
                ) { _, drag -> total += drag }
            }
            .safeContentPadding()
            .padding(16.dp),
    ) {
        if (screen == Screen.NAME) BasicTextField(
            value = name,
            onValueChange = { name = Leaderboard.cleanName(it) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onAction(Action.OK) }),
            modifier = Modifier.size(1.dp).alpha(0f).focusRequester(nameFocus),
        )

        val text = remember(frame, cursorOn, bootShown, screen, menuIndex, deadIndex, name, board) {
            val cursor = if (cursorOn) "█" else " "
            when (screen) {
                Screen.MENU -> menuScreen(bootShown, menuIndex, cursor)
                Screen.GAME -> gameScreen(game, cursorOn, cursor)
                Screen.DEAD -> deadScreen(game, deadChoices(), deadIndex, cursor)
                Screen.NAME -> nameScreen(game.score, name, cursor)
                Screen.BOARD -> boardScreen(board, mine, cursor)
            }
        }
        BoxWithConstraints {
            shape.portrait = maxHeight > maxWidth
            if (shape.portrait) TerminalText(text, ConsoleText, fitCols = 40, fitRows = 34)
            else TerminalText(text, ConsoleText)
        }
    }
}

private fun AnnotatedString.Builder.dim(s: String) = withStyle(SpanStyle(color = Dim)) { append(s) }

private fun AnnotatedString.Builder.prompt() = append("C:\\GAMES> snake.exe\n\n")

private fun menuScreen(bootShown: Int, index: Int, cursor: String) = buildAnnotatedString {
    dim(BootLines.take(bootShown).joinToString("\n"))
    if (bootShown < BootLines.size) return@buildAnnotatedString
    append("\n")
    prompt()
    Logo.forEach { append("  $it\n") }
    append("\n\n")
    listOf("START GAME", "LEADERBOARD").forEachIndexed { i, item ->
        if (i == index) append("     > $item\n") else dim("       $item\n")
    }
    append("\n\n")
    dim("  TAB/SWIPE: SELECT   ENTER/TAP: OK\n\n")
    append("> $cursor")
}

private fun gameScreen(game: SnakeGame, blinkOn: Boolean, cursor: String) = buildAnnotatedString {
    val body = game.snake.toHashSet()
    val head = game.snake.first()

    prompt()
    append(" SCORE ${game.score.toString().padStart(4, '0')}")
    append("  HIGH ${game.highScore.toString().padStart(4, '0')}")
    append("  SPEED ${game.speed}")
    if (game.rage == Rage.ACTIVE) withStyle(SpanStyle(color = Danger)) { append(" !!") }
    append("\n")

    val edge = "+" + "-".repeat(game.width * 2) + "+\n"
    dim(edge)
    for (y in 0 until game.height) {
        dim("|")
        for (x in 0 until game.width) {
            val c = Cell(x, y)
            when {
                c == head && game.status == Status.OVER ->
                    withStyle(SpanStyle(color = Danger)) { append("XX") }
                c == head -> when (game.rage) {
                    Rage.NONE -> append("@@")
                    Rage.WARNING -> withStyle(SpanStyle(color = Warning)) { append("@@") }
                    Rage.ACTIVE -> withStyle(SpanStyle(color = Danger)) { append("@@") }
                }
                c in body -> append("[]")
                c == game.food -> withStyle(SpanStyle(color = Food)) { append("<>") }
                c == game.golden && (blinkOn || !game.goldenBlinking) ->
                    withStyle(SpanStyle(color = Gold)) { append("$$") }
                else -> withStyle(SpanStyle(color = Dim.copy(alpha = 0.35f))) { append(" .") }
            }
        }
        dim("|\n")
    }
    dim(edge)
    append("\n")

    when (game.status) {
        Status.READY -> append("> ARROWS/WASD/SWIPE TO START $cursor")
        Status.RUNNING -> when (game.rage) {
            Rage.NONE ->
                if (game.bonusFlash > 0) {
                    withStyle(SpanStyle(color = Gold)) { append("> $$ +${SnakeGame.GOLDEN_POINTS} BONUS $$  $cursor") }
                } else {
                    append("> PAUSE: SPACE / TAP  $cursor")
                }
            Rage.WARNING -> withStyle(SpanStyle(color = Warning)) { append("> !! HEATING UP...  $cursor") }
            Rage.ACTIVE -> withStyle(SpanStyle(color = Danger)) { append("> !!! RAGE MODE !!!  $cursor") }
        }
        Status.PAUSED -> {
            append("> *** PAUSED ***\n")
            dim("  SPACE/TAP: RESUME   ESC: MENU  ")
            append(cursor)
        }
        Status.OVER -> withStyle(SpanStyle(color = Danger)) { append("> GAME OVER  $cursor") }
    }
}

private fun deadScreen(game: SnakeGame, choices: List<DeadChoice>, index: Int, cursor: String) = buildAnnotatedString {
    prompt()
    withStyle(SpanStyle(color = Danger)) {
        append("  +------------------------------+\n")
        append("  |                              |\n")
        append("  |        Y O U   D I E D       |\n")
        append("  |                              |\n")
        append("  +------------------------------+\n")
    }
    append("\n")
    append("  SCORE  ${game.score.toString().padStart(4, '0')}")
    append("     BEST   ${game.highScore.toString().padStart(4, '0')}\n")
    append("  LENGTH ${game.snake.size.toString().padStart(4)}")
    append("     SPEED  ${game.speed.toString().padStart(4)}\n\n\n")
    if (DeadChoice.SAVE in choices) append("  SAVE YOUR SCORE?\n\n") else append("  TRY AGAIN?\n\n")
    choices.forEachIndexed { i, choice ->
        val label = if (DeadChoice.SAVE in choices) choice.label else choice.plain
        if (i == index) append("     > $label\n") else dim("       $label\n")
    }
    append("\n\n")
    dim("  TAB/SWIPE: SELECT   ENTER/TAP: OK\n\n")
    append("> $cursor")
}

private fun nameScreen(score: Int, name: String, cursor: String) = buildAnnotatedString {
    prompt()
    append("  NEW RECORD\n\n")
    append("  SCORE: ${score.toString().padStart(4, '0')}\n\n")
    dim("  ENTER YOUR NAME\n")
    dim("  A-Z 0-9 _ -  MAX ${Leaderboard.MAX_NAME}\n\n")
    append("  NAME: $name$cursor\n\n\n")
    dim("  ENTER: SAVE   ESC: SKIP\n")
    dim("  MOBILE: TAP TO OPEN KEYBOARD")
}

private fun boardScreen(state: BoardState, mine: ScoreEntry?, cursor: String) = buildAnnotatedString {
    prompt()
    append("  === LEADERBOARD ===\n\n")
    when (state) {
        BoardState.Loading -> append("  LOADING...\n")
        BoardState.Disabled -> withStyle(SpanStyle(color = Danger)) { append("  RANKING NOT CONFIGURED\n") }
        is BoardState.Error -> withStyle(SpanStyle(color = Danger)) {
            append("  CONNECTION FAILED\n  ${state.message.take(34)}\n")
        }
        is BoardState.Loaded -> {
            dim("  RANK  NAME            SCORE\n")
            dim("  ----  ------------    -----\n")
            if (state.entries.isEmpty()) append("  NO RECORDS YET\n")
            var highlighted = false
            state.entries.forEachIndexed { i, e ->
                val line = "  ${(i + 1).toString().padStart(4)}  ${e.name.padEnd(Leaderboard.MAX_NAME)}    ${e.score.toString().padStart(5)}\n"
                if (!highlighted && e == mine) {
                    highlighted = true
                    withStyle(SpanStyle(color = Food)) { append(line) }
                } else {
                    append(line)
                }
            }
        }
    }
    append("\n\n")
    dim("  ENTER/ESC/TAP: MENU   R: PLAY\n\n")
    append("> $cursor")
}

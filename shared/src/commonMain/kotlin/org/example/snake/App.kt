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
import androidx.compose.ui.text.input.KeyboardType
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

private enum class Screen { MENU, MODES, GAME, DEAD, AUTH, BOARD }

private enum class MenuItem { START, RANKING, ACCOUNT }

private data class ModeItem(val title: String, val about: String, val mode: Mode?)

private val ModeItems = listOf(
    ModeItem("CLASSIC", "THE ORIGINAL. WALLS KILL.", Mode.CLASSIC),
    ModeItem("NO WALLS", "EDGES WRAP AROUND.", Mode.NO_WALL),
    ModeItem("SPEED", "STARTS FAST. RAGE ANY TIME.", Mode.SPEED),
    ModeItem("MAZE", "DODGE THE BLOCKS.", Mode.MAZE),
    ModeItem("MULTIPLAYER", "1 VS 1 ONLINE. COMING SOON.", null),
)

private enum class DeadChoice(val label: String, val plain: String) {
    SAVE("YES, SAVE", "SAVE"),
    RETRY("NO, RETRY", "RETRY"),
    MENU("NO, MENU", "MENU"),
}

private const val AUTH_ID = 0
private const val AUTH_PASS = 1
private const val AUTH_LOGIN = 2
private const val AUTH_SIGNUP = 3

private enum class Action { UP, DOWN, LEFT, RIGHT, NEXT, OK, BACK, PAUSE, RETRY }

private sealed interface BoardState {
    data object Loading : BoardState
    data object Disabled : BoardState
    data class Error(val message: String) : BoardState
    data class Loaded(val entries: List<ScoreEntry>) : BoardState
}

private fun errorText(e: Exception): String = when (val code = (e as? OnlineException)?.code) {
    null -> "CONNECTION FAILED"
    "NAME_TAKEN" -> "THAT ID IS ALREADY TAKEN"
    "BAD_LOGIN" -> "WRONG ID OR PASSWORD"
    "BAD_NAME" -> "ID: 2-12 OF A-Z 0-9 _ -"
    "BAD_PASS" -> "PASSWORD: 4-32 CHARACTERS"
    "NO_SESSION" -> "SESSION EXPIRED. LOGIN AGAIN"
    else -> if (code.startsWith("Could not find")) "SERVER NOT SET UP YET" else "SERVER: ${code.take(26)}"
}

@Composable
@Preview
fun App() {
    val game = remember { SnakeGame() }
    val online = remember { Online() }
    val scope = rememberCoroutineScope()

    var screen by remember { mutableStateOf(Screen.MENU) }
    var menuIndex by remember { mutableStateOf(0) }
    var menuNote by remember { mutableStateOf<String?>(null) }
    var modeIndex by remember { mutableStateOf(0) }
    var modeNote by remember { mutableStateOf<String?>(null) }
    var deadIndex by remember { mutableStateOf(0) }

    var token by remember { mutableStateOf(loadSetting("token")) }
    var user by remember { mutableStateOf(loadSetting("user")) }
    var idText by remember { mutableStateOf(loadSetting("user") ?: "") }
    var passText by remember { mutableStateOf("") }
    var authIndex by remember { mutableStateOf(AUTH_ID) }
    var authNote by remember { mutableStateOf<String?>(null) }
    var authError by remember { mutableStateOf(false) }
    var pendingSave by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    var boardMode by remember { mutableStateOf(Mode.CLASSIC) }
    var board by remember { mutableStateOf<BoardState>(BoardState.Loading) }

    var frame by remember { mutableStateOf(0) }
    var bootShown by remember { mutableStateOf(0) }
    var cursorOn by remember { mutableStateOf(true) }
    val focus = remember { FocusRequester() }
    val fieldFocus = remember { FocusRequester() }
    val shape = remember { ScreenShape() }

    fun redraw() { frame++ }

    fun menuItems() = MenuItem.entries

    fun setLogin(newToken: String?, newUser: String?) {
        token = newToken
        user = newUser
        saveSetting("token", newToken)
        saveSetting("user", newUser)
    }

    fun openAuth(save: Boolean, note: String? = null, error: Boolean = false) {
        pendingSave = save
        passText = ""
        authIndex = if (idText.isEmpty()) AUTH_ID else AUTH_PASS
        authNote = note
        authError = error
        screen = Screen.AUTH
    }

    fun openBoard(mode: Mode, submit: Boolean = false) {
        screen = Screen.BOARD
        boardMode = mode
        if (!online.enabled) { board = BoardState.Disabled; return }
        board = BoardState.Loading
        val score = game.score
        val currentToken = token
        scope.launch {
            try {
                if (submit && currentToken != null) online.submit(currentToken, mode, score)
                val entries = online.top(mode)
                if (boardMode == mode) board = BoardState.Loaded(entries)
            } catch (e: Exception) {
                if ((e as? OnlineException)?.code == "NO_SESSION") {
                    setLogin(null, null)
                    openAuth(save = true, note = errorText(e), error = true)
                } else if (boardMode == mode) {
                    board = BoardState.Error(errorText(e))
                }
            }
        }
    }

    fun startGame(mode: Mode = game.mode) {
        if (shape.portrait) game.reset(16, 24, mode) else game.reset(24, 16, mode)
        screen = Screen.GAME
    }

    fun deadChoices() =
        if (game.score > 0 && online.enabled) DeadChoice.entries
        else listOf(DeadChoice.RETRY, DeadChoice.MENU)

    fun showDeath() {
        deadIndex = 0
        screen = Screen.DEAD
    }

    fun authenticate(signUp: Boolean) {
        val id = Online.cleanName(idText)
        idText = id
        authError = true
        if (id.length < Online.MIN_NAME) { authNote = "ID: 2-12 OF A-Z 0-9 _ -"; authIndex = AUTH_ID; return }
        if (passText.length < Online.MIN_PASS) { authNote = "PASSWORD: 4-32 CHARACTERS"; authIndex = AUTH_PASS; return }
        busy = true
        authError = false
        authNote = if (signUp) "CREATING ACCOUNT..." else "LOGGING IN..."
        val pass = passText
        scope.launch {
            try {
                val newToken = if (signUp) online.signUp(id, pass) else online.signIn(id, pass)
                val name = runCatching { online.whoami(newToken) }.getOrNull() ?: id
                setLogin(newToken, name)
                passText = ""
                if (pendingSave) {
                    pendingSave = false
                    openBoard(game.mode, submit = true)
                } else {
                    menuNote = "WELCOME, $name"
                    screen = Screen.MENU
                }
            } catch (e: Exception) {
                authError = true
                authNote = errorText(e)
            } finally {
                busy = false
                redraw()
            }
        }
    }

    fun logout() {
        val old = token
        setLogin(null, null)
        passText = ""
        menuNote = "LOGGED OUT"
        if (old != null) scope.launch { runCatching { online.signOut(old) } }
    }

    fun onAction(a: Action) {
        if (busy) return
        when (screen) {
            Screen.MENU -> {
                val items = menuItems()
                when (a) {
                    Action.UP -> menuIndex = (menuIndex + items.size - 1) % items.size
                    Action.DOWN, Action.NEXT -> menuIndex = (menuIndex + 1) % items.size
                    Action.OK -> {
                        menuNote = null
                        when (items[menuIndex]) {
                            MenuItem.START -> { modeNote = null; screen = Screen.MODES }
                            MenuItem.RANKING -> openBoard(game.mode)
                            MenuItem.ACCOUNT -> if (token != null) logout() else openAuth(save = false)
                        }
                    }
                    else -> Unit
                }
            }
            Screen.MODES -> when (a) {
                Action.UP -> { modeIndex = (modeIndex + ModeItems.size - 1) % ModeItems.size; modeNote = null }
                Action.DOWN, Action.NEXT -> { modeIndex = (modeIndex + 1) % ModeItems.size; modeNote = null }
                Action.OK -> {
                    val mode = ModeItems[modeIndex].mode
                    if (mode != null) startGame(mode) else modeNote = "MULTIPLAYER IS NOT OPEN YET"
                }
                Action.BACK -> screen = Screen.MENU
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
                        DeadChoice.SAVE ->
                            if (token != null) openBoard(game.mode, submit = true)
                            else openAuth(save = true, note = "LOGIN OR SIGN UP TO SAVE")
                        DeadChoice.RETRY -> startGame()
                        DeadChoice.MENU -> screen = Screen.MENU
                    }
                    else -> Unit
                }
            }
            Screen.AUTH -> when (a) {
                Action.UP -> authIndex = (authIndex + 3) % 4
                Action.DOWN, Action.NEXT -> authIndex = (authIndex + 1) % 4
                Action.LEFT, Action.RIGHT -> when (authIndex) {
                    AUTH_LOGIN -> authIndex = AUTH_SIGNUP
                    AUTH_SIGNUP -> authIndex = AUTH_LOGIN
                }
                Action.OK -> when (authIndex) {
                    AUTH_ID -> authIndex = AUTH_PASS
                    AUTH_PASS, AUTH_LOGIN -> authenticate(signUp = false)
                    AUTH_SIGNUP -> authenticate(signUp = true)
                }
                Action.BACK -> if (pendingSave) { pendingSave = false; screen = Screen.DEAD } else screen = Screen.MENU
                else -> Unit
            }
            Screen.BOARD -> when (a) {
                Action.LEFT -> openBoard(Mode.entries[(boardMode.ordinal + Mode.entries.size - 1) % Mode.entries.size])
                Action.RIGHT -> openBoard(Mode.entries[(boardMode.ordinal + 1) % Mode.entries.size])
                Action.OK, Action.BACK -> screen = Screen.MENU
                Action.RETRY -> startGame(boardMode)
                else -> Unit
            }
        }
        redraw()
    }

    fun typeInto(e: androidx.compose.ui.input.key.KeyEvent): Boolean {
        if (screen != Screen.AUTH || busy || authIndex > AUTH_PASS) return false
        val ch = e.utf16CodePoint.toChar()
        when {
            e.key == Key.Backspace ->
                if (authIndex == AUTH_ID) idText = idText.dropLast(1) else passText = passText.dropLast(1)
            e.utf16CodePoint < 32 -> return false
            authIndex == AUTH_ID -> idText = Online.cleanName(idText + ch)
            else -> passText = Online.cleanPass(passText + ch)
        }
        authNote = null
        return true
    }

    LaunchedEffect(Unit) {
        while (bootShown < BootLines.size) { delay(220); bootShown++ }
    }
    LaunchedEffect(Unit) {
        while (true) { delay(500); cursorOn = !cursorOn }
    }
    LaunchedEffect(Unit) {
        val saved = token ?: return@LaunchedEffect
        try {
            val name = online.whoami(saved)
            if (name == null) setLogin(null, null) else setLogin(saved, name)
        } catch (_: Exception) {
        }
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
                val action = when (e.key) {
                    Key.Enter, Key.NumPadEnter -> Action.OK
                    Key.Escape -> Action.BACK
                    Key.Tab -> if (e.isShiftPressed) Action.UP else Action.NEXT
                    Key.DirectionUp -> Action.UP
                    Key.DirectionDown -> Action.DOWN
                    else -> {
                        if (typeInto(e)) return@onPreviewKeyEvent true
                        when (e.key) {
                            Key.W -> Action.UP
                            Key.S -> Action.DOWN
                            Key.DirectionLeft, Key.A -> Action.LEFT
                            Key.DirectionRight, Key.D -> Action.RIGHT
                            Key.Spacebar -> if (screen == Screen.GAME) Action.PAUSE else Action.OK
                            Key.P -> Action.PAUSE
                            Key.R -> Action.RETRY
                            else -> null
                        }
                    }
                } ?: return@onPreviewKeyEvent false
                onAction(action)
                true
            }
            .pointerInput(Unit) {
                detectTapGestures {
                    if (screen == Screen.AUTH && authIndex <= AUTH_PASS) fieldFocus.requestFocus()
                    else onAction(Action.OK)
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
        if (screen == Screen.AUTH && authIndex <= AUTH_PASS) {
            val onId = authIndex == AUTH_ID
            BasicTextField(
                value = if (onId) idText else passText,
                onValueChange = {
                    if (onId) idText = Online.cleanName(it) else passText = Online.cleanPass(it)
                    authNote = null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = if (onId) KeyboardType.Ascii else KeyboardType.Password,
                    imeAction = if (onId) ImeAction.Next else ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { onAction(Action.OK) },
                    onDone = { onAction(Action.OK) },
                ),
                modifier = Modifier.size(1.dp).alpha(0f).focusRequester(fieldFocus),
            )
        }

        val text = remember(
            frame, cursorOn, bootShown, screen, menuIndex, menuNote, modeIndex, modeNote, deadIndex,
            user, idText, passText, authIndex, authNote, authError, busy, board, boardMode,
        ) {
            val cursor = if (cursorOn) "█" else " "
            when (screen) {
                Screen.MENU -> menuScreen(bootShown, menuItems(), menuIndex, user, menuNote, cursor)
                Screen.MODES -> modesScreen(modeIndex, modeNote, cursor)
                Screen.GAME -> gameScreen(game, cursorOn, cursor)
                Screen.DEAD -> deadScreen(game, deadChoices(), deadIndex, user, cursor)
                Screen.AUTH -> authScreen(
                    idText, passText, authIndex, authNote, authError, busy,
                    if (pendingSave) game.score else null, cursor,
                )
                Screen.BOARD -> boardScreen(board, boardMode, user, cursor)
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

private fun AnnotatedString.Builder.prompt(arg: String = "") = append("C:\\GAMES> snake.exe$arg\n\n")

private fun AnnotatedString.Builder.choice(selected: Boolean, label: String) {
    if (selected) append("     > $label\n") else dim("       $label\n")
}

private fun AnnotatedString.Builder.note(text: String?, error: Boolean = false) {
    if (text == null) append("\n") else withStyle(SpanStyle(color = if (error) Danger else Food)) { append("  $text\n") }
}

private fun menuScreen(
    bootShown: Int,
    items: List<MenuItem>,
    index: Int,
    user: String?,
    note: String?,
    cursor: String,
) = buildAnnotatedString {
    dim(BootLines.take(bootShown).joinToString("\n"))
    if (bootShown < BootLines.size) return@buildAnnotatedString
    append("\n")
    prompt()
    Logo.forEach { append("  $it\n") }
    append("\n")
    dim("  PLAYER: ")
    if (user != null) append("$user\n") else dim("GUEST\n")
    append("\n")
    items.forEachIndexed { i, item ->
        val label = when (item) {
            MenuItem.START -> "START GAME"
            MenuItem.RANKING -> "RANKING"
            MenuItem.ACCOUNT -> if (user != null) "LOGOUT" else "LOGIN / SIGN UP"
        }
        choice(i == index, label)
    }
    append("\n")
    note(note)
    append("\n")
    dim("  TAB/SWIPE: SELECT   ENTER/TAP: OK\n\n")
    append("> $cursor")
}

private fun modesScreen(index: Int, note: String?, cursor: String) = buildAnnotatedString {
    prompt(" /mode")
    append("  === SELECT GAME MODE ===\n\n")
    ModeItems.forEachIndexed { i, item ->
        val label = if (item.mode == null) "${item.title}  [LOCKED]" else item.title
        when {
            i == index && item.mode == null -> dim("     > $label\n")
            else -> choice(i == index, label)
        }
    }
    append("\n")
    dim("  ${ModeItems[index].about}\n\n")
    note(note, error = true)
    append("\n")
    dim("  TAB/SWIPE: SELECT   ENTER/TAP: PLAY\n")
    dim("  ESC: BACK\n\n")
    append("> $cursor")
}

private fun gameScreen(game: SnakeGame, blinkOn: Boolean, cursor: String) = buildAnnotatedString {
    val body = game.snake.toHashSet()
    val head = game.snake.first()
    val open = game.mode == Mode.NO_WALL

    prompt(" /${game.mode.id}")
    append(" SCORE ${game.score.toString().padStart(4, '0')}")
    append("  HIGH ${game.highScore.toString().padStart(4, '0')}")
    append("  SPEED ${game.speed}")
    if (game.rage == Rage.ACTIVE) withStyle(SpanStyle(color = Danger)) { append(" !!") }
    append("\n")

    val edge = if (open) "+" + "- ".repeat(game.width) + "+\n" else "+" + "-".repeat(game.width * 2) + "+\n"
    val side = if (open) ":" else "|"
    dim(edge)
    for (y in 0 until game.height) {
        dim(side)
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
                c in game.walls -> dim("██")
                c == game.food -> withStyle(SpanStyle(color = Food)) { append("<>") }
                c == game.golden && (blinkOn || !game.goldenBlinking) ->
                    withStyle(SpanStyle(color = Gold)) { append("$$") }
                else -> withStyle(SpanStyle(color = Dim.copy(alpha = 0.35f))) { append(" .") }
            }
        }
        dim("$side\n")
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

private fun deadScreen(
    game: SnakeGame,
    choices: List<DeadChoice>,
    index: Int,
    user: String?,
    cursor: String,
) = buildAnnotatedString {
    prompt(" /${game.mode.id}")
    withStyle(SpanStyle(color = Danger)) {
        append("  +------------------------------+\n")
        append("  |                              |\n")
        append("  |        Y O U   D I E D       |\n")
        append("  |                              |\n")
        append("  +------------------------------+\n")
    }
    append("\n")
    append("  MODE   ${game.mode.title}\n")
    append("  SCORE  ${game.score.toString().padStart(4, '0')}")
    append("     BEST   ${game.highScore.toString().padStart(4, '0')}\n")
    append("  LENGTH ${game.snake.size.toString().padStart(4)}")
    append("     SPEED  ${game.speed.toString().padStart(4)}\n\n")
    if (DeadChoice.SAVE in choices) {
        append("  SAVE YOUR SCORE?\n")
        if (user != null) dim("  AS $user\n\n") else dim("  LOGIN REQUIRED\n\n")
    } else {
        append("  TRY AGAIN?\n\n")
    }
    choices.forEachIndexed { i, choice ->
        choice(i == index, if (DeadChoice.SAVE in choices) choice.label else choice.plain)
    }
    append("\n\n")
    dim("  TAB/SWIPE: SELECT   ENTER/TAP: OK\n\n")
    append("> $cursor")
}

private fun authScreen(
    id: String,
    pass: String,
    index: Int,
    note: String?,
    error: Boolean,
    busy: Boolean,
    saving: Int?,
    cursor: String,
) = buildAnnotatedString {
    prompt(" /login")
    append("  === LOGIN / SIGN UP ===\n\n")
    if (saving != null) dim("  SCORE ${saving.toString().padStart(4, '0')} WILL BE SAVED\n\n") else append("\n")

    fun field(i: Int, label: String, value: String) {
        val mark = if (i == index) "> " else "  "
        val line = "   $mark$label: $value"
        if (i == index) append(line + cursor + "\n") else dim("$line\n")
    }
    field(AUTH_ID, "ID      ", id)
    field(AUTH_PASS, "PASSWORD", "*".repeat(pass.length))
    append("\n")
    choice(index == AUTH_LOGIN, "LOGIN")
    choice(index == AUTH_SIGNUP, "SIGN UP")
    append("\n")
    if (busy) note(note) else note(note, error)
    append("\n")
    dim("  ID: 2-12 OF A-Z 0-9 _ -\n")
    dim("  PASSWORD: 4-32 CHARACTERS\n\n")
    dim("  TAB/SWIPE: MOVE   ENTER: OK\n")
    dim("  ESC: BACK   MOBILE: TAP TO TYPE\n")
}

private fun boardScreen(state: BoardState, mode: Mode, user: String?, cursor: String) = buildAnnotatedString {
    prompt(" /rank")
    append("  === RANKING ===\n\n")
    append("  <  ")
    withStyle(SpanStyle(color = Food)) { append(mode.title.padEnd(9)) }
    append("  >\n\n")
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
            state.entries.forEachIndexed { i, e ->
                val line = "  ${(i + 1).toString().padStart(4)}  ${e.name.padEnd(Online.MAX_NAME)}    ${e.score.toString().padStart(5)}\n"
                if (user != null && e.name.equals(user, ignoreCase = true)) {
                    withStyle(SpanStyle(color = Food)) { append(line) }
                } else {
                    append(line)
                }
            }
        }
    }
    append("\n\n")
    dim("  LEFT/RIGHT/SWIPE: MODE   R: PLAY\n")
    dim("  ENTER/ESC/TAP: MENU\n\n")
    append("> $cursor")
}

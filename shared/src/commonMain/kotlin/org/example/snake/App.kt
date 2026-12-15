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
import androidx.compose.ui.input.key.KeyEvent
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
private val Rival = Color(0xFF4DD8FF)

private val ConsoleText = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 18.sp,
    lineHeight = 20.sp,
    color = Fg,
    shadow = Shadow(color = Fg.copy(alpha = 0.6f), blurRadius = 8f),
)

private const val Credit = "made by Bjy"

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

private enum class Screen { TITLE, MENU, MODES, GAME, DEAD, AUTH, BOARD, MULTI, JOIN, MATCH, DELETE }

private enum class MenuItem(val label: String) {
    START("START GAME"),
    RANKING("RANKING"),
    LOGOUT("LOGOUT"),
    DELETE("DELETE ACCOUNT"),
}

private data class ModeItem(val title: String, val about: String, val mode: Mode?)

private val ModeItems = listOf(
    ModeItem("CLASSIC", "THE ORIGINAL. WALLS KILL.", Mode.CLASSIC),
    ModeItem("NO WALLS", "EDGES WRAP AROUND.", Mode.NO_WALL),
    ModeItem("SPEED", "STARTS FAST. RAGE ANY TIME.", Mode.SPEED),
    ModeItem("MAZE", "DODGE THE BLOCKS.", Mode.MAZE),
    ModeItem("MULTIPLAYER", "PLAY 1 VS 1 WITH A FRIEND.", null),
)

private enum class MultiItem(val label: String, val about: String) {
    BATTLE("CREATE BATTLE ROOM", "ONE BOARD. HIT THE RIVAL, YOU LOSE."),
    RACE("CREATE RACE ROOM", "SAME FOOD, 60 SECONDS. MOST POINTS WIN."),
    JOIN("JOIN ROOM", "ENTER YOUR FRIEND'S ROOM CODE."),
}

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

    var token by remember { mutableStateOf(loadSetting("token")) }
    var user by remember { mutableStateOf(loadSetting("user")) }

    var screen by remember { mutableStateOf(if (token != null && user != null) Screen.MENU else Screen.TITLE) }
    var menuIndex by remember { mutableStateOf(0) }
    var menuNote by remember { mutableStateOf<String?>(null) }
    var modeIndex by remember { mutableStateOf(0) }
    var multiIndex by remember { mutableStateOf(0) }
    var deadIndex by remember { mutableStateOf(0) }

    var idText by remember { mutableStateOf(loadSetting("user") ?: "") }
    var passText by remember { mutableStateOf("") }
    var authIndex by remember { mutableStateOf(AUTH_ID) }
    var authNote by remember { mutableStateOf<String?>(null) }
    var authError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    var boardMode by remember { mutableStateOf(Mode.CLASSIC) }
    var board by remember { mutableStateOf<BoardState>(BoardState.Loading) }

    var codeText by remember { mutableStateOf("") }
    var joinNote by remember { mutableStateOf<String?>(null) }
    var match by remember { mutableStateOf<Match?>(null) }
    var matchVersion by remember { mutableStateOf(0) }
    var resultIndex by remember { mutableStateOf(0) }

    var frame by remember { mutableStateOf(0) }
    var cursorOn by remember { mutableStateOf(true) }
    val focus = remember { FocusRequester() }
    val fieldFocus = remember { FocusRequester() }
    val shape = remember { ScreenShape() }

    fun redraw() { frame++ }

    fun loggedIn() = token != null && user != null

    fun setLogin(newToken: String?, newUser: String?) {
        token = newToken
        user = newUser
        saveSetting("token", newToken)
        saveSetting("user", newUser)
    }

    fun openAuth(note: String? = null, error: Boolean = false) {
        passText = ""
        authIndex = if (idText.isEmpty()) AUTH_ID else AUTH_PASS
        authNote = note
        authError = error
        screen = Screen.AUTH
    }

    fun sessionExpired(e: Exception) {
        match?.leave()
        match = null
        setLogin(null, null)
        openAuth(note = errorText(e), error = true)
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
                if ((e as? OnlineException)?.code == "NO_SESSION") sessionExpired(e)
                else if (boardMode == mode) board = BoardState.Error(errorText(e))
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
                menuIndex = 0
                menuNote = "WELCOME, $name"
                screen = Screen.MENU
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
        menuNote = null
        screen = Screen.TITLE
        if (old != null) scope.launch { runCatching { online.signOut(old) } }
    }

    fun deleteAccount() {
        val current = token ?: return
        if (passText.length < Online.MIN_PASS) { authNote = "TYPE YOUR PASSWORD"; authError = true; return }
        busy = true
        authError = false
        authNote = "DELETING..."
        val pass = passText
        scope.launch {
            try {
                online.deleteAccount(current, pass)
                setLogin(null, null)
                idText = ""
                passText = ""
                authNote = null
                screen = Screen.TITLE
            } catch (e: Exception) {
                authError = true
                authNote = if ((e as? OnlineException)?.code == "BAD_LOGIN") "WRONG PASSWORD" else errorText(e)
            } finally {
                busy = false
                redraw()
            }
        }
    }

    fun openMatch(code: String, side: Side, type: MatchType) {
        match?.leave()
        resultIndex = 0
        val m = Match(scope, code, side, type, user ?: "PLAYER") { matchVersion++ }
        match = m
        screen = Screen.MATCH
        m.start()
    }

    fun closeMatch() {
        match?.leave()
        match = null
        screen = Screen.MULTI
    }

    fun onMatchAction(m: Match, a: Action) {
        when (m.phase) {
            Phase.CONNECTING, Phase.WAITING, Phase.FAILED ->
                if (a == Action.BACK || (a == Action.OK && m.phase == Phase.FAILED)) closeMatch()
            Phase.COUNTDOWN, Phase.PLAYING -> when (a) {
                Action.UP -> m.input(Dir.UP)
                Action.DOWN -> m.input(Dir.DOWN)
                Action.LEFT -> m.input(Dir.LEFT)
                Action.RIGHT -> m.input(Dir.RIGHT)
                Action.BACK -> closeMatch()
                else -> Unit
            }
            Phase.RESULT -> when (a) {
                Action.UP, Action.DOWN, Action.NEXT -> resultIndex = 1 - resultIndex
                Action.RETRY -> m.rematch()
                Action.BACK -> closeMatch()
                Action.OK -> if (resultIndex == 0 && !m.peerGone) m.rematch() else closeMatch()
                else -> Unit
            }
        }
    }

    fun onAction(a: Action) {
        if (busy) return
        if (!loggedIn() && screen != Screen.TITLE && screen != Screen.AUTH) screen = Screen.TITLE
        when (screen) {
            Screen.TITLE -> if (a == Action.OK) openAuth()
            Screen.MENU -> {
                val items = MenuItem.entries
                when (a) {
                    Action.UP -> menuIndex = (menuIndex + items.size - 1) % items.size
                    Action.DOWN, Action.NEXT -> menuIndex = (menuIndex + 1) % items.size
                    Action.OK -> {
                        menuNote = null
                        when (items[menuIndex]) {
                            MenuItem.START -> screen = Screen.MODES
                            MenuItem.RANKING -> openBoard(game.mode)
                            MenuItem.LOGOUT -> logout()
                            MenuItem.DELETE -> {
                                passText = ""
                                authNote = null
                                authError = false
                                screen = Screen.DELETE
                            }
                        }
                    }
                    else -> Unit
                }
            }
            Screen.MODES -> when (a) {
                Action.UP -> modeIndex = (modeIndex + ModeItems.size - 1) % ModeItems.size
                Action.DOWN, Action.NEXT -> modeIndex = (modeIndex + 1) % ModeItems.size
                Action.OK -> {
                    val mode = ModeItems[modeIndex].mode
                    if (mode != null) startGame(mode) else screen = Screen.MULTI
                }
                Action.BACK -> screen = Screen.MENU
                else -> Unit
            }
            Screen.MULTI -> {
                val items = MultiItem.entries
                when (a) {
                    Action.UP -> multiIndex = (multiIndex + items.size - 1) % items.size
                    Action.DOWN, Action.NEXT -> multiIndex = (multiIndex + 1) % items.size
                    Action.OK -> when (items[multiIndex]) {
                        MultiItem.BATTLE -> openMatch(RealtimeRoom.newCode(), Side.HOST, MatchType.BATTLE)
                        MultiItem.RACE -> openMatch(RealtimeRoom.newCode(), Side.HOST, MatchType.RACE)
                        MultiItem.JOIN -> { codeText = ""; joinNote = null; screen = Screen.JOIN }
                    }
                    Action.BACK -> screen = Screen.MODES
                    else -> Unit
                }
            }
            Screen.JOIN -> when (a) {
                Action.OK ->
                    if (codeText.length == RealtimeRoom.CODE_LENGTH) openMatch(codeText, Side.GUEST, MatchType.BATTLE)
                    else joinNote = "THE CODE HAS ${RealtimeRoom.CODE_LENGTH} CHARACTERS"
                Action.BACK -> screen = Screen.MULTI
                else -> Unit
            }
            Screen.MATCH -> match?.let { onMatchAction(it, a) } ?: run { screen = Screen.MULTI }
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
                        DeadChoice.SAVE -> openBoard(game.mode, submit = true)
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
                Action.BACK -> screen = if (loggedIn()) Screen.MENU else Screen.TITLE
                else -> Unit
            }
            Screen.DELETE -> when (a) {
                Action.OK -> deleteAccount()
                Action.BACK -> { passText = ""; screen = Screen.MENU }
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

    fun isTyping() = (screen == Screen.AUTH && authIndex <= AUTH_PASS) || screen == Screen.JOIN || screen == Screen.DELETE

    fun typeInto(e: KeyEvent): Boolean {
        if (!isTyping() || busy) return false
        val ch = e.utf16CodePoint.toChar()
        when {
            e.key == Key.Backspace -> when {
                screen == Screen.JOIN -> codeText = codeText.dropLast(1)
                screen == Screen.DELETE -> passText = passText.dropLast(1)
                authIndex == AUTH_ID -> idText = idText.dropLast(1)
                else -> passText = passText.dropLast(1)
            }
            e.utf16CodePoint < 32 -> return false
            screen == Screen.JOIN -> codeText = RealtimeRoom.cleanCode(codeText + ch)
            screen == Screen.DELETE -> passText = Online.cleanPass(passText + ch)
            authIndex == AUTH_ID -> idText = Online.cleanName(idText + ch)
            else -> passText = Online.cleanPass(passText + ch)
        }
        authNote = null
        joinNote = null
        return true
    }

    LaunchedEffect(Unit) {
        while (true) { delay(500); cursorOn = !cursorOn }
    }
    LaunchedEffect(Unit) {
        val saved = token ?: return@LaunchedEffect
        try {
            val name = online.whoami(saved)
            if (name == null) {
                setLogin(null, null)
                screen = Screen.TITLE
            } else {
                setLogin(saved, name)
            }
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
                    if (isTyping()) fieldFocus.requestFocus() else onAction(Action.OK)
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
        if (isTyping()) {
            val field = when {
                screen == Screen.JOIN -> 2
                screen == Screen.DELETE -> 1
                authIndex == AUTH_ID -> 0
                else -> 1
            }
            BasicTextField(
                value = when (field) { 0 -> idText; 1 -> passText; else -> codeText },
                onValueChange = {
                    when (field) {
                        0 -> idText = Online.cleanName(it)
                        1 -> passText = Online.cleanPass(it)
                        else -> codeText = RealtimeRoom.cleanCode(it)
                    }
                    authNote = null
                    joinNote = null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = if (field == 2) KeyboardCapitalization.Characters else KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = if (field == 1) KeyboardType.Password else KeyboardType.Ascii,
                    imeAction = if (field == 0) ImeAction.Next else ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { onAction(Action.OK) },
                    onDone = { onAction(Action.OK) },
                ),
                modifier = Modifier.size(1.dp).alpha(0f).focusRequester(fieldFocus),
            )
        }

        val text = remember(
            frame, cursorOn, screen, menuIndex, menuNote, modeIndex, multiIndex, deadIndex,
            user, idText, passText, authIndex, authNote, authError, busy, board, boardMode,
            codeText, joinNote, matchVersion, resultIndex, match,
        ) {
            val cursor = if (cursorOn) "█" else " "
            when (screen) {
                Screen.TITLE -> titleScreen(cursor, shape.portrait)
                Screen.MENU -> menuScreen(MenuItem.entries, menuIndex, user, menuNote, cursor)
                Screen.MODES -> modesScreen(modeIndex, cursor)
                Screen.MULTI -> multiScreen(multiIndex, cursor)
                Screen.JOIN -> joinScreen(codeText, joinNote, cursor)
                Screen.MATCH -> match?.let { matchScreen(it, user ?: "", resultIndex, cursorOn, cursor) }
                    ?: AnnotatedString("")
                Screen.GAME -> gameScreen(game, cursorOn, cursor)
                Screen.DEAD -> deadScreen(game, deadChoices(), deadIndex, user, cursor)
                Screen.AUTH -> authScreen(idText, passText, authIndex, authNote, authError, busy, cursor)
                Screen.BOARD -> boardScreen(board, boardMode, user, cursor)
                Screen.DELETE -> deleteScreen(user ?: "", passText, authNote, authError, busy, cursor)
            }
        }
        BoxWithConstraints {
            shape.portrait = maxHeight > maxWidth
            val center = screen == Screen.TITLE
            if (shape.portrait) TerminalText(text, ConsoleText, fitCols = 40, fitRows = 34, center = center)
            else TerminalText(text, ConsoleText, center = center)
        }
    }
}

private fun AnnotatedString.Builder.dim(s: String) = withStyle(SpanStyle(color = Dim)) { append(s) }

private fun AnnotatedString.Builder.colored(color: Color, s: String) = withStyle(SpanStyle(color = color)) { append(s) }

private fun AnnotatedString.Builder.prompt(arg: String = "") = append("C:\\GAMES> snake.exe$arg\n\n")

private fun AnnotatedString.Builder.choice(selected: Boolean, label: String) {
    if (selected) append("     > $label\n") else dim("       $label\n")
}

private fun AnnotatedString.Builder.note(text: String?, error: Boolean = false) {
    if (text == null) append("\n") else colored(if (error) Danger else Food, "  $text\n")
}

private fun centered(s: String, width: Int): String {
    val pad = ((width - s.length) / 2).coerceAtLeast(0)
    return " ".repeat(pad) + s
}

private fun titleScreen(cursor: String, portrait: Boolean) = buildAnnotatedString {
    val width = Logo.maxOf { it.length }
    Logo.forEach { append("$it\n") }
    append("\n\n\n")
    append(centered("> LOGIN / SIGN UP $cursor", width))
    append("\n\n")
    dim(centered(if (portrait) "TAP TO START" else "PRESS ENTER", width))
    append("\n\n\n\n")
    dim(centered(Credit, width))
}

private fun menuScreen(
    items: List<MenuItem>,
    index: Int,
    user: String?,
    note: String?,
    cursor: String,
) = buildAnnotatedString {
    prompt()
    Logo.forEach { append("  $it\n") }
    append("\n")
    dim("  PLAYER: ")
    append("${user ?: ""}\n\n")
    items.forEachIndexed { i, item -> choice(i == index, item.label) }
    append("\n")
    note(note)
    append("\n")
    dim("  TAB/SWIPE: SELECT   ENTER/TAP: OK\n\n")
    append("> $cursor")
}

private fun modesScreen(index: Int, cursor: String) = buildAnnotatedString {
    prompt(" /mode")
    append("  === SELECT GAME MODE ===\n\n")
    ModeItems.forEachIndexed { i, item ->
        choice(i == index, if (item.mode == null) "${item.title}  [ONLINE]" else item.title)
    }
    append("\n")
    dim("  ${ModeItems[index].about}\n\n\n")
    dim("  TAB/SWIPE: SELECT   ENTER/TAP: PLAY\n")
    dim("  ESC: BACK\n\n")
    append("> $cursor")
}

private fun multiScreen(index: Int, cursor: String) = buildAnnotatedString {
    prompt(" /multi")
    append("  === MULTIPLAYER ===\n\n")
    MultiItem.entries.forEachIndexed { i, item -> choice(i == index, item.label) }
    append("\n")
    dim("  ${MultiItem.entries[index].about}\n\n\n")
    dim("  TAB/SWIPE: SELECT   ENTER/TAP: OK\n")
    dim("  ESC: BACK\n\n")
    append("> $cursor")
}

private fun joinScreen(code: String, note: String?, cursor: String) = buildAnnotatedString {
    prompt(" /join")
    append("  === JOIN ROOM ===\n\n")
    dim("  ASK YOUR FRIEND FOR THE ROOM CODE\n\n")
    append("     CODE: ")
    colored(Food, code)
    append("$cursor\n\n")
    note(note, error = true)
    append("\n")
    dim("  ENTER: JOIN   ESC: BACK\n")
    dim("  MOBILE: TAP TO TYPE\n")
}

private fun AnnotatedString.Builder.board(
    width: Int,
    height: Int,
    draw: AnnotatedString.Builder.(Cell) -> Unit,
) {
    val edge = "+" + "-".repeat(width * 2) + "+\n"
    dim(edge)
    for (y in 0 until height) {
        dim("|")
        for (x in 0 until width) draw(Cell(x, y))
        dim("|\n")
    }
    dim(edge)
}

private fun AnnotatedString.Builder.emptyCell() = colored(Dim.copy(alpha = 0.35f), " .")

private fun matchScreen(m: Match, me: String, resultIndex: Int, blinkOn: Boolean, cursor: String) = buildAnnotatedString {
    prompt(" /${m.type.id} ${m.code}")
    when (m.phase) {
        Phase.CONNECTING -> {
            append("  === ${m.type.title} ===\n\n")
            append("  CONNECTING TO ROOM ${m.code}...\n\n\n")
            dim("  ESC: CANCEL\n\n")
            append("> $cursor")
        }
        Phase.WAITING -> {
            append("  === ${m.type.title} ===\n\n")
            dim("  ROOM CODE\n\n")
            colored(Food, "        ${m.code.toList().joinToString(" ")}\n\n")
            dim("  SHARE THIS CODE WITH A FRIEND.\n")
            dim("  THEY PICK JOIN ROOM AND TYPE IT.\n\n")
            append("  WAITING FOR RIVAL... $cursor\n\n\n")
            dim("  ESC: CLOSE ROOM\n")
        }
        Phase.FAILED -> {
            append("  === ${m.type.title} ===\n\n")
            colored(Danger, "  ${m.note ?: "SOMETHING WENT WRONG"}\n\n\n")
            dim("  ENTER/ESC/TAP: BACK\n\n")
            append("> $cursor")
        }
        Phase.COUNTDOWN, Phase.PLAYING ->
            if (m.type == MatchType.BATTLE) battleView(m, me, cursor) else raceView(m, me, blinkOn, cursor)
        Phase.RESULT -> resultView(m, me, resultIndex, cursor)
    }
}

private fun AnnotatedString.Builder.versus(me: String, myScore: Int, rival: String, rivalScore: Int) {
    append(" ")
    append(me.take(8))
    append(" ${myScore.toString().padStart(3, '0')}")
    dim("  vs  ")
    colored(Rival, rival.take(8))
    colored(Rival, " ${rivalScore.toString().padStart(3, '0')}")
}

private fun AnnotatedString.Builder.battleView(m: Match, me: String, cursor: String) {
    val duel = m.duel
    val mine = duel.snake(m.side)
    val theirs = duel.snake(m.rivalSide)
    val mineSet = mine.toHashSet()
    val theirSet = theirs.toHashSet()
    versus(me, duel.score(m.side), m.peerName, duel.score(m.rivalSide))
    append("\n")
    board(duel.width, duel.height) { c ->
        when {
            c == mine.firstOrNull() -> append("@@")
            c == theirs.firstOrNull() -> colored(Rival, "@@")
            c in mineSet -> append("[]")
            c in theirSet -> colored(Rival, "()")
            c == duel.food -> colored(Food, "<>")
            else -> emptyCell()
        }
    }
    append("\n")
    if (m.phase == Phase.COUNTDOWN) {
        colored(Food, "> STARTING IN ${m.countdown}...  ")
        dim("YOU: ")
        append("[]@@")
    } else {
        append("> DON'T HIT ")
        colored(Rival, "()@@")
        append("  $cursor")
    }
}

private fun AnnotatedString.Builder.raceView(m: Match, me: String, blinkOn: Boolean, cursor: String) {
    val g = m.race
    val body = g.snake.toHashSet()
    val head = g.snake.first()
    versus(me, g.score, m.peerName, m.peerScore)
    dim("  TIME ")
    append("${(m.raceLeftMs / 1000).toString().padStart(2)}\n")
    board(g.width, g.height) { c ->
        when {
            c == head && g.status == Status.OVER -> colored(Danger, "XX")
            c == head -> append("@@")
            c in body -> append("[]")
            c == g.food -> colored(Food, "<>")
            c == g.golden && (blinkOn || !g.goldenBlinking) -> colored(Gold, "$$")
            else -> emptyCell()
        }
    }
    append("\n")
    when {
        m.phase == Phase.COUNTDOWN -> colored(Food, "> STARTING IN ${m.countdown}...  SAME FOOD")
        m.raceDone -> {
            append("> DONE: ${g.score}  ")
            if (!m.peerDone) colored(Rival, "RIVAL STILL PLAYING")
            append(" $cursor")
        }
        else -> append("> EAT MORE THAN ${m.peerName.take(8)}  $cursor")
    }
}

private fun AnnotatedString.Builder.resultView(m: Match, me: String, index: Int, cursor: String) {
    val (title, color) = when (m.result) {
        MatchResult.WIN -> "Y O U   W I N" to Fg
        MatchResult.LOSE -> "Y O U   L O S E" to Danger
        else -> "D R A W" to Food
    }
    withStyle(SpanStyle(color = color)) {
        append("  +------------------------------+\n")
        append("  |                              |\n")
        append("  |${centered(title, 30).padEnd(30)}|\n")
        append("  |                              |\n")
        append("  +------------------------------+\n")
    }
    append("\n")
    val mine = if (m.type == MatchType.BATTLE) m.duel.score(m.side) else m.race.score
    val theirs = if (m.type == MatchType.BATTLE) m.duel.score(m.rivalSide) else m.peerScore
    append("  ${m.type.title}\n")
    versus(me, mine, m.peerName, theirs)
    append("\n")
    dim("  SERIES  ")
    append("${m.wins} - ${m.losses}\n\n")
    note(m.note, error = true)
    when {
        m.peerGone -> append("\n")
        m.meReady -> colored(Food, "  WAITING FOR RIVAL TO ACCEPT...\n")
        m.peerReady -> colored(Rival, "  RIVAL WANTS A REMATCH!\n")
        else -> append("\n")
    }
    append("\n")
    if (m.peerGone) dim("       REMATCH\n") else choice(index == 0, "REMATCH")
    choice(index == 1 || m.peerGone, "LEAVE")
    append("\n")
    dim("  ENTER/TAP: OK   R: REMATCH   ESC: LEAVE\n\n")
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
    if (game.rage == Rage.ACTIVE) colored(Danger, " !!")
    append("\n")

    val edge = if (open) "+" + "- ".repeat(game.width) + "+\n" else "+" + "-".repeat(game.width * 2) + "+\n"
    val side = if (open) ":" else "|"
    dim(edge)
    for (y in 0 until game.height) {
        dim(side)
        for (x in 0 until game.width) {
            val c = Cell(x, y)
            when {
                c == head && game.status == Status.OVER -> colored(Danger, "XX")
                c == head -> when (game.rage) {
                    Rage.NONE -> append("@@")
                    Rage.WARNING -> colored(Warning, "@@")
                    Rage.ACTIVE -> colored(Danger, "@@")
                }
                c in body -> append("[]")
                c in game.walls -> dim("██")
                c == game.food -> colored(Food, "<>")
                c == game.golden && (blinkOn || !game.goldenBlinking) -> colored(Gold, "$$")
                else -> emptyCell()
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
                if (game.bonusFlash > 0) colored(Gold, "> $$ +${SnakeGame.GOLDEN_POINTS} BONUS $$  $cursor")
                else append("> PAUSE: SPACE / TAP  $cursor")
            Rage.WARNING -> colored(Warning, "> !! HEATING UP...  $cursor")
            Rage.ACTIVE -> colored(Danger, "> !!! RAGE MODE !!!  $cursor")
        }
        Status.PAUSED -> {
            append("> *** PAUSED ***\n")
            dim("  SPACE/TAP: RESUME   ESC: MENU  ")
            append(cursor)
        }
        Status.OVER -> colored(Danger, "> GAME OVER  $cursor")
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
        dim("  AS ${user ?: ""}\n\n")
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
    cursor: String,
) = buildAnnotatedString {
    prompt(" /login")
    append("  === LOGIN / SIGN UP ===\n\n\n")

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

private fun deleteScreen(
    user: String,
    pass: String,
    note: String?,
    error: Boolean,
    busy: Boolean,
    cursor: String,
) = buildAnnotatedString {
    prompt(" /delete")
    colored(Danger, "  === DELETE ACCOUNT ===\n\n")
    append("  ACCOUNT: $user\n\n")
    dim("  YOUR ACCOUNT AND ALL SAVED SCORES\n")
    dim("  WILL BE REMOVED. THIS CANNOT BE UNDONE.\n\n")
    append("   > PASSWORD: ${"*".repeat(pass.length)}$cursor\n\n")
    if (busy) note(note) else note(note, error)
    append("\n")
    dim("  ENTER: DELETE FOREVER   ESC: CANCEL\n")
    dim("  MOBILE: TAP TO TYPE\n")
}

private fun boardScreen(state: BoardState, mode: Mode, user: String?, cursor: String) = buildAnnotatedString {
    prompt(" /rank")
    append("  === RANKING ===\n\n")
    append("  <  ")
    colored(Food, mode.title.padEnd(9))
    append("  >\n\n")
    when (state) {
        BoardState.Loading -> append("  LOADING...\n")
        BoardState.Disabled -> colored(Danger, "  RANKING NOT CONFIGURED\n")
        is BoardState.Error -> colored(Danger, "  CONNECTION FAILED\n  ${state.message.take(34)}\n")
        is BoardState.Loaded -> {
            dim("  RANK  NAME            SCORE\n")
            dim("  ----  ------------    -----\n")
            if (state.entries.isEmpty()) append("  NO RECORDS YET\n")
            state.entries.forEachIndexed { i, e ->
                val line = "  ${(i + 1).toString().padStart(4)}  ${e.name.padEnd(Online.MAX_NAME)}    ${e.score.toString().padStart(5)}\n"
                if (user != null && e.name.equals(user, ignoreCase = true)) colored(Food, line) else append(line)
            }
        }
    }
    append("\n\n")
    dim("  LEFT/RIGHT/SWIPE: MODE   R: PLAY\n")
    dim("  ENTER/ESC/TAP: MENU\n\n")
    append("> $cursor")
}

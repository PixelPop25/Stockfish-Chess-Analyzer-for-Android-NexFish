package com.pixelpop25.n64speedchess

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelpop25.n64speedchess.chess.*
import com.pixelpop25.n64speedchess.data.AppDatabase
import com.pixelpop25.n64speedchess.data.UserProfile
import com.pixelpop25.n64speedchess.engine.EngineBackendMode
import com.pixelpop25.n64speedchess.engine.EngineEval
import com.pixelpop25.n64speedchess.engine.EngineManager
import com.pixelpop25.n64speedchess.ui.components.ChessBoardView
import com.pixelpop25.n64speedchess.ui.components.GlassCard
import com.pixelpop25.n64speedchess.ui.components.InsightBanner
import com.pixelpop25.n64speedchess.ui.components.MomentumBar
import com.pixelpop25.n64speedchess.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val engineManager = EngineManager(applicationContext)
        val database = AppDatabase.getDatabase(applicationContext)
        setContent {
            var themeMode by remember { mutableStateOf(AppThemeMode.CALM_DARK) }
            N64SpeedchessTheme(themeMode = themeMode) {
                NexusApp(
                    engineManager = engineManager,
                    database = database,
                    themeMode = themeMode,
                    onThemeToggle = {
                        themeMode = if (themeMode == AppThemeMode.CALM_DARK)
                            AppThemeMode.ROYAL_LIGHT else AppThemeMode.CALM_DARK
                    }
                )
            }
        }
    }
}

enum class AppScreen(val title: String) {
    PLAY("Play"),
    ACADEMY("Academy"),
    PGN("Games"),
    SETTINGS("Settings")
}

enum class TimeControl(val label: String, val baseSec: Int, val incrementSec: Int) {
    BULLET_1_0("1+0", 60, 0),
    BLITZ_3_2("3+2", 180, 2),
    BLITZ_5_0("5+0", 300, 0),
    RAPID_10_5("10+5", 600, 5),
    CLASSICAL_30("30+0", 1800, 0)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexusApp(
    engineManager: EngineManager,
    database: AppDatabase,
    themeMode: AppThemeMode,
    onThemeToggle: () -> Unit
) {
    val colors = LocalNexusColors.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val dao = database.chessDao()
    val profiles by dao.getAllProfiles().collectAsState(initial = emptyList())
    var activeUsername by remember { mutableStateOf("PixelPop25") }
    var currentScreen by remember { mutableStateOf(AppScreen.PLAY) }

    val engineName by engineManager.engineName.collectAsState()
    val isEngineReady by engineManager.isEngineReady.collectAsState()
    val currentEval by engineManager.currentEval.collectAsState()
    val backendMode by engineManager.backendMode.collectAsState()

    var statusBanner by remember {
        mutableStateOf("Online Stockfish ready. Optional: pick a folder for offline UCI.")
    }
    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            scope.launch {
                statusBanner = "Installing offline engine…"
                val res = engineManager.installFromFolder(it)
                statusBanner = res.fold(
                    onSuccess = { msg -> "Offline ready: $msg" },
                    onFailure = { err -> "Offline error: ${err.message}" }
                )
            }
        }
    }

    val controller = remember { ChessBoardController(GameVariant.STANDARD) }
    var boardVersion by remember { mutableIntStateOf(0) }
    var selectedSquare by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var legalTargets by remember { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }
    var lastMoveFrom by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var lastMoveTo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var engineStrength by remember { mutableIntStateOf(1500) }
    var boardFlipped by remember { mutableStateOf(false) }
    var timeControl by remember { mutableStateOf(TimeControl.BLITZ_3_2) }
    var premoveFrom by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var premoveTo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var vsEngine by remember { mutableStateOf(true) }

    // Puzzle state
    var currentPuzzle by remember { mutableStateOf(PuzzleBank.random()) }
    var puzzleSolved by remember { mutableIntStateOf(0) }
    var puzzleStreak by remember { mutableIntStateOf(0) }
    var puzzleArrowFrom by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var puzzleArrowTo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var puzzleFeedback by remember { mutableStateOf("") }

    fun refreshBoard() {
        boardVersion++
        selectedSquare = null
        legalTargets = emptyList()
    }

    fun uciToSquares(uci: String): Pair<Pair<Int, Int>, Pair<Int, Int>>? {
        if (uci.length < 4) return null
        val from = (8 - (uci[1] - '0')) to (uci[0] - 'a')
        val to = (8 - (uci[3] - '0')) to (uci[2] - 'a')
        return from to to
    }

    fun playEngineReply() {
        scope.launch {
            val fen = controller.toFen()
            engineManager.setEloStrength(engineStrength)
            engineManager.requestBestMove(fen, moveTimeMs = 700)
            delay(900)
            val uci = engineManager.currentEval.value.bestMove
            if (uci.isNotBlank() && controller.applyUciMove(uci)) {
                uciToSquares(uci)?.let { (f, t) ->
                    lastMoveFrom = f; lastMoveTo = t
                }
                refreshBoard()
                // Apply premove if set
                val pf = premoveFrom
                val pt = premoveTo
                if (pf != null && pt != null && !controller.isCheckmate && !controller.isStalemate) {
                    val applied = controller.makeMove(pf.first, pf.second, pt.first, pt.second)
                    if (applied != null) {
                        lastMoveFrom = pf; lastMoveTo = pt
                        premoveFrom = null; premoveTo = null
                        refreshBoard()
                        playEngineReply()
                        return@launch
                    } else {
                        premoveFrom = null; premoveTo = null
                    }
                }
                engineManager.analyzeFen(controller.toFen(), depth = 14)
            }
        }
    }

    fun onSquareTapped(r: Int, c: Int) {
        if (controller.isCheckmate || controller.isStalemate) return

        // Premove mode: when it's not our turn (engine thinking), queue a premove
        val ourColor = if (boardFlipped) PieceColor.BLACK else PieceColor.WHITE
        if (vsEngine && controller.activeColor != ourColor) {
            val sel = selectedSquare
            if (sel != null) {
                premoveFrom = sel
                premoveTo = r to c
                selectedSquare = null
                legalTargets = emptyList()
                boardVersion++
                return
            } else {
                val piece = controller.board[r][c]
                if (piece != null && piece.color == ourColor) {
                    selectedSquare = r to c
                    // show pseudo targets for premove preview
                    legalTargets = controller.getLegalTargets(r, c).ifEmpty {
                        // allow selecting even if not active color for premove
                        emptyList()
                    }
                    boardVersion++
                }
                return
            }
        }

        val sel = selectedSquare
        if (sel != null && (r to c) in legalTargets) {
            val uci = controller.makeMove(sel.first, sel.second, r, c)
            if (uci != null) {
                lastMoveFrom = sel
                lastMoveTo = r to c
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                if (controller.isInCheck) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                refreshBoard()
                scope.launch { engineManager.analyzeFen(controller.toFen(), depth = 14) }
                if (vsEngine && !controller.isCheckmate && !controller.isStalemate) {
                    playEngineReply()
                }
            }
        } else {
            val piece = controller.board[r][c]
            if (piece != null && piece.color == controller.activeColor) {
                selectedSquare = r to c
                legalTargets = controller.getLegalTargets(r, c)
                boardVersion++
            } else {
                selectedSquare = null
                legalTargets = emptyList()
                boardVersion++
            }
        }
    }

    Scaffold(
        containerColor = colors.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.bg),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("NEXUS ", color = colors.accent, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                        Text("CHESS", color = colors.textPrimary, fontWeight = FontWeight.Light, letterSpacing = 1.sp)
                    }
                },
                actions = {
                    IconButton(onClick = onThemeToggle) {
                        Icon(
                            if (themeMode == AppThemeMode.CALM_DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Theme",
                            tint = colors.accent
                        )
                    }
                    Surface(
                        color = colors.accent.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Text(
                            text = when (backendMode) {
                                EngineBackendMode.AUTO_ONLINE_FIRST -> "ONLINE"
                                EngineBackendMode.FORCE_OFFLINE_UCI -> "OFFLINE"
                            },
                            color = colors.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = colors.surface) {
                AppScreen.entries.forEach { screen ->
                    NavigationBarItem(
                        selected = currentScreen == screen,
                        onClick = { currentScreen = screen },
                        icon = {
                            Icon(
                                when (screen) {
                                    AppScreen.PLAY -> Icons.Default.SportsEsports
                                    AppScreen.ACADEMY -> Icons.Default.School
                                    AppScreen.PGN -> Icons.Default.ContentPaste
                                    AppScreen.SETTINGS -> Icons.Default.Settings
                                },
                                contentDescription = screen.title
                            )
                        },
                        label = { Text(screen.title, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.accent,
                            selectedTextColor = colors.accent,
                            indicatorColor = colors.accent.copy(alpha = 0.2f),
                            unselectedIconColor = colors.textSecondary,
                            unselectedTextColor = colors.textSecondary
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .background(colors.bg)
                .padding(padding)
                .padding(horizontal = 14.dp)
        ) {
            when (currentScreen) {
                AppScreen.PLAY -> PlayScreen(
                    controller = controller,
                    boardVersion = boardVersion,
                    selectedSquare = selectedSquare,
                    legalTargets = legalTargets,
                    lastMoveFrom = lastMoveFrom,
                    lastMoveTo = lastMoveTo,
                    currentEval = currentEval,
                    engineStrength = engineStrength,
                    boardFlipped = boardFlipped,
                    timeControl = timeControl,
                    vsEngine = vsEngine,
                    premoveActive = premoveFrom != null,
                    onStrengthChange = { engineStrength = it },
                    onTimeControlChange = { timeControl = it },
                    onVsEngineChange = { vsEngine = it },
                    onSquareClick = { r, c -> onSquareTapped(r, c) },
                    onFlip = { boardFlipped = !boardFlipped },
                    onEngineMove = { playEngineReply() },
                    onUndo = {
                        if (controller.undoMove()) {
                            lastMoveFrom = null; lastMoveTo = null
                            premoveFrom = null; premoveTo = null
                            refreshBoard()
                        }
                    },
                    onNewGame = { v ->
                        controller.resetBoard(v)
                        lastMoveFrom = null; lastMoveTo = null
                        premoveFrom = null; premoveTo = null
                        refreshBoard()
                    },
                    onRequestEval = {
                        scope.launch {
                            engineManager.setEloStrength(engineStrength)
                            engineManager.analyzeFen(controller.toFen(), depth = 14)
                        }
                    }
                )

                AppScreen.ACADEMY -> AcademyScreen(
                    activeUsername = activeUsername,
                    controller = controller,
                    currentPuzzle = currentPuzzle,
                    puzzleSolved = puzzleSolved,
                    puzzleStreak = puzzleStreak,
                    puzzleFeedback = puzzleFeedback,
                    puzzleArrowFrom = puzzleArrowFrom,
                    puzzleArrowTo = puzzleArrowTo,
                    boardVersion = boardVersion,
                    onLoadPuzzle = { p ->
                        currentPuzzle = p
                        controller.loadFen(p.fen)
                        puzzleArrowFrom = null
                        puzzleArrowTo = null
                        puzzleFeedback = p.theme
                        boardFlipped = p.playerColor == PieceColor.BLACK
                        refreshBoard()
                    },
                    onSquareClick = { r, c ->
                        val sel = selectedSquare
                        if (sel != null) {
                            val uci = controller.makeMove(sel.first, sel.second, r, c)
                            if (uci != null) {
                                lastMoveFrom = sel; lastMoveTo = r to c
                                val expected = currentPuzzle.solutionUci
                                if (expected.any { uci.startsWith(it.take(4)) }) {
                                    puzzleSolved++
                                    puzzleStreak++
                                    puzzleFeedback = "Correct! ${currentPuzzle.theme}"
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    scope.launch {
                                        delay(600)
                                        val next = PuzzleBank.next(currentPuzzle.id)
                                        currentPuzzle = next
                                        controller.loadFen(next.fen)
                                        puzzleArrowFrom = null; puzzleArrowTo = null
                                        puzzleFeedback = next.theme
                                        boardFlipped = next.playerColor == PieceColor.BLACK
                                        refreshBoard()
                                    }
                                } else {
                                    puzzleStreak = 0
                                    puzzleFeedback = "Not the best — try again or use Hint / Solve"
                                    controller.undoMove()
                                    refreshBoard()
                                }
                            }
                            selectedSquare = null
                            legalTargets = emptyList()
                        } else {
                            val piece = controller.board[r][c]
                            if (piece != null && piece.color == controller.activeColor) {
                                selectedSquare = r to c
                                legalTargets = controller.getLegalTargets(r, c)
                                boardVersion++
                            }
                        }
                    },
                    onHint = {
                        val sol = currentPuzzle.solutionUci.firstOrNull()
                        if (sol != null && sol.length >= 4) {
                            puzzleArrowFrom = (8 - (sol[1] - '0')) to (sol[0] - 'a')
                            puzzleArrowTo = (8 - (sol[3] - '0')) to (sol[2] - 'a')
                            puzzleFeedback = "Hint shown — won't count if you Solve"
                            boardVersion++
                        }
                    },
                    onSolve = {
                        val sol = currentPuzzle.solutionUci.firstOrNull()
                        if (sol != null) {
                            controller.loadFen(currentPuzzle.fen)
                            controller.applyUciMove(sol)
                            uciToSquares(sol)?.let { (f, t) ->
                                lastMoveFrom = f; lastMoveTo = t
                                puzzleArrowFrom = f; puzzleArrowTo = t
                            }
                            puzzleFeedback = "Solved for you — not counted"
                            // streak not incremented
                            refreshBoard()
                        }
                    },
                    onSkip = {
                        puzzleStreak = 0
                        val next = PuzzleBank.next(currentPuzzle.id)
                        currentPuzzle = next
                        controller.loadFen(next.fen)
                        puzzleArrowFrom = null; puzzleArrowTo = null
                        puzzleFeedback = "Skipped · ${next.theme}"
                        boardFlipped = next.playerColor == PieceColor.BLACK
                        refreshBoard()
                    },
                    onRedo = {
                        controller.loadFen(currentPuzzle.fen)
                        puzzleArrowFrom = null; puzzleArrowTo = null
                        puzzleFeedback = "Try again · ${currentPuzzle.theme}"
                        refreshBoard()
                    }
                )

                AppScreen.PGN -> PgnScreen(
                    controller = controller,
                    onLoaded = {
                        lastMoveFrom = null; lastMoveTo = null
                        refreshBoard()
                    }
                )

                AppScreen.SETTINGS -> SettingsScreen(
                    activeUsername = activeUsername,
                    profiles = profiles,
                    engineName = engineName,
                    backendMode = backendMode,
                    statusBanner = statusBanner,
                    isEngineReady = isEngineReady,
                    onSelectProfile = { activeUsername = it },
                    onCreateProfile = { name ->
                        scope.launch {
                            dao.upsertProfile(UserProfile(username = name))
                            activeUsername = name
                        }
                    },
                    onPickFolder = { folderPicker.launch(null) },
                    onToggleBackendMode = { engineManager.setBackendMode(it) },
                    themeMode = themeMode,
                    onThemeToggle = onThemeToggle
                )
            }
        }
    }
}

// ===================== PLAY =====================

@Composable
fun PlayScreen(
    controller: ChessBoardController,
    boardVersion: Int,
    selectedSquare: Pair<Int, Int>?,
    legalTargets: List<Pair<Int, Int>>,
    lastMoveFrom: Pair<Int, Int>?,
    lastMoveTo: Pair<Int, Int>?,
    currentEval: EngineEval,
    engineStrength: Int,
    boardFlipped: Boolean,
    timeControl: TimeControl,
    vsEngine: Boolean,
    premoveActive: Boolean,
    onStrengthChange: (Int) -> Unit,
    onTimeControlChange: (TimeControl) -> Unit,
    onVsEngineChange: (Boolean) -> Unit,
    onSquareClick: (Int, Int) -> Unit,
    onFlip: () -> Unit,
    onEngineMove: () -> Unit,
    onUndo: () -> Unit,
    onNewGame: (GameVariant) -> Unit,
    onRequestEval: () -> Unit
) {
    val colors = LocalNexusColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        if (controller.isCheckmate || controller.isStalemate) {
            GlassCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), pulse = true) {
                Text(
                    controller.gameOverReason ?: if (controller.isCheckmate) "Checkmate" else "Stalemate",
                    color = colors.danger,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onNewGame(controller.variant) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("New Game", color = if (colors.isDark) colors.bg else Color.White) }
            }
        } else if (controller.isInCheck) {
            Text("Check!", color = colors.danger, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                modifier = Modifier.padding(bottom = 6.dp))
        }

        // Stockfish insight
        if (currentEval.insight.isNotBlank()) {
            InsightBanner(
                text = currentEval.insight,
                isMate = currentEval.mateIn != null,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        if (currentEval.scoreCp != 0 || currentEval.mateIn != null) {
            MomentumBar(currentEval.scoreCp, currentEval.mateIn, Modifier.padding(bottom = 10.dp))
        }

        ChessBoardView(
            controller = controller,
            selectedSquare = selectedSquare,
            legalTargets = legalTargets,
            boardVersion = boardVersion,
            lastMoveFrom = lastMoveFrom,
            lastMoveTo = lastMoveTo,
            flipped = boardFlipped,
            onSquareClick = onSquareClick,
            modifier = Modifier.fillMaxWidth()
        )

        if (premoveActive) {
            Text("Premove set", color = colors.accent, fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp))
        }

        Spacer(Modifier.height(10.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onUndo, enabled = controller.canUndo(), modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent)) {
                Icon(Icons.Default.Undo, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Undo")
            }
            Button(onClick = onEngineMove, enabled = !controller.isCheckmate,
                modifier = Modifier.weight(1.3f),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent)) {
                Text("Engine", color = if (colors.isDark) colors.bg else Color.White)
            }
            OutlinedButton(onClick = onFlip, modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent)) {
                Icon(Icons.Default.SwapVert, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Flip")
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRequestEval, modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent)) {
                Text("Eval")
            }
            FilterChip(
                selected = vsEngine,
                onClick = { onVsEngineChange(!vsEngine) },
                label = { Text(if (vsEngine) "vs Engine" else "Free play") },
                modifier = Modifier.weight(1.2f)
            )
        }

        Spacer(Modifier.height(12.dp))

        // Engine lines
        GlassCard(Modifier.fillMaxWidth(), pulse = currentEval.mateIn != null) {
            Text("TOP MOVES", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(8.dp))
            val lines = currentEval.multipvLines.ifEmpty {
                buildList {
                    if (currentEval.bestMove.isNotBlank()) {
                        val score = when {
                            currentEval.mateIn != null -> "M${kotlin.math.abs(currentEval.mateIn!!)}"
                            else -> String.format("%+.2f", currentEval.scoreCp / 100.0)
                        }
                        add("1. ${currentEval.bestMove}  ($score  d${currentEval.depth})")
                    }
                    currentEval.pvLine.drop(1).take(4).forEachIndexed { i, mv -> add("${i + 2}. $mv") }
                }
            }
            lines.take(2).forEachIndexed { idx, line ->
                Surface(color = colors.surface, shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    Text(line, color = colors.textPrimary,
                        fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 15.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                }
            }
            lines.drop(2).take(3).forEach { line ->
                Text(line, color = colors.textSecondary, fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 2.dp, horizontal = 4.dp))
            }
            if (lines.isEmpty()) {
                Text("Make a move or tap Eval", color = colors.textSecondary, fontSize = 13.sp)
            }
        }

        Spacer(Modifier.height(12.dp))

        // Strength + time
        GlassCard(Modifier.fillMaxWidth()) {
            Text("ENGINE  $engineStrength ELO", color = colors.accent, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Slider(
                value = engineStrength.toFloat(),
                onValueChange = { onStrengthChange(it.toInt()) },
                valueRange = 800f..2800f, steps = 19,
                colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
            )
            Text("TIME CONTROL", color = colors.accent, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TimeControl.entries.forEach { tc ->
                    FilterChip(
                        selected = timeControl == tc,
                        onClick = { onTimeControlChange(tc) },
                        label = { Text(tc.label, fontSize = 11.sp) }
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("MODES", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp, modifier = Modifier.padding(bottom = 8.dp))
        GameVariant.entries.forEach { variant ->
            Surface(
                color = if (controller.variant == variant) colors.accent.copy(alpha = 0.15f) else colors.card,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .clickable { onNewGame(variant) }
                    .border(1.dp, if (controller.variant == variant) colors.accent else colors.border, RoundedCornerShape(12.dp))
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text(variant.displayName, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(variant.description, color = colors.textSecondary, fontSize = 12.sp)
                }
            }
        }
    }
}

// ===================== ACADEMY (puzzles + openings, no elo cal) =====================

@Composable
fun AcademyScreen(
    activeUsername: String,
    controller: ChessBoardController,
    currentPuzzle: ChessPuzzle,
    puzzleSolved: Int,
    puzzleStreak: Int,
    puzzleFeedback: String,
    puzzleArrowFrom: Pair<Int, Int>?,
    puzzleArrowTo: Pair<Int, Int>?,
    boardVersion: Int,
    onLoadPuzzle: (ChessPuzzle) -> Unit,
    onSquareClick: (Int, Int) -> Unit,
    onHint: () -> Unit,
    onSolve: () -> Unit,
    onSkip: () -> Unit,
    onRedo: () -> Unit
) {
    val colors = LocalNexusColors.current
    var selectedSquare by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var legalTargets by remember { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }

    LaunchedEffect(Unit) {
        if (controller.toFen().startsWith("rnbqkbnr/pppppppp")) {
            onLoadPuzzle(currentPuzzle)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        GlassCard(Modifier.fillMaxWidth().padding(bottom = 12.dp), pulse = puzzleStreak >= 3) {
            Text("PUZZLES", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(6.dp))
            Text("$activeUsername  ·  Solved $puzzleSolved  ·  Streak $puzzleStreak",
                color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (puzzleFeedback.isNotBlank()) {
                Text(puzzleFeedback, color = colors.textSecondary, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp))
            }
        }

        ChessBoardView(
            controller = controller,
            selectedSquare = selectedSquare,
            legalTargets = legalTargets,
            boardVersion = boardVersion,
            arrowFrom = puzzleArrowFrom,
            arrowTo = puzzleArrowTo,
            flipped = currentPuzzle.playerColor == PieceColor.BLACK,
            onSquareClick = { r, c ->
                val sel = selectedSquare
                if (sel != null && (r to c) in legalTargets) {
                    onSquareClick(r, c)
                    selectedSquare = null
                    legalTargets = emptyList()
                } else {
                    val piece = controller.board[r][c]
                    if (piece != null && piece.color == controller.activeColor) {
                        selectedSquare = r to c
                        legalTargets = controller.getLegalTargets(r, c)
                    } else {
                        selectedSquare = null
                        legalTargets = emptyList()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onHint, modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent)) { Text("Hint") }
            OutlinedButton(onClick = onRedo, modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent)) { Text("Redo") }
            OutlinedButton(onClick = onSolve, modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textSecondary)) { Text("Solve") }
            OutlinedButton(onClick = onSkip, modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textSecondary)) { Text("Skip") }
        }

        Spacer(Modifier.height(16.dp))
        Text("OPENINGS", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp, modifier = Modifier.padding(bottom = 8.dp))
        val openings = listOf(
            "Ruy Lopez", "Sicilian Najdorf", "Queen's Gambit", "Italian Game",
            "French Defense", "Caro-Kann", "King's Indian", "English Opening",
            "Scandinavian", "London System"
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(openings) { name ->
                Surface(
                    color = colors.card, shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .width(160.dp)
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                        .clickable {
                            controller.resetBoard(GameVariant.STANDARD)
                            onLoadPuzzle(currentPuzzle) // keep puzzle board separate later
                        }
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(name, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Spacer(Modifier.height(6.dp))
                        Text("TRAIN →", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ===================== PGN (simple) =====================

@Composable
fun PgnScreen(controller: ChessBoardController, onLoaded: () -> Unit) {
    val colors = LocalNexusColors.current
    var text by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(bottom = 16.dp)) {
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Paste your game", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("1. e4 e5 2. Nf3 …", color = colors.textSecondary) },
                modifier = Modifier.fillMaxWidth().height(160.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    val cleaned = text
                        .replace(Regex("\\{[^}]*\\}"), " ")
                        .replace(Regex("\\([^)]*\\)"), " ")
                        .replace(Regex("\\d+\\.+"), " ")
                        .replace(Regex("\\s+"), " ")
                        .trim()
                    val tokens = cleaned.split(" ").filter { it.isNotBlank() && !it.matches(Regex("\\d+")) }
                    controller.resetBoard(GameVariant.STANDARD)
                    var ok = 0
                    for (tok in tokens) {
                        if (controller.applySanMove(tok)) ok++ else break
                    }
                    status = if (ok > 0) "Loaded $ok moves" else "Couldn't parse — check the moves"
                    onLoaded()
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Load to board", color = if (colors.isDark) colors.bg else Color.White)
            }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(status, color = colors.textSecondary, fontSize = 13.sp)
            }
        }
    }
}

// ===================== SETTINGS =====================

@Composable
fun SettingsScreen(
    activeUsername: String,
    profiles: List<UserProfile>,
    engineName: String,
    backendMode: EngineBackendMode,
    statusBanner: String,
    isEngineReady: Boolean,
    onSelectProfile: (String) -> Unit,
    onCreateProfile: (String) -> Unit,
    onPickFolder: () -> Unit,
    onToggleBackendMode: (EngineBackendMode) -> Unit,
    themeMode: AppThemeMode,
    onThemeToggle: () -> Unit
) {
    val colors = LocalNexusColors.current
    var newName by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        GlassCard(Modifier.fillMaxWidth().padding(bottom = 12.dp), pulse = isEngineReady) {
            Text("ENGINE", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                if (backendMode == EngineBackendMode.AUTO_ONLINE_FIRST) "Online Stockfish (default)"
                else "Offline UCI only",
                color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp
            )
            Text(engineName, color = colors.textSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Text(statusBanner, color = colors.textSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = backendMode == EngineBackendMode.AUTO_ONLINE_FIRST,
                    onClick = { onToggleBackendMode(EngineBackendMode.AUTO_ONLINE_FIRST) },
                    label = { Text("Online") }
                )
                FilterChip(
                    selected = backendMode == EngineBackendMode.FORCE_OFFLINE_UCI,
                    onClick = { onToggleBackendMode(EngineBackendMode.FORCE_OFFLINE_UCI) },
                    label = { Text("Offline") }
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onPickFolder,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent)
            ) { Text("Choose offline engine folder") }
        }

        GlassCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Text("PROFILE", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(8.dp))
            Text(activeUsername, color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newName, onValueChange = { newName = it },
                    placeholder = { Text("New username") },
                    modifier = Modifier.weight(1f), singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent, unfocusedBorderColor = colors.border
                    )
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { if (newName.isNotBlank()) { onCreateProfile(newName.trim()); newName = "" } },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                ) { Text("Save", color = if (colors.isDark) colors.bg else Color.White) }
            }
            profiles.forEach { p ->
                Text(
                    p.username,
                    color = if (p.username == activeUsername) colors.accent else colors.textSecondary,
                    modifier = Modifier.fillMaxWidth().clickable { onSelectProfile(p.username) }.padding(vertical = 4.dp)
                )
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Text("LOOK", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (themeMode == AppThemeMode.CALM_DARK) "Calm Dark" else "Royal Light",
                    color = colors.textPrimary
                )
                Switch(
                    checked = themeMode == AppThemeMode.ROYAL_LIGHT,
                    onCheckedChange = { onThemeToggle() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.accent,
                        checkedTrackColor = colors.accent.copy(alpha = 0.4f)
                    )
                )
            }
        }
    }
}

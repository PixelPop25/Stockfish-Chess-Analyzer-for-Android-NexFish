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
    var activeModeId by remember { mutableStateOf("core_STANDARD") }

    // Branching ("Try variations") state
    var isBranching by remember { mutableStateOf(false) }
    var branchDepth by remember { mutableIntStateOf(0) }

    // Eval 5-move rollout arrows
    var evalArrows by remember { mutableStateOf<List<Pair<Pair<Int, Int>, Pair<Int, Int>>>>(emptyList()) }

    // Puzzle state
    var currentPuzzle by remember { mutableStateOf(PuzzleBank.random()) }
    var puzzleSolved by remember { mutableIntStateOf(0) }
    var puzzleStreak by remember { mutableIntStateOf(0) }
    var puzzleArrowFrom by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var puzzleArrowTo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var puzzleFeedback by remember { mutableStateOf("") }

    fun triggerAutoEval() {
        scope.launch {
            engineManager.setEloStrength(engineStrength)
            engineManager.analyzeFen(controller.toFen(), depth = 14)
        }
    }

    // Always evaluate automatically on launch
    LaunchedEffect(Unit) {
        triggerAutoEval()
    }

    fun refreshBoard(clearArrows: Boolean = true) {
        boardVersion++
        selectedSquare = null
        legalTargets = emptyList()
        if (clearArrows) evalArrows = emptyList()
    }

    fun uciToSquares(uci: String): Pair<Pair<Int, Int>, Pair<Int, Int>>? {
        if (uci.length < 4) return null
        val from = (8 - (uci[1] - '0')) to (uci[0] - 'a')
        val to = (8 - (uci[3] - '0')) to (uci[2] - 'a')
        return from to to
    }

    fun playEngineReply() {
        if (isBranching) return
        scope.launch {
            val fen = controller.toFen()
            engineManager.setEloStrength(engineStrength)
            engineManager.requestBestMove(fen, moveTimeMs = 700)
            delay(850)
            val uci = engineManager.currentEval.value.bestMove
            if (uci.isNotBlank() && controller.applyUciMove(uci)) {
                uciToSquares(uci)?.let { (f, t) ->
                    lastMoveFrom = f; lastMoveTo = t
                }
                refreshBoard()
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
                triggerAutoEval()
            }
        }
    }

    fun applyCandidateMove(uci: String) {
        val cleanUci = uci.trim().take(5).split(" ").first()
        if (cleanUci.length >= 4 && controller.applyUciMove(cleanUci)) {
            uciToSquares(cleanUci)?.let { (f, t) ->
                lastMoveFrom = f
                lastMoveTo = t
            }
            if (isBranching) branchDepth++
            refreshBoard()
            triggerAutoEval()
            if (vsEngine && !isBranching && !controller.isCheckmate && !controller.isStalemate) {
                playEngineReply()
            }
        }
    }

    fun playFiveMoveEvalRollout() {
        scope.launch {
            var pv = currentEval.pvLine.take(5)
            if (pv.isEmpty()) {
                engineManager.analyzeFen(controller.toFen(), depth = 14)
                delay(750)
                pv = engineManager.currentEval.value.pvLine.take(5)
            }
            if (pv.isEmpty() && currentEval.bestMove.isNotBlank()) {
                pv = listOf(currentEval.bestMove)
            }
            if (pv.isEmpty()) return@launch

            if (!isBranching) {
                isBranching = true
                branchDepth = 0
            }
            val collectedArrows = mutableListOf<Pair<Pair<Int, Int>, Pair<Int, Int>>>()
            for (mv in pv) {
                val squares = uciToSquares(mv)
                if (controller.applyUciMove(mv)) {
                    branchDepth++
                    if (squares != null) {
                        collectedArrows.add(squares)
                        lastMoveFrom = squares.first
                        lastMoveTo = squares.second
                    }
                    evalArrows = collectedArrows.toList()
                    boardVersion++
                    delay(260)
                } else {
                    break
                }
            }
            triggerAutoEval()
        }
    }

    fun onSquareTapped(r: Int, c: Int) {
        if (controller.isCheckmate || controller.isStalemate) return

        val ourColor = if (boardFlipped) PieceColor.BLACK else PieceColor.WHITE
        if (vsEngine && !isBranching && controller.activeColor != ourColor) {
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
                    legalTargets = controller.getLegalTargets(r, c)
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
                if (isBranching) branchDepth++
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                refreshBoard()
                triggerAutoEval()
                if (vsEngine && !isBranching && !controller.isCheckmate && !controller.isStalemate) {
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
                        Text("N64 ", color = colors.accent, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                        Text("SPEEDCHESS", color = colors.textPrimary, fontWeight = FontWeight.Light, letterSpacing = 0.8.sp)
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
                    isBranching = isBranching,
                    evalArrows = evalArrows,
                    timeControl = timeControl,
                    vsEngine = vsEngine,
                    premoveActive = premoveFrom != null,
                    activeModeId = activeModeId,
                    onStrengthChange = { engineStrength = it },
                    onTimeControlChange = { timeControl = it },
                    onVsEngineChange = { vsEngine = it },
                    onSquareClick = { r, c -> onSquareTapped(r, c) },
                    onFlip = { boardFlipped = !boardFlipped },
                    onToggleBranch = {
                        if (isBranching) {
                            // Exit branch mode and rewind variation moves cleanly
                            repeat(branchDepth) { controller.undoMove() }
                            branchDepth = 0
                            isBranching = false
                            lastMoveFrom = null; lastMoveTo = null
                            refreshBoard()
                            triggerAutoEval()
                        } else {
                            isBranching = true
                            branchDepth = 0
                            refreshBoard()
                        }
                    },
                    onEngineMove = { playEngineReply() },
                    onUndo = {
                        if (controller.undoMove()) {
                            if (isBranching && branchDepth > 0) {
                                branchDepth--
                                if (branchDepth == 0) isBranching = false
                            }
                            lastMoveFrom = null; lastMoveTo = null
                            premoveFrom = null; premoveTo = null
                            refreshBoard()
                            triggerAutoEval()
                        }
                    },
                    onSelectMode = { mode ->
                        activeModeId = mode.id
                        isBranching = false
                        branchDepth = 0
                        controller.resetBoard(mode.variant, mode.fen)
                        lastMoveFrom = null; lastMoveTo = null
                        premoveFrom = null; premoveTo = null
                        refreshBoard()
                        triggerAutoEval()
                    },
                    onRequestEvalRollout = { playFiveMoveEvalRollout() },
                    onPlaySuggestedMove = { uci -> applyCandidateMove(uci) }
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
                        isBranching = false
                        branchDepth = 0
                        lastMoveFrom = null; lastMoveTo = null
                        refreshBoard()
                        triggerAutoEval()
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
    isBranching: Boolean,
    evalArrows: List<Pair<Pair<Int, Int>, Pair<Int, Int>>>,
    timeControl: TimeControl,
    vsEngine: Boolean,
    premoveActive: Boolean,
    activeModeId: String,
    onStrengthChange: (Int) -> Unit,
    onTimeControlChange: (TimeControl) -> Unit,
    onVsEngineChange: (Boolean) -> Unit,
    onSquareClick: (Int, Int) -> Unit,
    onFlip: () -> Unit,
    onToggleBranch: () -> Unit,
    onEngineMove: () -> Unit,
    onUndo: () -> Unit,
    onSelectMode: (GameModeSpec) -> Unit,
    onRequestEvalRollout: () -> Unit,
    onPlaySuggestedMove: (String) -> Unit
) {
    val colors = LocalNexusColors.current
    val activeMode = remember(activeModeId) {
        GameModeCatalog.allModes.find { it.id == activeModeId } ?: GameModeCatalog.allModes.first()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        // Game Over banner (only at end of game; no jumping "Check!" tag during play)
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
                    onClick = { onSelectMode(activeMode) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("New Game", color = if (colors.isDark) colors.bg else Color.White) }
            }
        }

        // Always-visible Eval / Momentum Bar (shown at launch, equal material, and after undo)
        MomentumBar(
            scoreCp = currentEval.scoreCp,
            mateIn = currentEval.mateIn,
            modifier = Modifier.padding(bottom = 10.dp)
        )

        ChessBoardView(
            controller = controller,
            selectedSquare = selectedSquare,
            legalTargets = legalTargets,
            boardVersion = boardVersion,
            lastMoveFrom = lastMoveFrom,
            lastMoveTo = lastMoveTo,
            flipped = boardFlipped,
            isBranching = isBranching,
            extraArrows = evalArrows,
            onSquareClick = onSquareClick,
            modifier = Modifier.fillMaxWidth()
        )

        if (isBranching) {
            Text(
                "Branch mode active — exploring variations (tap 🌿 to return)",
                color = colors.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp)
            )
        } else if (premoveActive) {
            Text(
                "Premove queued",
                color = colors.accent,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        Spacer(Modifier.height(10.dp))

        // Compact 5-button action bar: Undo, Branch, Engine Move (primary), Eval, Flip Board
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Undo
            Surface(
                onClick = onUndo,
                enabled = controller.canUndo(),
                shape = RoundedCornerShape(10.dp),
                color = colors.card,
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                modifier = Modifier.weight(0.72f).height(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("↩️", fontSize = 18.sp)
                }
            }

            // 2. Branch (Try variations)
            Surface(
                onClick = onToggleBranch,
                shape = RoundedCornerShape(10.dp),
                color = if (isBranching) Color.White.copy(alpha = 0.25f) else colors.card,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (isBranching) Color.White else colors.border
                ),
                modifier = Modifier.weight(0.72f).height(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("🌿", fontSize = 18.sp)
                }
            }

            // 3. Engine Move (kept as primary pill button)
            Button(
                onClick = onEngineMove,
                enabled = !controller.isCheckmate && !controller.isStalemate,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(1.55f).height(44.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
            ) {
                Text(
                    "Engine Move",
                    color = if (colors.isDark) colors.bg else Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1
                )
            }

            // 4. Eval (plays 5 moves ahead with arrows)
            Surface(
                onClick = onRequestEvalRollout,
                shape = RoundedCornerShape(10.dp),
                color = if (evalArrows.isNotEmpty()) colors.accent.copy(alpha = 0.2f) else colors.card,
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                modifier = Modifier.weight(0.72f).height(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("🔮", fontSize = 18.sp)
                }
            }

            // 5. Flip Board
            Surface(
                onClick = onFlip,
                shape = RoundedCornerShape(10.dp),
                color = colors.card,
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                modifier = Modifier.weight(0.72f).height(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("🔄", fontSize = 18.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Top 5 Engine Suggested Moves (always active, plain-English, all 5 highlighted & tappable)
        GlassCard(Modifier.fillMaxWidth(), pulse = currentEval.mateIn != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "ENGINE SUGGESTIONS",
                    color = colors.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    if (currentEval.depth > 0) "Depth ${currentEval.depth}" else "Analyzing…",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.height(8.dp))

            val rawCandidates = remember(currentEval, boardVersion) {
                val uciRegex = Regex("\b([a-h][1-8][a-h][1-8][qrbn]?)\b")
                val parsed = mutableListOf<Pair<String, String>>()
                if (currentEval.multipvLines.isNotEmpty()) {
                    currentEval.multipvLines.take(5).forEach { line ->
                        val m = uciRegex.find(line)?.groupValues?.get(1)
                        val scoreTag = Regex("\(([^)]+)\)").find(line)?.groupValues?.get(1).orEmpty()
                        if (m != null) parsed.add(m to scoreTag)
                    }
                }
                if (parsed.isEmpty()) {
                    val mainScore = when {
                        currentEval.mateIn != null -> "M${kotlin.math.abs(currentEval.mateIn!!)}"
                        else -> String.format("%+.2f", currentEval.scoreCp / 100.0)
                    }
                    if (currentEval.bestMove.isNotBlank()) {
                        parsed.add(currentEval.bestMove to mainScore)
                    }
                    currentEval.pvLine.drop(1).take(4).forEach { mv ->
                        if (parsed.size < 5) parsed.add(mv to "")
                    }
                }
                parsed.take(5)
            }

            if (rawCandidates.isEmpty()) {
                Text(
                    "Evaluating position…",
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
            } else {
                rawCandidates.forEachIndexed { idx, (uci, scoreTag) ->
                    val plainText = PlainEnglishMoveFormatter.formatUci(uci, controller.board)
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .border(
                                width = 1.dp,
                                color = if (idx == 0) colors.accent.copy(alpha = 0.65f) else colors.border,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onPlaySuggestedMove(uci) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. $plainText",
                                color = colors.textPrimary,
                                fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.SemiBold,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (scoreTag.isNotBlank()) {
                                Text(
                                    text = scoreTag,
                                    color = colors.accent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Horizontal Game Modes Browser (120+ modes with clear win rules)
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "GAME MODES (${GameModeCatalog.allModes.size})",
                color = colors.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Text(
                activeMode.category,
                color = colors.textSecondary,
                fontSize = 11.sp
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(GameModeCatalog.allModes, key = { it.id }) { mode ->
                val isSelected = mode.id == activeModeId
                Surface(
                    color = if (isSelected) colors.accent.copy(alpha = 0.18f) else colors.card,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .width(210.dp)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) colors.accent else colors.border,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectMode(mode) }
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            text = mode.category.uppercase(),
                            color = colors.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = mode.title,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = mode.description,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 2
                        )
                    }
                }
            }
        }

        // Clear Rule Box for the currently active mode
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .border(1.dp, colors.border, RoundedCornerShape(10.dp))
        ) {
            Text(
                text = "Rules · ${activeMode.ruleSummary}",
                color = colors.textSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        Spacer(Modifier.height(12.dp))

        // Strength + time + vs Engine toggle
        GlassCard(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "ENGINE  $engineStrength ELO",
                    color = colors.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                FilterChip(
                    selected = vsEngine,
                    onClick = { onVsEngineChange(!vsEngine) },
                    label = { Text(if (vsEngine) "vs Engine" else "2-Player / Free", fontSize = 11.sp) }
                )
            }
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
    }
}

// ===================== ACADEMY =====================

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
                            onLoadPuzzle(currentPuzzle)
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

// ===================== PGN / GAMES IMPORTER (Lichess, FIDE, Checkmate Chess, Standard PGN) =====================

@Composable
fun PgnScreen(controller: ChessBoardController, onLoaded: () -> Unit) {
    val colors = LocalNexusColors.current
    var text by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var gameSummary by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(bottom = 16.dp)) {
        GlassCard(Modifier.fillMaxWidth()) {
            Text(
                "Import Game (Lichess, FIDE, Checkmate Chess, PGN)",
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = {
                    Text(
                        "[Site "Checkmate Chess"]\n1. e4 c5 2. Qg4 Nc6 …",
                        color = colors.textSecondary
                    )
                },
                modifier = Modifier.fillMaxWidth().height(180.dp),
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
                    val parsed = PgnParser.parseRawPgn(text)
                    controller.resetBoard(GameVariant.STANDARD, parsed.startingFen)
                    var ok = 0
                    for (san in parsed.moves) {
                        if (controller.applySanMove(san)) ok++ else break
                    }
                    if (ok > 0) {
                        val white = parsed.headers["White"] ?: "White"
                        val black = parsed.headers["Black"] ?: "Black"
                        val whiteElo = parsed.headers["WhiteElo"]?.let { " ($it)" }.orEmpty()
                        val blackElo = parsed.headers["BlackElo"]?.let { " ($it)" }.orEmpty()
                        val res = parsed.result?.let { " · Result: $it" }.orEmpty()
                        gameSummary = "${parsed.sourceApp}: $white$whiteElo vs $black$blackElo$res"
                        status = "Loaded $ok / ${parsed.moves.size} moves onto board"
                        onLoaded()
                    } else {
                        gameSummary = ""
                        status = "Couldn't parse moves — paste valid PGN or SAN notation"
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Load to board", color = if (colors.isDark) colors.bg else Color.White)
            }
            if (gameSummary.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(gameSummary, color = colors.accent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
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

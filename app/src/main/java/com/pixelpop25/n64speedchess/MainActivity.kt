package com.pixelpop25.n64speedchess

import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import com.pixelpop25.n64speedchess.ui.components.ClassificationBadge
import com.pixelpop25.n64speedchess.ui.components.ControlIcons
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
    var branchMode by remember { mutableStateOf(false) }
    var mainlineFen by remember { mutableStateOf<String?>(null) }
    var previewArrowFrom by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var previewArrowTo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var timeControl by remember { mutableStateOf(TimeControl.BLITZ_3_2) }
    var premoveFrom by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var premoveTo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    // Live classification context
    var evalBeforeMove by remember { mutableIntStateOf(0) }
    var bestBeforeMove by remember { mutableStateOf<String?>(null) }
    var classVersion by remember { mutableIntStateOf(0) }
    var vsEngine by remember { mutableStateOf(true) }

    var matchStarted by remember { mutableStateOf(false) }
    var playerColor by remember { mutableStateOf(PieceColor.WHITE) } // human color when vs engine

    // Always-on evaluation from cold start
    LaunchedEffect(Unit) {
        engineManager.analyzeFen(controller.toFen(), depth = 12)
    }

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

    fun snapshotEvalBeforeMove() {
        evalBeforeMove = currentEval.scoreCp
        bestBeforeMove = currentEval.bestMove.ifBlank { null }
    }

    fun classifyPendingMove() {
        if (controller.moveRecords.isEmpty()) return
        controller.classifyLastMove(
            evalCpBefore = evalBeforeMove,
            evalCpAfter = currentEval.scoreCp,
            bestUciBefore = bestBeforeMove
        )
        classVersion++
        boardVersion++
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
            snapshotEvalBeforeMove()
            val uci = engineManager.currentEval.value.bestMove
            if (uci.isNotBlank() && controller.applyUciMove(uci)) {
                uciToSquares(uci)?.let { (f, t) ->
                    lastMoveFrom = f; lastMoveTo = t
                }
                refreshBoard()
                // classify engine move after a short analysis of resulting position
                engineManager.analyzeFen(controller.toFen(), depth = 12)
                delay(900)
                classifyPendingMove()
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
        // Wait for color selection before playing vs engine
        if (vsEngine && !matchStarted) return

        // Premove mode: when it's not our turn (engine thinking), queue a premove
        val ourColor = playerColor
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
            snapshotEvalBeforeMove()
            val uci = controller.makeMove(sel.first, sel.second, r, c)
            if (uci != null) {
                lastMoveFrom = sel
                lastMoveTo = r to c
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                if (controller.isInCheck) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                refreshBoard()
                scope.launch {
                    engineManager.analyzeFen(controller.toFen(), depth = 14)
                    delay(1100)
                    classifyPendingMove()
                }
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
                        Text("N64 ", color = colors.accent, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                        Text("SPEEDCHESS", color = colors.textPrimary, fontWeight = FontWeight.Light, letterSpacing = 1.sp)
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
                    branchMode = branchMode,
                    timeControl = timeControl,
                    vsEngine = vsEngine,
                    premoveActive = premoveFrom != null,
                    premoveFromSq = premoveFrom,
                    premoveToSq = premoveTo,
                    classVersion = classVersion,
                    arrowFrom = previewArrowFrom,
                    arrowTo = previewArrowTo,
                    onStrengthChange = { engineStrength = it },
                    onTimeControlChange = { timeControl = it },
                    onVsEngineChange = {
                        vsEngine = it
                        if (!it) matchStarted = true // free play needs no overlay
                    },
                    onSquareClick = { r, c -> onSquareTapped(r, c) },
                    onFlip = { boardFlipped = !boardFlipped },
                    onEngineMove = { playEngineReply() },
                    onUndo = {
                        if (controller.undoMove()) {
                            lastMoveFrom = null; lastMoveTo = null
                            premoveFrom = null; premoveTo = null
                            previewArrowFrom = null; previewArrowTo = null
                            refreshBoard()
                            scope.launch { engineManager.analyzeFen(controller.toFen(), depth = 14) }
                        }
                    },
                    onBranchToggle = {
                        if (!branchMode) {
                            mainlineFen = controller.toFen()
                            branchMode = true
                        } else {
                            mainlineFen?.let { controller.loadFen(it) }
                            mainlineFen = null
                            branchMode = false
                            lastMoveFrom = null; lastMoveTo = null
                            refreshBoard()
                            scope.launch { engineManager.analyzeFen(controller.toFen(), depth = 14) }
                        }
                    },
                    onEvalPreview = {
                        scope.launch {
                            engineManager.setEloStrength(engineStrength)
                            engineManager.analyzeFen(controller.toFen(), depth = 14)
                            delay(800)
                            val pv = engineManager.currentEval.value.pvLine.take(5)
                            val saved = controller.toFen()
                            for (uci in pv) {
                                if (controller.applyUciMove(uci)) {
                                    uciToSquares(uci)?.let { (f, t) ->
                                        previewArrowFrom = f
                                        previewArrowTo = t
                                        lastMoveFrom = f
                                        lastMoveTo = t
                                    }
                                    refreshBoard()
                                    delay(550)
                                } else break
                            }
                            delay(400)
                            controller.loadFen(saved)
                            previewArrowFrom = null
                            previewArrowTo = null
                            refreshBoard()
                            engineManager.analyzeFen(controller.toFen(), depth = 14)
                        }
                    },
                    onPlaySuggestion = { uci ->
                        if (controller.applyUciMove(uci)) {
                            uciToSquares(uci)?.let { (f, t) ->
                                lastMoveFrom = f; lastMoveTo = t
                            }
                            refreshBoard()
                            scope.launch {
                                engineManager.analyzeFen(controller.toFen(), depth = 14)
                            }
                            if (vsEngine && !controller.isCheckmate && !branchMode) {
                                playEngineReply()
                            }
                        }
                    },
                    onNewGame = { v ->
                        controller.resetBoard(v)
                        lastMoveFrom = null; lastMoveTo = null
                        premoveFrom = null; premoveTo = null
                        branchMode = false; mainlineFen = null
                        previewArrowFrom = null; previewArrowTo = null
                        matchStarted = false
                        refreshBoard()
                        scope.launch { engineManager.analyzeFen(controller.toFen(), depth = 12) }
                    },
                    matchStarted = matchStarted,
                    playerColor = playerColor,
                    onStartMatch = { color ->
                        playerColor = color
                        boardFlipped = color == PieceColor.BLACK
                        matchStarted = true
                        // If engine plays White, move immediately
                        if (vsEngine && color == PieceColor.BLACK) {
                            playEngineReply()
                        } else {
                            scope.launch { engineManager.analyzeFen(controller.toFen(), depth = 12) }
                        }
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



@Composable
private fun AccuracyRow(report: AccuracyReport, colors: NexusColors) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            report.side.name.lowercase().replaceFirstChar { it.uppercase() },
            color = colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp
        )
        Text(
            "${"%.1f".format(report.accuracyPercent)}%",
            color = when {
                report.accuracyPercent >= 90 -> BestGreen
                report.accuracyPercent >= 75 -> GreatBlue
                report.accuracyPercent >= 60 -> InaccuracyYellow
                else -> BlunderRed
            },
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
        Text(
            "ACPL ${"%.0f".format(report.averageCpl)}",
            color = colors.textSecondary,
            fontSize = 11.sp
        )
    }
    Text(report.summary.substringAfter("· ").trim(), color = colors.textSecondary, fontSize = 11.sp)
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
    branchMode: Boolean,
    timeControl: TimeControl,
    vsEngine: Boolean,
    premoveActive: Boolean,
    premoveFromSq: Pair<Int, Int>? = null,
    premoveToSq: Pair<Int, Int>? = null,
    classVersion: Int = 0,
    matchStarted: Boolean = true,
    playerColor: PieceColor = PieceColor.WHITE,
    arrowFrom: Pair<Int, Int>?,
    arrowTo: Pair<Int, Int>?,
    onStrengthChange: (Int) -> Unit,
    onTimeControlChange: (TimeControl) -> Unit,
    onVsEngineChange: (Boolean) -> Unit,
    onSquareClick: (Int, Int) -> Unit,
    onFlip: () -> Unit,
    onEngineMove: () -> Unit,
    onUndo: () -> Unit,
    onBranchToggle: () -> Unit,
    onEvalPreview: () -> Unit,
    onPlaySuggestion: (String) -> Unit,
    onNewGame: (GameVariant) -> Unit,
    onRequestEval: () -> Unit,
    onStartMatch: (PieceColor) -> Unit = {}
) {
    val colors = LocalNexusColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        // Pre-game color selection overlay (vs Engine)
        if (vsEngine && !matchStarted && !controller.isCheckmate && !controller.isStalemate) {
            GlassCard(Modifier.fillMaxWidth().padding(bottom = 12.dp), pulse = true) {
                Text("PLAY VS ENGINE", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text("Choose your color. The engine moves automatically on its turn.", color = colors.textSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onStartMatch(PieceColor.WHITE) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                    ) { Text("White", color = if (colors.isDark) colors.bg else Color.White, maxLines = 1) }
                    Button(
                        onClick = { onStartMatch(PieceColor.BLACK) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.surface)
                    ) { Text("Black", color = colors.textPrimary, maxLines = 1) }
                    Button(
                        onClick = {
                            onStartMatch(if (kotlin.random.Random.nextBoolean()) PieceColor.WHITE else PieceColor.BLACK)
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentSoft)
                    ) { Text("Random", color = Color.White, maxLines = 1) }
                }
            }
        }

        // Game-over only (no shifting Check! banner) + accuracy for both sides
        if (controller.isCheckmate || controller.isStalemate) {
            val records = controller.moveRecords
            val (whiteAcc, blackAcc) = GameAccuracy.bothSides(records)
            GlassCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), pulse = true) {
                Text(
                    controller.gameOverReason ?: if (controller.isCheckmate) "Checkmate" else "Stalemate",
                    color = colors.danger,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                if (records.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("ACCURACY", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Spacer(Modifier.height(6.dp))
                    AccuracyRow(whiteAcc, colors)
                    Spacer(Modifier.height(4.dp))
                    AccuracyRow(blackAcc, colors)
                    Spacer(Modifier.height(8.dp))
                    // Badge tallies for the whole game
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf(
                            MoveClassification.BRILLIANT to (whiteAcc.brilliant + blackAcc.brilliant),
                            MoveClassification.GREAT to (whiteAcc.great + blackAcc.great),
                            MoveClassification.BEST to (whiteAcc.best + blackAcc.best),
                            MoveClassification.INACCURACY to (whiteAcc.inaccuracy + blackAcc.inaccuracy),
                            MoveClassification.MISTAKE to (whiteAcc.mistake + blackAcc.mistake),
                            MoveClassification.BLUNDER to (whiteAcc.blunder + blackAcc.blunder)
                        ).filter { it.second > 0 }.forEach { (cls, n) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ClassificationBadge(cls)
                                Spacer(Modifier.width(3.dp))
                                Text("×$n", color = colors.textSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { onNewGame(controller.variant) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("New Game", color = if (colors.isDark) colors.bg else Color.White) }
            }
        }

        // Insight (mate etc.) — does not replace eval bar
        if (currentEval.insight.isNotBlank() && currentEval.mateIn != null) {
            InsightBanner(
                text = currentEval.insight,
                isMate = true,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        // ALWAYS-ON eval bar (even at 0.0)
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
            branchMode = branchMode,
            arrowFrom = arrowFrom,
            arrowTo = arrowTo,
            premoveFrom = premoveFromSq,
            premoveTo = premoveToSq,
            lastClassification = controller.lastMoveClassification(),
            onSquareClick = onSquareClick,
            modifier = Modifier.fillMaxWidth()
        )

        if (branchMode) {
            Text("Branch mode — exploring side lines", color = colors.accent, fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp))
        } else if (premoveActive) {
            Text("Premove set", color = colors.accent, fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp))
        }

        Spacer(Modifier.height(10.dp))

        // ---- 5-button compact bar (vector icons, no emoji) ----
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconActionButton(
                onClick = onUndo,
                modifier = Modifier.weight(1f),
                colors = colors,
                highlighted = false
            ) { c -> ControlIcons.Undo(c) }
            IconActionButton(
                onClick = onBranchToggle,
                modifier = Modifier.weight(1f),
                colors = colors,
                highlighted = branchMode
            ) { c -> ControlIcons.Branch(c) }
            Button(
                onClick = onEngineMove,
                enabled = matchStarted && !controller.isCheckmate && !controller.isStalemate,
                modifier = Modifier.weight(1.6f).height(44.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ControlIcons.Engine(if (colors.isDark) colors.bg else Color.White, size = 16.dp)
                    Text(
                        "Engine Move",
                        color = if (colors.isDark) colors.bg else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            IconActionButton(
                onClick = onEvalPreview,
                modifier = Modifier.weight(1f),
                colors = colors
            ) { c -> ControlIcons.Eval(c) }
            IconActionButton(
                onClick = onFlip,
                modifier = Modifier.weight(1f),
                colors = colors
            ) { c -> ControlIcons.Flip(c) }
        }

        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = vsEngine,
                onClick = { onVsEngineChange(!vsEngine) },
                label = { Text(if (vsEngine) "vs Engine" else "Free play", fontSize = 12.sp) }
            )
        }

        Spacer(Modifier.height(12.dp))

        // Engine suggestions — all equal cards, English, tappable
        GlassCard(Modifier.fillMaxWidth(), pulse = currentEval.mateIn != null) {
            Text("ENGINE SUGGESTIONS", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(8.dp))

            val suggestions: List<Pair<String, String>> = buildList {
                // Prefer multipvLines; fall back to bestMove + pv
                val raw = currentEval.multipvLines.ifEmpty {
                    buildList {
                        if (currentEval.bestMove.isNotBlank()) {
                            val score = when {
                                currentEval.mateIn != null -> "M${kotlin.math.abs(currentEval.mateIn!!)}"
                                else -> String.format("%+.2f", currentEval.scoreCp / 100.0)
                            }
                            add("1. ${currentEval.bestMove}  ($score  d${currentEval.depth})")
                        }
                        currentEval.pvLine.drop(1).take(4).forEachIndexed { i, mv ->
                            add("${i + 2}. $mv")
                        }
                    }
                }
                raw.take(5).forEachIndexed { idx, line ->
                    val num = idx + 1
                    val uci = line.removePrefix("$num.").trim()
                        .split(Regex("\\s+"))
                        .firstOrNull { it.matches(Regex("[a-h][1-8][a-h][1-8][qrbn]?")) }
                        ?: currentEval.bestMove
                    val scorePart = Regex("""\(([^)]+)\)""").find(line)?.groupValues?.getOrNull(1) ?: ""
                    val english = MoveLanguage.describeUci(uci, controller)
                    if (english == "…" || english.isBlank()) return@forEachIndexed
                    val label = if (scorePart.isNotBlank()) "$english  ·  $scorePart" else english
                    add(uci to label)
                }
            }

            if (suggestions.isEmpty()) {
                Text("Evaluating…", color = colors.textSecondary, fontSize = 13.sp)
            } else {
                suggestions.forEach { (uci, label) ->
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .clickable { if (uci.isNotBlank()) onPlaySuggestion(uci) }
                    ) {
                        Text(
                            label,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Annotated move list with classification badges
        @Suppress("UNUSED_VARIABLE")
        val _cv = classVersion // force recompose when classifications update
        val records = controller.moveRecords
        if (records.isNotEmpty()) {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("MOVES", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(8.dp))
                records.takeLast(24).forEach { rec ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "${rec.moveNumber}${if (rec.color == PieceColor.WHITE) "." else "..."}",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.width(36.dp)
                        )
                        Text(
                            rec.san,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        ClassificationBadge(rec.classification)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Text("ENGINE  $engineStrength ELO", color = colors.accent, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Slider(
                value = engineStrength.toFloat(),
                onValueChange = { onStrengthChange(it.toInt()) },
                valueRange = 800f..2800f, steps = 19,
                colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
            )
            Text("TIME", color = colors.accent, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(top = 6.dp))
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
        Text("GAME MODES", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp, modifier = Modifier.padding(bottom = 8.dp))

        GameVariant.byCategory().forEach { (category, variants) ->
            Text(category.uppercase(), color = colors.textSecondary, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(variants) { variant ->
                    Surface(
                        color = if (controller.variant == variant) colors.accent.copy(alpha = 0.18f) else colors.card,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .width(170.dp)
                            .clickable { onNewGame(variant) }
                            .border(
                                1.dp,
                                if (controller.variant == variant) colors.accent else colors.border,
                                RoundedCornerShape(12.dp)
                            )
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(variant.displayName, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(variant.winRule, color = colors.textSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextButton(
    emoji: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: NexusColors,
    highlighted: Boolean = false
) {
    Surface(
        color = if (highlighted) colors.accent.copy(alpha = 0.2f) else colors.card,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .height(44.dp)
            .clickable(onClick = onClick)
            .border(1.dp, if (highlighted) colors.accent else colors.border, RoundedCornerShape(12.dp)),
        contentColor = colors.textPrimary
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(emoji, fontSize = 20.sp)
        }
    }
}

@Composable
private fun IconActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: NexusColors,
    highlighted: Boolean = false,
    icon: @Composable (Color) -> Unit
) {
    Surface(
        color = if (highlighted) colors.accent.copy(alpha = 0.2f) else colors.card,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .height(44.dp)
            .clickable(onClick = onClick)
            .border(1.dp, if (highlighted) colors.accent else colors.border, RoundedCornerShape(12.dp))
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            icon(if (highlighted) colors.accent else colors.textPrimary)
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
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var fenText by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val stream = context.contentResolver.openInputStream(uri)
                val bytes = stream?.readBytes()
                stream?.close()
                if (bytes == null) {
                    status = "Could not read image"
                    return@launch
                }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bmp == null) {
                    status = "Unsupported image"
                    return@launch
                }
                // Prefer embedded FEN text patterns if any readable from EXIF-less binary as string
                val asText = runCatching { String(bytes, Charsets.ISO_8859_1) }.getOrNull().orEmpty()
                val fromText = BoardImageParser.extractFenFromText(asText)
                val fen = fromText ?: BoardImageParser.bitmapToFen(bmp)
                fenText = fen
                controller.loadFen(fen)
                status = if (fromText != null) "FEN extracted from image text"
                else "Board occupancy guessed from screenshot — refine FEN if needed"
                onLoaded()
            } catch (e: Exception) {
                status = "Import failed: ${e.message}"
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp)
    ) {
        GlassCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Text("BOARD SCREENSHOT → FEN", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text(
                "Pick a clean digital board screenshot. Offline heuristic maps occupancy; paste a FEN below to refine.",
                color = colors.textSecondary,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { imagePicker.launch("image/*") },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Import board image", color = if (colors.isDark) colors.bg else Color.White)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = fenText,
                onValueChange = { fenText = it },
                placeholder = { Text("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", color = colors.textSecondary) },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val fen = fenText.trim()
                    if (fen.isBlank()) {
                        status = "Enter a FEN first"
                        return@Button
                    }
                    controller.loadFen(fen)
                    status = "Position loaded from FEN"
                    onLoaded()
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Load FEN to board", color = colors.textPrimary)
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Text("Paste your game (PGN)", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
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
                    val game = PgnParser.parse(text)
                    val ok = PgnParser.replay(controller, game)
                    val white = game.headers["White"] ?: "?"
                    val black = game.headers["Black"] ?: "?"
                    status = if (ok > 0) "Loaded $ok moves · $white vs $black"
                    else "Couldn't parse — check the moves"
                    onLoaded()
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Load PGN to board", color = if (colors.isDark) colors.bg else Color.White)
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

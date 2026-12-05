package com.pixelpop25.n64speedchess

import android.os.Bundle
import com.pixelpop25.n64speedchess.chess.Accuracy
import com.pixelpop25.n64speedchess.vision.TemplateSet
import com.pixelpop25.n64speedchess.vision.Raster
import com.pixelpop25.n64speedchess.vision.BoardImageParser
import android.graphics.BitmapFactory
import android.provider.MediaStore
import android.media.ToneGenerator
import android.media.AudioManager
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
    var branchMode by remember { mutableStateOf(false) }
    var mainlineFen by remember { mutableStateOf<String?>(null) }
    var previewArrowFrom by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var previewArrowTo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var timeControl by remember { mutableStateOf(TimeControl.BLITZ_3_2) }
    
    var vsEngine by remember { mutableStateOf(true) }
    var matchStarted by remember { mutableStateOf(false) }
    var humanIsWhite by remember { mutableStateOf(true) }
    var showStartOverlay by remember { mutableStateOf(true) }
    var whiteAccuracy by remember { mutableStateOf<Double?>(null) }
    var blackAccuracy by remember { mutableStateOf<Double?>(null) }
    var whiteCpls by remember { mutableStateOf(listOf<Int>()) }
    var blackCpls by remember { mutableStateOf(listOf<Int>()) }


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

    fun uciToSquares(uci: String): Pair<Pair<Int, Int>, Pair<Int, Int>>? {
        if (uci.length < 4) return null
        val from = (8 - (uci[1] - '0')) to (uci[0] - 'a')
        val to = (8 - (uci[3] - '0')) to (uci[2] - 'a')
        return from to to
    }

    fun playTone(type: Int) {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
            tg.startTone(type, 120)
        } catch (_: Exception) {}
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
                engineManager.analyzeFen(controller.toFen(), depth = 14)
            }
        }
    }

    fun onSquareTapped(r: Int, c: Int) {
        if (controller.isCheckmate || controller.isStalemate) return
        // Ignore taps while engine is to move in a started match
        if (vsEngine && matchStarted) {
            val ourColor = if (humanIsWhite) PieceColor.WHITE else PieceColor.BLACK
            if (controller.activeColor != ourColor) return
        }

        val sel = selectedSquare
        if (sel != null && (r to c) in legalTargets) {
            val uci = controller.makeMove(sel.first, sel.second, r, c)
            if (uci != null) {
                lastMoveFrom = sel
                lastMoveTo = r to c
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                playTone(ToneGenerator.TONE_PROP_BEEP)
                if (controller.isInCheck) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    playTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD)
                }
                selectedSquare = null
                legalTargets = emptyList()
                refreshBoard()
                scope.launch { engineManager.analyzeFen(controller.toFen(), depth = 14) }
                if (vsEngine && matchStarted && !controller.isCheckmate && !controller.isStalemate) {
                    playEngineReply()
                }
            } else {
                selectedSquare = null
                legalTargets = emptyList()
                boardVersion++
            }
            return
        }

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
                    showStartOverlay = showStartOverlay && vsEngine && !matchStarted,
                    humanIsWhite = humanIsWhite,
                    whiteAccuracy = whiteAccuracy,
                    blackAccuracy = blackAccuracy,
                    onChooseColor = { asWhite ->
                        humanIsWhite = asWhite
                        boardFlipped = !asWhite
                    },
                    onStartMatch = {
                        matchStarted = true
                        showStartOverlay = false
                        controller.resetBoard(controller.variant)
                        refreshBoard()
                        // If human is black, engine (white) moves first
                        if (!humanIsWhite) playEngineReply()
                        else scope.launch { engineManager.analyzeFen(controller.toFen(), depth = 12) }
                    },
                    onComputeAccuracy = {
                        whiteAccuracy = Accuracy.fromAverageCpl(Accuracy.sideAverageCpl(whiteCpls))
                        blackAccuracy = Accuracy.fromAverageCpl(Accuracy.sideAverageCpl(blackCpls))
                    },
                    arrowFrom = previewArrowFrom,
                    arrowTo = previewArrowTo,
                    onStrengthChange = { engineStrength = it },
                    onTimeControlChange = { timeControl = it },
                    onVsEngineChange = { vsEngine = it },
                    onSquareClick = { r, c -> onSquareTapped(r, c) },
                    onFlip = { boardFlipped = !boardFlipped },
                    onEngineMove = { playEngineReply() },
                    onUndo = {
                        if (controller.undoMove()) {
                            lastMoveFrom = null; lastMoveTo = null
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
                            engineManager.analyzeFen(controller.toFen(), depth = 16)
                            delay(900)
                            val pv = engineManager.currentEval.value.pvLine.take(10)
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
                                    delay(1000)
                                } else break
                            }
                            delay(500)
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
                        branchMode = false; mainlineFen = null
                        previewArrowFrom = null; previewArrowTo = null
                        matchStarted = false
                        showStartOverlay = vsEngine
                        whiteCpls = emptyList(); blackCpls = emptyList()
                        whiteAccuracy = null; blackAccuracy = null
                        refreshBoard()
                        scope.launch { engineManager.analyzeFen(controller.toFen(), depth = 12) }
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
    branchMode: Boolean,
    timeControl: TimeControl,
    vsEngine: Boolean,
    showStartOverlay: Boolean = false,
    humanIsWhite: Boolean = true,
    whiteAccuracy: Double? = null,
    blackAccuracy: Double? = null,
    arrowFrom: Pair<Int, Int>?,
    arrowTo: Pair<Int, Int>?,
    onChooseColor: (Boolean) -> Unit = {},
    onStartMatch: () -> Unit = {},
    onComputeAccuracy: () -> Unit = {},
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
    onRequestEval: () -> Unit
) {
    val colors = LocalNexusColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        // Game-over only (no shifting Check! banner)
        // No shifting banners above the board. Post-game uses a Dialog overlay.
        // Mate insight is folded into the eval bar label (M3 etc.), not a separate header.


        // ALWAYS-ON eval bar (even at 0.0)
        MomentumBar(
            scoreCp = currentEval.scoreCp,
            mateIn = currentEval.mateIn,
            modifier = Modifier.padding(bottom = 10.dp)
        )

        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth()) {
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
                    onSquareClick = onSquareClick,
                    modifier = Modifier.fillMaxWidth()
                )
                val openingName = OpeningBook.identify(controller.moveHistorySan)
                if (openingName != null) {
                    Text(openingName, color = colors.textSecondary, fontSize = 13.sp,
                        modifier = Modifier.padding(top = 6.dp))
                }
            }
            if (showStartOverlay) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(Modifier.fillMaxWidth(), pulse = true) {
                        Text("PLAY VS ENGINE", color = colors.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.sp)
                        Spacer(Modifier.height(6.dp))
                        Text("Choose your color. The engine moves automatically on its turn.", color = colors.textSecondary, fontSize = 13.sp)
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onChooseColor(true); onStartMatch() },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) { Text("White", color = if (colors.isDark) colors.bg else Color.White, maxLines = 1) }
                            Button(
                                onClick = { onChooseColor(false); onStartMatch() },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.surface),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) { Text("Black", color = colors.textPrimary, maxLines = 1) }
                            Button(
                                onClick = { onChooseColor(kotlin.random.Random.nextBoolean()); onStartMatch() },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.card),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) { Text("Random", color = colors.textPrimary, maxLines = 1, softWrap = false) }
                        }
                    }
                }
            }
        }

        if (branchMode) {
            Text("Branch mode — exploring side lines", color = colors.accent, fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp))




        Spacer(Modifier.height(10.dp))

        // ---- 5-button compact bar ----
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconAction(Icons.Default.Undo, onUndo, colors, Modifier.weight(1f))
            IconAction(Icons.Default.AccountTree, onBranchToggle, colors, Modifier.weight(1f), highlighted = branchMode)
            Button(
                onClick = onEngineMove,
                enabled = !controller.isCheckmate && !controller.isStalemate && !showStartOverlay,
                modifier = Modifier.weight(1.6f).height(44.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text(
                    "Engine Move",
                    color = if (colors.isDark) colors.bg else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
            IconAction(Icons.Default.Timeline, onEvalPreview, colors, Modifier.weight(1f))
            IconAction(Icons.Default.SwapVert, onFlip, colors, Modifier.weight(1f))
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
                // Freeze until search has a real depth (stops flicker)
                if (currentEval.depth < 8 && currentEval.bestMove.isBlank()) return@buildList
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
                    if (english.isBlank()) return@forEachIndexed // stale UCI for another FEN
                    val label = if (scorePart.isNotBlank()) "$english  ·  $scorePart" else english
                    add(uci to label)
                }
            }

            if (suggestions.isEmpty()) {
                Text(if (currentEval.depth < 6) "Evaluating…" else "No move yet", color = colors.textSecondary, fontSize = 13.sp)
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

    // Post-game overlay — does not push the board
    if (controller.isCheckmate || controller.isStalemate) {
        LaunchedEffect(controller.gameOverReason) { onComputeAccuracy() }
        AlertDialog(
            onDismissRequest = { },
            confirmButton = {
                Button(
                    onClick = { onNewGame(controller.variant) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                ) { Text("New Game", color = if (colors.isDark) colors.bg else Color.White) }
            },
            title = {
                Text(
                    controller.gameOverReason ?: if (controller.isCheckmate) "Checkmate" else "Stalemate",
                    color = colors.danger,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text("Accuracy", color = colors.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("White  ${"%.1f".format(whiteAccuracy ?: 0.0)}%", color = colors.textPrimary)
                    Text("Black  ${"%.1f".format(blackAccuracy ?: 0.0)}%", color = colors.textPrimary)
                }
            },
            containerColor = colors.card
        )
    }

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
}

@Composable
private fun IconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    colors: NexusColors,
    modifier: Modifier = Modifier,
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
            Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(22.dp))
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
    val context = androidx.compose.ui.platform.LocalContext.current
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val stream = context.contentResolver.openInputStream(uri) ?: return@rememberLauncherForActivityResult
            val bmp = BitmapFactory.decodeStream(stream)
            stream.close()
            if (bmp == null) { status = "Could not read image"; return@rememberLauncherForActivityResult }
            val w = bmp.width; val h = bmp.height
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            val raster = Raster(w, h, px)
            val found = BoardImageParser.detectBoard(raster)
            if (found != null) {
                // Load empty-ish board FEN from detected grid — full classify needs templates
                val result = BoardImageParser.parse(raster, TemplateSet(emptyList()))
                val fenBoard = result.boardFen()
                val fen = "$fenBoard w - - 0 1"
                controller.loadFen(fen)
                status = "Board scanned (confidence ${(result.confidence * 100).toInt()}%). Correct pieces if needed."
                onLoaded()
            } else {
                status = "No board found in image — try a clearer screenshot"
            }
        } catch (e: Exception) {
            status = "Scan failed: ${e.message}"
        }
    }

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
                    try {
                        val trimmed = text.trim()
                        if (trimmed.isEmpty()) {
                            status = "Paste a game first"
                            return@Button
                        }
                        val game = PgnParser.parse(trimmed)
                        if (game.moves.isEmpty() && game.headers["FEN"].isNullOrBlank()) {
                            status = "No moves found — paste PGN or a move list"
                            return@Button
                        }
                        val ok = PgnParser.replay(controller, game)
                        val white = game.headers["White"] ?: "?"
                        val black = game.headers["Black"] ?: "?"
                        status = if (ok > 0) "Loaded $ok moves · $white vs $black"
                        else if (game.headers["FEN"] != null) "Position loaded from FEN"
                        else "Couldn't apply moves — check the notation"
                        onLoaded()
                    } catch (e: Exception) {
                        status = "Parse error: ${e.message ?: "unknown"}"
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Load to board", color = if (colors.isDark) colors.bg else Color.White)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { imagePicker.launch("image/*") },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent)
            ) { Text("Scan board photo") }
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

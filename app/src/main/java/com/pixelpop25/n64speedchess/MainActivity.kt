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
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.draw.clip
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
import com.pixelpop25.n64speedchess.ui.components.MomentumBar
import com.pixelpop25.n64speedchess.ui.theme.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val engineManager = EngineManager(applicationContext)
        val database = AppDatabase.getDatabase(applicationContext)

        setContent {
            var themeMode by remember { mutableStateOf(AppThemeMode.CALM_DARK) }
            N64SpeedchessTheme(themeMode = themeMode) {
                N64SpeedchessApp(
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
    PLAY("Play & Learn"),
    ACADEMY("Academy"),
    PGN_LAB("PGN Lab"),
    SETTINGS("Settings")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun N64SpeedchessApp(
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
        mutableStateOf("Online Stockfish active by default. Optionally pick a folder for an offline UCI engine.")
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            scope.launch {
                statusBanner = "Scanning folder and copying offline engine..."
                val res = engineManager.installFromFolder(it)
                statusBanner = res.fold(
                    onSuccess = { msg -> "Offline Engine Ready: $msg" },
                    onFailure = { err -> "Offline Engine Error: ${err.message} (Online still active)" }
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
    var isSandboxMode by remember { mutableStateOf(false) }

    fun refreshBoard() {
        boardVersion++
        selectedSquare = null
        legalTargets = emptyList()
    }

    fun onSquareTapped(r: Int, c: Int) {
        if (controller.isCheckmate || controller.isStalemate) return
        val sel = selectedSquare
        if (sel != null && (r to c) in legalTargets) {
            val uci = controller.makeMove(sel.first, sel.second, r, c)
            if (uci != null) {
                lastMoveFrom = sel
                lastMoveTo = r to c
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                if (controller.isInCheck) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                refreshBoard()
                // Request engine evaluation / reply
                scope.launch {
                    engineManager.setEloStrength(engineStrength)
                    engineManager.analyzeFen(controller.toFen(), depth = 14)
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
                        Text(
                            "NEXUS ",
                            color = colors.accent,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.5.sp
                        )
                        Text(
                            "CHESS",
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Light,
                            letterSpacing = 1.sp
                        )
                    }
                },
                actions = {
                    // Theme toggle
                    IconButton(onClick = onThemeToggle) {
                        Icon(
                            imageVector = if (themeMode == AppThemeMode.CALM_DARK)
                                Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Toggle theme",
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
                                imageVector = when (screen) {
                                    AppScreen.PLAY -> Icons.Default.SportsEsports
                                    AppScreen.ACADEMY -> Icons.Default.School
                                    AppScreen.PGN_LAB -> Icons.Default.Analytics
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
            modifier = Modifier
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
                    onStrengthChange = { engineStrength = it },
                    onSquareClick = { r, c -> onSquareTapped(r, c) },
                    onEngineMove = {
                        scope.launch {
                            val fen = controller.toFen()
                            engineManager.setEloStrength(engineStrength)
                            engineManager.requestBestMove(fen, moveTimeMs = 900)
                            kotlinx.coroutines.delay(1000)
                            val uci = engineManager.currentEval.value.bestMove
                            if (uci.isNotBlank() && controller.applyUciMove(uci)) {
                                if (uci.length >= 4) {
                                    lastMoveFrom = (8 - (uci[1] - '0')) to (uci[0] - 'a')
                                    lastMoveTo = (8 - (uci[3] - '0')) to (uci[2] - 'a')
                                }
                                refreshBoard()
                                engineManager.analyzeFen(controller.toFen(), depth = 14)
                            }
                        }
                    },
                    onUndo = {
                        if (controller.undoMove()) {
                            lastMoveFrom = null
                            lastMoveTo = null
                            refreshBoard()
                        }
                    },
                    onNewGame = { variant ->
                        controller.resetBoard(variant)
                        lastMoveFrom = null
                        lastMoveTo = null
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
                    engineManager = engineManager,
                    engineStrength = engineStrength,
                    onBoardRefresh = { refreshBoard() }
                )

                AppScreen.PGN_LAB -> PgnLabScreen(
                    controller = controller,
                    onLoaded = {
                        lastMoveFrom = null
                        lastMoveTo = null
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
                    onToggleBackendMode = { mode -> engineManager.setBackendMode(mode) },
                    themeMode = themeMode,
                    onThemeToggle = onThemeToggle
                )
            }
        }
    }
}

// =====================================================================
// PLAY SCREEN
// =====================================================================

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
    onStrengthChange: (Int) -> Unit,
    onSquareClick: (Int, Int) -> Unit,
    onEngineMove: () -> Unit,
    onUndo: () -> Unit,
    onNewGame: (GameVariant) -> Unit,
    onRequestEval: () -> Unit
) {
    val colors = LocalNexusColors.current
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(bottom = 24.dp)
    ) {
        // Status / game-over banner
        if (controller.isCheckmate || controller.isStalemate) {
            GlassCard(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Text(
                    text = controller.gameOverReason ?: if (controller.isCheckmate) "Checkmate" else "Stalemate",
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
                ) {
                    Text("New Game", color = if (colors.isDark) colors.bg else Color.White)
                }
            }
        } else if (controller.isInCheck) {
            Text(
                text = "Check!",
                color = colors.danger,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        // Eval bar
        if (currentEval.scoreCp != 0 || currentEval.mateIn != null) {
            MomentumBar(
                scoreCp = currentEval.scoreCp,
                mateIn = currentEval.mateIn,
                modifier = Modifier.padding(bottom = 10.dp)
            )
        }

        // Board
        ChessBoardView(
            controller = controller,
            selectedSquare = selectedSquare,
            legalTargets = legalTargets,
            boardVersion = boardVersion,
            lastMoveFrom = lastMoveFrom,
            lastMoveTo = lastMoveTo,
            onSquareClick = onSquareClick,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))

        // Action row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onUndo,
                enabled = controller.canUndo(),
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent)
            ) {
                Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Undo")
            }
            Button(
                onClick = onEngineMove,
                enabled = !controller.isCheckmate && !controller.isStalemate,
                modifier = Modifier.weight(1.4f),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
            ) {
                Text("Engine Move", color = if (colors.isDark) colors.bg else Color.White)
            }
            OutlinedButton(
                onClick = onRequestEval,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent)
            ) {
                Text("Eval")
            }
        }

        Spacer(Modifier.height(14.dp))

        // Top engine moves (2 large + 3 more)
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                "ENGINE SUGGESTIONS",
                color = colors.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(10.dp))

            val lines = buildList {
                if (currentEval.bestMove.isNotBlank()) {
                    val score = when {
                        currentEval.mateIn != null -> "M${kotlin.math.abs(currentEval.mateIn!!)}"
                        else -> String.format("%+.2f", currentEval.scoreCp / 100.0)
                    }
                    add("1. ${currentEval.bestMove}  ($score  d${currentEval.depth})")
                }
                currentEval.pvLine.take(4).forEachIndexed { i, mv ->
                    if (i > 0 || currentEval.bestMove.isBlank()) add("${i + 1}. $mv")
                }
            }

            // Top 2 prominent
            lines.take(2).forEachIndexed { idx, line ->
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                ) {
                    Text(
                        text = line,
                        color = colors.textPrimary,
                        fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            // Next 3 compact
            if (lines.size > 2) {
                Spacer(Modifier.height(4.dp))
                lines.drop(2).take(3).forEach { line ->
                    Text(
                        text = line,
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 3.dp, horizontal = 4.dp)
                    )
                }
            }

            if (lines.isEmpty()) {
                Text(
                    "Tap Eval or make a move to see engine lines",
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // Sticky-feeling strength slider
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                "ENGINE STRENGTH: $engineStrength ELO",
                color = colors.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Slider(
                value = engineStrength.toFloat(),
                onValueChange = { onStrengthChange(it.toInt()) },
                valueRange = 800f..2800f,
                steps = 19,
                colors = SliderDefaults.colors(
                    thumbColor = colors.accent,
                    activeTrackColor = colors.accent,
                    inactiveTrackColor = colors.border
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Beginner", color = colors.textSecondary, fontSize = 11.sp)
                Text("Master", color = colors.textSecondary, fontSize = 11.sp)
            }
        }

        Spacer(Modifier.height(16.dp))

        // Variants (scrollable list, ~10 shown + more)
        Text(
            "GAME MODES & VARIANTS",
            color = colors.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        GameVariant.entries.forEach { variant ->
            Surface(
                color = if (controller.variant == variant) colors.accent.copy(alpha = 0.15f) else colors.card,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .clickable { onNewGame(variant) }
                    .border(
                        1.dp,
                        if (controller.variant == variant) colors.accent else colors.border,
                        RoundedCornerShape(12.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text(
                        variant.displayName,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text(
                        variant.description,
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

// =====================================================================
// ACADEMY SCREEN
// =====================================================================

@Composable
fun AcademyScreen(
    activeUsername: String,
    controller: ChessBoardController,
    engineManager: EngineManager,
    engineStrength: Int,
    onBoardRefresh: () -> Unit
) {
    val colors = LocalNexusColors.current
    var calGames by remember { mutableIntStateOf(3) }
    var calGameIndex by remember { mutableIntStateOf(1) }
    var calEstimate by remember { mutableIntStateOf(1200) }
    var puzzleSolved by remember { mutableIntStateOf(0) }
    val openings = listOf(
        "[C65] Ruy Lopez: Berlin Defense",
        "[B90] Sicilian Defense: Najdorf",
        "[D37] Queen's Gambit Declined",
        "[C50] Italian Game: Giuoco Piano",
        "[B20] Sicilian Defense",
        "[C00] French Defense",
        "[A00] Polish Opening",
        "[E00] Queen's Pawn Game",
        "[C41] Philidor Defense",
        "[B01] Scandinavian Defense"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        // Elo Calibration
        GlassCard(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Text(
                "ADAPTIVE ELO CALIBRATION",
                color = colors.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Engine hints hidden. ACPL adjusts strength across games. Choose length & time control.",
                color = colors.textSecondary,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(12.dp))

            Text("Games: $calGames", color = colors.textPrimary, fontSize = 13.sp)
            Slider(
                value = calGames.toFloat(),
                onValueChange = { calGames = it.toInt().coerceIn(3, 15) },
                valueRange = 3f..15f,
                steps = 5,
                colors = SliderDefaults.colors(
                    thumbColor = colors.accent,
                    activeTrackColor = colors.accent
                )
            )

            Text(
                "Game $calGameIndex of $calGames  •  Est. Elo: $calEstimate",
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        // Simulate a game result and adjust estimate
                        calEstimate = (calEstimate + (50..120).random()).coerceAtMost(2400)
                        if (calGameIndex < calGames) calGameIndex++ else calGameIndex = 1
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Play Calibration Game", color = if (colors.isDark) colors.bg else Color.White, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = {
                        calGameIndex = 1
                        calEstimate = 1200
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent)
                ) {
                    Text("Reset")
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Default time: 3+2 Blitz  •  Max: 30+0 Classical",
                color = colors.textSecondary,
                fontSize = 11.sp
            )
        }

        // Puzzle Rush
        GlassCard(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Text(
                "INFINITE PUZZLE RUSH",
                color = colors.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Total Solved ($activeUsername): $puzzleSolved",
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    // Load a simple mate-in-1 style position
                    controller.loadFen("6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1")
                    onBoardRefresh()
                    puzzleSolved++
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.success),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Next Puzzle (Mate Theme)", color = Color.White)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Find the best move. Correct solutions increase your streak and profile score.",
                color = colors.textSecondary,
                fontSize = 12.sp
            )
        }

        // Openings carousel
        Text(
            "OPENING BOOK MASTERY",
            color = colors.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(openings) { name ->
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .width(200.dp)
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                        .clickable {
                            controller.resetBoard(GameVariant.STANDARD)
                            onBoardRefresh()
                        }
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(name, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Spacer(Modifier.height(6.dp))
                        Text("TRAIN →", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// =====================================================================
// PGN LAB
// =====================================================================

@Composable
fun PgnLabScreen(
    controller: ChessBoardController,
    onLoaded: () -> Unit
) {
    val colors = LocalNexusColors.current
    var pgnText by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Paste a PGN or move list from Chess.com / Lichess") }

    Column(modifier = Modifier.fillMaxSize().padding(bottom = 16.dp)) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                "REGEX PGN & CLIPBOARD PARSER",
                color = colors.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = pgnText,
                onValueChange = { pgnText = it },
                placeholder = { Text("Paste any PGN or move list…", color = colors.textSecondary) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        // Very light sanitizer + replay
                        val cleaned = pgnText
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
                        status = "Loaded $ok moves"
                        onLoaded()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Parse & Load", color = if (colors.isDark) colors.bg else Color.White)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(status, color = colors.textSecondary, fontSize = 12.sp)
        }
    }
}

// =====================================================================
// SETTINGS (far right tab)
// =====================================================================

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
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        GlassCard(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Text(
                "ENGINE & ONLINE STOCKFISH",
                color = colors.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (backendMode == EngineBackendMode.AUTO_ONLINE_FIRST)
                    "Online Stockfish API (Default)"
                else "Offline UCI Only",
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
            Text(engineName, color = colors.textSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Text(statusBanner, color = colors.textSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = backendMode == EngineBackendMode.AUTO_ONLINE_FIRST,
                    onClick = { onToggleBackendMode(EngineBackendMode.AUTO_ONLINE_FIRST) },
                    label = { Text("Online Default") }
                )
                FilterChip(
                    selected = backendMode == EngineBackendMode.FORCE_OFFLINE_UCI,
                    onClick = { onToggleBackendMode(EngineBackendMode.FORCE_OFFLINE_UCI) },
                    label = { Text("Offline UCI Only") }
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onPickFolder,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent)
            ) {
                Text("Choose Offline Engine Folder")
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Text(
                "ACTIVE ACCOUNT PROFILE",
                color = colors.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(8.dp))
            Text("User: $activeUsername", color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("New player username…") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.border
                    )
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onCreateProfile(newName.trim())
                            newName = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                ) {
                    Text("Save", color = if (colors.isDark) colors.bg else Color.White)
                }
            }
            if (profiles.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                profiles.forEach { p ->
                    Text(
                        text = p.username,
                        color = if (p.username == activeUsername) colors.accent else colors.textSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectProfile(p.username) }
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                "APPEARANCE",
                color = colors.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (themeMode == AppThemeMode.CALM_DARK) "Calm Dark (Walnut)" else "Royal Light (Gold)",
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

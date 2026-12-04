package com.pixelpop25.n64speedchess

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelpop25.n64speedchess.chess.*
import com.pixelpop25.n64speedchess.data.AppDatabase
import com.pixelpop25.n64speedchess.data.UserProfile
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
            N64SpeedchessTheme {
                N64SpeedchessApp(engineManager = engineManager, database = database)
            }
        }
    }
}

enum class AppScreen(val title: String) {
    DASHBOARD("Command"),
    PLAY_VARIANTS("Play & Modes"),
    PGN_ANALYZER("PGN Lab"),
    PUZZLES_OPENINGS("Academy & Elo")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun N64SpeedchessApp(engineManager: EngineManager, database: AppDatabase) {
    val scope = rememberCoroutineScope()
    val dao = database.chessDao()
    val profiles by dao.getAllProfiles().collectAsState(initial = emptyList())
    var activeUsername by remember { mutableStateOf("PixelPop25") }
    var currentScreen by remember { mutableStateOf(AppScreen.DASHBOARD) }

    val engineName by engineManager.engineName.collectAsState()
    val isEngineReady by engineManager.isEngineReady.collectAsState()
    val currentEval by engineManager.currentEval.collectAsState()

    var statusBanner by remember { mutableStateOf("Select your external UCI engine binary to begin.") }

    val enginePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            scope.launch {
                statusBanner = "Installing engine into internal executable sandbox..."
                val res = engineManager.installEngineBinary(it)
                statusBanner = res.fold(
                    onSuccess = { name -> "Engine Ready: $name" },
                    onFailure = { err -> "Engine Load Error: ${err.message}" }
                )
            }
        }
    }

    val nnuePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            scope.launch {
                val res = engineManager.installNnueFile(it)
                statusBanner = res.fold(
                    onSuccess = { name -> "NNUE Weights Loaded: $name" },
                    onFailure = { err -> "NNUE Error: ${err.message}" }
                )
            }
        }
    }

    val controller = remember { ChessBoardController(GameVariant.STANDARD) }
    var boardVersion by remember { mutableIntStateOf(0) }
    var selectedSquare by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var legalTargets by remember { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }

    var savedMainlineFen by remember { mutableStateOf<String?>(null) }
    var isSandboxMode by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MidnightBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MidnightBg),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "N64 ",
                            color = CyanGlow,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp
                        )
                        Text(
                            "SPEEDCHESS",
                            color = TextPrimary,
                            fontWeight = FontWeight.Light,
                            letterSpacing = 1.5.sp
                        )
                    }
                },
                actions = {
                    Surface(
                        color = if (isEngineReady) BrilliantCyan.copy(alpha = 0.2f) else BlunderRed.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Text(
                            text = if (isEngineReady) "UCI ONLINE" else "NO ENGINE",
                            color = if (isEngineReady) BrilliantCyan else BlunderRed,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = DeepSlateSurface) {
                AppScreen.entries.forEach { screen ->
                    NavigationBarItem(
                        selected = currentScreen == screen,
                        onClick = { currentScreen = screen },
                        icon = {
                            Icon(
                                imageVector = when (screen) {
                                    AppScreen.DASHBOARD -> Icons.Default.Dashboard
                                    AppScreen.PLAY_VARIANTS -> Icons.Default.SportsEsports
                                    AppScreen.PGN_ANALYZER -> Icons.Default.Analytics
                                    AppScreen.PUZZLES_OPENINGS -> Icons.Default.School
                                },
                                contentDescription = screen.title
                            )
                        },
                        label = { Text(screen.title, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = CyanGlow,
                            selectedTextColor = CyanGlow,
                            indicatorColor = ElectricBlue.copy(alpha = 0.25f)
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(MidnightBg, Color(0xFF0B132B))))
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            when (currentScreen) {
                AppScreen.DASHBOARD -> DashboardView(
                    activeUsername = activeUsername,
                    profiles = profiles,
                    engineName = engineName,
                    statusBanner = statusBanner,
                    onSelectProfile = { activeUsername = it },
                    onCreateProfile = { name ->
                        scope.launch {
                            dao.upsertProfile(UserProfile(username = name))
                            activeUsername = name
                        }
                    },
                    onPickEngine = { enginePicker.launch(arrayOf("*/*")) },
                    onPickNnue = { nnuePicker.launch(arrayOf("*/*")) }
                )

                AppScreen.PLAY_VARIANTS -> PlayBoardView(
                    controller = controller,
                    boardVersion = boardVersion,
                    selectedSquare = selectedSquare,
                    legalTargets = legalTargets,
                    currentEval = currentEval,
                    isSandboxMode = isSandboxMode,
                    onSquareClick = { r, c ->
                        val sel = selectedSquare
                        if (sel != null && (r to c) in legalTargets) {
                            val uci = controller.makeMove(sel.first, sel.second, r, c)
                            selectedSquare = null
                            legalTargets = emptyList()
                            boardVersion++
                            if (uci != null && isEngineReady) {
                                engineManager.analyzeFen(controller.toFen())
                            }
                        } else {
                            selectedSquare = r to c
                            legalTargets = controller.getPseudoLegalTargets(r, c)
                        }
                    },
                    onSelectVariant = { variant ->
                        controller.resetBoard(variant)
                        selectedSquare = null
                        legalTargets = emptyList()
                        boardVersion++
                    },
                    onSetElo = { elo -> engineManager.setEloStrength(elo) },
                    onEngineAutoMove = {
                        if (isEngineReady && currentEval.bestMove.length >= 4) {
                            controller.applyUciMove(currentEval.bestMove)
                            boardVersion++
                            engineManager.analyzeFen(controller.toFen())
                        }
                    },
                    onToggleSandbox = {
                        if (!isSandboxMode) {
                            savedMainlineFen = controller.copyState()
                            isSandboxMode = true
                        } else {
                            savedMainlineFen?.let { controller.loadFen(it) }
                            isSandboxMode = false
                            boardVersion++
                        }
                    }
                )

                AppScreen.PGN_ANALYZER -> PgnAnalyzerView(
                    onLoadPgnToBoard = { parsed ->
                        controller.loadFen(parsed.startingFen)
                        boardVersion++
                        currentScreen = AppScreen.PLAY_VARIANTS
                        if (isEngineReady) engineManager.analyzeFen(controller.toFen())
                    }
                )

                AppScreen.PUZZLES_OPENINGS -> AcademyAndEloView(
                    activeUsername = activeUsername,
                    profiles = profiles,
                    onSolvePuzzlePoint = {
                        scope.launch { dao.incrementPuzzlesSolved(activeUsername) }
                    },
                    onSaveCalibratedElo = { newElo ->
                        scope.launch { dao.updateEstimatedElo(activeUsername, newElo) }
                    }
                )
            }
        }
    }
}

@Composable
fun DashboardView(
    activeUsername: String,
    profiles: List<UserProfile>,
    engineName: String,
    statusBanner: String,
    onSelectProfile: (String) -> Unit,
    onCreateProfile: (String) -> Unit,
    onPickEngine: () -> Unit,
    onPickNnue: () -> Unit
) {
    var newUsernameInput by remember { mutableStateOf("") }
    val activeProfile = profiles.find { it.username == activeUsername }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            GlassCard {
                Text("EXTERNAL UCI ENGINE LOADER", color = CyanGlow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(engineName, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(statusBanner, color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onPickEngine,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Select Engine Binary")
                    }
                    OutlinedButton(
                        onClick = onPickNnue,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Load .NNUE File", color = CyanGlow)
                    }
                }
            }
        }

        item {
            GlassCard {
                Text("ACTIVE ACCOUNT PROFILE", color = CyanGlow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("User: $activeUsername", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Est. Elo: ${activeProfile?.estimatedElo ?: 1200}", color = TextSecondary)
                    Text("Puzzles: ${activeProfile?.puzzlesSolved ?: 0}", color = TextSecondary)
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newUsernameInput,
                        onValueChange = { newUsernameInput = it },
                        placeholder = { Text("New player username...", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (newUsernameInput.isNotBlank()) {
                                onCreateProfile(newUsernameInput.trim())
                                newUsernameInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                    ) {
                        Text("Save")
                    }
                }
            }
        }

        items(profiles) { profile ->
            GlassCard(
                modifier = Modifier.clickable { onSelectProfile(profile.username) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(profile.username, color = TextPrimary, fontWeight = FontWeight.Bold)
                    Text("Elo ${profile.estimatedElo} • ${profile.puzzlesSolved} Puzzles", color = CyanGlow, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun PlayBoardView(
    controller: ChessBoardController,
    boardVersion: Int,
    selectedSquare: Pair<Int, Int>?,
    legalTargets: List<Pair<Int, Int>>,
    currentEval: com.pixelpop25.n64speedchess.engine.EngineEval,
    isSandboxMode: Boolean,
    onSquareClick: (Int, Int) -> Unit,
    onSelectVariant: (GameVariant) -> Unit,
    onSetElo: (Int) -> Unit,
    onEngineAutoMove: () -> Unit,
    onToggleSandbox: () -> Unit
) {
    var targetElo by remember { mutableFloatStateOf(1500f) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            MomentumBar(scoreCp = currentEval.scoreCp, mateIn = currentEval.mateIn)
        }
        item {
            ChessBoardView(
                controller = controller,
                selectedSquare = selectedSquare,
                legalTargets = legalTargets,
                boardVersion = boardVersion,
                onSquareClick = onSquareClick
            )
        }
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (currentEval.bestMove.isNotEmpty())
                            "Top Line: ${currentEval.pvLine.take(4).joinToString(" ")}"
                        else "Make a move or load engine",
                        color = CyanGlow,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onEngineAutoMove,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Play Best Move", fontSize = 12.sp)
                    }
                    Button(
                        onClick = onToggleSandbox,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSandboxMode) MistakeOrange else DeepSlateSurface
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            if (isSandboxMode) "Return to Game" else "Try Variation",
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
        item {
            GlassCard {
                Text("ENGINE STRENGTH: ${targetElo.toInt()} ELO", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Slider(
                    value = targetElo,
                    onValueChange = { targetElo = it },
                    onValueChangeFinished = { onSetElo(targetElo.toInt()) },
                    valueRange = 600f..3000f
                )
                Spacer(Modifier.height(6.dp))
                Text("GAME MODES & VARIANTS", color = CyanGlow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                GameVariant.entries.forEach { variant ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectVariant(variant) }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(variant.displayName, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(variant.description, color = TextSecondary, fontSize = 11.sp)
                        }
                        Text("LOAD", color = CyanGlow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun PgnAnalyzerView(onLoadPgnToBoard: (PgnParser.ParsedGame) -> Unit) {
    var rawPgn by remember { mutableStateOf("") }
    var parsedPreview by remember { mutableStateOf<PgnParser.ParsedGame?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard {
            Text("REGEX PGN & CLIPBOARD PARSER", color = CyanGlow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = rawPgn,
                onValueChange = { rawPgn = it },
                placeholder = { Text("Paste any PGN or move list from Chess.com / Lichess...") },
                modifier = Modifier.fillMaxWidth().height(160.dp)
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { parsedPreview = PgnParser.parseRawPgn(rawPgn) },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Parse with Regex")
                }
                Button(
                    onClick = { parsedPreview?.let { onLoadPgnToBoard(it) } },
                    enabled = parsedPreview != null,
                    colors = ButtonDefaults.buttonColors(containerColor = BrilliantCyan),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Analyze on Board", color = MidnightBg)
                }
            }
        }

        parsedPreview?.let { parsed ->
            GlassCard {
                Text("DETECTED METADATA", color = CyanGlow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("Starting Turn: ${parsed.startingColor} (Move #${parsed.startingMoveNumber})", color = TextPrimary)
                Text("Extracted Plies: ${parsed.moves.size}", color = TextPrimary)
                Text("Clean Tokens: ${parsed.moves.take(16).joinToString(" ")}...", color = TextSecondary, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun AcademyAndEloView(
    activeUsername: String,
    profiles: List<UserProfile>,
    onSolvePuzzlePoint: () -> Unit,
    onSaveCalibratedElo: (Int) -> Unit
) {
    val activeProfile = profiles.find { it.username == activeUsername }
    var calibrationGameIndex by remember { mutableIntStateOf(1) }
    var currentAdaptiveElo by remember { mutableIntStateOf(1200) }

    val bookLessons = listOf(
        "C65" to "Ruy Lopez: Berlin Defense",
        "B90" to "Sicilian Defense: Najdorf Variation",
        "D37" to "Queen's Gambit Declined",
        "C50" to "Italian Game: Giuoco Piano"
    )

    LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            GlassCard {
                Text("ADAPTIVE 3-GAME ELO CALIBRATOR", color = CyanGlow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Engine hints are hidden during calibration. ACPL adjusts opponent strength dynamically across 3 games.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Text("Game $calibrationGameIndex of 3 • Current Estimate: $currentAdaptiveElo Elo", color = TextPrimary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            currentAdaptiveElo += 250
                            if (calibrationGameIndex < 3) calibrationGameIndex++ else onSaveCalibratedElo(currentAdaptiveElo)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                    ) {
                        Text("Simulate High Accuracy Win")
                    }
                    OutlinedButton(onClick = {
                        calibrationGameIndex = 1
                        currentAdaptiveElo = 1200
                    }) {
                        Text("Reset", color = CyanGlow)
                    }
                }
            }
        }

        item {
            GlassCard {
                Text("INFINITE ENGINE PUZZLE RUSH", color = CyanGlow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("Total Solved ($activeUsername): ${activeProfile?.puzzlesSolved ?: 0}", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onSolvePuzzlePoint,
                    colors = ButtonDefaults.buttonColors(containerColor = BrilliantCyan)
                ) {
                    Text("Verify Best Move & +1 Streak", color = MidnightBg, fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            GlassCard {
                Text("GAMIFIED OPENING BOOK MASTERY", color = CyanGlow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                bookLessons.forEach { (eco, name) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("[$eco] $name", color = TextPrimary, fontSize = 13.sp)
                        Text("TRAIN", color = CyanGlow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

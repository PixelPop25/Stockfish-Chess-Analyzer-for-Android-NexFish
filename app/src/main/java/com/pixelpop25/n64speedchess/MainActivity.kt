package com.pixelpop25.n64speedchess

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelpop25.n64speedchess.audio.Feedback
import com.pixelpop25.n64speedchess.chess.*
import com.pixelpop25.n64speedchess.data.AppDatabase
import com.pixelpop25.n64speedchess.data.UserProfile
import com.pixelpop25.n64speedchess.engine.EngineManager
import com.pixelpop25.n64speedchess.engine.EngineMode
import com.pixelpop25.n64speedchess.game.*
import com.pixelpop25.n64speedchess.review.ReviewState
import com.pixelpop25.n64speedchess.ui.components.*
import com.pixelpop25.n64speedchess.ui.theme.*
import com.pixelpop25.n64speedchess.vision.BoardImageParser
import com.pixelpop25.n64speedchess.vision.Raster
import com.pixelpop25.n64speedchess.vision.TemplateSet
import android.graphics.BitmapFactory
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = AppDatabase.getDatabase(applicationContext)
        val engine = EngineManager(applicationContext, db.analysisDao())
        val feedback = Feedback(applicationContext)
        setContent {
            var themeMode by remember { mutableStateOf(AppThemeMode.CALM_DARK) }
            N64SpeedchessTheme(themeMode = themeMode) {
                NexusApp(
                    engine = engine,
                    feedback = feedback,
                    database = db,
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

enum class AppScreen { PLAY, ACADEMY, GAMES, SETTINGS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexusApp(
    engine: EngineManager,
    feedback: Feedback,
    database: AppDatabase,
    themeMode: AppThemeMode,
    onThemeToggle: () -> Unit
) {
    val colors = LocalNexusColors.current
    val scope = rememberCoroutineScope()
    val session = remember { GameSession(scope, engine, feedback) }
    DisposableEffect(Unit) { onDispose { session.close() } }

    var screen by remember { mutableStateOf(AppScreen.PLAY) }
    val status by engine.status.collectAsState()
    val dao = database.chessDao()
    val profiles by dao.getAllProfiles().collectAsState(initial = emptyList())
    var activeUser by remember { mutableStateOf("Player") }

    LaunchedEffect(Unit) {
        if (profiles.isEmpty()) {
            dao.upsertProfile(UserProfile(username = "Player"))
        }
    }

    Scaffold(
        containerColor = colors.bg,
        topBar = {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("N64", color = colors.accent, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 1.sp)
                    Text("SPEEDCHESS", color = colors.textPrimary, fontWeight = FontWeight.Light, fontSize = 12.sp, letterSpacing = 2.sp)
                }
                IconButton(onClick = onThemeToggle) {
                    Icon(
                        if (themeMode == AppThemeMode.CALM_DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = "Theme",
                        tint = colors.accent
                    )
                }
                Surface(color = colors.card, shape = RoundedCornerShape(20.dp)) {
                    Text(
                        when (status.mode) {
                            EngineMode.ONLINE_ONLY -> "ONLINE"
                            EngineMode.OFFLINE_ONLY -> "OFFLINE"
                            EngineMode.AUTO -> if (status.offlineReady) "AUTO" else "ONLINE"
                        },
                        color = colors.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = colors.card) {
                data class Tab(val s: AppScreen, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)
                val tabs = listOf(
                    Tab(AppScreen.PLAY, "Play", Icons.Default.SportsEsports),
                    Tab(AppScreen.ACADEMY, "Academy", Icons.Default.School),
                    Tab(AppScreen.GAMES, "Games", Icons.Default.ContentPaste),
                    Tab(AppScreen.SETTINGS, "Settings", Icons.Default.Settings)
                )
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = screen == t.s,
                        onClick = { screen = t.s },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.accent,
                            selectedTextColor = colors.accent,
                            indicatorColor = colors.accent.copy(alpha = 0.15f),
                            unselectedIconColor = colors.textSecondary,
                            unselectedTextColor = colors.textSecondary
                        )
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).padding(horizontal = 12.dp)) {
            when (screen) {
                AppScreen.PLAY -> PlayTab(session, colors)
                AppScreen.ACADEMY -> AcademyTab(session, colors)
                AppScreen.GAMES -> GamesTab(session, colors)
                AppScreen.SETTINGS -> SettingsTab(
                    engine = engine,
                    statusLabel = status.label,
                    mode = status.mode,
                    profiles = profiles,
                    activeUser = activeUser,
                    themeMode = themeMode,
                    onThemeToggle = onThemeToggle,
                    onSelectUser = { activeUser = it },
                    onCreateUser = { name ->
                        scope.launch {
                            dao.upsertProfile(UserProfile(username = name))
                            activeUser = name
                        }
                    },
                    onMode = { m -> scope.launch { engine.setMode(m) } },
                    colors = colors
                )
            }
        }
    }
}

@Composable
private fun PlayTab(session: GameSession, colors: NexusColors) {
    // Touch session state so recomposition tracks mutations
    val version = session.version
    val matchState = session.matchState
    val eval = session.evalForCurrent()
    val suggestions = session.suggestions()
    val review = session.reviewState
    val end = session.gameEnd
    val showEnd = end != null && !session.gameEndHidden

    if (showEnd && end != null) {
        AlertDialog(
            onDismissRequest = { session.dismissEnd() },
            confirmButton = {
                Button(onClick = { session.rematch() }, colors = ButtonDefaults.buttonColors(containerColor = colors.accent)) {
                    Text("New Game", color = if (colors.isDark) colors.bg else Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { session.dismissEnd() }) { Text("Close", color = colors.textSecondary) }
            },
            title = { Text(end.title, color = colors.danger, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(end.detail, color = colors.textSecondary, fontSize = 13.sp)
                    when (val r = review) {
                        is ReviewState.Done -> {
                            Spacer(Modifier.height(10.dp))
                            AccuracyPanel(result = r.result, focus = PieceColor.WHITE, youColor = session.humanColor)
                        }
                        is ReviewState.Running -> Text("Reviewing… ${r.done}/${r.total}", color = colors.textSecondary, fontSize = 12.sp)
                        is ReviewState.Failed -> Text(r.message, color = colors.danger, fontSize = 12.sp)
                        else -> {}
                    }
                }
            },
            containerColor = colors.card
        )
    }

    // Promotion picker
    session.pendingPromotion?.let { promo ->
        AlertDialog(
            onDismissRequest = { },
            confirmButton = {},
            title = { Text("Promote to", color = colors.textPrimary) },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    promo.choices.forEach { t ->
                        Button(onClick = { session.choosePromotion(t) }) {
                            Text(t.name.lowercase().replaceFirstChar { it.uppercase() })
                        }
                    }
                }
            },
            containerColor = colors.card
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp)
    ) {
        // Clocks
        if (matchState == MatchState.RUNNING || matchState == MatchState.OVER) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ClockChip("White", session.whiteMs, session.controller.activeColor == PieceColor.WHITE, colors)
                ClockChip("Black", session.blackMs, session.controller.activeColor == PieceColor.BLACK, colors)
            }
            Spacer(Modifier.height(8.dp))
        }

        // Eval bar — always present so the board never jumps
        val win = run {
            val cp = eval?.scoreCp ?: 0
            // simple logistic map of White-POV cp to 0..1
            (1.0 / (1.0 + kotlin.math.exp(-cp / 400.0))).toFloat()
        }
        val label = eval?.scoreLabel() ?: "0.0"
        MomentumBar(whiteWin = win, label = label, modifier = Modifier.padding(bottom = 8.dp))

        // Board with start overlay
        ChessBoardView(
            controller = session.displayController(),
            version = version,
            flipped = session.flipped,
            selected = session.selected,
            targets = session.targets,
            lastFrom = session.lastFrom,
            lastTo = session.lastTo,
            premove = null, // premoves disabled
            arrows = session.previewArrows,
            interactive = matchState != MatchState.SETUP && !session.previewing,
            onTap = { r, c -> session.onSquareTap(r, c) },
            modifier = Modifier.fillMaxWidth(),
            overlay = {
                if (matchState == MatchState.SETUP) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(Color.Black.copy(alpha = 0.5f))
                            .padding(18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        GlassCard(Modifier.fillMaxWidth(), pulse = true) {
                            SectionLabel("PLAY VS ENGINE")
                            Text("Choose your color. Engine moves on its turn.", color = colors.textSecondary, fontSize = 13.sp)
                            Spacer(Modifier.height(12.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    ColorChoice.WHITE to "White",
                                    ColorChoice.BLACK to "Black",
                                    ColorChoice.RANDOM to "Random"
                                ).forEach { (choice, title) ->
                                    Button(
                                        onClick = {
                                            session.colorChoice = choice
                                            session.startMatch()
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (session.colorChoice == choice) colors.accent else colors.surface
                                        ),
                                        contentPadding = PaddingValues(8.dp)
                                    ) {
                                        Text(
                                            title,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Clip,
                                            color = if (session.colorChoice == choice && colors.isDark) colors.bg else colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        )

        if (session.previewing && session.previewCaption.isNotBlank()) {
            Text(session.previewCaption, color = colors.accent, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }
        Text(session.statusLine(), color = colors.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))

        Spacer(Modifier.height(10.dp))

        // 5-button control bar
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CtrlIcon(Icons.Default.Undo, colors) { session.undo() }
            CtrlIcon(Icons.Default.CallSplit, colors, on = session.branchMode) { session.toggleBranch() }
            Button(
                onClick = { session.engineMoveNow() },
                enabled = matchState == MatchState.RUNNING || matchState == MatchState.FREE,
                modifier = Modifier.weight(1.6f).height(44.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 6.dp)
            ) {
                Text("Engine Move", maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    color = if (colors.isDark) colors.bg else Color.White)
            }
            CtrlIcon(Icons.Default.Analytics, colors, on = session.previewing) { session.togglePreview() }
            CtrlIcon(Icons.Default.ScreenRotation, colors) { session.flipped = !session.flipped }
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = session.vsEngine,
                onClick = { session.changeVsEngine(!session.vsEngine) },
                label = { Text(if (session.vsEngine) "vs Engine" else "Free play", fontSize = 12.sp) }
            )
            if (matchState == MatchState.RUNNING) {
                FilterChip(selected = false, onClick = { session.resign() }, label = { Text("Resign", fontSize = 12.sp) })
            }
        }

        Spacer(Modifier.height(12.dp))
        GlassCard(Modifier.fillMaxWidth(), pulse = eval?.mateIn != null) {
            SectionLabel("ENGINE SUGGESTIONS")
            if (suggestions.isEmpty()) {
                Text(if (session.thinking) "Thinking…" else "Evaluating…", color = colors.textSecondary, fontSize = 13.sp)
            } else {
                suggestions.forEach { s ->
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .clickable { session.playSuggestion(s) }
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text("${s.english}  ·  ${s.score}", color = colors.textPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            if (s.line.isNotBlank()) {
                                Text(s.line, color = colors.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        GlassCard(Modifier.fillMaxWidth()) {
            SectionLabel("ENGINE STRENGTH  ${session.engineElo}")
            Slider(
                value = session.engineElo.toFloat(),
                onValueChange = { session.engineElo = it.toInt() },
                valueRange = 800f..2800f,
                steps = 19,
                colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
            )
            SectionLabel("TIME")
            Spacer(Modifier.height(4.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TimeControl.entries.forEach { tc ->
                    FilterChip(
                        selected = session.timeControl == tc,
                        onClick = { session.timeControl = tc },
                        label = { Text(tc.label, fontSize = 11.sp, maxLines = 1) }
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        SectionLabel("GAME MODES")
        GameVariant.byCategory().forEach { (category, variants) ->
            Text(category.uppercase(), color = colors.textSecondary, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                variants.forEach { v ->
                    val selected = session.controller.variant == v
                    Surface(
                        color = if (selected) colors.accent.copy(alpha = 0.18f) else colors.card,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .width(170.dp)
                            .clickable { session.newGame(v) }
                            .border(1.dp, if (selected) colors.accent else colors.border, RoundedCornerShape(12.dp))
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(v.displayName, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(v.winRule, color = colors.textSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CtrlIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    colors: NexusColors,
    on: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        color = if (on) colors.accent.copy(alpha = 0.2f) else colors.card,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .size(44.dp)
            .clickable(onClick = onClick)
            .border(1.dp, if (on) colors.accent else colors.border, RoundedCornerShape(12.dp))
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = colors.accent, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun ClockChip(label: String, ms: Long, active: Boolean, colors: NexusColors) {
    val sec = (ms / 1000).coerceAtLeast(0)
    val text = "%d:%02d".format(sec / 60, sec % 60)
    Surface(
        color = if (active) colors.accent.copy(alpha = 0.2f) else colors.card,
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$label ", color = colors.textSecondary, fontSize = 12.sp)
            Text(text, color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

@Composable
private fun AcademyTab(session: GameSession, colors: NexusColors) {
    var puzzle by remember { mutableStateOf(PuzzleBank.random()) }
    var status by remember { mutableStateOf(puzzle.theme) }
    var solved by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }

    LaunchedEffect(puzzle.id) {
        session.loadPosition(puzzle.fen)
        session.changeVsEngine(false)
        status = puzzle.theme
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        GlassCard(Modifier.fillMaxWidth(), pulse = streak >= 3) {
            Text("PUZZLES", color = colors.accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text(status, color = colors.textPrimary, fontSize = 14.sp)
            Text("Solved $solved · streak $streak", color = colors.textSecondary, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        ChessBoardView(
            controller = session.controller,
            version = session.version,
            flipped = puzzle.playerColor == PieceColor.BLACK,
            selected = session.selected,
            targets = session.targets,
            lastFrom = session.lastFrom,
            lastTo = session.lastTo,
            premove = null,
            arrows = emptyList(),
            interactive = true,
            onTap = { r, c -> session.onSquareTap(r, c) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    // Judge last move if any
                    val uci = session.controller.moveHistoryUci.lastOrNull()
                    if (uci != null) {
                        val snap = session.controller.copyForSearch()
                        val v = PuzzleChecker.judge(puzzle, snap, uci, puzzle.mateIn)
                        when (v) {
                            is PuzzleVerdict.Correct -> {
                                if (v.solved) {
                                    solved++; streak++
                                    status = "Solved!"
                                    puzzle = PuzzleBank.random()
                                } else {
                                    status = "Good — keep going"
                                    v.reply?.let { session.controller.applyUciMove(it) }
                                }
                            }
                            PuzzleVerdict.Wrong -> {
                                streak = 0
                                status = "Wrong — try next"
                                puzzle = PuzzleBank.random()
                            }
                        }
                    } else status = "Make a move first"
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
            ) { Text("Check", color = if (colors.isDark) colors.bg else Color.White) }
            OutlinedButton(onClick = {
                streak = 0
                puzzle = PuzzleBank.random()
                status = puzzle.theme
            }) { Text("Skip", color = colors.textSecondary) }
        }
        Spacer(Modifier.height(16.dp))
        SectionLabel("OPENINGS")
        OpeningBook.openings.forEach { line ->
            Surface(
                color = colors.card,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clickable {
                        session.newGame(GameVariant.STANDARD)
                        session.changeVsEngine(false)
                        line.san.forEach { san -> session.controller.applySanMove(san) }
                        session.requestAnalysis()
                    }
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text("${line.eco}  ${line.name}", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                    Text(line.san.joinToString(" "), color = colors.textSecondary, fontSize = 12.sp, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun GamesTab(session: GameSession, colors: NexusColors) {
    var text by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val stream = context.contentResolver.openInputStream(uri) ?: return@rememberLauncherForActivityResult
            val bmp = BitmapFactory.decodeStream(stream)
            stream.close()
            if (bmp == null) { status = "Could not read image"; return@rememberLauncherForActivityResult }
            val w = bmp.width; val h = bmp.height
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            val result = BoardImageParser.parse(Raster(w, h, px), TemplateSet(emptyList()))
            val fen = "${result.boardFen()} w - - 0 1"
            if (session.loadPosition(fen)) status = "Board scanned · confidence ${(result.confidence * 100).toInt()}%"
            else status = "Could not load scanned FEN"
        } catch (e: Exception) {
            status = "Scan failed: ${e.message}"
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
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
                        val game = PgnParser.parse(text.trim())
                        if (game.moves.isEmpty() && game.headers["FEN"].isNullOrBlank()) {
                            status = "No moves found"
                            return@Button
                        }
                        session.changeVsEngine(false)
                        val fen = game.headers["FEN"]
                        if (!fen.isNullOrBlank()) session.loadPosition(fen)
                        else session.newGame(GameVariant.STANDARD)
                        var ok = 0
                        for (san in game.moves) {
                            if (session.controller.applySanMove(san)) ok++ else break
                        }
                        status = if (ok > 0) "Loaded $ok moves" else "Could not apply moves"
                        session.requestAnalysis()
                    } catch (e: Exception) {
                        status = "Parse error: ${e.message}"
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Load to board", color = if (colors.isDark) colors.bg else Color.White) }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                Text("Scan board photo", color = colors.accent)
            }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(status, color = colors.textSecondary, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun SettingsTab(
    engine: EngineManager,
    statusLabel: String,
    mode: EngineMode,
    profiles: List<UserProfile>,
    activeUser: String,
    themeMode: AppThemeMode,
    onThemeToggle: () -> Unit,
    onSelectUser: (String) -> Unit,
    onCreateUser: (String) -> Unit,
    onMode: (EngineMode) -> Unit,
    colors: NexusColors
) {
    var newName by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        GlassCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            SectionLabel("ENGINE")
            Text(statusLabel, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EngineMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { onMode(m) },
                        label = { Text(m.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }, fontSize = 11.sp, maxLines = 1) }
                    )
                }
            }
        }
        GlassCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            SectionLabel("PROFILE")
            profiles.forEach { p ->
                Text(
                    p.username,
                    color = if (p.username == activeUser) colors.accent else colors.textSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectUser(p.username) }
                        .padding(vertical = 4.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                placeholder = { Text("New username") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { if (newName.isNotBlank()) { onCreateUser(newName.trim()); newName = "" } },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
            ) { Text("Add profile", color = if (colors.isDark) colors.bg else Color.White) }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            SectionLabel("LOOK")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (themeMode == AppThemeMode.CALM_DARK) "Calm Dark" else "Royal Light", color = colors.textPrimary)
                Switch(
                    checked = themeMode == AppThemeMode.ROYAL_LIGHT,
                    onCheckedChange = { onThemeToggle() },
                    colors = SwitchDefaults.colors(checkedThumbColor = colors.accent, checkedTrackColor = colors.accent.copy(alpha = 0.4f))
                )
            }
        }
    }
}

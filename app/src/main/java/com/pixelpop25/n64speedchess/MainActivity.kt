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
import androidx.compose.ui.draw.clip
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
import com.pixelpop25.n64speedchess.ui.components.*
import com.pixelpop25.n64speedchess.ui.theme.*
import com.pixelpop25.n64speedchess.vision.BoardImageParser
import com.pixelpop25.n64speedchess.vision.Raster
import com.pixelpop25.n64speedchess.vision.TemplateSet
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = AppDatabase.getDatabase(applicationContext)
        val engine = EngineManager(applicationContext, db.analysisDao())
        val feedback = Feedback(applicationContext)
        setContent {
            val prefs = getSharedPreferences("nexfish_prefs", android.content.Context.MODE_PRIVATE)
            var themeMode by remember {
                mutableStateOf(
                    runCatching {
                        AppThemeMode.valueOf(prefs.getString("theme", AppThemeMode.CALM_WALNUT.name)!!)
                    }.getOrDefault(AppThemeMode.CALM_WALNUT)
                )
            }
            // Restore audio mute
            remember {
                feedback.enabled = prefs.getBoolean("sound_enabled", true)
                true
            }
            N64SpeedchessTheme(themeMode = themeMode) {
                NexusApp(
                    engine = engine,
                    feedback = feedback,
                    database = db,
                    themeMode = themeMode,
                    prefs = prefs,
                    onThemeChange = {
                        themeMode = it
                        prefs.edit().putString("theme", it.name).apply()
                    }
                )
            }
        }
    }
}

enum class AppScreen { PLAY, ACADEMY, PUZZLES, GAMES, SETTINGS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexusApp(
    engine: EngineManager,
    feedback: Feedback,
    database: AppDatabase,
    themeMode: AppThemeMode,
    prefs: android.content.SharedPreferences,
    onThemeChange: (AppThemeMode) -> Unit
) {
    val colors = LocalNexusColors.current
    val scope = rememberCoroutineScope()
    // Separate board instances so switching tabs never wipes the other tab's state
    val playSession = remember { GameSession(scope, engine, feedback) }
    val academySession = remember { GameSession(scope, engine, feedback) }
    val puzzlesSession = remember { GameSession(scope, engine, feedback) }
    val gamesSession = remember { GameSession(scope, engine, feedback) }
    DisposableEffect(Unit) {
        onDispose {
            playSession.close()
            academySession.close()
            puzzlesSession.close()
            gamesSession.close()
        }
    }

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
                    Text("NexFish", color = colors.accent, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 1.sp)
                    Text("CHESS ENGINE", color = colors.textPrimary, fontWeight = FontWeight.Light, fontSize = 11.sp, letterSpacing = 2.sp)
                }
                IconButton(onClick = {
                    val modes = AppThemeMode.entries
                    val i = modes.indexOf(themeMode)
                    onThemeChange(modes[(i + 1) % modes.size])
                }) {
                    Icon(
                        Icons.Default.Palette,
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
                    Tab(AppScreen.PUZZLES, "Puzzles", Icons.Default.Extension),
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
                AppScreen.PLAY -> PlayTab(playSession, colors)
                AppScreen.ACADEMY -> AcademyTab(academySession, colors)
                AppScreen.PUZZLES -> PuzzlesTab(puzzlesSession, colors)
                AppScreen.GAMES -> GamesTab(gamesSession, colors)
                                AppScreen.SETTINGS -> SettingsTab(
                    engine = engine,
                    feedback = feedback,
                    prefs = prefs,
                    statusLabel = status.label,
                    mode = status.mode,
                    profiles = profiles,
                    activeUser = activeUser,
                    themeMode = themeMode,
                    onThemeChange = onThemeChange,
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
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    fun scrollTop() { scope.launch { scroll.animateScrollTo(0) } }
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
            .verticalScroll(scroll)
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
            branchTint = session.branchMode,
            glyphSq = session.classGlyphSq,
            glyph = session.currentMoveClass?.badge?.takeIf { it.isNotBlank() },
            overlay = {
                if (matchState == MatchState.SETUP) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(Color.Black.copy(alpha = 0.5f))
                            .padding(18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        GlassCard(Modifier.fillMaxWidth()) {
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
        GlassCard(Modifier.fillMaxWidth()) {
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
            Text(
                "Default 3200 = full strength. Lower the slider to handicap vs-engine games. Suggestions and Engine Move always use max strength.",
                color = colors.textSecondary,
                fontSize = 11.sp
            )
            Slider(
                value = session.engineElo.toFloat().coerceIn(800f, 3200f),
                onValueChange = { session.engineElo = it.toInt() },
                valueRange = 800f..3200f,
                steps = 23,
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

        Spacer(Modifier.height(14.dp))
        SectionLabel("PLAY AS A LEGEND (ENGINE SIDE)")
        Text(
            "You play your colour; the engine answers in the chosen legend's style.",
            color = colors.textSecondary,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = session.opponentBot == null,
                onClick = { session.opponentBot = null },
                label = { Text("Standard", fontSize = 11.sp) }
            )
            LegendBot.entries.forEach { bot ->
                FilterChip(
                    selected = session.opponentBot == bot,
                    onClick = {
                        session.opponentBot = bot
                        session.engineElo = bot.strength.coerceIn(800, 3200)
                    },
                    label = { Text(bot.displayName.split(" ").last(), fontSize = 11.sp, maxLines = 1) }
                )
            }
        }
        session.opponentBot?.let { bot ->
            Text(
                "${bot.displayName} · ${bot.style} · ~${bot.strength}",
                color = colors.accent,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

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
                            .clickable { session.newGame(v); scrollTop() }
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
    var selectedOpening by remember { mutableStateOf<Opening?>(null) }
    var training by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Pick an opening to study or train") }
    var accuracyHits by remember { mutableIntStateOf(0) }
    var accuracyTotal by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var autoplayJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val scroll = rememberScrollState()
    fun scrollTop() { scope.launch { scroll.animateScrollTo(0) } }
    // Track ply index the trainee is expected to play next (0-based into opening.san)
    var expectedPly by remember { mutableIntStateOf(0) }
    val boardVersion = session.version

    fun stopAutoplay() { autoplayJob?.cancel(); autoplayJob = null }

    fun playOpeningSlowly(op: Opening) {
        stopAutoplay()
        session.changeVsEngine(false)
        session.newGame(GameVariant.STANDARD); scrollTop()
        selectedOpening = op
        training = false
        status = "Watching ${op.eco} ${op.name}"
        autoplayJob = scope.launch {
            for (san in op.san) {
                delay(1500)
                if (!session.applySanRefresh(san)) {
                    status = "Could not play $san — stopped"
                    break
                }
                session.requestAnalysis()
            }
            if (status.startsWith("Watching")) {
                status = "Finished ${op.name} — tap Train to reconstruct it"
            }
        }
    }

    fun startTraining(op: Opening) {
        stopAutoplay()
        session.changeVsEngine(false)
        session.newGame(GameVariant.STANDARD); scrollTop()
        selectedOpening = op
        training = true
        accuracyHits = 0
        accuracyTotal = 0
        // User only plays their colour; book plays the other
        val userIsWhite = op.side == PieceColor.WHITE
        expectedPly = if (userIsWhite) 0 else 1
        status = "Your move — play ${op.name} as ${if (userIsWhite) "White" else "Black"}"
        if (!userIsWhite && op.san.isNotEmpty()) {
            session.applySanRefresh(op.san[0])
            session.requestAnalysis()
        }
        session.refreshBoard()
    }

    /** Validate the trainee's last move against the book; auto-play opponent reply. */
    fun checkTraineeMove() {
        val op = selectedOpening ?: return
        val played = session.controller.moveHistoryUci.lastOrNull()
        if (played == null) {
            status = "Make a move first"
            return
        }
        // Undo to the pre-move position so SAN lookup is valid, then compare
        session.undoRefresh()
        val expected = OpeningBook.expectedUci(op, session.controller, expectedPly)
        accuracyTotal++
        if (expected != null && played.equals(expected, ignoreCase = true)) {
            accuracyHits++
            session.applyUciRefresh(played)
            val nextOpp = expectedPly + 1
            val replySan = op.san.getOrNull(nextOpp)
            if (replySan != null) {
                session.applySanRefresh(replySan)
                expectedPly = nextOpp + 1
                status = "Correct! Opponent played $replySan"
                session.requestAnalysis()
            } else {
                expectedPly = nextOpp
                val pct = if (accuracyTotal > 0) accuracyHits * 100 / accuracyTotal else 100
                status = "Line complete! Accuracy $pct% ($accuracyHits/$accuracyTotal)"
                training = false
            }
        } else {
            val want = op.san.getOrNull(expectedPly) ?: "?"
            status = "Wrong — book wanted $want. Try again."
            // already undone
            session.requestAnalysis()
        }
    }

    // Auto-check when the trainee makes a move (no need to mash Check)
    LaunchedEffect(boardVersion, training, selectedOpening) {
        if (!training || selectedOpening == null) return@LaunchedEffect
        val op = selectedOpening ?: return@LaunchedEffect
        val hist = session.controller.moveHistoryUci.size
        // User just moved if history length matches expectedPly+1 (their move applied, opp not yet)
        if (hist == expectedPly + 1) {
            delay(120) // let UI settle
            checkTraineeMove()
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 16.dp)) {
        GlassCard(Modifier.fillMaxWidth()) {
            Text("OPENING ACADEMY", color = colors.accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text(status, color = colors.textPrimary, fontSize = 14.sp)
            if (training && accuracyTotal > 0) {
                val pct = (accuracyHits * 100 / accuracyTotal)
                Text("Accuracy $pct% ($accuracyHits / $accuracyTotal)", color = colors.textSecondary, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        ChessBoardView(
            controller = session.controller,
            version = boardVersion,
            flipped = selectedOpening?.side == PieceColor.BLACK,
            selected = session.selected,
            targets = session.targets,
            lastFrom = session.lastFrom,
            lastTo = session.lastTo,
            premove = null,
            arrows = emptyList(),
            interactive = training,
            onTap = { r, c -> session.onSquareTap(r, c) },
            modifier = Modifier.fillMaxWidth()
        )
        if (training && selectedOpening != null) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { selectedOpening?.let { startTraining(it) } }) {
                    Text("Restart", color = colors.textSecondary)
                }
                OutlinedButton(onClick = {
                    stopAutoplay()
                    training = false
                    status = "Training stopped"
                }) { Text("Stop", color = colors.textSecondary) }
            }
            Text(
                "Only your colour — the book answers automatically after each correct move.",
                color = colors.textSecondary,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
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
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text("${line.eco}  ${line.name}", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                    Text(
                        "You play ${if (line.side == PieceColor.WHITE) "White" else "Black"} · ${line.san.joinToString(" ")}",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 2
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { playOpeningSlowly(line) }) {
                            Text("Watch", color = colors.accent, fontSize = 12.sp)
                        }
                        Button(
                            onClick = { startTraining(line) },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                        ) {
                            Text("Train", color = if (colors.isDark) colors.bg else Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PuzzlesTab(session: GameSession, colors: NexusColors) {
    var puzzle by remember { mutableStateOf(PuzzleBank.random()) }
    var status by remember { mutableStateOf(puzzle.theme) }
    var score by remember { mutableIntStateOf(0) }
    var hintsUsed by remember { mutableIntStateOf(0) }
    var showHint by remember { mutableStateOf(false) }
    var streak by remember { mutableIntStateOf(0) }
    var justSolved by remember { mutableStateOf(false) }
    var wrongFlash by remember { mutableStateOf(false) }
    val boardVersion = session.version
    val scope = rememberCoroutineScope()

    fun loadPuzzle(p: ChessPuzzle) {
        puzzle = p
        status = p.theme
        hintsUsed = 0
        showHint = false
        wrongFlash = false
        session.changeVsEngine(false)
        session.loadPosition(p.fen)
        session.refreshBoard()
    }

    fun nextPuzzle() {
        justSolved = false
        loadPuzzle(PuzzleBank.next(puzzle.id))
    }

    LaunchedEffect(Unit) { loadPuzzle(puzzle) }

    // Auto-advance after a successful solve
    LaunchedEffect(justSolved) {
        if (justSolved) {
            delay(1400)
            nextPuzzle()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            GlassCard(Modifier.fillMaxWidth(), pulse = streak >= 3) {
                Text("PUZZLES", color = colors.accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(status, color = colors.textPrimary, fontSize = 14.sp)
                Text(
                    "Score $score · Streak $streak · ${PuzzleBank.puzzles.size} in bank · Hints $hintsUsed",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
                if (showHint) {
                    val hint = puzzle.accept.firstOrNull()
                        ?: PuzzleChecker.solution(puzzle, session.controller, puzzle.mateIn)
                    Text(
                        if (hint != null) "Hint: try ${hint.take(4)}…" else "Hint: checks and captures first",
                        color = colors.accent,
                        fontSize = 12.sp
                    )
                }
                if (wrongFlash) {
                    Text("Wrong move — try again or skip", color = colors.danger, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                if (justSolved) {
                    Text("Solved!", color = colors.success, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Box {
                ChessBoardView(
                    controller = session.controller,
                    version = boardVersion,
                    flipped = puzzle.playerColor == PieceColor.BLACK,
                    selected = session.selected,
                    targets = session.targets,
                    lastFrom = session.lastFrom,
                    lastTo = session.lastTo,
                    premove = null,
                    arrows = emptyList(),
                    interactive = !justSolved,
                    onTap = { r, c -> session.onSquareTap(r, c) },
                    modifier = Modifier.fillMaxWidth()
                )
                if (justSolved) {
                    // Green cup / trophy in bottom-right of board
                    Text(
                        "🏆",
                        fontSize = 42.sp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val uci = session.controller.moveHistoryUci.lastOrNull()
                        if (uci == null) {
                            status = "Make a move first"
                            return@Button
                        }
                        val acceptHit = puzzle.accept.any {
                            it.take(4).equals(uci.take(4), ignoreCase = true)
                        }
                        val snap = session.controller.copyForSearch()
                        val ok = acceptHit || when (val v = PuzzleChecker.judge(puzzle, snap, uci, puzzle.mateIn)) {
                            is PuzzleVerdict.Correct -> {
                                if (!v.solved && v.reply != null) {
                                    session.applyUciRefresh(v.reply)
                                    status = "Good — keep going"
                                    return@Button
                                }
                                true
                            }
                            PuzzleVerdict.Wrong -> false
                        }
                        if (ok) {
                            val pts = (3 - hintsUsed).coerceAtLeast(1)
                            score += pts
                            streak++
                            status = "Correct! +$pts pts"
                            wrongFlash = false
                            justSolved = true
                        } else {
                            streak = 0
                            wrongFlash = true
                            status = "Wrong move"
                            // undo so they can try again
                            session.undoRefresh()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                ) { Text("Check", color = if (colors.isDark) colors.bg else Color.White) }
                OutlinedButton(onClick = {
                    if (hintsUsed < 2) {
                        hintsUsed++
                        showHint = true
                        score = (score - 1).coerceAtLeast(0)
                        status = "Hint used (−1 pt)"
                    } else status = "No more hints"
                }) { Text("Hint (−1)", color = colors.textSecondary) }
                OutlinedButton(onClick = {
                    streak = 0
                    nextPuzzle()
                }) { Text("Skip", color = colors.textSecondary) }
            }
            Text(
                "Bank of ${PuzzleBank.puzzles.size} puzzles · Clean solve = 3 pts · hint = −1",
                color = colors.textSecondary,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun GamesTab(session: GameSession, colors: NexusColors) {
    var text by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    val context = LocalContext.current
    val version = session.version
    val teaching = session.teachingMode
    val review = session.reviewState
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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        if (!teaching) {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Paste your game", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("1. e4 e5 2. Nf3 … or full PGN", color = colors.textSecondary) },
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
                            val fen = game.headers["FEN"]
                            val opening = game.headers["Opening"] ?: game.headers["ECO"] ?: ""
                            session.loadImportedGame(
                                sans = game.moves,
                                startFen = fen,
                                variant = GameVariant.STANDARD,
                                openingHint = opening
                            )
                            status = "Loaded ${game.moves.size} moves — step through to learn"
                        } catch (e: Exception) {
                            status = "Parse error: ${e.message}"
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Load & teach", color = if (colors.isDark) colors.bg else Color.White) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                    Text("Scan board photo", color = colors.accent)
                }
                Text(
                    "Tip: for a photo of a scoresheet, use Google Lens / Keep to OCR the moves into text, then paste above.",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
                if (status.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(status, color = colors.textSecondary, fontSize = 13.sp)
                }
            }
        } else {
            // Teaching review UI — fixed-height header so the board never jumps
            val cls = session.currentMoveClass
            val eval = session.evalForCurrent()
            val win = run {
                val cp = eval?.scoreCp ?: 0
                (1.0 / (1.0 + kotlin.math.exp(-cp / 400.0))).toFloat()
            }
            val evalLabel = eval?.scoreLabel() ?: "0.0"

            Surface(
                color = colors.card,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        if (session.importedOpening.isNotBlank()) session.importedOpening else "Game review",
                        color = colors.accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        session.currentMoveNote.ifBlank { "Step through moves to learn" },
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.heightIn(min = 36.dp)
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val accText = when (val r = review) {
                            is ReviewState.Running -> "Full-game analysis ${r.done}/${r.total} — autoplay unlocks when done"
                            is ReviewState.Done ->
                                "White ${"%.0f".format(r.result.whiteAccuracy)}% · Black ${"%.0f".format(r.result.blackAccuracy)}%"
                            is ReviewState.Failed -> r.message
                            else -> " "
                        }
                        Text(
                            accText,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (cls != null && cls.badge.isNotBlank()) {
                            Text(
                                "${cls.badge} ${cls.label}",
                                color = when (cls) {
                                    MoveClassification.BRILLIANT, MoveClassification.GREAT -> Color(0xFF1DB954)
                                    MoveClassification.BLUNDER, MoveClassification.MISTAKE -> Color(0xFFE53935)
                                    MoveClassification.INACCURACY -> Color(0xFFFFC107)
                                    else -> colors.accent
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            MomentumBar(whiteWin = win, label = evalLabel, modifier = Modifier.padding(bottom = 8.dp))
            ChessBoardView(
                controller = session.controller,
                version = version,
                flipped = false,
                selected = null,
                targets = emptyList(),
                lastFrom = session.lastFrom,
                lastTo = session.lastTo,
                premove = null,
                arrows = emptyList(),
                interactive = false,
                onTap = { _, _ -> },
                modifier = Modifier.fillMaxWidth(),
                glyphSq = session.classGlyphSq,
                glyph = session.currentMoveClass?.badge?.takeIf { it.isNotBlank() }
            )
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (session.reviewState is ReviewState.Running) return@IconButton
                        session.toggleReviewAutoplay(forward = false)
                    },
                    enabled = session.reviewState !is ReviewState.Running
                ) {
                    Icon(
                        if (session.reviewAutoplaying) Icons.Default.Pause else Icons.Default.SkipPrevious,
                        contentDescription = "Autoplay back",
                        tint = if (session.reviewState is ReviewState.Running) colors.textSecondary else colors.accent
                    )
                }
                IconButton(onClick = {
                    session.stopReviewAutoplay()
                    session.reviewPrev()
                }) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Prev", tint = colors.accent)
                }
                Text(
                    "${session.reviewPly} / ${session.importedSans.size}",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = {
                    session.stopReviewAutoplay()
                    session.reviewNext()
                }) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Next", tint = colors.accent)
                }
                IconButton(
                    onClick = {
                        if (session.reviewState is ReviewState.Running) return@IconButton
                        session.toggleReviewAutoplay(forward = true)
                    },
                    enabled = session.reviewState !is ReviewState.Running
                ) {
                    Icon(
                        if (session.reviewAutoplaying) Icons.Default.Pause else Icons.Default.SkipNext,
                        contentDescription = "Autoplay forward",
                        tint = if (session.reviewState is ReviewState.Running) colors.textSecondary else colors.accent
                    )
                }
            }
            // Top engine suggestions for the current review position
            val sug = session.suggestions()
            if (sug.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("ENGINE TOP MOVES", color = colors.accent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                sug.take(5).forEach { s ->
                    Text(
                        "${s.english}  ·  ${s.score}",
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { session.exitTeaching(); status = "" },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Exit review", color = colors.textSecondary) }
        }
    }
}

@Composable
private fun SettingsTab(
    engine: EngineManager,
    feedback: Feedback,
    prefs: android.content.SharedPreferences,
    statusLabel: String,
    mode: EngineMode,
    profiles: List<UserProfile>,
    activeUser: String,
    themeMode: AppThemeMode,
    onThemeChange: (AppThemeMode) -> Unit,
    onSelectUser: (String) -> Unit,
    onCreateUser: (String) -> Unit,
    onMode: (EngineMode) -> Unit,
    colors: NexusColors
) {
    var newName by remember { mutableStateOf("") }
    var installMsg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            installMsg = "Installing…"
            val result = engine.installFromFolder(uri)
            installMsg = result.fold(
                onSuccess = { "Installed: $it" },
                onFailure = { "Failed: ${it.message}" }
            )
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        GlassCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            SectionLabel("SOUND")
            var soundOn by remember { mutableStateOf(prefs.getBoolean("sound_enabled", true)) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Move sounds & haptics", color = colors.textPrimary)
                Switch(
                    checked = soundOn,
                    onCheckedChange = {
                        soundOn = it
                        feedback.enabled = it
                        prefs.edit().putBoolean("sound_enabled", it).apply()
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = colors.accent, checkedTrackColor = colors.accent.copy(alpha = 0.4f))
                )
            }
        }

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
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { folderPicker.launch(null) },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Select Stockfish folder (ARM64)", color = if (colors.isDark) colors.bg else Color.White)
            }
            Text(
                "Pick the extracted folder that contains the Stockfish binary and any .nnue nets.",
                color = colors.textSecondary,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
            if (installMsg.isNotBlank()) {
                Text(installMsg, color = colors.accent, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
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
            SectionLabel("PALETTE")
            Text(themeMode.label, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppThemeMode.entries.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { m ->
                            val pc = colorsFor(m)
                            Surface(
                                color = if (themeMode == m) pc.accent.copy(alpha = 0.2f) else colors.surface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onThemeChange(m) }
                                    .border(
                                        1.dp,
                                        if (themeMode == m) pc.accent else colors.border,
                                        RoundedCornerShape(12.dp)
                                    )
                            ) {
                                Row(
                                    Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        Modifier
                                            .size(18.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(pc.accent)
                                    )
                                    Box(
                                        Modifier
                                            .size(18.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(pc.boardDark)
                                    )
                                    Text(m.label, color = colors.textPrimary, fontSize = 12.sp, maxLines = 1)
                                }
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

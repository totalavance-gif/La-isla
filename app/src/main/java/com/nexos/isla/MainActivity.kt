package com.nexos.isla

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.nexos.isla.sim.Game
import com.nexos.isla.sim.PlanBrain
import com.nexos.isla.sim.Pos
import com.nexos.isla.sim.SIZE
import com.nexos.isla.sim.ScriptedBrain
import com.nexos.isla.sim.Tile
import com.nexos.isla.sim.Weather
import com.nexos.isla.sim.gameFromSave
import com.nexos.isla.sim.isNight
import com.nexos.isla.sim.toSave
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    private var resumeTick by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    IslandScreen(resumeTick)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }
}

private data class Snap(
    val day: Int,
    val hour: Int,
    val night: Boolean,
    val weatherIcon: String,
    val weather: String,
    val personality: String,
    val hp: Int,
    val satiety: Int,
    val energy: Int,
    val wood: Int,
    val food: Int,
    val shelter: Int,
    val upgrades: String,
    val nextBuild: String,
    val alive: Boolean,
    val escaped: Boolean,
    val cause: String,
    val action: String,
    val planLeft: Int,
    val discovery: Int,
    val events: Int,
    val pos: Pos,
    val log: List<String>,
)

private class Controller(val ctx: android.content.Context, seed: Long) {
    var game: Game = loadOrNew(seed)
    var planner: PlanBrain = wrap(game)
    var snap by mutableStateOf(snapshot())

    private fun loadOrNew(seed: Long): Game {
        val loaded = try {
            readSave(ctx)?.let { gameFromSave(it) }
        } catch (e: Exception) {
            null
        }
        return loaded ?: Game(seed)
    }

    private fun wrap(g: Game): PlanBrain {
        val p = PlanBrain(ScriptedBrain(g.personality))
        g.brain = p
        return p
    }

    fun reload() {
        val loaded = try {
            readSave(ctx)?.let { gameFromSave(it) }
        } catch (e: Exception) {
            null
        }
        if (loaded != null) {
            game = loaded
            planner = wrap(game)
            snap = snapshot()
        }
    }

    fun tick() {
        game.tick()
        snap = snapshot()
        try {
            writeSave(ctx, game.toSave())
        } catch (e: Exception) {
            // Si no se pudo guardar, el juego sigue.
        }
    }

    private fun snapshot(): Snap {
        val g = game
        val ups = listOf(
            "Huerto" to g.garden,
            "Fogata" to g.campfire,
            "Bote" to g.boat,
        ).joinToString(" · ") { (n, ok) -> "$n ${if (ok) "✓" else "…"}" }
        return Snap(
            day = g.day,
            hour = g.hour,
            night = isNight(g.hour),
            weatherIcon = when (g.weather) {
                Weather.SUNNY -> "☀"
                Weather.CLOUDY -> "☁"
                Weather.STORM -> "⛈"
            },
            weather = g.weather.label,
            personality = g.personality.label,
            hp = g.hp,
            satiety = g.satiety,
            energy = g.energy,
            wood = g.wood,
            food = g.food,
            shelter = g.shelter,
            upgrades = ups,
            nextBuild = g.nextBuildName() ?: "todo listo",
            alive = g.alive,
            escaped = g.escaped,
            cause = g.cause,
            action = g.lastAction?.label ?: "—",
            planLeft = planner.remaining(),
            discovery = g.discoveryPct(),
            events = g.eventsSeen(),
            pos = g.pos,
            log = g.log.toList(),
        )
    }
}

@Composable
private fun IslandScreen(resumeTick: Int) {
    val ctx = LocalContext.current.applicationContext
    var seed by remember { mutableStateOf(Random.nextLong() and Long.MAX_VALUE) }
    val ctrl = remember(seed) { Controller(ctx, seed) }
    var playing by remember(seed) { mutableStateOf(ctrl.game.alive && !ctrl.game.escaped) }
    var speed by remember(seed) { mutableIntStateOf(1) }
    var cfg by remember { mutableStateOf(loadLlmCfg(ctx)) }
    var records by remember { mutableStateOf(loadRecords(ctx)) }
    var serviceRunning by remember { mutableStateOf(SimService.running) }
    var planning by remember(seed) { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val s = ctrl.snap

    fun startService() {
        try {
            writeSave(ctx, ctrl.game.toSave())
        } catch (e: Exception) {
            // Igual se inicia: el servicio usa lo que haya.
        }
        ctx.startForegroundService(Intent(ctx, SimService::class.java))
        serviceRunning = true
        playing = false
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { startService() }

    fun toggleService() {
        if (SimService.running) {
            ctx.stopService(Intent(ctx, SimService::class.java))
            serviceRunning = false
            ctrl.reload()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                ctx, Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startService()
        }
    }

    fun maybePlan() {
        if (!cfg.enabled || cfg.token.isBlank() || planning) return
        if (!ctrl.game.alive || ctrl.game.escaped || SimService.running) return
        if (ctrl.planner.remaining() >= 2) return
        planning = true
        scope.launch(Dispatchers.IO) {
            try {
                val plan = parsePlan(postPlan(cfg.server, cfg.token, buildPlanPrompt(ctrl.game)))
                if (plan.size >= 2) ctrl.planner.setPlan(plan)
            } catch (e: Exception) {
                // Sin plan del LLM: siguen las reglas. Se reintenta solo.
            } finally {
                planning = false
            }
        }
    }

    LaunchedEffect(resumeTick) {
        serviceRunning = SimService.running
        if (!SimService.running) ctrl.reload()
    }

    fun newGame() {
        if (SimService.running) {
            ctx.stopService(Intent(ctx, SimService::class.java))
            serviceRunning = false
        }
        clearSave(ctx)
        seed = Random.nextLong() and Long.MAX_VALUE
    }

    LaunchedEffect(playing, speed, seed, serviceRunning) {
        while (playing && ctrl.game.alive && !ctrl.game.escaped && !serviceRunning) {
            delay(1000L / speed)
            ctrl.tick()
            maybePlan()
        }
        playing = false
    }

    LaunchedEffect(s.alive, s.escaped) {
        if (!s.alive || s.escaped) {
            val g = ctrl.game
            if (recordEndOnce(ctx, endKey(g), s.day, endCauseText(g), g.seed, s.escaped)) {
                records = loadRecords(ctx)
            }
        }
    }

    Column(modifier = Modifier.padding(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Día ${s.day} · %02d:00 · %s".format(s.hour, if (s.night) "noche" else "día"))
            Text("Isla ${s.discovery}%")
        }
        Text(
            "${s.weatherIcon} ${s.weather} · ${s.personality} · semilla ${ctrl.game.seed}",
            fontSize = 12.sp, color = Color.Gray,
        )
        Text(
            s.action + if (s.planLeft > 0) " · 🧠IA(${s.planLeft})" else "",
            fontSize = 12.sp, color = Color.Gray,
        )
        Spacer(Modifier.height(8.dp))
        Box {
            IslandMap(ctrl.game.island, ctrl.game.discovered, s.pos, ctrl.game.home, s.shelter, s.hour)
            if (!s.alive) {
                Card(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                ) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Murió de ${s.cause}", style = MaterialTheme.typography.titleMedium)
                        Text("Sobrevivió ${s.day} días · ${s.discovery}% explorado")
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { newGame() }) {
                            Text("Nueva isla")
                        }
                    }
                }
            }
            if (s.escaped) {
                Card(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                ) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("¡Escapó en bote!", style = MaterialTheme.typography.titleMedium)
                        Text("Día ${s.day} · ${s.discovery}% explorado · ${s.events} eventos")
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { newGame() }) {
                            Text("Nueva isla")
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Stat("Vida", s.hp, Color(0xFFE57373))
        Stat("Saciedad", s.satiety, Color(0xFFFFB74D))
        Stat("Energía", s.energy, Color(0xFF64B5F6))
        Spacer(Modifier.height(4.dp))
        Text("Madera ${s.wood} · Comida ${s.food} · Refugio nv.${s.shelter}")
        Text(s.upgrades, fontSize = 12.sp, color = Color.Gray)
        Text(
            "Siguiente: ${s.nextBuild} · Eventos ${s.events}",
            fontSize = 12.sp, color = Color.Gray,
        )
        Text(
            "Récord ${records.bestDays} días · Escapes ${records.escapes} · Partidas ${records.games}",
            fontSize = 12.sp, color = Color.Gray,
        )
        if (serviceRunning) {
            Text("Simulando en segundo plano…", fontSize = 12.sp, color = Color(0xFF64B5F6))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { if (s.alive && !s.escaped) playing = !playing },
                enabled = s.alive && !s.escaped && !serviceRunning,
            ) {
                Text(if (playing) "Pausar" else "Jugar")
            }
            Button(onClick = { speed = if (speed >= 4) 1 else speed * 2 }) {
                Text("${speed}x")
            }
            Button(onClick = { newGame() }) {
                Text("Nueva isla")
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { toggleService() },
                enabled = s.alive && !s.escaped,
            ) {
                Text(if (serviceRunning) "Fondo OFF" else "Fondo ON")
            }
            Button(onClick = { showHistory = true }) {
                Text("Historial")
            }
            Button(onClick = { showSettings = true }) {
                Text("Ajustes")
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Bitácora", style = MaterialTheme.typography.titleSmall)
        LazyColumn(modifier = Modifier.weight(1f), reverseLayout = true) {
            items(s.log.asReversed().take(60)) { line ->
                Text(line, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }

    if (showSettings) {
        SettingsDialog(
            cfg = cfg,
            onDismiss = { showSettings = false },
            onSave = { server, token, enabled ->
                saveLlmCfg(ctx, server, token, enabled)
                cfg = loadLlmCfg(ctx)
                showSettings = false
            },
        )
    }
    if (showHistory) {
        HistoryDialog(onDismiss = { showHistory = false })
    }
}

@Composable
private fun SettingsDialog(cfg: LlmCfg, onDismiss: () -> Unit, onSave: (String, String, Boolean) -> Unit) {
    var server by remember { mutableStateOf(cfg.server) }
    var token by remember { mutableStateOf(cfg.token) }
    var enabled by remember { mutableStateOf(cfg.enabled) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cerebro IA local") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Usa tu servidor de chat-agent (127.0.0.1:8090) para " +
                        "planear cada 6 horas. Si falla, siguen las reglas.",
                    fontSize = 13.sp,
                )
                TextField(
                    value = server,
                    onValueChange = { server = it },
                    label = { Text("Servidor") },
                    singleLine = true,
                )
                TextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Token") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Activar IA")
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(server, token, enabled) }) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        },
    )
}

@Composable
private fun HistoryDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val entries = remember { loadHistory(ctx) }
    val fmt = remember { SimpleDateFormat("d/M HH:mm", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Historial") },
        text = {
            if (entries.isEmpty()) {
                Text("Aún no hay partidas terminadas.", fontSize = 13.sp)
            } else {
                LazyColumn {
                    items(entries) { e ->
                        val fecha = if (e.at > 0) fmt.format(java.util.Date(e.at)) else ""
                        Text(
                            "${e.days}d · ${e.cause} · $fecha",
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        },
    )
}

@Composable
private fun Stat(name: String, value: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, modifier = Modifier.weight(0.35f), fontSize = 13.sp)
        LinearProgressIndicator(
            progress = value / 100f,
            modifier = Modifier.weight(0.5f),
            color = color,
        )
        Text(" $value", modifier = Modifier.weight(0.15f), fontSize = 13.sp)
    }
}

@Composable
private fun IslandMap(
    island: Array<Array<Tile>>,
    discovered: Set<Pos>,
    agent: Pos,
    home: Pos,
    shelter: Int,
    hour: Int,
) {
    Canvas(
        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
    ) {
        val cell = size.width / SIZE
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val base = when {
                    !discovered.contains(Pos(x, y)) -> Color(0xFF0A0A0A)
                    else -> when (island[y][x]) {
                        Tile.WATER -> Color(0xFF1B3A5C)
                        Tile.SAND -> Color(0xFFC2A35C)
                        Tile.GRASS -> Color(0xFF4C7A45)
                        Tile.FOREST -> Color(0xFF2E5B33)
                        Tile.ROCK -> Color(0xFF7A7A7A)
                    }
                }
                drawRect(base, Offset(x * cell, y * cell), Size(cell, cell))
            }
        }
        if (shelter > 0 && discovered.contains(home)) {
            drawRect(
                Color(0xFF8D6E63),
                Offset(home.x * cell + cell * 0.2f, home.y * cell + cell * 0.2f),
                Size(cell * 0.6f, cell * 0.6f),
            )
        }
        drawCircle(
            Color(0xFFFF7043),
            radius = cell * 0.38f,
            center = Offset(agent.x * cell + cell / 2, agent.y * cell + cell / 2),
        )
        val darkness = nightAlpha(hour)
        if (darkness > 0f) {
            drawRect(Color.Black.copy(alpha = darkness), size = size)
        }
    }
}

private fun nightAlpha(hour: Int): Float = when (hour) {
    in 6..20 -> 0f
    21, 5 -> 0.15f
    22, 4 -> 0.3f
    else -> 0.45f
}

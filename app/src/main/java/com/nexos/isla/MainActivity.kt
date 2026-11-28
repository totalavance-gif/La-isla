package com.nexos.isla

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexos.isla.sim.Game
import com.nexos.isla.sim.Pos
import com.nexos.isla.sim.SIZE
import com.nexos.isla.sim.Tile
import com.nexos.isla.sim.isNight
import kotlinx.coroutines.delay
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    IslandScreen()
                }
            }
        }
    }
}

private data class Snap(
    val day: Int,
    val hour: Int,
    val night: Boolean,
    val hp: Int,
    val satiety: Int,
    val energy: Int,
    val wood: Int,
    val food: Int,
    val shelter: Int,
    val alive: Boolean,
    val cause: String,
    val action: String,
    val discovery: Int,
    val pos: Pos,
    val log: List<String>,
)

private class Controller(seed: Long) {
    val game = Game(seed)
    var snap by mutableStateOf(snapshot())

    fun tick() {
        game.tick()
        snap = snapshot()
    }

    private fun snapshot(): Snap = Snap(
        day = game.day,
        hour = game.hour,
        night = isNight(game.hour),
        hp = game.hp,
        satiety = game.satiety,
        energy = game.energy,
        wood = game.wood,
        food = game.food,
        shelter = game.shelter,
        alive = game.alive,
        cause = game.cause,
        action = game.lastAction?.label ?: "—",
        discovery = game.discoveryPct(),
        pos = game.pos,
        log = game.log.toList(),
    )
}

@Composable
private fun IslandScreen() {
    var seed by remember { mutableStateOf(Random.nextLong() and Long.MAX_VALUE) }
    val ctrl = remember(seed) { Controller(seed) }
    var playing by remember(seed) { mutableStateOf(true) }
    var speed by remember(seed) { mutableIntStateOf(1) }
    val s = ctrl.snap

    LaunchedEffect(playing, speed, seed) {
        while (playing && ctrl.game.alive) {
            delay(1000L / speed)
            ctrl.tick()
        }
        playing = false
    }

    Column(modifier = Modifier.padding(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Día ${s.day} · %02d:00 · %s".format(s.hour, if (s.night) "noche" else "día"))
            Text("Isla ${s.discovery}%")
        }
        Text("Semilla $seed · ${s.action}", fontSize = 12.sp, color = Color.Gray)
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
                        Button(onClick = { seed = Random.nextLong() and Long.MAX_VALUE }) {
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
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { if (s.alive) playing = !playing }) {
                Text(if (playing) "Pausar" else "Jugar")
            }
            Button(onClick = { speed = if (speed >= 4) 1 else speed * 2 }) {
                Text("${speed}x")
            }
            Button(onClick = { seed = Random.nextLong() and Long.MAX_VALUE }) {
                Text("Nueva isla")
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

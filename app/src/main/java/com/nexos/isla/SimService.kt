package com.nexos.isla

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.nexos.isla.sim.Game
import com.nexos.isla.sim.gameFromSave
import com.nexos.isla.sim.toSave
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Simula la partida en segundo plano (1 hora de juego por segundo). */
class SimService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var game: Game? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (job != null) return START_STICKY
        val g = try {
            readSave(this)?.let { gameFromSave(it) }
        } catch (e: Exception) {
            null
        }.takeIf { it != null && it.alive && !it.escaped }
            ?: Game(System.currentTimeMillis() and Long.MAX_VALUE)
        game = g
        ServiceCompat.startForeground(
            this, NOTIF_SIM, simNotification(this, desc(g)),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        running = true
        job = scope.launch {
            while (g.alive && !g.escaped) {
                delay(1000)
                g.tick()
                try {
                    writeSave(this@SimService, g.toSave())
                } catch (e: Exception) {
                    // Si no se pudo guardar, la sim sigue.
                }
                notifySim(desc(g))
            }
            finishRun(g)
        }
        return START_STICKY
    }

    private fun desc(g: Game): String =
        "Día ${g.day} · %02d:00 · vida ${g.hp} · ${g.lastAction?.label ?: "—"}"
            .format(g.hour)

    private fun notifySim(text: String) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_SIM, simNotification(this, text))
        } catch (e: Exception) {
            // Sin permiso de notificar: la sim sigue sin avisar.
        }
    }

    private fun finishRun(g: Game) {
        val cause = endCauseText(g)
        recordEndOnce(this, endKey(g), g.day, cause, g.seed, g.escaped)
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val title = if (g.escaped) "¡Escapó de la isla!" else "El náufrago murió"
            nm.notify(
                NOTIF_ALERT,
                alertNotification(
                    this, title,
                    "Día ${g.day} · $cause · ${g.discoveryPct()}% explorado",
                ),
            )
        } catch (e: Exception) {
            // Sin permiso: queda registrado en el historial.
        }
        try {
            writeSave(this, g.toSave())
        } catch (e: Exception) {
            // Nada que hacer.
        }
        stopSelf()
    }

    override fun onDestroy() {
        job?.cancel()
        job = null
        game?.let {
            try {
                writeSave(this, it.toSave())
            } catch (e: Exception) {
                // Nada que hacer.
            }
        }
        game = null
        running = false
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile
        var running = false
    }
}

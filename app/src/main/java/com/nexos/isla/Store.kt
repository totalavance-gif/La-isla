package com.nexos.isla

import android.content.Context
import android.content.SharedPreferences
import com.nexos.isla.sim.Game
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class HistoryEntry(
    val days: Int,
    val cause: String,
    val seed: Long,
    val at: Long,
)

data class Records(val bestDays: Int, val escapes: Int, val games: Int)

data class LlmCfg(val server: String, val token: String, val enabled: Boolean)

private fun prefs(c: Context): SharedPreferences =
    c.getSharedPreferences("isla", Context.MODE_PRIVATE)

/** Texto del final de partida, igual para app y servicio. */
fun endCauseText(g: Game): String =
    if (g.escaped) "escapó en bote" else "murió de ${g.cause}"

/** Clave única del final, para registrarlo una sola vez. */
fun endKey(g: Game): String =
    "${g.seed}-${g.day}-${if (g.escaped) "esc" else g.cause}"

/**
 * Registra el final una sola vez (récords + historial). Devuelve true si
 * era nuevo.
 */
fun recordEndOnce(
    c: Context,
    key: String,
    days: Int,
    cause: String,
    seed: Long,
    escaped: Boolean,
): Boolean {
    val p = prefs(c)
    if (p.getString("last_end", "") == key) return false
    val best = maxOf(p.getInt("best_days", 0), days)
    val escapes = p.getInt("escapes", 0) + if (escaped) 1 else 0
    val games = p.getInt("games", 0) + 1
    val arr = try {
        JSONArray(p.getString("history", "[]") ?: "[]")
    } catch (e: Exception) {
        JSONArray()
    }
    val out = JSONArray()
    out.put(
        JSONObject().put("d", days).put("c", cause).put("s", seed)
            .put("t", System.currentTimeMillis()),
    )
    for (i in 0 until minOf(arr.length(), 29)) out.put(arr.getJSONObject(i))
    p.edit()
        .putString("last_end", key)
        .putInt("best_days", best)
        .putInt("escapes", escapes)
        .putInt("games", games)
        .putString("history", out.toString())
        .apply()
    return true
}

fun loadRecords(c: Context): Records {
    val p = prefs(c)
    return Records(
        bestDays = p.getInt("best_days", 0),
        escapes = p.getInt("escapes", 0),
        games = p.getInt("games", 0),
    )
}

fun loadHistory(c: Context): List<HistoryEntry> {
    val raw = prefs(c).getString("history", "[]") ?: "[]"
    val arr = try {
        JSONArray(raw)
    } catch (e: Exception) {
        return emptyList()
    }
    return (0 until arr.length()).mapNotNull {
        try {
            val o = arr.getJSONObject(it)
            HistoryEntry(
                days = o.getInt("d"),
                cause = o.getString("c"),
                seed = o.getLong("s"),
                at = o.optLong("t", 0L),
            )
        } catch (e: Exception) {
            null
        }
    }
}

fun loadLlmCfg(c: Context): LlmCfg {
    val p = prefs(c)
    return LlmCfg(
        server = p.getString("llm_server", DEFAULT_SERVER) ?: DEFAULT_SERVER,
        token = p.getString("llm_token", "") ?: "",
        enabled = p.getBoolean("llm_enabled", false),
    )
}

fun saveLlmCfg(c: Context, server: String, token: String, enabled: Boolean) {
    prefs(c).edit()
        .putString("llm_server", server.ifBlank { DEFAULT_SERVER })
        .putString("llm_token", token)
        .putBoolean("llm_enabled", enabled)
        .apply()
}

private fun saveFile(c: Context): File = File(c.filesDir, "save.txt")

fun writeSave(c: Context, text: String) {
    saveFile(c).writeText(text, Charsets.UTF_8)
}

fun readSave(c: Context): String? {
    val f = saveFile(c)
    return if (f.exists()) f.readText(Charsets.UTF_8) else null
}

fun clearSave(c: Context) {
    saveFile(c).delete()
}

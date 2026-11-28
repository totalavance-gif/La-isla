package com.nexos.isla

import com.nexos.isla.sim.Action
import com.nexos.isla.sim.Game
import com.nexos.isla.sim.isNight
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

const val DEFAULT_SERVER = "http://127.0.0.1:8090"

/**
 * Pide un plan de 6 horas al servidor local de chat-agent.
 * Devuelve la respuesta cruda o lanza. Llamar fuera del hilo UI.
 */
fun postPlan(server: String, token: String, prompt: String): String {
    val url = URL(server.trim().trimEnd('/') + "/chat")
    val body = JSONObject()
        .put("token", token)
        .put("prompt", prompt)
        .put("effort", "low")
        .toString()
    val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 10000
        readTimeout = 120000
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
    }
    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
    val code = conn.responseCode
    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
    val text = stream?.bufferedReader()?.readText() ?: ""
    conn.disconnect()
    if (code !in 200..299) {
        val msg = try {
            JSONObject(text).optString("message", text)
        } catch (e: Exception) {
            text
        }
        throw Exception("HTTP $code: ${msg.take(200)}")
    }
    return JSONObject(text).getString("reply").trim()
}

/** Saca acciones válidas de la respuesta, aunque venga con texto extra. */
fun parsePlan(reply: String): List<Action> {
    val names = Action.entries.map { it.name }.toSet()
    return Regex("\\b[A-Z]+\\b").findAll(reply)
        .map { it.value }
        .filter { it in names }
        .map { Action.valueOf(it) }
        .take(8)
        .toList()
}

/** Estado compacto para que el LLM planee 6 horas. */
fun buildPlanPrompt(g: Game): String {
    val momento = if (isNight(g.hour)) "noche" else "día"
    val construye = g.nextBuildName() ?: "nada (todo listo)"
    return "Eres el cerebro de un náufrago en una isla. Estado: día ${g.day} " +
        "hora ${g.hour}:00 ($momento, clima ${g.weather.label}), " +
        "vida ${g.hp}, saciedad ${g.satiety}, energía ${g.energy}, " +
        "madera ${g.wood}, comida ${g.food}, refugio nv.${g.shelter}, " +
        "huerto ${if (g.garden) "sí" else "no"}, fogata " +
        "${if (g.campfire) "sí" else "no"}, isla ${g.discoveryPct()}% " +
        "explorada. Siguiente construcción: $construye. " +
        "Meta: sobrevivir y escapar en bote. Acciones válidas: FORAGE " +
        "GATHER EAT SLEEP EXPLORE REST BUILD FISH. " +
        "Responde SOLO este JSON, sin explicaciones: " +
        "{\"plan\":[\"ACCION\",...]} con 6 acciones."
}

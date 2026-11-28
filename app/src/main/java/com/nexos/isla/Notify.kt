package com.nexos.isla

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

const val CH_SIM = "isla_sim"
const val CH_ALERT = "isla_alert"
const val NOTIF_SIM = 1
const val NOTIF_ALERT = 2

fun ensureChannels(c: Context) {
    val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.createNotificationChannel(
        NotificationChannel(CH_SIM, "Simulación", NotificationManager.IMPORTANCE_LOW),
    )
    nm.createNotificationChannel(
        NotificationChannel(CH_ALERT, "Avisos", NotificationManager.IMPORTANCE_HIGH),
    )
}

private fun tapIntent(c: Context): PendingIntent {
    val intent = c.packageManager.getLaunchIntentForPackage(c.packageName)
        ?: Intent(c, MainActivity::class.java)
    return PendingIntent.getActivity(
        c, 0, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

fun simNotification(c: Context, text: String): Notification =
    NotificationCompat.Builder(c, CH_SIM)
        .setContentTitle("Nexos Isla")
        .setContentText(text)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentIntent(tapIntent(c))
        .setOngoing(true)
        .build()

fun alertNotification(c: Context, title: String, text: String): Notification =
    NotificationCompat.Builder(c, CH_ALERT)
        .setContentTitle(title)
        .setContentText(text)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentIntent(tapIntent(c))
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .build()

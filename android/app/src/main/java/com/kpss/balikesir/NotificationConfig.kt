package com.kpss.balikesir

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object NotificationConfig {
    const val CHANNEL_ID = "yeni_ilanlar"
    const val EXTRA_ILAN_ID = "ilanId"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_description)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}

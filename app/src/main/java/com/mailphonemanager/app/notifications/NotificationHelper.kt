package com.mailphonemanager.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mailphonemanager.app.MainActivity
import com.mailphonemanager.app.R
import com.mailphonemanager.app.core.ellipsize

class NotificationHelper(context: Context) {
    private val appContext = context.applicationContext

    init {
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        val mail = NotificationChannel(CHANNEL_MAIL, appContext.getString(R.string.channel_mail), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = appContext.getString(R.string.channel_mail_desc)
        }
        val provider = NotificationChannel(CHANNEL_PROVIDER, appContext.getString(R.string.channel_provider), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = appContext.getString(R.string.channel_provider_desc)
        }
        manager.createNotificationChannel(mail)
        manager.createNotificationChannel(provider)
    }

    fun canNotify(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(appContext).areNotificationsEnabled()
    }

    private fun contentIntent(): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(appContext, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun notifyNewMail(account: String, count: Int, preview: String) {
        if (!canNotify()) return
        val title = appContext.resources.getQuantityString(R.plurals.notification_new_mail_title, count, count)
        val text = if (preview.isBlank()) account else "$account — ${preview.ellipsize(80)}"
        val notification = NotificationCompat.Builder(appContext, CHANNEL_MAIL)
            .setSmallIcon(R.drawable.ic_notification_mail)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent())
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { NotificationManagerCompat.from(appContext).notify(NOTIFY_MAIL, notification) }
    }

    fun notifyProviderSms(number: String, from: String, body: String, count: Int) {
        if (!canNotify()) return
        val title = if (count > 1) "$count novas mensagens em $number" else "Nova mensagem em $number"
        val text = "$from: ${body.ellipsize(100)}"
        val notification = NotificationCompat.Builder(appContext, CHANNEL_PROVIDER)
            .setSmallIcon(R.drawable.ic_notification_phone)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent())
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { NotificationManagerCompat.from(appContext).notify(NOTIFY_PROVIDER, notification) }
    }

    companion object {
        const val CHANNEL_MAIL = "mail_new"
        const val CHANNEL_PROVIDER = "provider_sms"
        const val NOTIFY_MAIL = 1001
        const val NOTIFY_PROVIDER = 1002
    }
}

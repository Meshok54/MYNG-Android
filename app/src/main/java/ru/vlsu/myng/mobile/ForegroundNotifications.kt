package ru.vlsu.myng.mobile

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

internal class NotificationHistory {
    private var initialized = false
    private val seenIds = mutableSetOf<Int>()

    fun newEntries(entries: List<ProfileNotification>): List<ProfileNotification> {
        val added = entries.filter { seenIds.add(it.id) }
        if (initialized) return added
        initialized = true
        return emptyList()
    }
}

internal object ForegroundNotifications {
    private const val channelId = "myng_account"

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) &&
            context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    fun shouldRequestPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) return false
        val preferences = context.getSharedPreferences("myng-notifications", Context.MODE_PRIVATE)
        if (preferences.getBoolean("asked", false)) return false
        preferences.edit().putBoolean("asked", true).apply()
        return true
    }

    suspend fun watch(context: Context, api: ProfileApi, history: NotificationHistory) {
        while (true) {
            val entries = try {
                api.notifications()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                delay(10_000)
                continue
            }
            currentCoroutineContext().ensureActive()
            if (canPost(context)) history.newEntries(entries).asReversed().forEach { show(context, it) }
            delay(5_000)
        }
    }

    fun clear(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancelAll()
    }

    @SuppressLint("MissingPermission")
    private fun show(context: Context, entry: ProfileNotification) {
        val title = when (entry.type) {
            "moderation" -> "Решение модерации"
            "warning" -> "Предупреждение"
            "system" -> "Уведомление MYNG"
            else -> return
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(channelId, "Уведомления MYNG", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val open = PendingIntent.getActivity(context, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(entry.id, NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.myng_notification_bell)
            .setContentTitle(title)
            .setContentText(entry.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(entry.text))
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build())
    }
}

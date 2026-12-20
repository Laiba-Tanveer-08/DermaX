package com.example.dermax.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.dermax.MainActivity
import com.example.dermax.R
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.repository.RoutineTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Fires when a reminder alarm goes off: shows the DermaX notification ("DermaX – Morning Skincare" /
 * "DermaX – Evening Skincare") and sets the alarm for the next day.
 *
 * The notification is ALWAYS shown when the alarm fires. Today's unticked routine steps are only an extra
 * line in the expanded notification: if they cannot be read, or there are none, the reminder still appears.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderScheduler.ACTION_REMIND) return
        val reminderId = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, -1L)
        Log.d(TAG, "alarm fired, reminderId=$reminderId")
        if (reminderId < 0) return

        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handle(appContext, reminderId)
            } catch (e: Exception) {
                // Never let a problem here crash the app or swallow the next day's reminder
                Log.e(TAG, "reminder failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(appContext: Context, reminderId: Long) {
        val db = AppDatabase.getInstance(appContext)
        val user = db.userDao().getCurrent()
        val reminder = user?.let { db.reminderDao().getForUser(it.id).firstOrNull { r -> r.id == reminderId } }
        Log.d(TAG, "reminder=${reminder?.title} enabled=${reminder?.enabled}")
        if (reminder == null || !reminder.enabled) return   // switched off (or deleted) after the alarm was set

        // 1. Tomorrow's alarm first, so nothing below can stop the reminders of the coming days
        runCatching { ReminderScheduler.scheduleNext(appContext, reminder) }
            .onFailure { Log.e(TAG, "could not set tomorrow's alarm", it) }

        // 2. Optional extra text. Any problem here only removes this line, never the notification.
        val type = ReminderScheduler.typeOf(reminder)
        val stepNames = runCatching {
            RoutineTracker.remainingToday(appContext, type).map { it.category.ifBlank { it.productName } }
        }.getOrDefault(emptyList())
        Log.d(TAG, "steps still to do: ${stepNames.size}")

        // 3. Show it
        show(
            appContext, reminder.id.toInt(),
            ReminderTexts.title(type), ReminderTexts.message(type), ReminderTexts.stepsLine(stepNames)
        )
    }

    private fun show(context: Context, id: Int, title: String, text: String, extraLine: String? = null) {
        val allowed = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, ReminderScheduler.NOTIFICATION_PERMISSION) ==
                PackageManager.PERMISSION_GRANTED
        val enabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        Log.d(TAG, "show: permissionGranted=$allowed notificationsEnabled=$enabled")
        if (!allowed || !enabled) return

        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context, id, Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val expanded = if (extraLine.isNullOrBlank()) text else "$text\n$extraLine"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            // Android 7.1 and older: priority + sound/vibration are what make the pop-up banner appear
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_BASE + id, notification)
        } catch (e: SecurityException) {
            // The permission was taken away a moment ago: nothing to show.
        }
    }

    companion object {
        private const val CHANNEL_ID = "routine_reminders_v2"
        private const val NOTIFICATION_BASE = 4200
        private const val TAG = "DermaXReminder"

        /**
         * Creates the notification channel (Android 8+). IMPORTANCE_HIGH is what allows the pop-up banner.
         * Safe to call many times. Android never changes the importance of an existing channel: if the user
         * lowered it in phone settings, only the user can raise it again.
         */
        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val channel = NotificationChannel(CHANNEL_ID, "Routine reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Daily reminders for your morning and evening skincare routine"
                enableVibration(true)
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        /** Shows a notification right now (long-press the night reminder time on Weekly Plan). */
        fun sendTest(context: Context) {
            ReminderReceiver().show(
                context.applicationContext, 1, "DermaX test",
                "If you can see this, notifications work on your phone."
            )
        }
    }
}

/** Alarms are forgotten when the phone restarts, the app is updated or the clock changes: set them again. */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ReminderScheduler.rescheduleAll(appContext)
            } finally {
                pending.finish()
            }
        }
    }
}
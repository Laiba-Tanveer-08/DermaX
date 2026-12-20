package com.example.dermax.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.dermax.ai.RoutineSchedule
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.Db
import com.example.dermax.data.entity.Reminder
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date

/**
 * Daily "time for your routine" reminders.
 *
 * Two rows live in the Reminders table per user (morning and night). The Weekly plan screen turns
 * them on/off and changes their time. This object keeps Android's alarm clock in step with those rows:
 * each alarm fires once, [ReminderReceiver] shows the notification and schedules the next day.
 *
 * It uses an exact alarm when the phone allows it ("Alarms & reminders" access) and a normal alarm
 * (can be a few minutes late) when it does not.
 */
object ReminderScheduler {

    const val MORNING_TITLE = "Morning routine"
    const val NIGHT_TITLE = "Night routine"
    private const val DEFAULT_MORNING = "08:00"
    private const val DEFAULT_NIGHT = "21:00"

    // (written out so it compiles on any compileSdk)
    const val NOTIFICATION_PERMISSION = "android.permission.POST_NOTIFICATIONS"

    const val ACTION_REMIND = "com.example.dermax.ACTION_ROUTINE_REMINDER"
    const val EXTRA_REMINDER_ID = "reminder_id"

    // Allowed clock windows, in minutes after midnight.
    //  Morning reminder: 4:00 AM - 11:59 AM.   Night reminder: 5:00 PM - 3:59 AM (so 12:30 AM still counts as "night").
    private const val MORNING_FROM = 4 * 60
    private const val MORNING_TO = 11 * 60 + 59
    private const val NIGHT_FROM = 17 * 60
    private const val NIGHT_TO = 3 * 60 + 59

    /** True if [time] ("HH:mm") makes sense for this reminder: AM for morning, PM/late night for night. */
    fun isValidTime(type: String, time: String): Boolean {
        val m = RoutineSchedule.minutesOf(time) ?: return false
        return if (type == Db.MORNING) m in MORNING_FROM..MORNING_TO
        else m >= NIGHT_FROM || m <= NIGHT_TO
    }

    /** Text for the "not allowed" message and the tooltip. */
    fun windowText(type: String): String =
        if (type == Db.MORNING) "Morning reminders can be set between 4:00 AM and 11:59 AM."
        else "Night reminders can be set between 5:00 PM and 3:59 AM."

    fun defaultTime(type: String): String = if (type == Db.MORNING) DEFAULT_MORNING else DEFAULT_NIGHT

    /** MORNING or NIGHT, from the reminder's title. */
    fun typeOf(reminder: Reminder): String =
        if (reminder.title == NIGHT_TITLE) Db.NIGHT else Db.MORNING

    /**
     * The user's two reminders. They are created (switched OFF) the first time this is called.
     * Call inside withContext(Dispatchers.IO).
     */
    suspend fun ensureReminders(context: Context, userId: Long): List<Reminder> {
        val dao = AppDatabase.getInstance(context.applicationContext).reminderDao()
        var all = dao.getForUser(userId)
        retireLegacy(context, all)   // an old demo reminder would otherwise ring a second time at 9 PM
        if (all.none { it.title == MORNING_TITLE }) {
            dao.insert(Reminder(userId = userId, title = MORNING_TITLE, time = DEFAULT_MORNING,
                message = "Time for your morning routine", enabled = false))
        }
        if (all.none { it.title == NIGHT_TITLE }) {
            dao.insert(Reminder(userId = userId, title = NIGHT_TITLE, time = DEFAULT_NIGHT,
                message = "Time for your night routine", enabled = false))
        }
        all = dao.getForUser(userId)

        // Repair reminders saved with an impossible time (e.g. a "morning" reminder at 10:23 PM)
        all.filter { it.title == MORNING_TITLE || it.title == NIGHT_TITLE }.forEach { r ->
            val type = typeOf(r)
            if (!isValidTime(type, r.time)) {
                save(context, r.copy(time = defaultTime(type)))
            }
        }
        all = dao.getForUser(userId)
        return all.filter { it.title == MORNING_TITLE || it.title == NIGHT_TITLE }
            .sortedBy { if (it.title == MORNING_TITLE) 0 else 1 }
    }

    /** Saves a change (on/off, time) and updates the alarm. Call inside withContext(Dispatchers.IO). */
    suspend fun save(context: Context, reminder: Reminder) {
        AppDatabase.getInstance(context.applicationContext).reminderDao().update(reminder)
        if (reminder.enabled) schedule(context, reminder) else cancel(context, reminder)
    }

    /** Sets every enabled reminder again (after reboot, app update, time change). */
    suspend fun rescheduleAll(context: Context) {
        val db = AppDatabase.getInstance(context.applicationContext)
        val user = db.userDao().getCurrent() ?: return
        val rows = db.reminderDao().getForUser(user.id)
        retireLegacy(context, rows)
        rows.filter { isManaged(it) }.forEach {
            if (it.enabled) schedule(context, it) else cancel(context, it)
        }
    }

    /** True for the two reminders the Weekly plan screen controls (morning and night). */
    private fun isManaged(reminder: Reminder) = reminder.title == MORNING_TITLE || reminder.title == NIGHT_TITLE

    /**
     * The demo data contains an extra, already switched-ON "Evening routine" reminder that the Weekly plan
     * screen cannot show or turn off. It would ring at the same time as the real night reminder (a duplicate),
     * so it is switched off and its alarm is cancelled. Nothing is deleted.
     */
    private suspend fun retireLegacy(context: Context, rows: List<Reminder>) {
        val dao = AppDatabase.getInstance(context.applicationContext).reminderDao()
        rows.filter { !isManaged(it) && it.enabled }.forEach {
            cancel(context, it)
            dao.update(it.copy(enabled = false))
        }
    }

    /** True if the phone lets the app set exact alarms (always on Android 11 and older). */
    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }

    /**
     * Sets (or replaces) the alarm of one reminder. The alarm has a fixed id (the reminder's row id), so
     * calling this again with a new time REPLACES the old alarm instead of adding a second one.
     * Morning and night have different row ids, so they never overwrite each other.
     */
    fun schedule(context: Context, reminder: Reminder, now: LocalDateTime = LocalDateTime.now()) {
        val triggerAt = nextTriggerMillis(reminder.time, now) ?: return
        ReminderReceiver.ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = pendingIntent(context, reminder)
        Log.d("DermaXReminder", "schedule ${reminder.title} at ${Date(triggerAt)} exactAllowed=${canScheduleExact(context)}")
        try {
            if (canScheduleExact(context)) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        } catch (e: SecurityException) {
            // The phone refused exact alarms: a normal alarm can be a few minutes late but never crashes
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    /**
     * Used right after an alarm fired: always picks TOMORROW (the +1 minute stops an alarm that arrives a few
     * seconds early from being set again for the same minute, which would show the notification twice).
     */
    fun scheduleNext(context: Context, reminder: Reminder) =
        schedule(context, reminder, LocalDateTime.now().plusMinutes(1))

    fun cancel(context: Context, reminder: Reminder) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pendingIntent(context, reminder))
    }

    /** Today at [time] if that is still ahead, otherwise tomorrow. Null if [time] is not "HH:mm". */
    internal fun nextTriggerMillis(time: String, now: LocalDateTime = LocalDateTime.now()): Long? {
        val minutes = RoutineSchedule.minutesOf(time) ?: return null
        var at = now.toLocalDate().atTime(LocalTime.of(minutes / 60, minutes % 60))
        if (!at.isAfter(now)) at = at.plusDays(1)
        return at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun pendingIntent(context: Context, reminder: Reminder): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMIND
            putExtra(EXTRA_REMINDER_ID, reminder.id)
        }
        return PendingIntent.getBroadcast(
            context, reminder.id.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
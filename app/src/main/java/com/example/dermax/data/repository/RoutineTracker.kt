package com.example.dermax.data.repository

import android.content.Context
import com.example.dermax.ai.RoutineSchedule
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.Db
import com.example.dermax.data.entity.Routine
import com.example.dermax.data.entity.RoutineLog
import com.example.dermax.data.entity.User
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Reads and saves the daily tick boxes (RoutineLogs).
 * Home, the Weekly plan and the reminders all use this, so they always show the same thing.
 * Call inside withContext(Dispatchers.IO).
 */
object RoutineTracker {

    /** One step that is due on a day, with its tick state. */
    data class TodayStep(
        val routine: Routine,
        val completed: Boolean,
        val completedAt: String   // "8:05 AM" or ""
    )

    data class DayPlan(
        val user: User?,
        val morning: List<TodayStep>,
        val night: List<TodayStep>
    ) {
        val all: List<TodayStep> get() = morning + night
        val doneCount: Int get() = all.count { it.completed }
        val isEmpty: Boolean get() = all.isEmpty()
    }

    private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    /** Makes sure the routine exists and is current, then returns what is due on [date]. */
    suspend fun planFor(context: Context, date: LocalDate): DayPlan {
        val appContext = context.applicationContext
        RoutineBuilder.syncIfNeeded(appContext)

        val db = AppDatabase.getInstance(appContext)
        val user = db.userDao().getCurrent() ?: return DayPlan(null, emptyList(), emptyList())

        val logs = db.routineLogDao().getForDate(user.id, date.toString())
            .associateBy { it.routineId }
        val code = RoutineSchedule.dayCode(date)

        // getStepsForDay does the "DAILY or MON,WED,FRI" check in SQL
        val routineDao = db.routineDao()
        return DayPlan(
            user,
            routineDao.getStepsForDay(user.id, Db.MORNING, code).map { toStep(it, logs[it.id]) },
            routineDao.getStepsForDay(user.id, Db.NIGHT, code).map { toStep(it, logs[it.id]) }
        )
    }

    private fun toStep(routine: Routine, log: RoutineLog?) = TodayStep(
        routine = routine,
        completed = log?.completed == true,
        completedAt = log?.completedAt.orEmpty()
    )

    /** Ticks or un-ticks one step on one day. Returns the saved "completed at" text. */
    suspend fun setCompleted(
        context: Context,
        userId: Long,
        routineId: Long,
        date: LocalDate,
        completed: Boolean
    ): String {
        val dao = AppDatabase.getInstance(context.applicationContext).routineLogDao()
        val at = if (completed) LocalTime.now().format(timeFormat) else ""
        dao.insert(   // same step + same date replaces the old row, so ticking twice never doubles
            RoutineLog(
                userId = userId,
                routineId = routineId,
                date = date.toString(),
                completed = completed,
                completedAt = at
            )
        )
        return at
    }

    /** Steps still not ticked today for one period ("MORNING" / "NIGHT"). Used by the reminders. */
    suspend fun remainingToday(context: Context, type: String): List<Routine> {
        val plan = planFor(context, LocalDate.now())
        val steps = if (type == Db.MORNING) plan.morning else plan.night
        return steps.filter { !it.completed }.map { it.routine }
    }
}

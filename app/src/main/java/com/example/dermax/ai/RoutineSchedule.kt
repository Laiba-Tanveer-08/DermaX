package com.example.dermax.ai

import com.example.dermax.data.Db
import com.example.dermax.data.entity.Routine
import com.example.dermax.data.entity.RoutineLog
import java.time.LocalDate

/**
 * Which routine steps belong to which day, and how well the user is following them.
 * Pure Kotlin (no Android classes), so it can be unit tested easily.
 */
object RoutineSchedule {

    private val DAY_CODES = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")

    /** 2026-12-20 -> "SUN" (the same words Routines.days uses). */
    fun dayCode(date: LocalDate): String = DAY_CODES[date.dayOfWeek.value - 1]

    /** True if a step with this Routines.days value ("DAILY" or "MON,WED,FRI") is used on [date]. */
    fun isScheduled(days: String, date: LocalDate): Boolean =
        days == Db.DAILY || days.split(",").any { it.trim().equals(dayCode(date), ignoreCase = true) }

    /** "08:05" -> 485 minutes after midnight. Null if the text is not a time. */
    fun minutesOf(time: String): Int? {
        val parts = time.split(":")
        if (parts.size != 2) return null
        val h = parts[0].trim().toIntOrNull() ?: return null
        val m = parts[1].trim().toIntOrNull() ?: return null
        return if (h in 0..23 && m in 0..59) h * 60 + m else null
    }

    /** "21:10" -> "9:10 PM". Returns the original text if it is not a time. */
    fun clock12(time: String): String {
        val minutes = minutesOf(time) ?: return time
        val h24 = minutes / 60
        val h12 = when (val h = h24 % 12) { 0 -> 12; else -> h }
        return "%d:%02d %s".format(h12, minutes % 60, if (h24 < 12) "AM" else "PM")
    }

    /** Steps done out of steps planned. [percent] is null when nothing was planned. */
    data class Adherence(val done: Int, val planned: Int) {
        val percent: Int? get() = if (planned == 0) null else (done * 100) / planned
    }

    /**
     * How many planned steps were ticked between [from] and [to] (both included).
     *
     *  - Days before the routine started do not count against the user.
     *  - For today only the steps whose time has already passed (or that are already ticked) count,
     *    so the morning does not start at 0% just because the night routine is still ahead.
     *  - Days in the future are ignored.
     */
    fun adherence(
        routines: List<Routine>,
        logs: List<RoutineLog>,
        from: LocalDate,
        to: LocalDate,
        today: LocalDate,
        nowMinutes: Int,
        routineStart: LocalDate? = null
    ): Adherence {
        val first = if (routineStart != null && routineStart.isAfter(from)) routineStart else from
        val last = if (to.isAfter(today)) today else to
        if (first.isAfter(last)) return Adherence(0, 0)

        val doneKeys = logs.filter { it.completed }.map { it.routineId to it.date }.toSet()

        var planned = 0
        var done = 0
        var day = first
        while (!day.isAfter(last)) {
            val date = day.toString()
            routines.forEach { step ->
                if (isScheduled(step.days, day)) {
                    val isDone = (step.id to date) in doneKeys
                    val due = day.isBefore(today) || isDone ||
                            (minutesOf(step.time)?.let { it <= nowMinutes } ?: true)
                    if (due) {
                        planned++
                        if (isDone) done++
                    }
                }
            }
            day = day.plusDays(1)
        }
        return Adherence(done, planned)
    }
}

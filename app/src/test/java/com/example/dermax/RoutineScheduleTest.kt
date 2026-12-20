package com.example.dermax

import com.example.dermax.ai.RoutineSchedule
import com.example.dermax.data.Db
import com.example.dermax.data.entity.Routine
import com.example.dermax.data.entity.RoutineLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RoutineScheduleTest {

    private val sunday = LocalDate.parse("2026-12-20")

    private fun step(id: Long, days: String = Db.DAILY, time: String = "08:00", type: String = Db.MORNING) =
        Routine(id = id, userId = 1, type = type, stepOrder = 1, productName = "p$id", reason = "", days = days, time = time)

    private fun log(routineId: Long, date: String) =
        RoutineLog(userId = 1, routineId = routineId, date = date, completed = true)

    @Test
    fun dayCodesMatchTheDatabaseWords() {
        assertEquals("SUN", RoutineSchedule.dayCode(sunday))
        assertEquals("MON", RoutineSchedule.dayCode(sunday.plusDays(1)))
    }

    @Test
    fun stepsAreOnlyDueOnTheirDays() {
        assertTrue(RoutineSchedule.isScheduled(Db.DAILY, sunday))
        assertFalse(RoutineSchedule.isScheduled("MON,WED,FRI", sunday))
        assertTrue(RoutineSchedule.isScheduled("THU,SUN", sunday))
    }

    @Test
    fun clockIsShownInTwelveHours() {
        assertEquals("9:10 PM", RoutineSchedule.clock12("21:10"))
        assertEquals("12:05 AM", RoutineSchedule.clock12("00:05"))
        assertEquals("12:00 PM", RoutineSchedule.clock12("12:00"))
        assertEquals("junk", RoutineSchedule.clock12("junk"))
        assertNull(RoutineSchedule.minutesOf("25:00"))
    }

    @Test
    fun adherenceCountsOnlyDueSteps() {
        val steps = listOf(step(1), step(2, time = "21:00", type = Db.NIGHT), step(3, days = "MON,WED,FRI"))
        val logs = listOf(
            log(1, "2026-12-18"), log(2, "2026-12-18"), log(3, "2026-12-18"),
            log(1, "2026-12-19"), log(1, "2026-12-20")
        )
        // Fri: 3 planned / 3 done. Sat: 2 / 1. Sun at 09:00: only the morning step is due, and it is done.
        val a = RoutineSchedule.adherence(steps, logs, LocalDate.parse("2026-12-18"), sunday, sunday, 9 * 60)
        assertEquals(6, a.planned)
        assertEquals(5, a.done)
        assertEquals(83, a.percent)
    }

    @Test
    fun daysBeforeTheRoutineStartedAndFutureDaysDoNotCount() {
        val steps = listOf(step(1))
        val a = RoutineSchedule.adherence(
            steps, emptyList(), LocalDate.parse("2026-12-01"), sunday, sunday, 600,
            routineStart = LocalDate.parse("2026-12-19")
        )
        assertEquals(2, a.planned) // Sat + Sun only
        assertEquals(0, RoutineSchedule.adherence(steps, emptyList(), sunday.plusDays(1), sunday.plusDays(5), sunday, 600).planned)
    }

    @Test
    fun noPlannedStepsMeansNoPercent() {
        assertNull(RoutineSchedule.Adherence(0, 0).percent)
    }
}

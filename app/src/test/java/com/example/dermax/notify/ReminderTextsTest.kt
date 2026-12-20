package com.example.dermax.notify

import com.example.dermax.data.Db
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Runs on your computer (no phone needed): Android Studio -> right-click -> Run. */
class ReminderTextsTest {

    @Test
    fun morningReminder_hasTheRequestedTitleAndMessage() {
        assertEquals("DermaX – Morning Skincare", ReminderTexts.title(Db.MORNING))
        assertEquals("Good morning! It's time to follow your morning skincare routine.", ReminderTexts.message(Db.MORNING))
    }

    @Test
    fun eveningReminder_hasTheRequestedTitleAndMessage() {
        assertEquals("DermaX – Evening Skincare", ReminderTexts.title(Db.NIGHT))
        assertEquals("Don't forget your evening skincare routine. Take care of your skin!", ReminderTexts.message(Db.NIGHT))
    }

    @Test
    fun stepsLine_isOptional_andPluralisedCorrectly() {
        assertNull(ReminderTexts.stepsLine(emptyList()))
        assertNull(ReminderTexts.stepsLine(listOf("  ", "")))
        assertEquals("1 step to do: Cleanser", ReminderTexts.stepsLine(listOf("Cleanser")))
        assertEquals("2 steps to do: Cleanser, Serum", ReminderTexts.stepsLine(listOf("Cleanser", " Serum ")))
    }
}

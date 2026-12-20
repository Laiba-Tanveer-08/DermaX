package com.example.dermax.notify

import com.example.dermax.data.Db

/**
 * The words shown in the reminder notification. No Android classes here, so it can be unit tested on a PC.
 * (ReminderScheduler.MORNING_TITLE / NIGHT_TITLE are different: they are only the keys of the two rows in the
 * Reminders table. These are the texts the user actually reads.)
 */
object ReminderTexts {

    const val MORNING_TITLE = "DermaX – Morning Skincare"
    const val MORNING_MESSAGE = "Good morning! It's time to follow your morning skincare routine."

    const val NIGHT_TITLE = "DermaX – Evening Skincare"
    const val NIGHT_MESSAGE = "Don't forget your evening skincare routine. Take care of your skin!"

    /** [type] is Db.MORNING or Db.NIGHT. */
    fun title(type: String): String = if (type == Db.NIGHT) NIGHT_TITLE else MORNING_TITLE

    fun message(type: String): String = if (type == Db.NIGHT) NIGHT_MESSAGE else MORNING_MESSAGE

    /** Extra line shown only when the notification is expanded, e.g. "2 steps to do: Cleanser, Moisturizer". */
    fun stepsLine(stepNames: List<String>): String? {
        val names = stepNames.map { it.trim() }.filter { it.isNotEmpty() }
        if (names.isEmpty()) return null
        return "${names.size} step${if (names.size == 1) "" else "s"} to do: ${names.joinToString(", ")}"
    }
}

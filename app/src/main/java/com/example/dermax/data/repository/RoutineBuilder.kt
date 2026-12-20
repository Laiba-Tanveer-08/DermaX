package com.example.dermax.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.dermax.ai.RoutineGenerator
import com.example.dermax.auth.SessionManager
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.Db
import com.example.dermax.data.entity.Product
import com.example.dermax.data.entity.User
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

/**
 * The one place that (re)builds the saved routine.
 *
 * It uses everything the routine should be based on:
 *  - the profile (skin type, concerns, sensitivities)
 *  - the concern the user chose to work on first (after the skin scan)
 *  - the products on the shelf, minus the ones the shelf check marked REPLACE
 *  - the products the user chose to buy on the Recommend screen
 *
 * How the routine stays up to date:
 *  - [syncIfNeeded] is called by every screen that shows the routine (Home, Routine, Weekly plan).
 *    It remembers a "fingerprint" of the inputs above and only rebuilds when one of them changed,
 *    so a new scan, a new product or an edited profile is picked up automatically.
 *  - [rebuild] always rebuilds. It UPDATES the existing steps instead of deleting them, so the
 *    ticked-off history (RoutineLogs) of a step survives when its product changes.
 *
 * Call both inside withContext(Dispatchers.IO).
 */
object RoutineBuilder {

    private const val PREFS = "dermax_routine"

    /** Rebuilds only if there is no routine yet or the inputs changed. Returns true if it rebuilt. */
    suspend fun syncIfNeeded(context: Context): Boolean {
        val appContext = context.applicationContext
        val db = AppDatabase.getInstance(appContext)
        val user = db.userDao().getCurrent() ?: return false

        markTrackingStart(appContext, user.id)

        val hasSteps = db.routineDao().getAllForUser(user.id).isNotEmpty()
        val products = db.productDao().getForRoutine(user.id)
        val fingerprint = fingerprint(user, products, SessionManager.targetConcern(appContext))
        val saved = prefs(appContext).getString(key(user.id), null)

        if (hasSteps && saved == fingerprint) return false
        return rebuild(appContext)
    }

    suspend fun rebuild(context: Context): Boolean {
        val appContext = context.applicationContext
        val db = AppDatabase.getInstance(appContext)

        val user = db.userDao().getCurrent() ?: return false
        val products = db.productDao().getForRoutine(user.id)
        val target = SessionManager.targetConcern(appContext)

        val generated = RoutineGenerator().generate(user, products, target)

        val routineDao = db.routineDao()
        db.withTransaction {
            // A step is "the same step" when it has the same period, category and days
            // (e.g. MORNING + Cleanser + DAILY). Same step -> update in place, keep its history.
            val leftover = routineDao.getAllForUser(user.id).toMutableList()
            generated.forEach { step ->
                val match = leftover.firstOrNull {
                    it.type == step.type && it.category == step.category && it.days == step.days
                }
                if (match != null) {
                    leftover.remove(match)
                    routineDao.update(step.copy(id = match.id))
                } else {
                    routineDao.insert(step)
                }
            }
            // Steps that are no longer part of the routine (their history goes with them)
            leftover.forEach { routineDao.delete(it) }
        }

        // "Day 1" of the routine starts today, the first time a routine is made
        if (user.routineStartDate.isBlank()) {
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            db.userDao().update(user.copy(routineStartDate = today))
        }

        prefs(appContext).edit()
            .putString(key(user.id), fingerprint(user, products, target))
            .apply()
        return true
    }

    /**
     * The first day the daily checklist existed for this user. Adherence is counted from this day
     * (earlier days had no checklist, so they must not count as "missed").
     */
    fun trackingStart(context: Context, userId: Long): LocalDate? =
        prefs(context.applicationContext).getString("tracking_start_$userId", null)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    private fun markTrackingStart(context: Context, userId: Long) {
        val p = prefs(context)
        if (p.getString("tracking_start_$userId", null) == null) {
            p.edit().putString("tracking_start_$userId", LocalDate.now().toString()).apply()
        }
    }

    // ---- helpers ----

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(userId: Long) = "fingerprint_$userId"

    /** Everything the generator reads. If this text is the same, the routine would come out the same. */
    internal fun fingerprint(user: User, products: List<Product>, target: String): String {
        val text = buildString {
            append(user.skinType).append('#')
            append(user.concerns).append('#')
            append(user.sensitivities).append('#')
            append(target).append('#')
            products.forEach {
                append(it.id).append(':').append(it.category).append(':')
                append(it.verdict).append(':').append(it.status).append(':')
                append(it.ingredients.hashCode()).append(';')
            }
        }
        return text.hashCode().toString()
    }
}

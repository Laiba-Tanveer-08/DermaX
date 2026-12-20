package com.example.dermax.auth

import android.content.Context
import com.example.dermax.R

/**
 * Remembers WHO is signed in and whether that person finished the two setup screens.
 * (Saved in SharedPreferences, so it survives closing the app.)
 *
 * Rules of the app:
 *  - No Google account  -> only the Welcome screen.
 *  - Signed in, setup not finished -> Profile setup, then Budget, then Home.
 *  - Signed in, setup finished -> straight to Home.
 */
object SessionManager {

    private const val PREFS = "dermax_session"
    private const val KEY_ACCOUNT_EMAIL = "account_email"      // set at sign-in, removed at log out
    private const val KEY_ONBOARDED_EMAIL = "onboarded_email"  // account that finished the setup

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isSignedIn(context: Context): Boolean =
        !prefs(context).getString(KEY_ACCOUNT_EMAIL, "").isNullOrBlank()

    fun setSignedIn(context: Context, email: String) {
        prefs(context).edit().putString(KEY_ACCOUNT_EMAIL, email.lowercase()).apply()
    }

    /** True only if the account that is signed in now is the one that finished the setup. */
    fun isOnboardingDone(context: Context): Boolean {
        val p = prefs(context)
        val account = p.getString(KEY_ACCOUNT_EMAIL, "").orEmpty()
        return account.isNotBlank() && account == p.getString(KEY_ONBOARDED_EMAIL, "")
    }

    fun markOnboardingDone(context: Context) {
        val p = prefs(context)
        val account = p.getString(KEY_ACCOUNT_EMAIL, "").orEmpty()
        if (account.isNotBlank()) p.edit().putString(KEY_ONBOARDED_EMAIL, account).apply()
    }

    /** Log out: forget who is signed in. (The finished-setup mark stays for that same account.) */
    fun signOut(context: Context) {
        prefs(context).edit().remove(KEY_ACCOUNT_EMAIL).apply()
    }

    // ---- The concern the user wants to work on first (chosen after the skin scan) ----

    private fun targetKey(context: Context): String =
        "target_concern_" + prefs(context).getString(KEY_ACCOUNT_EMAIL, "").orEmpty()

    /** One word from Db.CONCERNS, or "" if the user has not chosen yet. */
    fun targetConcern(context: Context): String =
        prefs(context).getString(targetKey(context), "").orEmpty()

    fun setTargetConcern(context: Context, concern: String) {
        prefs(context).edit().putString(targetKey(context), concern).apply()
    }

    /** The screen the app must open on. */
    fun startDestination(context: Context): Int = when {
        !isSignedIn(context) -> R.id.welcomeFragment
        !isOnboardingDone(context) -> R.id.profileSetupFragment
        else -> R.id.homeFragment
    }
}
package com.swu.os.facelite.account

import android.content.Context

object AppOnboardingStore {
    private const val PREFS_NAME = "face_onboarding_v1"

    fun shouldShow(context: Context, accountId: String): Boolean =
        !context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean("seen_$accountId", false)

    fun markSeen(context: Context, accountId: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("seen_$accountId", true)
            .apply()
    }
}

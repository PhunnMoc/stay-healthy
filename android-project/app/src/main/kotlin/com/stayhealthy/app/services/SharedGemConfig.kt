package com.stayhealthy.app.services

import android.content.Context

object SharedGemConfig {
    const val DEFAULT_SHARED_GEM_URL = "https://gemini.google.com/app"
    private const val PREFS_NAME = "stay_healthy_prefs"
    private const val KEY_SHARED_GEM_URL = "shared_gem_url"

    fun getUrl(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_SHARED_GEM_URL, null)?.trim()
        return if (saved.isNullOrEmpty()) DEFAULT_SHARED_GEM_URL else saved
    }

    fun saveUrl(context: Context, url: String) {
        val normalized = url.trim().ifEmpty { DEFAULT_SHARED_GEM_URL }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SHARED_GEM_URL, normalized)
            .apply()
    }
}

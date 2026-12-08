package com.sift.recipes.data

import android.content.Context
import androidx.core.content.edit

enum class AppThemeMode(val storageKey: String, val label: String, val subtitle: String) {
    LIGHT("light", "Light", "Warm kitchen paper"),
    DARK("dark", "Dark", "Low-glare cast iron"),
    EINK("eink", "E-Ink", "High-contrast B&W"),
    ;

    companion object {
        fun fromStorageKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: LIGHT
    }
}

interface ThemeStore {
    fun loadThemeMode(): AppThemeMode
    fun saveThemeMode(mode: AppThemeMode)
}

class SharedPrefsThemeStore(context: Context) : ThemeStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun loadThemeMode(): AppThemeMode =
        AppThemeMode.fromStorageKey(prefs.getString(KEY_THEME_MODE, AppThemeMode.LIGHT.storageKey))

    override fun saveThemeMode(mode: AppThemeMode) {
        prefs.edit { putString(KEY_THEME_MODE, mode.storageKey) }
    }

    companion object {
        private const val PREFS_NAME = "sift_preferences"
        private const val KEY_THEME_MODE = "theme_mode"
    }
}

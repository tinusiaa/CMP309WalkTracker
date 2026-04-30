package com.cmp309.walktracker

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// The three possible states for theme
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * ViewModel responsible for managing and persisting the user's theme preference.
 */
class ThemeViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("theme_prefs", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(
        ThemeMode.valueOf(prefs.getString("theme", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
    )

    val themeMode: StateFlow<ThemeMode> = _themeMode

    //Updates the active theme and saves the preference to local storage
    fun setTheme(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString("theme", mode.name).apply()
    }
}
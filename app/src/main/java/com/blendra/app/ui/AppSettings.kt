package com.blendra.app.ui

import android.content.Context

/** App preferences, kept in private storage. Defaults: English, Blen shown. */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var language: Language
        get() = Language.fromCode(prefs.getString("language", null))
        set(v) { prefs.edit().putString("language", v.code).apply() }

    /** Id of the chosen colour [Palette]; see [Themes]. */
    var themeId: String
        get() = prefs.getString("theme", null) ?: Themes.DEFAULT_ID
        set(v) { prefs.edit().putString("theme", v).apply() }

    /** False until the user has seen the first-run theme picker. */
    var themeChosen: Boolean
        get() = prefs.getBoolean("theme_chosen", false)
        set(v) { prefs.edit().putBoolean("theme_chosen", v).apply() }

    /** False until the Blen tour has been shown (or skipped) once. */
    var tourSeen: Boolean
        get() = prefs.getBoolean("tour_seen", false)
        set(v) { prefs.edit().putBoolean("tour_seen", v).apply() }

    var showBlen: Boolean
        get() = prefs.getBoolean("show_modo", true)
        set(v) { prefs.edit().putBoolean("show_modo", v).apply() }
}

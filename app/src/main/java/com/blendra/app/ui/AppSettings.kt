package com.blendra.app.ui

import android.content.Context

/** App preferences, kept in private storage. Defaults: English, Modo shown. */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var language: Language
        get() = Language.fromCode(prefs.getString("language", null))
        set(v) { prefs.edit().putString("language", v.code).apply() }

    var showModo: Boolean
        get() = prefs.getBoolean("show_modo", true)
        set(v) { prefs.edit().putBoolean("show_modo", v).apply() }
}

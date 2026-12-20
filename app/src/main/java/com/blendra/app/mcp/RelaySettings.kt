package com.blendra.app.mcp

import android.content.Context

/** Where the app connects and with which secret. Stored in the app's private preferences (not readable by other apps). */
class RelaySettings(context: Context) {
    private val prefs = context.getSharedPreferences("relay", Context.MODE_PRIVATE)

    var url: String
        get() = prefs.getString("url", "") ?: ""
        set(v) { prefs.edit().putString("url", v.trim()).apply() }

    var token: String
        get() = prefs.getString("token", "") ?: ""
        set(v) { prefs.edit().putString("token", v.trim()).apply() }

    /** The Google account that is signed in (shown in the dialog); empty when signed out. */
    var email: String
        get() = prefs.getString("email", "") ?: ""
        set(v) { prefs.edit().putString("email", v.trim()).apply() }

    /** Reconnect on the next launch. */
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(v) { prefs.edit().putBoolean("enabled", v).apply() }

    companion object {
        /** Only encrypted connections are accepted. Returns an error message, or null when [url] is fine. */
        fun validateUrl(url: String): String? {
            val u = url.trim()
            if (!u.startsWith("wss://")) return "The address must start with wss://"
            val host = u.removePrefix("wss://").substringBefore('/').substringBefore(':')
            if (host.isEmpty() || host.any { it.isWhitespace() }) return "The address has no valid host"
            return null
        }
    }
}

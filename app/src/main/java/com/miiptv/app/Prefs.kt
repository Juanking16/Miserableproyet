package com.miiptv.app

import android.content.Context

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("miiptv", Context.MODE_PRIVATE)

    var quality: String
        get() = sp.getString("quality", "720") ?: "720"
        set(v) {
            sp.edit().putString("quality", v).apply()
        }

    fun favs(): Set<String> = sp.getStringSet("favs", emptySet())?.toSet() ?: emptySet()

    fun saveFavs(s: Set<String>) {
        sp.edit().putStringSet("favs", HashSet(s)).apply()
    }

    fun recents(): List<String> =
        (sp.getString("recents", "") ?: "").split('\n').filter { it.isNotEmpty() }

    fun saveRecents(l: List<String>) {
        sp.edit().putString("recents", l.joinToString("\n")).apply()
    }
}

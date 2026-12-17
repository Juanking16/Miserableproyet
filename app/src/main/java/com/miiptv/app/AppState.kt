package com.miiptv.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

val QUALITIES = listOf("auto", "480", "720", "1080")

fun qualityLabel(q: String): String = if (q == "auto") "Auto" else "${q}p"

class AppState(private val prefs: Prefs) {
    var channels by mutableStateOf<List<Channel>>(emptyList())
    var loading by mutableStateOf(true)
    var reloadKey by mutableIntStateOf(0)

    var query by mutableStateOf("")
    var category by mutableStateOf("all")   // all | fav | recent | g:<categoria>
    var favs by mutableStateOf(prefs.favs())
    var recents by mutableStateOf(prefs.recents())
    var quality by mutableStateOf(prefs.quality)

    var playing by mutableStateOf<Channel?>(null)
    var queue by mutableStateOf<List<Channel>>(emptyList())

    fun toggleFav(ch: Channel) {
        favs = if (ch.id in favs) favs - ch.id else favs + ch.id
        prefs.saveFavs(favs)
    }

    fun play(ch: Channel, list: List<Channel>? = null) {
        if (list != null) queue = list
        playing = ch
        recents = (listOf(ch.id) + recents.filter { it != ch.id }).take(30)
        prefs.saveRecents(recents)
    }

    fun stop() {
        playing = null
    }

    fun step(d: Int) {
        val cur = playing ?: return
        val q = queue
        if (q.isEmpty()) return
        val i = q.indexOfFirst { it.id == cur.id }
        play(q[Math.floorMod(i + d, q.size)])
    }

    fun cycleQuality(d: Int) {
        val i = QUALITIES.indexOf(quality).coerceAtLeast(0)
        quality = QUALITIES[Math.floorMod(i + d, QUALITIES.size)]
        prefs.quality = quality
    }
}

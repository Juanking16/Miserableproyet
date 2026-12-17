package com.miiptv.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Canales en español latino: listas públicas de iptv-org.
 *  - Un archivo por país latinoamericano.
 *  - La lista de idioma español, de la que solo se usan los canales de EE. UU.
 */
object Repository {
    private const val BASE = "https://iptv-org.github.io/iptv/"
    private const val CACHE_HOURS = 12L

    val LATAM = listOf(
        "mx", "co", "ar", "cl", "pe", "ve", "ec", "bo", "py", "uy",
        "cr", "pa", "do", "gt", "hn", "sv", "ni", "cu", "pr"
    )

    private class Src(val code: String, val url: String, val onlyUs: Boolean)

    private class Builder(val id: String, var name: String, var logo: String, val country: String) {
        val cats = LinkedHashSet<String>()
        val streams = ArrayList<StreamInfo>()
        val urls = HashSet<String>()
    }

    suspend fun load(ctx: Context, forceRefresh: Boolean = false): List<Channel> =
        withContext(Dispatchers.IO) {
            val cache = File(ctx.cacheDir, "channels_v1.json")
            val fresh = cache.exists() &&
                System.currentTimeMillis() - cache.lastModified() < CACHE_HOURS * 3_600_000L
            if (fresh && !forceRefresh) {
                val cached = readCache(cache)
                if (!cached.isNullOrEmpty()) return@withContext cached
            }
            val fetched = fetchAll()
            if (fetched.isNotEmpty()) {
                writeCache(cache, fetched)
                return@withContext fetched
            }
            readCache(cache) ?: emptyList()
        }

    private suspend fun fetchAll(): List<Channel> = coroutineScope {
        val srcs = listOf(Src("", BASE + "languages/spa.m3u", true)) +
            LATAM.map { Src(it, BASE + "countries/$it.m3u", false) }

        val results = srcs.map { s ->
            async { s to runCatching { http(s.url) }.getOrNull() }
        }.awaitAll()

        val map = LinkedHashMap<String, Builder>()
        for ((s, text) in results) {
            if (text == null) continue
            for (e in M3u.parse(text)) {
                val base = e.tvgId.substringBefore('@')
                val derived = base.substringAfterLast('.', "").lowercase()
                val country = if (s.code.isNotEmpty()) s.code else derived
                if (s.onlyUs && country != "us") continue
                val key = if (base.isNotEmpty()) base else normalize(e.name) + "|" + country
                val b = map.getOrPut(key) { Builder(key, e.name, e.logo, country) }
                if (b.logo.isEmpty()) b.logo = e.logo
                b.cats.addAll(e.groups)
                if (b.urls.add(e.stream.url)) b.streams.add(e.stream)
            }
        }

        map.values
            .map { b ->
                Channel(
                    id = b.id,
                    name = b.name,
                    logo = b.logo,
                    country = b.country.uppercase(),
                    categories = b.cats.toList(),
                    streams = b.streams.sortedWith(compareBy<StreamInfo>({ it.geo }, { -it.quality }))
                )
            }
            .sortedBy { it.searchKey }
    }

    private fun http(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        return try {
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun writeCache(f: File, list: List<Channel>) {
        try {
            val arr = JSONArray()
            for (ch in list) {
                val o = JSONObject()
                o.put("i", ch.id)
                o.put("n", ch.name)
                o.put("l", ch.logo)
                o.put("c", ch.country)
                o.put("g", JSONArray(ch.categories))
                val ss = JSONArray()
                for (s in ch.streams) {
                    ss.put(
                        JSONObject()
                            .put("u", s.url)
                            .put("r", s.referrer)
                            .put("a", s.userAgent)
                            .put("q", s.quality)
                            .put("x", s.geo)
                    )
                }
                o.put("s", ss)
                arr.put(o)
            }
            f.writeText(arr.toString())
        } catch (_: Exception) {
        }
    }

    private fun readCache(f: File): List<Channel>? {
        if (!f.exists()) return null
        return try {
            val arr = JSONArray(f.readText())
            val out = ArrayList<Channel>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val g = o.getJSONArray("g")
                val s = o.getJSONArray("s")
                out.add(
                    Channel(
                        id = o.getString("i"),
                        name = o.getString("n"),
                        logo = o.getString("l"),
                        country = o.getString("c"),
                        categories = List(g.length()) { g.getString(it) },
                        streams = List(s.length()) {
                            val so = s.getJSONObject(it)
                            StreamInfo(
                                so.getString("u"),
                                so.getString("r"),
                                so.getString("a"),
                                so.getInt("q"),
                                so.getBoolean("x")
                            )
                        }
                    )
                )
            }
            out
        } catch (e: Exception) {
            null
        }
    }
}

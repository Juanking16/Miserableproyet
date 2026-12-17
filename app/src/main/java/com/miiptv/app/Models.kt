package com.miiptv.app

import java.text.Normalizer

data class StreamInfo(
    val url: String,
    val referrer: String = "",
    val userAgent: String = "",
    val quality: Int = 0,
    val geo: Boolean = false
)

data class Channel(
    val id: String,
    val name: String,
    val logo: String,
    val country: String,
    val categories: List<String>,
    val streams: List<StreamInfo>
) {
    val searchKey: String = normalize(name)

    val bestQuality: Int get() = streams.maxOfOrNull { it.quality } ?: 0

    val badge: String
        get() = when {
            bestQuality >= 2160 -> "4K"
            bestQuality >= 1080 -> "FHD"
            bestQuality >= 720 -> "HD"
            else -> ""
        }
}

fun normalize(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

val GROUP_ES = mapOf(
    "animation" to "Animación", "auto" to "Autos", "business" to "Negocios",
    "classic" to "Clásicos", "comedy" to "Comedia", "cooking" to "Cocina",
    "culture" to "Cultura", "documentary" to "Documentales", "education" to "Educación",
    "entertainment" to "Entretenimiento", "family" to "Familia", "general" to "General",
    "kids" to "Infantil", "legislative" to "Legislativo", "lifestyle" to "Estilo de vida",
    "movies" to "Películas", "music" to "Música", "news" to "Noticias",
    "outdoor" to "Aire libre", "public" to "Público", "relax" to "Relax",
    "religious" to "Religión", "science" to "Ciencia", "series" to "Series",
    "shop" to "Compras", "sports" to "Deportes", "travel" to "Viajes",
    "weather" to "Clima", "otros" to "Otros"
)

fun groupLabel(g: String): String =
    GROUP_ES[g.lowercase()] ?: g.replaceFirstChar { it.uppercase() }

/** Ordena las señales de un canal respetando el tope de calidad elegido. */
fun orderStreams(ch: Channel, quality: String): List<StreamInfo> {
    val cap = quality.toIntOrNull() ?: return ch.streams
    return ch.streams.sortedWith(
        compareBy<StreamInfo>(
            { it.quality > cap },
            { it.geo },
            { if (it.quality > cap) it.quality else -it.quality }
        )
    )
}

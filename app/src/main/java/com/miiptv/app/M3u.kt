package com.miiptv.app

/** Lector de listas M3U (formato de iptv-org). */
object M3u {
    class Entry(
        val tvgId: String,
        val name: String,
        val logo: String,
        val groups: List<String>,
        val stream: StreamInfo
    )

    private val attrRe = Regex("([\\w-]+)=\"([^\"]*)\"")
    private val qualityRe = Regex("\\s*\\((\\d{3,4})[pi]\\)")
    private val labelRe = Regex("\\s*\\[([^\\]]*)\\]")

    fun parse(text: String): List<Entry> {
        val out = ArrayList<Entry>()
        var attrs: Map<String, String>? = null
        var name = ""
        var quality = 0
        var geo = false
        var referrer = ""
        var ua = ""

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTINF") -> {
                    attrs = attrRe.findAll(line).associate { it.groupValues[1] to it.groupValues[2] }
                    val cut = line.lastIndexOf("\",")
                    val rawName = if (cut >= 0) line.substring(cut + 2) else line.substringAfter(',', "")
                    quality = qualityRe.find(rawName)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    val labels = labelRe.findAll(rawName).joinToString(" ") { it.groupValues[1] }
                    geo = labels.contains("geo", ignoreCase = true)
                    name = labelRe.replace(qualityRe.replace(rawName, ""), "").trim()
                    referrer = ""
                    ua = ""
                }
                line.startsWith("#EXTVLCOPT:http-referr") -> referrer = line.substringAfter("=")
                line.startsWith("#EXTVLCOPT:http-user-agent") -> ua = line.substringAfter("=")
                line.startsWith("#") -> Unit
                else -> {
                    val a = attrs
                    if (a != null && name.isNotEmpty()) {
                        val groups = (a["group-title"] ?: "")
                            .split(';')
                            .map { it.trim().lowercase() }
                            .filter { it.isNotEmpty() }
                        out.add(
                            Entry(
                                tvgId = a["tvg-id"] ?: "",
                                name = name,
                                logo = a["tvg-logo"] ?: "",
                                groups = groups,
                                stream = StreamInfo(line, referrer, ua, quality, geo)
                            )
                        )
                    }
                    attrs = null
                    name = ""
                }
            }
        }
        return out
    }
}

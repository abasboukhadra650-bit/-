package com.iptv.app

/** Same channel found several times -> one tile with several "servers" (best quality first). */
private fun keyOf(t: String): String {
    val k = t.lowercase().replace(Regex("\\(.*?\\)|\\[.*?\\]"), "")
        .replace(Regex("\\b(4k|uhd|fhd|hd|sd|1080p?|720p?|480p?|hevc|h265)\\b"), "")
        .replace(Regex("[^\\p{L}\\p{N}]"), "")
    return k.ifBlank { t }
}

fun mergeServers(list: List<Media>): List<Media> {
    val map = LinkedHashMap<String, MutableList<Media>>()
    for (m in list) map.getOrPut(keyOf(m.title)) { mutableListOf() }.add(m)
    return map.values.map { g ->
        if (g.size == 1) g[0] else {
            val s = g.sortedBy { Library.qualityOf(it.title) }
            s[0].copy(alts = s.mapNotNull { it.url }.distinct())
        }
    }
}

fun isRadioEntry(title: String, group: String, url: String): Boolean {
    val s = "$title $group".lowercase()
    val p = url.lowercase().substringBefore('?')
    return listOf("radio", "راديو", "إذاعة", "اذاعة", "idaa").any { s.contains(it) } || s.contains(" fm") ||
        listOf(".mp3", ".aac", ".ogg", ".m4a").any { p.endsWith(it) }
}

fun isSportMedia(m: Media): Boolean {
    val s = (m.title + " " + (m.group ?: "")).lowercase()
    return listOf("sport", "bein", "رياض", "ssc", "alkass", "dazn", "espn", "arryadia", "match", "كأس", "kooora", "eurosport").any { s.contains(it) }
}

val BRANDS: List<Pair<String, List<String>>> = listOf(
    "MBC" to listOf("mbc"),
    "beIN Sports" to listOf("bein"),
    "الجزيرة · Al Jazeera" to listOf("jazeera", "الجزيرة"),
    "Rotana · روتانا" to listOf("rotana", "روتانا"),
    "OSN" to listOf("osn"),
    "SSC" to listOf("ssc"),
    "Dubai · Abu Dhabi · Sharjah" to listOf("dubai", "abu dhabi", "sharjah", "دبي", "أبوظبي"),
    "Canal+" to listOf("canal+", "canal plus"),
    "Sky" to listOf("sky "),
    "Nile · النيل" to listOf("nile", "النيل"),
    "Alkass · الكاس" to listOf("alkass", "الكاس"),
    "Arryadia · الرياضية" to listOf("arryadia", "الرياضية")
)

fun brandMatch(m: Media, kws: List<String>): Boolean { val s = m.title.lowercase(); return kws.any { s.contains(it) } }

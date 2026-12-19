package com.iptv.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Merges every M3U link the user added (+ Xtream) into live / movies / series. Nothing is ever replaced. */
object Library {
    class Catalog(val live: List<Media>, val movies: List<Media>, val series: List<Media>, val episodes: Map<String, List<Media>>, val radio: List<Media> = emptyList())
    private class Entry(val title: String, val logo: String?, val group: String, val url: String)

    private var cached: Catalog? = null
    private var sig = ""
    fun invalidate() { cached = null }
    fun episodesOf(id: String): List<Media> = cached?.episodes?.get(id) ?: emptyList()

    suspend fun playlists(): Catalog {
        val pls = Store.playlists()
        val s = pls.joinToString("|") { it.url }
        cached?.let { if (sig == s) return it }
        val texts = listOf(Builtin.MA, Builtin.MBC) + pls.mapNotNull { pl -> try { Repo.m3uText(pl.url) } catch (e: Exception) { null } }
        val c = withContext(Dispatchers.Default) { build(texts) }
        cached = c; sig = s
        return c
    }

    private suspend fun xtreamLive(): List<Media> {
        if (Store.server.isBlank() || Store.user.isBlank()) return emptyList()
        val cats = try { Repo.categories(Kind.LIVE).associate { (it.category_id ?: "") to (it.category_name ?: "") } } catch (e: Exception) { emptyMap() }
        return Repo.all(Kind.LIVE).map { it.copy(group = cats[it.group ?: ""] ?: it.group) }
    }

    suspend fun liveAll(): List<Media> {
        val x = try { xtreamLive() } catch (e: Exception) { emptyList() }
        val p = try { playlists().live } catch (e: Exception) { emptyList() }
        return x + p
    }

    private fun parse(t: String): List<Entry> {
        val out = ArrayList<Entry>()
        var name = ""; var logo: String? = null; var group = "Other"
        val logoRe = Regex("tvg-logo=\"([^\"]*)\""); val groupRe = Regex("group-title=\"([^\"]*)\"")
        for (raw in t.lineSequence()) {
            val line = raw.trim()
            when {
                line.startsWith("#EXTINF") -> {
                    name = line.substringAfterLast(',').trim()
                    logo = logoRe.find(line)?.groupValues?.get(1)?.ifBlank { null }
                    groupRe.find(line)?.groupValues?.get(1)?.ifBlank { null }?.let { group = it }
                }
                line.startsWith("#EXTGRP:") -> group = line.removePrefix("#EXTGRP:").trim().ifBlank { "Other" }
                line.isNotEmpty() && !line.startsWith("#") -> { out.add(Entry(name.ifBlank { line }, logo, group, line)); name = ""; logo = null; group = "Other" }
            }
        }
        return out
    }

    private val seriesKw = listOf("series", "serie", "مسلسل", "episode", "dizi", "novela")
    private val movieKw = listOf("movie", "film", "vod", "cinema", "أفلام", "افلام", "فيلم")
    private val vodExt = listOf(".mp4", ".mkv", ".avi", ".mov", ".m4v")

    private fun classify(e: Entry): Kind {
        val u = e.url.lowercase(); val g = e.group.lowercase(); val path = u.substringBefore('?')
        return when {
            "/series/" in u -> Kind.SERIES
            "/movie/" in u -> Kind.MOVIE
            path.endsWith(".m3u8") || path.endsWith(".ts") || "/live/" in u -> Kind.LIVE
            vodExt.any { path.endsWith(it) } ->
                if (seriesKw.any { g.contains(it) } || epRe.containsMatchIn(e.title) || epRe2.containsMatchIn(e.title) || arRe.containsMatchIn(e.title)) Kind.SERIES else Kind.MOVIE
            else -> Kind.LIVE
        }
    }

    private val epRe = Regex("""^(.*?)[\s._\-]*[Ss](\d{1,2})[\s._\-]*[Ee](\d{1,3})""")
    private val epRe2 = Regex("""^(.*?)[\s._\-]*(\d{1,2})x(\d{1,3})\b""")
    private val arRe = Regex("""^(.*?)[\s._\-]*(?:الحلقة|حلقة|Episode|Ep\.?)\s*(\d{1,3})""", RegexOption.IGNORE_CASE)

    private fun parseEp(title: String): Triple<String, Int, Int> {
        epRe.find(title)?.let { return Triple(it.groupValues[1].trim().ifBlank { title }, it.groupValues[2].toInt(), it.groupValues[3].toInt()) }
        epRe2.find(title)?.let { return Triple(it.groupValues[1].trim().ifBlank { title }, it.groupValues[2].toInt(), it.groupValues[3].toInt()) }
        arRe.find(title)?.let { return Triple(it.groupValues[1].trim().ifBlank { title }, 1, it.groupValues[2].toInt()) }
        return Triple(title, 1, 0)
    }

    private fun build(texts: List<String>): Catalog {
        val live = ArrayList<Media>(); val movies = ArrayList<Media>(); val radio = ArrayList<Media>()
        val seriesMap = LinkedHashMap<String, Media>()
        val eps = HashMap<String, MutableList<Triple<Int, Int, Media>>>()
        val seen = HashSet<String>()
        for (t in texts) for (e in parse(t)) {
            if (!e.url.startsWith("http") || !seen.add(e.url)) continue
            when (classify(e)) {
                Kind.MOVIE -> movies.add(Media("pl_${e.url.hashCode()}", e.title, e.logo, Kind.MOVIE, e.url, null, 0L, e.group))
                Kind.SERIES -> {
                    val (name, s, n) = parseEp(e.title)
                    val sid = "pl_s_${name.lowercase().hashCode()}"
                    if (!seriesMap.containsKey(sid)) seriesMap[sid] = Media(sid, name, e.logo, Kind.SERIES, null, null, 0L, e.group)
                    val label = if (n > 0) "$name · S$s E$n" else e.title
                    eps.getOrPut(sid) { mutableListOf() }.add(Triple(s, n, Media("ep_pl_${e.url.hashCode()}", label, e.logo, Kind.MOVIE, e.url)))
                }
                else -> {
                    val mm = Media(e.url.hashCode().toString(), e.title, e.logo, Kind.LIVE, e.url, null, 0L, e.group)
                    if (isRadioEntry(e.title, e.group, e.url)) radio.add(mm) else live.add(mm)
                }
            }
        }
        return Catalog(mergeServers(live), movies, seriesMap.values.toList(),
            eps.mapValues { en -> en.value.sortedWith(compareBy({ it.first }, { it.second })).map { it.third } }, mergeServers(radio))
    }

    suspend fun radioAll(): List<Media> = try { playlists().radio } catch (e: Exception) { emptyList() }

    fun qualityOf(t: String): Int {
        val s = t.lowercase()
        return when {
            Regex("4k|uhd|2160").containsMatchIn(s) -> 0
            Regex("1080|fhd|full ?hd").containsMatchIn(s) -> 1
            Regex("720|hd").containsMatchIn(s) -> 2
            Regex("480|576|360|240|\\bsd\\b").containsMatchIn(s) -> 3
            else -> 4
        }
    }

    fun prio(n: String): Int {
        val s = n.lowercase()
        val keys = listOf(listOf("maroc", "moroc", "مغرب", "|ma|"), listOf("رمضان", "ramadan"), listOf("arab", "عرب"),
            listOf("turk", "ترك"), listOf("gulf", "khalij", "خليج"), listOf("egypt", "مصر"), listOf("syri", "سوري"),
            listOf("korea", "كوري"), listOf("anim", "cartoon", "كرتون", "أنمي", "انمي", "kids", "أطفال"))
        keys.forEachIndexed { i, k -> if (k.any { s.contains(it) }) return i }
        return keys.size
    }
}

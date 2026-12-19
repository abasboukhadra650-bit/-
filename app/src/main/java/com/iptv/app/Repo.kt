package com.iptv.app

import android.net.Uri
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object Repo {
    lateinit var dir: File
    private val gson = Gson()
    private val client = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    private val allCache = mutableMapOf<Kind, List<Media>>()
    private const val FRESH_MS = 30 * 60 * 1000L

    val base: String get() {
        val s = Store.server.trim()
        return (if (s.isEmpty() || s.startsWith("http")) s else "http://$s").trimEnd('/')
    }
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Fresh cache -> use it. Else network; if network fails -> stale cache (offline mode). */
    private suspend fun fetch(action: String, extra: String = "", ttl: Long = FRESH_MS): String = withContext(Dispatchers.IO) {
        val url = "$base/player_api.php?username=${enc(Store.user)}&password=${enc(Store.pass)}&action=$action$extra"
        val f = File(dir, "api_${url.hashCode()}.json")
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < ttl) return@withContext f.readText()
        try {
            val body = client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                r.body!!.string()
            }
            f.writeText(body); body
        } catch (e: Exception) {
            if (f.exists()) f.readText() else throw e
        }
    }

    fun clearCache() { dir.listFiles()?.filter { it.name.startsWith("api_") || it.name.startsWith("m3u_") }?.forEach { it.delete() }; allCache.clear(); Library.invalidate() }

    private inline fun <reified T> parseList(body: String): List<T> {
        val el = JsonParser.parseString(body)
        if (!el.isJsonArray) return emptyList()
        return el.asJsonArray.mapNotNull { try { gson.fromJson(it, T::class.java) } catch (e: Exception) { null } }
    }

    suspend fun m3uText(url: String): String = withContext(Dispatchers.IO) {
        val f = File(dir, "m3u_${url.hashCode()}.txt")
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < 6 * 3600_000L) return@withContext f.readText()
        try {
            val t = client.newCall(Request.Builder().url(url.trim()).build()).execute().use { r ->
                if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                r.body!!.string()
            }
            f.writeText(t); t
        } catch (e: Exception) { if (f.exists()) f.readText() else throw e }
    }

    /** Free/public M3U playlist support (live channels only). */
    suspend fun m3uGroups(url: String = Store.m3u): List<Pair<String, List<Media>>> = withContext(Dispatchers.IO) {
        val f = File(dir, "m3u_${url.hashCode()}.txt")
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < FRESH_MS) return@withContext parseM3u(f.readText())
        val text = try {
            val t = client.newCall(Request.Builder().url(url.trim()).build()).execute().use { r ->
                if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                r.body!!.string()
            }
            f.writeText(t); t
        } catch (e: Exception) { if (f.exists()) f.readText() else throw e }
        parseM3u(text)
    }

    private fun parseM3u(t: String): List<Pair<String, List<Media>>> {
        val out = LinkedHashMap<String, MutableList<Media>>()
        var name = ""; var logo: String? = null; var group = "Other"
        val logoRe = Regex("tvg-logo=\"([^\"]*)\""); val groupRe = Regex("group-title=\"([^\"]*)\"")
        for (raw in t.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("#EXTINF")) {
                name = line.substringAfterLast(',').trim()
                logo = logoRe.find(line)?.groupValues?.get(1)?.ifBlank { null }
                group = groupRe.find(line)?.groupValues?.get(1)?.ifBlank { null } ?: "Other"
            } else if (line.isNotEmpty() && !line.startsWith("#")) {
                out.getOrPut(group) { mutableListOf() }.add(Media(line.hashCode().toString(), name.ifBlank { line }, logo, Kind.LIVE, line))
                name = ""
            }
        }
        return out.map { it.key to it.value }
    }

    private fun getCached(url: String, ttl: Long = FRESH_MS): String {
        val f = File(dir, "api_${url.hashCode()}.json")
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < ttl) return f.readText()
        return try {
            val b = client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                r.body!!.string()
            }
            f.writeText(b); b
        } catch (e: Exception) { if (f.exists()) f.readText() else throw e }
    }

    /** Free legal movies: Internet Archive public-domain collections. */
    suspend fun iaList(collection: String): List<Media> = withContext(Dispatchers.IO) {
        val q = enc("collection:$collection AND mediatype:movies")
        val body = getCached("https://archive.org/advancedsearch.php?q=$q&fl%5B%5D=identifier&fl%5B%5D=title&sort%5B%5D=downloads+desc&rows=40&output=json")
        val docs = JsonParser.parseString(body).asJsonObject.getAsJsonObject("response").getAsJsonArray("docs")
        docs.mapNotNull { el ->
            val o = el.asJsonObject
            val id = o.str("identifier") ?: return@mapNotNull null
            Media("ia_$id", o.str("title") ?: id, "https://archive.org/services/img/$id", Kind.MOVIE)
        }
    }

    suspend fun iaUrl(id: String): String = withContext(Dispatchers.IO) {
        val body = getCached("https://archive.org/metadata/${enc(id)}")
        val files = JsonParser.parseString(body).asJsonObject.getAsJsonArray("files")
        val mp4 = files.mapNotNull { it.takeIf { x -> x.isJsonObject }?.asJsonObject }.filter { (it.str("name") ?: "").endsWith(".mp4", true) }
        if (mp4.isEmpty()) throw IOException("ما كاين حتى ملف mp4")
        val size = { o: JsonObject -> o.str("size")?.toLongOrNull() ?: 0L }
        val pick = if (Store.quality == 1 || Store.quality == 3) mp4.minByOrNull(size)
            else (mp4.firstOrNull { (it.str("format") ?: "").contains("h.264", true) } ?: mp4.maxByOrNull(size))
        "https://archive.org/download/$id/${Uri.encode(pick!!.str("name")!!, "/")}"
    }

    suspend fun matchesToday(): List<Media> = withContext(Dispatchers.IO) {
        val d = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val body = getCached("https://www.thesportsdb.com/api/v1/json/3/eventsday.php?d=$d&s=Soccer", 600_000L)
        val ev = JsonParser.parseString(body).takeIf { it.isJsonObject }?.asJsonObject?.get("events")
        if (ev == null || !ev.isJsonArray) return@withContext emptyList<Media>()
        val inF = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
        val outF = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
        ev.asJsonArray.mapNotNull { e ->
            val o = e.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val h = o.str("strHomeTeam") ?: return@mapNotNull null
            val a = o.str("strAwayTeam") ?: return@mapNotNull null
            val t = try { outF.format(inF.parse("${o.str("dateEvent")} ${o.str("strTime") ?: "00:00:00"}")!!) } catch (x: Exception) { "" }
            Media("m_${h}_$a", "$h - $a", o.str("strHomeTeamBadge"), Kind.ACTION, null, "${o.str("strLeague") ?: ""} • $t")
        }.sortedBy { it.info?.substringAfterLast("• ") ?: "" }
    }

    private fun action(kind: Kind) = when (kind) { Kind.LIVE -> "get_live_streams"; Kind.MOVIE -> "get_vod_streams"; else -> "get_series" }

    suspend fun categories(kind: Kind): List<Cat> {
        val a = when (kind) { Kind.LIVE -> "get_live_categories"; Kind.MOVIE -> "get_vod_categories"; else -> "get_series_categories" }
        val body = fetch(a)
        return withContext(Dispatchers.Default) { parseList<Cat>(body) }
    }

    suspend fun items(kind: Kind, cat: String): List<Media> {
        val body = fetch(action(kind), "&category_id=${enc(cat)}")
        return withContext(Dispatchers.Default) { parseList<Item>(body).mapNotNull { x -> toMedia(kind, x)?.copy(group = x.category_id) } }
    }

    /** Whole catalogue of one kind (used by search). */
    suspend fun all(kind: Kind): List<Media> {
        allCache[kind]?.let { return it }
        val body = fetch(action(kind))
        val l = withContext(Dispatchers.Default) { parseList<Item>(body).mapNotNull { x -> toMedia(kind, x)?.copy(group = x.category_id) } }
        allCache[kind] = l
        return l
    }

    private fun toMedia(kind: Kind, it: Item): Media? {
        val title = it.name ?: return null
        val u = Store.user; val p = Store.pass
        return when (kind) {
            Kind.LIVE -> { val id = it.stream_id ?: return null; Media(id, title, it.stream_icon, kind, "$base/live/$u/$p/$id.m3u8") }
            Kind.MOVIE -> { val id = it.stream_id ?: return null
                Media(id, title, it.stream_icon, kind, "$base/movie/$u/$p/$id.${it.container_extension ?: "mp4"}", it.rating, it.added?.toLongOrNull() ?: 0L) }
            else -> { val id = it.series_id ?: return null
                Media(id, title, it.cover, Kind.SERIES, null, it.rating, (it.last_modified ?: it.added)?.toLongOrNull() ?: 0L) }
        }
    }

    private fun JsonObject.str(k: String): String? = get(k)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString

    private fun info(o: JsonObject?): Info {
        if (o == null) return Info(null, null, null, null, null, null, null, null, null)
        val bd = o.get("backdrop_path")
        val backdrop = when {
            bd != null && bd.isJsonArray && bd.asJsonArray.size() > 0 && bd.asJsonArray[0].isJsonPrimitive -> bd.asJsonArray[0].asString
            bd != null && bd.isJsonPrimitive -> bd.asString
            else -> null
        }
        return Info(o.str("plot") ?: o.str("description"), o.str("cast"), o.str("director"), o.str("genre"),
            (o.str("releasedate") ?: o.str("releaseDate") ?: o.str("release_date"))?.take(4),
            o.str("duration"), o.str("rating"), backdrop, o.str("movie_image") ?: o.str("cover"))
    }

    suspend fun vodInfo(id: String): Info {
        val body = fetch("get_vod_info", "&vod_id=${enc(id)}")
        return withContext(Dispatchers.Default) {
            val o = JsonParser.parseString(body).takeIf { it.isJsonObject }?.asJsonObject
            info(o?.get("info")?.takeIf { it.isJsonObject }?.asJsonObject)
        }
    }

    suspend fun seriesInfo(id: String): Pair<Info, List<Media>> {
        val body = fetch("get_series_info", "&series_id=${enc(id)}")
        return withContext(Dispatchers.Default) {
            val root = JsonParser.parseString(body)
            val o = root.takeIf { it.isJsonObject }?.asJsonObject
            Pair(info(o?.get("info")?.takeIf { it.isJsonObject }?.asJsonObject), parseEpisodes(root))
        }
    }

    private fun parseEpisodes(root: JsonElement): List<Media> {
        val eps = root.takeIf { it.isJsonObject }?.asJsonObject?.get("episodes")
        if (eps == null || !eps.isJsonObject) return emptyList()
        val out = mutableListOf<Triple<Int, Int, Media>>()
        for ((season, arr) in eps.asJsonObject.entrySet()) {
            if (!arr.isJsonArray) continue
            for (e in arr.asJsonArray) {
                val o = e.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val id = o.str("id") ?: continue
                val ext = o.str("container_extension") ?: "mp4"
                val n = o.str("episode_num")?.toIntOrNull() ?: 0
                val s = season.toIntOrNull() ?: 0
                out.add(Triple(s, n, Media("ep_$id", "S$s E$n · ${o.str("title") ?: ""}", null, Kind.MOVIE,
                    "$base/series/${Store.user}/${Store.pass}/$id.$ext")))
            }
        }
        return out.sortedWith(compareBy({ it.first }, { it.second })).map { it.third }
    }

    suspend fun epg(streamId: String): List<Epg> {
        val body = fetch("get_short_epg", "&stream_id=${enc(streamId)}&limit=3", 120_000L)
        return withContext(Dispatchers.Default) {
            val l = JsonParser.parseString(body).takeIf { it.isJsonObject }?.asJsonObject?.get("epg_listings")
            if (l == null || !l.isJsonArray) return@withContext emptyList<Epg>()
            l.asJsonArray.mapNotNull { el ->
                val o = el.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val raw = o.str("title") ?: return@mapNotNull null
                val t = try { String(Base64.decode(raw, Base64.DEFAULT), Charsets.UTF_8) } catch (e: Exception) { raw }
                val st = o.str("start_timestamp")?.toLongOrNull(); val en = o.str("stop_timestamp")?.toLongOrNull()
                if (st == null || en == null) null else Epg(t, st * 1000, en * 1000)
            }
        }
    }
}

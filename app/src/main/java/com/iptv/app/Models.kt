package com.iptv.app

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

enum class Kind { LIVE, MOVIE, SERIES, ACTION }

data class Media(val id: String, val title: String, val image: String?, val kind: Kind, val url: String? = null, val info: String? = null, val added: Long = 0, val group: String? = null, val alts: List<String>? = null)
data class Cat(val category_id: String?, val category_name: String?)
data class Item(val name: String?, val stream_id: String?, val series_id: String?, val stream_icon: String?,
                val cover: String?, val container_extension: String?, val rating: String?, val added: String?, val last_modified: String?, val category_id: String?)
data class Info(val plot: String?, val cast: String?, val director: String?, val genre: String?, val year: String?,
                val duration: String?, val rating: String?, val backdrop: String?, val poster: String?)
data class Epg(val title: String, val start: Long, val end: Long)
data class Playlist(val name: String, val url: String)

object Session { var list: List<Media> = emptyList(); var index = 0 }

class App : Application() {
    override fun onCreate() {
        super.onCreate(); Store.init(this); Repo.dir = cacheDir
        // migrate old single M3U fields into the playlist list
        if (Store.m3u.isNotBlank()) { Store.addPlaylist("M3U", Store.m3u); Store.m3u = "" }
        Store.extra.lines().forEach { l ->
            val p = l.split("|", limit = 2)
            if (p.size == 2 && p[1].trim().startsWith("http")) Store.addPlaylist(p[0].trim(), p[1].trim())
            else if (l.trim().startsWith("http")) Store.addPlaylist("", l.trim())
        }
        Store.extra = ""
        if (!Store.seeded) {
            if (Store.playlists().isEmpty()) Store.addPlaylist("🌍 قنوات العالم المفتوحة", "https://iptv-org.github.io/iptv/index.m3u")
            Store.seeded = true
        }
    }
}

object Store {
    private lateinit var p: SharedPreferences
    private val gson = Gson()
    private var favKeys: Set<String>? = null
    fun init(c: Context) { p = c.getSharedPreferences("iptv", Context.MODE_PRIVATE) }

    private fun s(k: String) = p.getString(k, "") ?: ""
    private fun put(k: String, v: String) = p.edit().putString(k, v).apply()
    var server: String get() = s("server"); set(v) = put("server", v)
    var user: String get() = s("user"); set(v) = put("user", v)
    var pass: String get() = s("pass"); set(v) = put("pass", v)
    var m3u: String get() = s("m3u"); set(v) = put("m3u", v)
    var extra: String get() = s("extra"); set(v) = put("extra", v)
    var seeded: Boolean get() = p.getBoolean("seeded", false); set(v) { p.edit().putBoolean("seeded", v).apply() }
    var quality: Int get() = p.getInt("quality", 0); set(v) { p.edit().putInt("quality", v).apply() }
    var audio: Int get() = p.getInt("audio", 0); set(v) { p.edit().putInt("audio", v).apply() }
    var cfgVersion: Int get() = p.getInt("cfg", 0); set(v) { p.edit().putInt("cfg", v).apply() }

    fun audioLangs(): Array<String> = when (audio) {
        0 -> arrayOf("ary", "ar", "fr", "en")
        1 -> arrayOf("ar", "ary", "fr", "en")
        2 -> arrayOf("fr", "en", "ar")
        else -> arrayOf("en", "fr", "ar")
    }

    fun list(key: String): MutableList<Media> = try {
        gson.fromJson<MutableList<Media>>(s(key).ifEmpty { "[]" }, object : TypeToken<MutableList<Media>>() {}.type) ?: mutableListOf()
    } catch (e: Exception) { mutableListOf() }

    private fun save(key: String, l: List<Media>) = put(key, gson.toJson(l))
    private fun key(m: Media) = "${m.kind}:${m.id}"

    fun isFav(m: Media): Boolean {
        val set = favKeys ?: list("fav").map { key(it) }.toSet().also { favKeys = it }
        return key(m) in set
    }
    fun toggleFav(m: Media): Boolean {
        val l = list("fav"); val ex = l.firstOrNull { key(it) == key(m) }
        if (ex != null) l.remove(ex) else l.add(0, m)
        save("fav", l); favKeys = null
        return ex == null
    }
    fun addRecent(m: Media) {
        if (m.kind != Kind.LIVE && m.kind != Kind.MOVIE) return
        val l = list("recent"); l.removeAll { key(it) == key(m) }; l.add(0, m)
        save("recent", l.take(20))
    }
    fun addDownload(m: Media) { val l = list("dl"); l.removeAll { it.id == m.id }; l.add(0, m); save("dl", l) }
    fun removeDownload(id: String) { val l = list("dl"); l.removeAll { it.id == id }; save("dl", l) }
    fun dlId(id: String): Long = p.getLong("dl_$id", -1L)
    fun setDlId(id: String, v: Long) { p.edit().putLong("dl_$id", v).apply() }
    fun playlists(): MutableList<Playlist> = try {
        gson.fromJson<MutableList<Playlist>>(s("playlists").ifEmpty { "[]" }, object : TypeToken<MutableList<Playlist>>() {}.type) ?: mutableListOf()
    } catch (e: Exception) { mutableListOf() }
    private fun savePlaylists(l: List<Playlist>) = put("playlists", gson.toJson(l))
    fun addPlaylist(name: String, url: String) {
        val l = playlists()
        if (l.none { it.url == url }) { l.add(Playlist(name.ifBlank { url.substringAfter("://").substringBefore("/") }, url)); savePlaylists(l) }
    }
    fun removePlaylist(url: String) { val l = playlists(); l.removeAll { it.url == url }; savePlaylists(l) }
    fun position(id: String): Long = p.getLong("pos_$id", 0L)
    fun setPosition(id: String, v: Long) { p.edit().putLong("pos_$id", v).apply() }
}

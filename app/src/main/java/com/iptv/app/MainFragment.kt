package com.iptv.app

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.leanback.app.BackgroundManager
import androidx.leanback.app.BrowseSupportFragment
import androidx.leanback.app.RowsSupportFragment
import androidx.leanback.widget.*
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import kotlinx.coroutines.launch

class SectionFragment : RowsSupportFragment() {
    private val rows = ArrayObjectAdapter(ListRowPresenter())
    private val type get() = requireArguments().getInt("t")
    private var loaded = false
    private var sub = false
    private var bm: BackgroundManager? = null
    private var bgUrl: String? = null
    private val h = Handler(Looper.getMainLooper())

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        adapter = rows
        onItemViewClickedListener = OnItemViewClickedListener { _, item, _, row -> onClick(item, row as? ListRow) }
        onItemViewSelectedListener = OnItemViewSelectedListener { _, item, _, _ -> scheduleBg((item as? Media)?.image) }
    }

    override fun onViewCreated(view: View, s: Bundle?) {
        super.onViewCreated(view, s)
        if (loaded) return
        loaded = true
        when (type) {
            1 -> loadCats(Kind.LIVE)
            2 -> loadCats(Kind.MOVIE)
            3 -> loadCats(Kind.SERIES)
            6 -> loadFreeCatalog()
            5 -> {}
            7 -> loadSport()
        }
    }

    override fun onResume() {
        super.onResume()
        if (type == 0) loadHome() else if (type == 4) loadDownloads() else if (type == 5) loadSettings()
    }

    override fun onDestroyView() { h.removeCallbacksAndMessages(null); super.onDestroyView() }

    // Netflix-style: background follows the focused poster
    private fun scheduleBg(url: String?) {
        if (url == bgUrl) return
        bgUrl = url; h.removeCallbacksAndMessages(null)
        h.postDelayed({ applyBg(url) }, 300)
    }

    private fun applyBg(url: String?) { (activity as? MainActivity)?.setBackdrop(url) }

    private fun act(id: String, t: String) = Media(id, t, null, Kind.ACTION)

    private fun row(t: String, l: List<Media>): ListRow {
        val a = ArrayObjectAdapter(CardPresenter()); a.addAll(0, l)
        return ListRow(HeaderItem(t), a)
    }

    private fun loadSettings() {
        rows.clear()
        rows.add(row("⚙ الإعدادات", listOf(act("addm3u", "➕ إضافة رابط M3U"), act("settings", "🎚 الجودة ولغة الصوت"), act("refresh", "🔄 تحديث القوائم"))))
        val pls = Store.playlists()
        if (pls.isNotEmpty()) rows.add(row("📎 روابطي (كليكي على رابط باش تحيدو)", pls.map { Media("pl|${it.url}", it.name, null, Kind.ACTION) }))
    }

    private fun loadLocal(kind: Kind) {
        lifecycleScope.launch {
            val c = try { Library.playlists() } catch (e: Exception) { null }
            val items = (if (kind == Kind.MOVIE) c?.movies else c?.series) ?: emptyList()
            if (items.isNotEmpty()) {
                rows.add(row("🆕 آخر ما زدتي", items.takeLast(20).reversed()))
                items.groupBy { it.group ?: "Other" }.toList().sortedBy { prio(it.first) }.forEach { (g, l) -> rows.add(row(g, l.take(300))) }
            } else if (Store.server.isBlank()) {
                rows.add(row("زيد رابط M3U (فيه أفلام/مسلسلات)", listOf(act("addm3u", "➕ إضافة رابط M3U"))))
            }
        }
    }

    private fun addDialog() {
        val ctx = requireContext()
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 0) }
        val name = EditText(ctx).apply { hint = "الاسم (اختياري)"; isSingleLine = true }
        val url = EditText(ctx).apply { hint = "https://.../list.m3u"; isSingleLine = true; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI }
        col.addView(name); col.addView(url)
        AlertDialog.Builder(ctx).setTitle("➕ إضافة رابط M3U").setView(col)
            .setPositiveButton("إضافة") { _, _ ->
                val u = url.text.toString().trim()
                if (u.startsWith("http")) { Store.addPlaylist(name.text.toString().trim(), u); afterChange() }
                else Toast.makeText(ctx, "الرابط خاصو يبدا بـ http", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun removeDialog(url: String, name: String) {
        AlertDialog.Builder(requireContext()).setTitle(name).setMessage("تحيد هاد الرابط؟ غير القنوات والأفلام ديالو اللي غيتحيدو.")
            .setPositiveButton("حيّد") { _, _ -> Store.removePlaylist(url); afterChange() }.setNegativeButton("إلغاء", null).show()
    }

    private fun afterChange() {
        Store.cfgVersion++; Library.invalidate()
        Toast.makeText(requireContext(), "تزاد ✔ — القنوات فـ 📺 مباشر والأفلام والمسلسلات فأقسامهم", Toast.LENGTH_LONG).show()
        if (type == 5) loadSettings()
    }

    fun back(): Boolean { if (type == 6 && sub) { loadFreeCatalog(); return true }; return false }

    private fun loadSport() {
        lifecycleScope.launch {
            val ms = try { Repo.matchesToday() } catch (e: Exception) { emptyList() }
            rows.add(row("📅 مباريات اليوم", if (ms.isEmpty()) listOf(act("none", "ما لقيتش مباريات (تأكد من الإنترنت)")) else ms))
            val ch = try { Library.liveAll().filter { isSportMedia(it) } } catch (e: Exception) { emptyList() }
            if (ch.isEmpty()) rows.add(row("📺 قنوات رياضية", listOf(act("addm3u", "➕ زيد رابط M3U فيه قنوات رياضية"))))
            else {
                var rest = ch
                for ((n, kws) in BRANDS) {
                    val l = rest.filter { brandMatch(it, kws) }
                    if (l.isNotEmpty()) { rows.add(row("📺 $n — ${l.size}", l.sortedBy { Library.qualityOf(it.title) }.take(200))); rest = rest.filter { !brandMatch(it, kws) } }
                }
                if (rest.isNotEmpty()) rows.add(row("📺 قنوات رياضية أخرى — ${rest.size}", rest.sortedBy { Library.qualityOf(it.title) }.take(300)))
            }
        }
    }

    private fun loadHome() {
        rows.clear()
        val rec = Store.list("recent"); val fav = Store.list("fav")
        if (rec.isNotEmpty()) rows.add(row("▶ متابعة المشاهدة", rec))
        if (fav.isNotEmpty()) rows.add(row("★ قائمتي / المفضلة", fav))
        if (rows.size() == 0) rows.add(row("مرحباً — ابدأ من هنا", listOf(act("settings", "⚙ إعدادات السيرفر"))))
    }

    private fun loadDownloads() {
        rows.clear()
        val ctx = requireContext()
        val l = Store.list("dl").map { it.copy(info = Downloads.status(ctx, it)) }
        rows.add(row("📥 تحميلاتي (كتخدم بلا إنترنت)",
            if (l.isEmpty()) listOf(act("none", "ما كاين حتى تحميل — حمّل فيلم من صفحة التفاصيل")) else l))
    }

    // ---- Channel quality sections: 4K / Full HD / HD / SD, each in its own row ----
    private fun quality(t: String): Int {
        val s = t.lowercase()
        return when {
            Regex("4k|uhd|2160").containsMatchIn(s) -> 0
            Regex("1080|fhd|full ?hd").containsMatchIn(s) -> 1
            Regex("720|hd").containsMatchIn(s) -> 2
            Regex("480|576|360|240|\\bsd\\b").containsMatchIn(s) -> 3
            else -> 4
        }
    }

    private fun addQualityRows(all: List<Media>, at: Int = 0) {
        val names = listOf("🔷 4K Ultra HD", "🟦 Full HD (1080p)", "🟩 HD (720p)", "🟨 SD (جودة عادية)")
        val by = all.groupBy { quality(it.title) }
        var pos = at
        for (q in 0..3) {
            val l = by[q]?.sortedBy { it.title }?.take(300) ?: continue
            rows.add(pos++, row("${names[q]} — ${by[q]!!.size} قناة", l))
        }
    }

    // Drama-Live-like ordering: Moroccan / Ramadan / Arabic / Turkish / Gulf / Egyptian / Syrian / Korean / kids first
    private fun prio(n: String): Int {
        val s = n.lowercase()
        val keys = listOf(listOf("maroc", "moroc", "مغرب", "|ma|"), listOf("رمضان", "ramadan"), listOf("arab", "عرب"),
            listOf("turk", "ترك"), listOf("gulf", "khalij", "خليج"), listOf("egypt", "مصر"), listOf("syri", "سوري"),
            listOf("korea", "كوري"), listOf("anim", "cartoon", "كرتون", "أنمي", "انمي", "kids", "أطفال"))
        keys.forEachIndexed { i, k -> if (k.any { s.contains(it) }) return i }
        return keys.size
    }

    // ---- Free public channels (iptv-org playlists, fetched live) ----
    private val countries = listOf("ma" to "المغرب", "dz" to "الجزائر", "tn" to "تونس", "eg" to "مصر", "ly" to "ليبيا", "mr" to "موريتانيا",
        "sa" to "السعودية", "ae" to "الإمارات", "qa" to "قطر", "kw" to "الكويت", "bh" to "البحرين", "om" to "عمان", "ye" to "اليمن",
        "iq" to "العراق", "sy" to "سوريا", "lb" to "لبنان", "jo" to "الأردن", "ps" to "فلسطين", "sd" to "السودان",
        "fr" to "فرنسا", "be" to "بلجيكا", "es" to "إسبانيا", "pt" to "البرتغال", "it" to "إيطاليا", "de" to "ألمانيا",
        "nl" to "هولندا", "uk" to "بريطانيا", "us" to "أمريكا", "ca" to "كندا", "tr" to "تركيا", "br" to "البرازيل")
    private val categories = listOf("news" to "أخبار", "sports" to "رياضة", "movies" to "أفلام", "series" to "مسلسلات", "entertainment" to "ترفيه",
        "kids" to "أطفال", "animation" to "رسوم متحركة", "music" to "موسيقى", "documentary" to "وثائقي", "religious" to "ديني",
        "comedy" to "كوميديا", "family" to "عائلي", "education" to "تعليم", "culture" to "ثقافة", "lifestyle" to "نمط حياة",
        "cooking" to "طبخ", "travel" to "سفر", "science" to "علوم", "business" to "اقتصاد", "weather" to "طقس",
        "classic" to "كلاسيك", "general" to "عام", "public" to "عمومية", "relax" to "استرخاء", "outdoor" to "طبيعة")
    private val languages = listOf("ara" to "العربية", "fra" to "Français", "eng" to "English", "spa" to "Español", "por" to "Português",
        "deu" to "Deutsch", "ita" to "Italiano", "tur" to "Türkçe", "nld" to "Nederlands", "rus" to "Русский")
    private val iptvBase = "https://iptv-org.github.io/iptv"

    private fun flag(cc: String): String {
        val c = if (cc == "uk") "gb" else cc
        return c.uppercase().map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
    }
    private fun srcUrl(url: String, name: String) = Media("src|$url|$name", name, null, Kind.ACTION)
    private fun src(path: String, name: String) = srcUrl("$iptvBase/$path.m3u", name)

    private fun loadFreeCatalog() {
        rows.clear(); sub = false
        val mine = Store.extra.lines().map { it.trim() }.mapNotNull { l ->
            val p = l.split("|", limit = 2)
            when {
                p.size == 2 && p[1].trim().startsWith("http") -> srcUrl(p[1].trim(), p[0].trim().ifBlank { "لائحتي" })
                l.startsWith("http") -> srcUrl(l, l.substringAfter("://").substringBefore("/"))
                else -> null
            }
        }
        if (mine.isNotEmpty()) rows.add(row("📎 لوائحي (زدتها من الإعدادات)", mine))
        rows.add(row("🎬 أفلام (قانونية ومجانية)", listOf(Media("ia|catalog", "🎞 أفلام كلاسيكية ملك عام", null, Kind.ACTION))))
        rows.add(row("⭐ ابدا من هنا (قنوات مفتوحة بالمجان)", listOf(src("countries/ma", "🇲🇦 المغرب"), src("languages/ara", "🗣 كل القنوات العربية"), src("index", "🌐 كل القنوات (لائحة كبيرة)"))))
        rows.add(row("🌍 حسب الدولة", countries.map { src("countries/${it.first}", "${flag(it.first)} ${it.second}") }))
        rows.add(row("🗂 حسب النوع", categories.map { src("categories/${it.first}", it.second) }))
        rows.add(row("🗣 حسب اللغة", languages.map { src("languages/${it.first}", it.second) }))
        rows.add(row("🧭 حسب المنطقة", listOf(src("regions/arab", "العالم العربي"), src("regions/mena", "الشرق الأوسط وشمال إفريقيا"))))
    }

    private fun loadFreeMovies() {
        rows.clear(); sub = true
        rows.add(row("🎞 أفلام ومسلسلات قديمة مجانية (Internet Archive)", listOf(act("back", "⬅ رجوع"))))
        lifecycleScope.launch {
            val cols = listOf("feature_films" to "🎬 أفلام طويلة", "classic_tv" to "📺 مسلسلات كلاسيكية",
                "SciFi_Horror" to "👽 خيال علمي ورعب", "film_noir" to "🕵 فيلم نوار", "silent_films" to "🎞 أفلام صامتة")
            for ((c, n) in cols) {
                try { val l = Repo.iaList(c); if (l.isNotEmpty()) rows.add(row(n, l)) } catch (e: Exception) { }
            }
            if (rows.size() == 1) rows.add(row("⚠ تعذر التحميل (تأكد من الإنترنت)", listOf(act("back", "⬅ رجوع"))))
        }
    }

    private fun loadFree(url: String, name: String) {
        rows.clear(); sub = true
        rows.add(row(name, listOf(act("back", "⬅ رجوع للائحة"), Media("addfree|$url|$name", "➕ أضف هاد اللائحة لمكتبتي", null, Kind.ACTION))))
        lifecycleScope.launch {
            try {
                val g = Repo.m3uGroups(url)
                if (g.isEmpty()) rows.add(row("اللائحة فارغة", listOf(act("back", "⬅ رجوع"))))
                else { for ((n, l) in g) rows.add(row(n, l.sortedBy { quality(it.title) })); addQualityRows(g.flatMap { it.second }, 1) }
            } catch (e: Exception) {
                rows.add(row("⚠ تعذر تحميل اللائحة (${e.message})", listOf(act("back", "⬅ رجوع"))))
            }
        }
    }

    private fun loadM3u() {
        lifecycleScope.launch {
            try {
                val g = Repo.m3uGroups()
                if (g.isEmpty()) rows.add(row("القائمة فارغة", listOf(act("settings", "⚙ الإعدادات"))))
                else { for ((n, l) in g) rows.add(row(n, l.sortedBy { quality(it.title) })); addQualityRows(g.flatMap { it.second }) }
            } catch (e: Exception) {
                rows.add(row("⚠ تعذر تحميل قائمة M3U (${e.message})", listOf(act("settings", "⚙ الإعدادات"), act("refresh", "🔄 إعادة المحاولة"))))
            }
        }
    }

    private fun loadCats(kind: Kind) {
        if (kind != Kind.LIVE) loadLocal(kind)
        if (Store.server.isBlank() || Store.user.isBlank()) return
        lifecycleScope.launch {
            try {
                val cats = Repo.categories(kind)
                if (cats.isEmpty()) { rows.add(row("لا توجد فئات — تحقق من الإعدادات", listOf(act("settings", "⚙ الإعدادات")))); return@launch }
                val acc = mutableListOf<Media>()
                for (c in (if (kind == Kind.LIVE) cats else cats.sortedBy { prio(it.category_name ?: "") })) {
                    val id = c.category_id ?: continue
                    val items = try { Repo.items(kind, id) } catch (e: Exception) { continue }
                    if (items.isNotEmpty()) { rows.add(row(c.category_name ?: "", if (kind == Kind.LIVE) items.sortedBy { quality(it.title) } else items)); acc.addAll(items) }
                }
                if (kind == Kind.LIVE) addQualityRows(acc)
                if (kind != Kind.LIVE && acc.size > 20) {
                    val top = acc.filter { (it.info?.toDoubleOrNull() ?: 0.0) > 0 }.sortedByDescending { it.info!!.toDouble() }.take(20)
                    val recent = if (acc.any { it.added > 0 }) acc.sortedByDescending { it.added }.take(20) else emptyList()
                    if (top.isNotEmpty()) rows.add(0, row("🔥 الأكثر تقييماً", top))
                    if (recent.isNotEmpty()) rows.add(0, row("🆕 أُضيف حديثاً", recent))
                }
            } catch (e: Exception) {
                rows.clear()
                rows.add(row("⚠ تعذر التحميل (${e.message})", listOf(act("settings", "⚙ الإعدادات"), act("refresh", "🔄 إعادة المحاولة"))))
            }
        }
    }

    private fun onClick(item: Any?, row: ListRow?) {
        val m = item as? Media ?: return
        if (m.kind == Kind.ACTION) {
            when (m.id) {
                "settings" -> startActivity(Intent(requireContext(), SettingsActivity::class.java))
                "refresh" -> { Repo.clearCache(); (activity as? MainActivity)?.reload() }
                "back" -> loadFreeCatalog()
                "addm3u" -> addDialog()
                else -> when {
                    m.id.startsWith("src|") -> { val p = m.id.split("|"); loadFree(p[1], p[2]) }
                    m.id == "ia|catalog" -> loadFreeMovies()
                    m.id.startsWith("addfree|") -> { val p = m.id.split("|"); Store.addPlaylist(p[2], p[1]); afterChange() }
                    m.id.startsWith("pl|") -> removeDialog(m.id.removePrefix("pl|"), m.title)
                    m.id.startsWith("m_") -> Toast.makeText(requireContext(), "القنوات الرياضية فالصف لتحت ⬇", Toast.LENGTH_SHORT).show()
                }
            }
            return
        }
        if (type == 4) { downloadDialog(m); return }
        val siblings = row?.adapter?.let { a -> (0 until a.size()).mapNotNull { a.get(it) as? Media } } ?: listOf(m)
        Nav.open(requireActivity(), m, siblings, direct = row?.headerItem?.name?.startsWith("▶") == true)
    }

    private fun downloadDialog(m: Media) {
        val ctx = requireContext()
        val ready = Downloads.ready(ctx, m)
        val opts = if (ready) arrayOf("▶ تشغيل", "🗑 حذف") else arrayOf("🗑 إلغاء وحذف")
        AlertDialog.Builder(ctx).setTitle(m.title).setItems(opts) { _, i ->
            if (ready && i == 0) Nav.play(ctx, listOf(m), 0) else { Downloads.delete(ctx, m); loadDownloads() }
        }.show()
    }
}

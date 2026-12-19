package com.iptv.app

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import kotlinx.coroutines.launch

/** Drama-Live-style movies/series: category tiles -> poster grid. Only real VOD (movies/series), never live channels. */
class VodFragment : Fragment() {
    companion object { fun of(k: Kind) = VodFragment().apply { arguments = Bundle().apply { putString("k", k.name) } } }

    private var kind = Kind.MOVIE
    private var all: List<Media> = emptyList()
    private var inCat = false
    private lateinit var head: TextView
    private val ad = Ad()
    private var dp = 1f
    private fun px(v: Int) = (v * dp).toInt()

    private fun freeCols() = if (kind == Kind.MOVIE)
        listOf("feature_films" to "🎞 أفلام كلاسيكية (مجانية)", "SciFi_Horror" to "👽 خيال علمي ورعب (مجانية)",
            "film_noir" to "🕵 فيلم نوار (مجانية)", "silent_films" to "🎞 أفلام صامتة (مجانية)")
    else listOf("classic_tv" to "📺 مسلسلات كلاسيكية (مجانية)")

    fun back(): Boolean { if (!inCat) return false; showCats(); return true }

    override fun onCreateView(i: LayoutInflater, c: ViewGroup?, s: Bundle?): View {
        kind = Kind.valueOf(requireArguments().getString("k")!!)
        val ctx = requireContext(); dp = ctx.resources.displayMetrics.density
        val root = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        head = TextView(ctx).apply { setTextColor(Color.WHITE); textSize = 18f; setPadding(px(24), px(10), px(24), px(6)) }
        root.addView(head, LinearLayout.LayoutParams(-1, -2))
        val spans = maxOf(2, ctx.resources.displayMetrics.widthPixels / px(190))
        val grid = RecyclerView(ctx).apply {
            layoutManager = GridLayoutManager(ctx, spans); adapter = ad
            clipToPadding = false; setPadding(px(12), px(8), px(12), px(24))
        }
        root.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        return root
    }

    override fun onViewCreated(view: View, s: Bundle?) {
        super.onViewCreated(view, s)
        head.text = "جاري التحميل…"
        viewLifecycleOwner.lifecycleScope.launch {
            val c = try { Library.playlists() } catch (e: Exception) { null }
            all = (if (kind == Kind.MOVIE) c?.movies else c?.series) ?: emptyList()
            showCats()
        }
    }

    private fun showCats() {
        inCat = false
        val label = if (kind == Kind.MOVIE) "🎬 أفلام" else "📚 مسلسلات"
        head.text = if (all.isEmpty())
            "$label — الروابط ديالك ما فيها حتى ${if (kind == Kind.MOVIE) "فيلم" else "مسلسل"}.\nللأحدث زيد رابط M3U فيه ${if (kind == Kind.MOVIE) "أفلام" else "مسلسلات"} (⚙ الإعدادات). تحت: محتوى مجاني وقانوني."
        else "$label (${all.size})"
        val tiles = ArrayList<Media>()
        val rec = Store.list("recent").filter { it.kind == kind && !it.id.startsWith("ep_") }
        if (rec.isNotEmpty()) tiles.add(Media("cat|recent", "⭐ الأكثر مشاهدة (${rec.size})", rec.first().image, Kind.ACTION))
        if (all.isNotEmpty()) tiles.add(Media("cat|new", "🆕 آخر ما تزاد", all.last().image, Kind.ACTION))
        all.groupBy { it.group ?: "Other" }.toList().sortedBy { Library.prio(it.first) }.forEach { (g, l) ->
            tiles.add(Media("cat|g:$g", "$g (${l.size})", l.firstOrNull { !it.image.isNullOrBlank() }?.image, Kind.ACTION))
        }
        freeCols().forEach { (c, n) -> tiles.add(Media("cat|ia:$c", n, null, Kind.ACTION)) }
        ad.submit(tiles)
    }

    private fun openCat(key: String, name: String) {
        inCat = true
        head.text = "⬅ رجوع — $name"
        if (key.startsWith("ia:")) {
            ad.submit(emptyList())
            viewLifecycleOwner.lifecycleScope.launch {
                val l = try { Repo.iaList(key.removePrefix("ia:")) } catch (e: Exception) { emptyList() }
                if (l.isEmpty()) head.text = "⬅ رجوع — $name\nما لقيت والو (تأكد من الإنترنت)"
                ad.submit(l)
            }
            return
        }
        val l = when {
            key == "recent" -> Store.list("recent").filter { it.kind == kind && !it.id.startsWith("ep_") }
            key == "new" -> all.takeLast(80).reversed()
            else -> all.filter { (it.group ?: "Other") == key.removePrefix("g:") }
        }
        ad.submit(l)
    }

    private fun cardBg(focused: Boolean) = GradientDrawable().apply {
        cornerRadius = px(14).toFloat(); setColor(0xCC0B3D4D.toInt())
        setStroke(px(if (focused) 3 else 1), if (focused) 0xFFFFC107.toInt() else 0x33FFFFFF)
    }

    private class VH2(v: View, val img: ImageView, val name: TextView) : RecyclerView.ViewHolder(v)

    private inner class Ad : RecyclerView.Adapter<VH2>() {
        private var items: List<Media> = emptyList()
        fun submit(l: List<Media>) { items = l; notifyDataSetChanged() }
        override fun getItemCount() = items.size

        override fun onCreateViewHolder(p: ViewGroup, t: Int): VH2 {
            val ctx = p.context
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL; isFocusable = true; isClickable = true
                layoutParams = RecyclerView.LayoutParams(-1, px(250)).apply { setMargins(px(6), px(6), px(6), px(6)) }
                background = cardBg(false)
            }
            val img = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setPadding(px(8), px(8), px(8), px(2)) }
            card.addView(img, LinearLayout.LayoutParams(-1, 0, 1f))
            val name = TextView(ctx).apply {
                setTextColor(Color.WHITE); textSize = 13f; gravity = Gravity.CENTER; maxLines = 2; minLines = 2
                ellipsize = TextUtils.TruncateAt.END; setPadding(px(6), px(2), px(6), px(8))
            }
            card.addView(name, LinearLayout.LayoutParams(-1, -2))
            card.setOnFocusChangeListener { v, f ->
                v.background = cardBg(f); v.animate().scaleX(if (f) 1.06f else 1f).scaleY(if (f) 1.06f else 1f).setDuration(100).start()
            }
            return VH2(card, img, name)
        }

        override fun onBindViewHolder(h: VH2, i: Int) {
            val m = items[i]
            h.name.text = m.title
            if (m.image.isNullOrBlank()) { Glide.with(h.img).clear(h.img); h.img.setImageDrawable(null) }
            else Glide.with(h.img).load(m.image).into(h.img)
            h.itemView.setOnClickListener {
                if (m.kind == Kind.ACTION) openCat(m.id.removePrefix("cat|"), m.title) else Nav.open(requireActivity(), m, listOf(m))
            }
        }
    }
}

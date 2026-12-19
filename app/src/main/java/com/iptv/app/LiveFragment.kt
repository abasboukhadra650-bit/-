package com.iptv.app

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import kotlinx.coroutines.launch

/** Drama-Live-style live TV: category/quality chips on top + grid of square channel cards. */
class LiveFragment : Fragment() {
    companion object { fun of(mode: String) = LiveFragment().apply { arguments = Bundle().apply { putString("mode", mode) } } }
    private var all: List<Media> = emptyList()
    private lateinit var grid: RecyclerView
    private lateinit var chips: LinearLayout
    private lateinit var status: TextView
    private val chipViews = LinkedHashMap<String, TextView>()
    private var sel = "all"
    private val ad = GridAdapter()
    private var dp = 1f
    private fun px(v: Int) = (v * dp).toInt()

    override fun onCreateView(i: LayoutInflater, c: ViewGroup?, s: Bundle?): View {
        val ctx = requireContext(); dp = ctx.resources.displayMetrics.density
        val root = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val sv = HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false }
        chips = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; setPadding(px(16), px(6), px(16), px(6)) }
        sv.addView(chips)
        root.addView(sv, LinearLayout.LayoutParams(-1, -2))
        status = TextView(ctx).apply { setTextColor(Color.WHITE); textSize = 18f; setPadding(px(24), px(24), px(24), px(8)) }
        root.addView(status, LinearLayout.LayoutParams(-2, -2))
        val spans = maxOf(3, ctx.resources.displayMetrics.widthPixels / px(170))
        grid = RecyclerView(ctx).apply {
            layoutManager = GridLayoutManager(ctx, spans); adapter = ad
            clipToPadding = false; setPadding(px(12), px(8), px(12), px(24))
        }
        root.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        return root
    }

    override fun onViewCreated(view: View, s: Bundle?) {
        super.onViewCreated(view, s)
        status.text = "جاري تحميل القنوات…"
        viewLifecycleOwner.lifecycleScope.launch {
            all = try { if (arguments?.getString("mode") == "radio") Library.radioAll() else Library.liveAll() } catch (e: Exception) { emptyList() }
            if (all.isEmpty()) status.text = "ما كاين حتى قناة.\nزيد رابط M3U من ⚙ الإعدادات." else status.visibility = View.GONE
            buildChips(); select("all")
        }
    }

    fun back(): Boolean { if (sel != "all") { select("all"); return true }; return false }

    private fun pill(c: Int) = GradientDrawable().apply { cornerRadius = px(20).toFloat(); setColor(c) }

    private fun buildChips() {
        chips.removeAllViews(); chipViews.clear()
        fun add(key: String, label: String) {
            val t = TextView(requireContext()).apply {
                text = label; textSize = 16f; setTextColor(Color.WHITE); setPadding(px(16), px(8), px(16), px(8))
                isFocusable = true; isClickable = true
                setOnClickListener { select(key) }
                setOnFocusChangeListener { v, f -> v.animate().scaleX(if (f) 1.1f else 1f).scaleY(if (f) 1.1f else 1f).setDuration(100).start() }
            }
            chipViews[key] = t
            chips.addView(t, LinearLayout.LayoutParams(-2, -2).apply { setMargins(px(4), 0, px(4), 0) })
        }
        add("all", "الكل (${all.size})"); add("fav", "⭐ المفضلة")
        val qn = listOf("🔷 4K", "🟦 FHD", "🟩 HD", "🟨 SD")
        for (q in 0..3) { val n = all.count { Library.qualityOf(it.title) == q }; if (n > 0) add("q$q", "${qn[q]} ($n)") }
        BRANDS.forEach { (n, kws) -> val c = all.count { brandMatch(it, kws) }; if (c > 0) add("b:$n", "🏷 $n ($c)") }
        all.groupBy { it.group ?: "Other" }.toList().sortedBy { Library.prio(it.first) }.forEach { (g, l) -> add("g:$g", "$g (${l.size})") }
    }

    private fun select(key: String) {
        sel = key
        chipViews.forEach { (k, v) -> v.background = pill(if (k == key) 0xFF1E88E5.toInt() else 0x33FFFFFF) }
        val l = when {
            key == "all" -> all
            key == "fav" -> Store.list("fav").filter { it.kind == Kind.LIVE }
            key.startsWith("q") && key.length == 2 -> all.filter { Library.qualityOf(it.title) == key[1] - '0' }
            key.startsWith("b:") -> { val kws = BRANDS.firstOrNull { it.first == key.removePrefix("b:") }?.second ?: emptyList(); all.filter { brandMatch(it, kws) } }
            else -> all.filter { (it.group ?: "Other") == key.removePrefix("g:") }
        }
        ad.submit(if (key.startsWith("g:") || key.startsWith("b:")) l.sortedBy { Library.qualityOf(it.title) } else l)
    }

    private fun cardBg(focused: Boolean) = GradientDrawable().apply {
        cornerRadius = px(14).toFloat(); setColor(0xCC0B3D4D.toInt())
        setStroke(px(if (focused) 3 else 1), if (focused) 0xFFFFC107.toInt() else 0x33FFFFFF)
    }

    private class VH(v: View, val img: ImageView, val name: TextView) : RecyclerView.ViewHolder(v)

    private inner class GridAdapter : RecyclerView.Adapter<VH>() {
        private var items: List<Media> = emptyList()
        fun submit(l: List<Media>) { items = l; notifyDataSetChanged() }
        override fun getItemCount() = items.size

        override fun onCreateViewHolder(p: ViewGroup, t: Int): VH {
            val ctx = p.context
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL; isFocusable = true; isClickable = true
                layoutParams = RecyclerView.LayoutParams(-1, px(150)).apply { setMargins(px(6), px(6), px(6), px(6)) }
                background = cardBg(false)
            }
            val img = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER; setPadding(px(14), px(12), px(14), px(4)) }
            card.addView(img, LinearLayout.LayoutParams(-1, 0, 1f))
            val name = TextView(ctx).apply {
                setTextColor(Color.WHITE); textSize = 13f; gravity = Gravity.CENTER; maxLines = 2; minLines = 2
                ellipsize = TextUtils.TruncateAt.END; setPadding(px(6), px(2), px(6), px(8))
            }
            card.addView(name, LinearLayout.LayoutParams(-1, -2))
            card.setOnFocusChangeListener { v, f ->
                v.background = cardBg(f); v.animate().scaleX(if (f) 1.07f else 1f).scaleY(if (f) 1.07f else 1f).setDuration(100).start()
            }
            return VH(card, img, name)
        }

        override fun onBindViewHolder(h: VH, i: Int) {
            val m = items[i]
            h.name.text = (if (Store.isFav(m)) "★ " else "") + m.title
            if (m.image.isNullOrBlank()) { Glide.with(h.img).clear(h.img); h.img.setImageDrawable(null) }
            else Glide.with(h.img).load(m.image).into(h.img)
            h.itemView.setOnClickListener { Nav.open(requireActivity(), m, items) }
        }
    }
}

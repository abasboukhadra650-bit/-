package com.iptv.app

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.google.gson.Gson
import kotlinx.coroutines.launch

class DetailsActivity : FragmentActivity() {
    private lateinit var m: Media

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        m = Gson().fromJson(intent.getStringExtra("m"), Media::class.java)
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        val bg = 0xFF062C36.toInt()

        val root = FrameLayout(this).apply { setBackgroundColor(bg) }
        val backdrop = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; alpha = 0.55f }
        root.addView(backdrop, FrameLayout.LayoutParams(-1, -1))
        root.addView(View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(bg, 0xDD062C36.toInt(), 0x22062C36))
        }, FrameLayout.LayoutParams(-1, -1))

        val content = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(px(48), px(32), px(48), px(24)) }
        val poster = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(0xFF2A2A2A.toInt()) }
        content.addView(poster, LinearLayout.LayoutParams(px(180), px(270)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(32), 0, 0, 0) }
        content.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        root.addView(content, FrameLayout.LayoutParams(-1, -1))

        fun tv(t: String, sp: Float, color: Int = Color.WHITE, bold: Boolean = false) = TextView(this).apply {
            text = t; textSize = sp; setTextColor(color); setPadding(0, px(5), 0, px(5))
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }.also { col.addView(it) }

        tv(m.title, 30f, bold = true)
        val meta = tv(m.info?.let { "★ $it" } ?: "", 15f, 0xFFB3B3B3.toInt())
        val plot = tv("", 16f, 0xFFE0E0E0.toInt()).apply { maxLines = 5; ellipsize = TextUtils.TruncateAt.END }
        val cast = tv("", 14f, 0xFF9E9E9E.toInt()).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }
        val btns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, px(8), 0, px(8)) }
        col.addView(btns)
        fun btn(t: String, f: (Button) -> Unit) = Button(this).apply { text = t; setOnClickListener { f(this) } }.also { btns.addView(it) }

        if (m.kind == Kind.MOVIE) {
            btn(if (Store.position(m.id) > 0) "▶ متابعة" else "▶ تشغيل") { Nav.play(this, listOf(m), 0) }
        }
        fun listLabel() = if (Store.isFav(m)) "✔ فـ قائمتي" else "➕ قائمتي"
        btn(listLabel()) { it.text = if (Store.toggleFav(m)) "✔ فـ قائمتي" else "➕ قائمتي" }
        if (m.kind == Kind.MOVIE) btn("⬇ تحميل") {
            val ok = Downloads.start(this, m)
            Toast.makeText(this, if (ok) "بدا التحميل — شوفو فقسم 📥 تحميلاتي" else "تعذر بدء التحميل", Toast.LENGTH_LONG).show()
        }
        btns.getChildAt(0)?.requestFocus()

        Glide.with(this).load(m.image).into(poster)

        lifecycleScope.launch {
            try {
                val i: Info
                var eps: List<Media> = emptyList()
                if (m.id.startsWith("pl_")) { i = Info(null, null, null, null, null, null, null, null, null); if (m.kind == Kind.SERIES) eps = Library.episodesOf(m.id) }
                else if (m.kind == Kind.MOVIE) i = Repo.vodInfo(m.id) else { val r = Repo.seriesInfo(m.id); i = r.first; eps = r.second }
                meta.text = listOfNotNull(i.year, i.duration, i.rating?.takeIf { it.isNotBlank() && it != "0" }?.let { "★ $it" }, i.genre)
                    .filter { it.isNotBlank() }.joinToString("  •  ")
                plot.text = i.plot ?: ""
                cast.text = i.cast?.takeIf { it.isNotBlank() }?.let { "الممثلون: $it" } ?: ""
                (i.backdrop ?: i.poster ?: m.image)?.let { Glide.with(this@DetailsActivity).load(it).into(backdrop) }
                if (eps.isNotEmpty()) {
                    val titles = eps.map { it.title }
                    val lv = ListView(this@DetailsActivity).apply {
                        divider = null
                        adapter = object : ArrayAdapter<String>(this@DetailsActivity, android.R.layout.simple_list_item_1, titles) {
                            override fun getView(pos: Int, v: View?, p: ViewGroup): View =
                                super.getView(pos, v, p).also { (it as TextView).setTextColor(Color.WHITE) }
                        }
                        setOnItemClickListener { _, _, pos, _ -> Nav.play(this@DetailsActivity, eps, pos) }
                    }
                    col.addView(lv, LinearLayout.LayoutParams(-1, 0, 1f))
                    lv.requestFocus()
                }
            } catch (e: Exception) { plot.text = "تعذر تحميل التفاصيل (${e.message})" }
        }
    }
}

package com.iptv.app

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import com.bumptech.glide.Glide

/** Drama-Live-style shell: teal background, tabs on top, content below. */
class MainActivity : FragmentActivity() {
    private val containerId = View.generateViewId()
    private lateinit var bg: ImageView
    private val tabs = mutableListOf<TextView>()
    private var current = -1
    private var ver = -1
    private var lastBack = 0L
    private var dp = 1f
    private fun px(v: Int) = (v * dp).toInt()

    private fun sec(t: Int): Fragment = SectionFragment().apply { arguments = Bundle().apply { putInt("t", t) } }

    private val defs: List<Pair<String, () -> Fragment>> = listOf(
        "🏠 الرئيسية" to { sec(0) },
        "📺 مباشر" to { LiveFragment.of("live") },
        "⚽ رياضة" to { sec(7) },
        "📻 راديو" to { LiveFragment.of("radio") },
        "🎬 أفلام" to { VodFragment.of(Kind.MOVIE) },
        "📚 مسلسلات" to { VodFragment.of(Kind.SERIES) },
        "🌍 مجانية" to { sec(6) },
        "📥 تحميلاتي" to { sec(4) },
        "⚙ الإعدادات" to { sec(5) }
    )

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        dp = resources.displayMetrics.density
        val root = FrameLayout(this)
        bg = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; alpha = 0.22f }
        root.addView(bg, FrameLayout.LayoutParams(-1, -1))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sv = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(px(20), px(10), px(20), px(6))
        }
        sv.addView(bar)
        bar.addView(TextView(this).apply {
            text = "Abibis"; textSize = 22f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD); setPadding(0, 0, px(20), 0)
        })
        fun tab(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
            text = label; textSize = 17f; setTextColor(Color.WHITE); setPadding(px(16), px(8), px(16), px(8))
            isFocusable = true; isClickable = true; setOnClickListener { onClick() }
            setOnFocusChangeListener { v, f -> v.animate().scaleX(if (f) 1.08f else 1f).scaleY(if (f) 1.08f else 1f).setDuration(100).start() }
        }.also { bar.addView(it, LinearLayout.LayoutParams(-2, -2).apply { setMargins(px(3), 0, px(3), 0) }) }
        defs.forEachIndexed { i, d -> tabs.add(tab(d.first) { show(i) }) }
        tab("🔀 متعدد") { startActivity(Intent(this, MultiActivity::class.java)) }
        tab("🔍 بحث") { startActivity(Intent(this, SearchActivity::class.java)) }
        col.addView(sv, LinearLayout.LayoutParams(-1, -2))
        col.addView(FrameLayout(this).apply { id = containerId }, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(col, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (current == -1) {
            ver = Store.cfgVersion
            show(if (Store.playlists().isNotEmpty()) 1 else defs.size - 1)
        } else if (ver != Store.cfgVersion) { ver = Store.cfgVersion; show(current, true) }
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        val f = supportFragmentManager.findFragmentById(containerId)
        if (f is VodFragment && f.back()) return
        if (f is SectionFragment && f.back()) return
        if (f is LiveFragment && f.back()) return
        if (current != 1) { show(1); return }
        if (System.currentTimeMillis() - lastBack < 2000) { super.onBackPressed(); return }
        lastBack = System.currentTimeMillis()
        Toast.makeText(this, "اضغط Back مرة أخرى للخروج", Toast.LENGTH_SHORT).show()
    }

    fun reload() { show(if (current < 0) 1 else current, true) }

    fun setBackdrop(url: String?) {
        if (url.isNullOrBlank()) bg.setImageDrawable(null) else Glide.with(this).load(url).override(960, 540).into(bg)
    }

    fun show(i: Int, force: Boolean = false) {
        if (i == current && !force) return
        current = i
        tabs.forEachIndexed { k, t ->
            t.background = if (k == i) GradientDrawable().apply { cornerRadius = px(20).toFloat(); setColor(0xFF1E88E5.toInt()) } else null
        }
        setBackdrop(null)
        supportFragmentManager.beginTransaction().replace(containerId, defs[i].second()).commitAllowingStateLoss()
    }
}

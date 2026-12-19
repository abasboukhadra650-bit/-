package com.iptv.app

import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.launch

/** Multi-player: up to 4 channels at once (2x2), low resolution each, sound on one cell. */
class MultiActivity : FragmentActivity() {
    private val players = arrayOfNulls<ExoPlayer>(4)
    private val views = ArrayList<PlayerView>()
    private val labels = ArrayList<TextView>()
    private var audioCell = 0
    private var all: List<Media> = emptyList()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK) }
        for (r in 0..1) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in 0..1) {
                val i = r * 2 + c
                val cell = FrameLayout(this).apply {
                    isFocusable = true; isClickable = true; setBackgroundColor(0xFF111111.toInt())
                    setOnClickListener { cellMenu(i) }
                    setOnFocusChangeListener { v, f -> v.setBackgroundColor(if (f) 0xFF1E88E5.toInt() else 0xFF111111.toInt()) }
                }
                val pv = PlayerView(this).apply { useController = false }
                val lb = TextView(this).apply {
                    text = "➕ اختار قناة"; gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = 16f
                    setBackgroundColor(0x66000000); setPadding(8, 8, 8, 8)
                }
                cell.addView(pv, FrameLayout.LayoutParams(-1, -1).apply { setMargins(4, 4, 4, 4) })
                cell.addView(lb, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(4, 4, 4, 4) })
                views.add(pv); labels.add(lb)
                row.addView(cell, LinearLayout.LayoutParams(0, -1, 1f))
            }
            root.addView(row, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        setContentView(root)
        lifecycleScope.launch { all = try { Library.liveAll() } catch (e: Exception) { emptyList() } }
    }

    private fun cellMenu(i: Int) {
        val has = players[i] != null
        val opts = if (has) arrayOf("📺 غيّر القناة", "🔊 الصوت هنا", "✖ حيّد") else arrayOf("📺 اختار قناة")
        AlertDialog.Builder(this).setItems(opts) { _, w ->
            when {
                w == 0 -> pick(i)
                w == 1 && has -> { audioCell = i; players.forEachIndexed { k, p -> p?.volume = if (k == i) 1f else 0f } }
                w == 2 && has -> stopCell(i)
            }
        }.show()
    }

    private fun pick(i: Int) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val q = EditText(this).apply { hint = "بحث…"; isSingleLine = true }
        val lv = ListView(this)
        box.addView(q); box.addView(lv, LinearLayout.LayoutParams(-1, 600))
        var shown: List<Media> = all.take(200)
        fun refresh() { lv.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, shown.map { it.title }) }
        q.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, bf: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val t = s.toString().trim()
                shown = if (t.length < 2) all.take(200) else all.filter { it.title.contains(t, true) }.take(200)
                refresh()
            }
        })
        val dlg = AlertDialog.Builder(this).setView(box).create()
        lv.setOnItemClickListener { _, _, p, _ -> dlg.dismiss(); startCell(i, shown[p]) }
        refresh(); dlg.show()
    }

    private fun startCell(i: Int, m: Media) {
        val url = m.url ?: return
        stopCell(i)
        if (players.indices.none { it != i && players[it] != null }) audioCell = i
        val ts = DefaultTrackSelector(this)
        val pb = ts.buildUponParameters(); pb.setMaxVideoSize(854, 480); pb.setMaxVideoBitrate(1_200_000); ts.setParameters(pb)
        val p = ExoPlayer.Builder(this).setTrackSelector(ts).build()
        p.volume = if (i == audioCell) 1f else 0f
        p.setMediaItem(MediaItem.fromUri(url)); p.prepare(); p.playWhenReady = true
        views[i].player = p; players[i] = p; labels[i].text = m.title
    }

    private fun stopCell(i: Int) {
        players[i]?.release(); players[i] = null
        views[i].player = null; labels[i].text = "➕ اختار قناة"
    }

    override fun onStop() { super.onStop(); players.indices.forEach { stopCell(it) } }
}

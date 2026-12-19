package com.iptv.app

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.util.Rational
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.text.TextUtils
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView

@OptIn(UnstableApi::class)
class PlayerActivity : FragmentActivity() {
    private lateinit var view: PlayerView
    private lateinit var label: TextView
    private lateinit var star: TextView
    private lateinit var current: Media
    private var player: ExoPlayer? = null
    private var retries = 0
    private var serverIdx = 0
    private lateinit var servers: LinearLayout
    private lateinit var strip: RecyclerView
    private val stripItems = ArrayList<Media>()
    private val h = Handler(Looper.getMainLooper())
    private val hideLabel = Runnable { label.visibility = View.GONE }
    private val saver = object : Runnable { override fun run() { savePos(); h.postDelayed(this, 10_000) } }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Session.list.isEmpty()) { finish(); return }
        current = Session.list[Session.index]
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        view = PlayerView(this).apply {
            setShowSubtitleButton(true); controllerShowTimeoutMs = 4000
            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
        }
        root.addView(view, FrameLayout.LayoutParams(-1, -1))
        label = TextView(this).apply { textSize = 24f; setTextColor(Color.WHITE); setBackgroundColor(0x99000000.toInt()); setPadding(24, 12, 24, 12) }
        root.addView(label, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply { setMargins(32, 32, 32, 32) })
        star = TextView(this).apply {
            textSize = 32f; setTextColor(Color.YELLOW); setPadding(24, 12, 24, 12)
            isFocusable = true; setOnClickListener { toggleFav() }
        }
        root.addView(star, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { setMargins(32, 32, 32, 32) })
        val dp = resources.displayMetrics.density
        servers = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        root.addView(servers, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = (24 * dp).toInt() })
        strip = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@PlayerActivity, LinearLayoutManager.HORIZONTAL, false)
            adapter = StripAdapter(); visibility = View.GONE; setBackgroundColor(0xAA000000.toInt())
        }
        root.addView(strip, FrameLayout.LayoutParams(-1, (96 * dp).toInt(), Gravity.BOTTOM).apply { bottomMargin = (130 * dp).toInt() })
        view.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
            strip.visibility = if (v == View.VISIBLE && current.kind == Kind.LIVE && stripItems.size > 1) View.VISIBLE else View.GONE
        })
        setContentView(root)
    }

    override fun onStart() { super.onStart(); if (player == null && ::current.isInitialized) play(current); h.postDelayed(saver, 10_000) }

    override fun onStop() {
        super.onStop()
        h.removeCallbacksAndMessages(null); savePos()
        view.player = null; player?.release(); player = null
    }

    private fun buildPlayer(live: Boolean, plain: Boolean): ExoPlayer {
        val http = DefaultHttpDataSource.Factory().setUserAgent("Mozilla/5.0 (Linux; Android TV) IPTV")
            .setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(40_000).setReadTimeoutMs(45_000)
        // Live playlists must never come from disk cache; movies use a 512MB disk cache.
        val dsf: DataSource.Factory = if (plain) DefaultDataSource.Factory(this, http)
        else CacheDataSource.Factory().setCache(PlayerCache.get(this)).setUpstreamDataSourceFactory(http)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val ts = DefaultTrackSelector(this)
        val pb = ts.buildUponParameters()
        pb.setPreferredAudioLanguages(*Store.audioLangs())
        if (Store.quality == 1) { pb.setMaxVideoSize(854, 480); pb.setMaxVideoBitrate(1_200_000) }
        val weak = Store.quality == 3
        if (weak) { pb.setMaxVideoSize(640, 360); pb.setMaxVideoBitrate(600_000) }
        ts.setParameters(pb)
        val lc = DefaultLoadControl.Builder()
            .setBufferDurationsMs(if (weak) 60_000 else if (live) 20_000 else 40_000, if (weak) 180_000 else if (live) 60_000 else 120_000,
                if (weak) 5_000 else 2_500, if (weak) 10_000 else 5_000).build()
        val bw = DefaultBandwidthMeter.Builder(this).setInitialBitrateEstimate(if (weak || Store.quality == 0) 800_000L else 3_000_000L).build()
        val p = ExoPlayer.Builder(this).setMediaSourceFactory(DefaultMediaSourceFactory(dsf))
            .setTrackSelector(ts).setLoadControl(lc).setBandwidthMeter(bw).setHandleAudioBecomingNoisy(true).build()
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) retries = 0
                if (state == Player.STATE_ENDED) {
                    if (current.kind == Kind.MOVIE && Session.index + 1 < Session.list.size) { Session.index++; play(Session.list[Session.index]) }
                    else finish()
                }
            }
            override fun onPlayerError(e: PlaybackException) {
                if (retries >= 10 && current.kind != Kind.LIVE) { toast("تعذر التشغيل: ${e.errorCodeName}"); return }
                retries++
                toast("ضعف في الاتصال… إعادة المحاولة ($retries)")
                h.postDelayed({
                    val pl = player ?: return@postDelayed
                    if (urls().size > 1 && retries % 2 == 0) { switchServer((serverIdx + 1) % urls().size); return@postDelayed }
                    if (liveLike(current)) {
                        val u = current.url ?: ""
                        if (retries == 4 && u.contains("/live/${Store.user}/") && u.endsWith(".m3u8")) {   // some servers only serve .ts
                            current = current.copy(url = u.removeSuffix(".m3u8") + ".ts"); pl.setMediaItem(mediaItem(current))
                        } else pl.seekToDefaultPosition()
                    }
                    pl.prepare()
                }, minOf(2000L * retries, 8000L))
            }
        })
        return p
    }

    private fun mediaItem(m: Media): MediaItem {
        val b = MediaItem.Builder().setUri(m.url)
        if (liveLike(m)) b.setLiveConfiguration(
            MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(if (Store.quality == 3) 30_000L else 15_000L).setMinPlaybackSpeed(1f).setMaxPlaybackSpeed(1f).build())
        return b.build()
    }

    private fun play(m: Media) {
        current = m; retries = 0; serverIdx = 0
        label.text = m.title; label.visibility = View.VISIBLE; h.removeCallbacks(hideLabel); h.postDelayed(hideLabel, 3500)
        star.text = if (Store.isFav(m)) "★" else "☆"
        Store.addRecent(m)
        if (m.kind == Kind.LIVE && Store.server.isNotBlank() && (m.url ?: "").contains("/live/${Store.user}/")) lifecycleScope.launch {
            try {
                val ep = Repo.epg(m.id); val now = System.currentTimeMillis()
                val cur = ep.firstOrNull { now in it.start..it.end }; val nxt = ep.firstOrNull { it.start > now }
                if (current.id == m.id && (cur != null || nxt != null)) {
                    val f = SimpleDateFormat("HH:mm", Locale.getDefault())
                    label.text = buildString {
                        append(m.title)
                        cur?.let { append("\n▶ ${it.title} (${f.format(Date(it.start))}–${f.format(Date(it.end))})") }
                        nxt?.let { append("\n⏭ ${it.title} (${f.format(Date(it.start))})") }
                    }
                    label.visibility = View.VISIBLE; h.removeCallbacks(hideLabel); h.postDelayed(hideLabel, 5000)
                }
            } catch (e: Exception) { }
        }
        val p = player ?: buildPlayer(liveLike(m), liveLike(m) || m.url?.startsWith("file:") == true).also { player = it; view.player = it }
        val pos = if (m.kind == Kind.MOVIE && !liveLike(m)) Store.position(m.id) else 0L
        p.setMediaItem(mediaItem(m), if (pos > 0) pos else C.TIME_UNSET)
        p.prepare(); p.playWhenReady = true
        rebuildServers(); refreshStrip()
    }

    private fun savePos() {
        val p = player ?: return
        if (current.kind != Kind.MOVIE || p.duration <= 0) return
        val pos = p.currentPosition
        Store.setPosition(current.id, if (pos > 30_000 && pos < p.duration - 60_000) pos else 0L)
    }

    private fun zap(d: Int) {
        val l = Session.list; if (l.size < 2) return
        Session.index = (Session.index + d + l.size) % l.size
        play(l[Session.index])
    }

    private fun liveLike(m: Media): Boolean {
        if (m.kind == Kind.LIVE) return true
        val u = (m.url ?: "").lowercase().substringBefore('?')
        return u.endsWith(".m3u8") || u.endsWith(".ts") || "/live/" in u
    }

    private fun urls(): List<String> = current.alts ?: listOf(current.url ?: "")

    private fun rebuildServers() {
        servers.removeAllViews()
        val u = urls(); if (u.size < 2) return
        val d = resources.displayMetrics.density
        u.forEachIndexed { i, _ ->
            servers.addView(TextView(this).apply {
                text = "${i + 1}"; textSize = 18f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
                isFocusable = true; isClickable = true
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(0xAA000000.toInt())
                    setStroke((3 * d).toInt(), if (i == serverIdx) 0xFF1E88E5.toInt() else Color.WHITE)
                }
                setOnClickListener { switchServer(i) }
            }, LinearLayout.LayoutParams((44 * d).toInt(), (44 * d).toInt()).apply { setMargins(8, 0, 8, 0) })
        }
    }

    private fun switchServer(i: Int) {
        val u = urls(); if (i !in u.indices) return
        serverIdx = i; retries = 0
        player?.let { it.setMediaItem(mediaItem(current.copy(url = u[i]))); it.prepare(); it.playWhenReady = true }
        rebuildServers()
    }

    private fun refreshStrip() {
        stripItems.clear()
        if (current.kind == Kind.LIVE) {
            val l = Session.list; val s = maxOf(0, Session.index - 5)
            stripItems.addAll(l.subList(s, minOf(l.size, s + 40)))
        }
        strip.adapter?.notifyDataSetChanged()
        if (stripItems.size <= 1) strip.visibility = View.GONE
    }

    private class StripVH(val box: LinearLayout, val img: ImageView, val nm: TextView) : RecyclerView.ViewHolder(box)

    private inner class StripAdapter : RecyclerView.Adapter<StripVH>() {
        override fun getItemCount() = stripItems.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int): StripVH {
            val d = resources.displayMetrics.density
            val box = LinearLayout(p.context).apply {
                orientation = LinearLayout.VERTICAL; isFocusable = true; isClickable = true; gravity = Gravity.CENTER
                layoutParams = RecyclerView.LayoutParams((100 * d).toInt(), -1)
            }
            val img = ImageView(p.context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
            val nm = TextView(p.context).apply { setTextColor(Color.WHITE); textSize = 11f; maxLines = 1; gravity = Gravity.CENTER; ellipsize = TextUtils.TruncateAt.END }
            box.addView(img, LinearLayout.LayoutParams(-1, (56 * d).toInt())); box.addView(nm, LinearLayout.LayoutParams(-1, -2))
            box.setOnFocusChangeListener { v, f -> v.setBackgroundColor(if (f) 0xFF1E88E5.toInt() else 0) }
            return StripVH(box, img, nm)
        }
        override fun onBindViewHolder(h: StripVH, i: Int) {
            val m = stripItems[i]
            h.nm.text = m.title
            Glide.with(h.img).load(m.image).into(h.img)
            h.box.setBackgroundColor(if (m.id == current.id) 0xFF1E88E5.toInt() else 0)
            h.box.setOnClickListener {
                val idx = Session.list.indexOfFirst { it.id == m.id }
                if (idx >= 0) { Session.index = idx; play(Session.list[idx]) }
            }
        }
    }

    private fun toggleFav() { star.text = if (Store.toggleFav(current)) "★" else "☆" }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun enterPip() {
        if (Build.VERSION.SDK_INT >= 26 && player != null) {
            try { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()) }
            catch (e: Exception) { toast("PiP ما مدعومش فهاد الجهاز") }
        }
    }

    override fun onUserLeaveHint() { super.onUserLeaveHint(); if (player?.isPlaying == true) enterPip() }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        view.useController = !isInPictureInPictureMode
        star.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
        servers.visibility = star.visibility
        if (isInPictureInPictureMode) strip.visibility = View.GONE
        if (isInPictureInPictureMode) label.visibility = View.GONE
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN && ::current.isInitialized) {
            when (e.keyCode) {
                KeyEvent.KEYCODE_CHANNEL_UP -> { zap(-1); return true }
                KeyEvent.KEYCODE_CHANNEL_DOWN -> { zap(1); return true }
                KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_BOOKMARK -> { toggleFav(); return true }
                KeyEvent.KEYCODE_PROG_YELLOW -> { enterPip(); return true }
                KeyEvent.KEYCODE_DPAD_UP -> if (current.kind == Kind.LIVE && !view.isControllerFullyVisible) { zap(-1); return true }
                KeyEvent.KEYCODE_DPAD_DOWN -> if (current.kind == Kind.LIVE && !view.isControllerFullyVisible) { zap(1); return true }
            }
        }
        return super.dispatchKeyEvent(e)
    }
}

package com.iptv.app

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import android.os.Environment
import com.google.gson.Gson
import java.io.File

object Nav {
    fun play(ctx: Context, list: List<Media>, index: Int) {
        Session.list = list; Session.index = index.coerceIn(0, maxOf(0, list.size - 1))
        ctx.startActivity(Intent(ctx, PlayerActivity::class.java))
    }

    fun open(ctx: Context, m: Media, siblings: List<Media> = listOf(m), direct: Boolean = false) {
        when (m.kind) {
            Kind.LIVE -> { val l = siblings.filter { it.kind == Kind.LIVE }.ifEmpty { listOf(m) }; play(ctx, l, l.indexOfFirst { it.id == m.id }) }
            Kind.MOVIE -> when {
                m.id.startsWith("ia_") -> resolveIa(ctx, m)
                direct || m.id.startsWith("ep_") || m.url?.startsWith("file:") == true -> play(ctx, listOf(m), 0)
                else -> details(ctx, m)
            }
            Kind.SERIES -> details(ctx, m)
            Kind.ACTION -> {}
        }
    }

    private fun resolveIa(ctx: Context, m: Media) {
        val act = ctx as? FragmentActivity ?: return
        Toast.makeText(ctx, "جاري التحضير…", Toast.LENGTH_SHORT).show()
        act.lifecycleScope.launch {
            try { play(ctx, listOf(m.copy(url = Repo.iaUrl(m.id.removePrefix("ia_")))), 0) }
            catch (e: Exception) { Toast.makeText(ctx, "تعذر التشغيل: ${e.message}", Toast.LENGTH_LONG).show() }
        }
    }

    private fun details(ctx: Context, m: Media) =
        ctx.startActivity(Intent(ctx, DetailsActivity::class.java).putExtra("m", Gson().toJson(m)))
}

object Downloads {
    private fun dm(ctx: Context) = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager

    fun start(ctx: Context, m: Media): Boolean = try {
        val d = dm(ctx) ?: throw IllegalStateException()
        val ext = m.url!!.substringAfterLast('.', "mp4").substringBefore('?')
        val name = "${m.id}.$ext"
        val file = File(ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES), name)
        val req = DownloadManager.Request(Uri.parse(m.url)).setTitle(m.title)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalFilesDir(ctx, Environment.DIRECTORY_MOVIES, name)
        Store.setDlId(m.id, d.enqueue(req))
        Store.addDownload(Media(m.id, m.title, m.image, Kind.MOVIE, Uri.fromFile(file).toString()))
        true
    } catch (e: Exception) { false }

    fun status(ctx: Context, m: Media): String {
        val path = Uri.parse(m.url).path ?: return ""
        val id = Store.dlId(m.id)
        val d = dm(ctx)
        if (d != null && id >= 0) {
            d.query(DownloadManager.Query().setFilterById(id))?.use { c ->
                if (c.moveToFirst()) {
                    val st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val got = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val tot = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    return when (st) {
                        DownloadManager.STATUS_SUCCESSFUL -> "✔ جاهز بلا إنترنت"
                        DownloadManager.STATUS_FAILED -> "✖ فشل التحميل"
                        DownloadManager.STATUS_PAUSED -> "⏸ كيتسنى الشبكة"
                        else -> if (tot > 0) "⬇ ${got * 100 / tot}%" else "⬇ جاري التحميل…"
                    }
                }
            }
        }
        val f = File(path)
        return if (f.exists() && f.length() > 0) "✔ جاهز بلا إنترنت" else "✖ غير موجود"
    }

    fun ready(ctx: Context, m: Media) = status(ctx, m).startsWith("✔")

    fun delete(ctx: Context, m: Media) {
        val id = Store.dlId(m.id)
        try { if (id >= 0) dm(ctx)?.remove(id) } catch (e: Exception) { }
        Uri.parse(m.url).path?.let { File(it).delete() }
        Store.removeDownload(m.id)
    }
}

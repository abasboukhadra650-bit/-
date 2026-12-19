package com.iptv.app

import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import androidx.fragment.app.FragmentActivity
import androidx.leanback.app.SearchSupportFragment
import androidx.leanback.widget.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SearchActivity : FragmentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val id = View.generateViewId()
        setContentView(FrameLayout(this).apply { this.id = id })
        if (b == null) supportFragmentManager.beginTransaction().replace(id, SearchFragment()).commit()
    }
}

class SearchFragment : SearchSupportFragment(), SearchSupportFragment.SearchResultProvider {
    private val rows = ArrayObjectAdapter(ListRowPresenter())
    private var job: Job? = null

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        setSearchResultProvider(this)
        setOnItemViewClickedListener(OnItemViewClickedListener { _, item, _, row ->
            val m = item as? Media ?: return@OnItemViewClickedListener
            val siblings = (row as? ListRow)?.adapter?.let { a -> (0 until a.size()).mapNotNull { a.get(it) as? Media } } ?: listOf(m)
            Nav.open(requireActivity(), m, siblings)
        })
    }

    override fun getResultsAdapter(): ObjectAdapter = rows
    override fun onQueryTextChange(newQuery: String?): Boolean { search(newQuery ?: ""); return true }
    override fun onQueryTextSubmit(query: String?): Boolean { search(query ?: ""); return true }

    private fun search(q: String) {
        job?.cancel()
        val t = q.trim()
        if (t.length < 2) { rows.clear(); return }
        job = lifecycleScope.launch {
            delay(350)
            rows.clear()
            for ((kind, name) in listOf(Kind.LIVE to "📺 قنوات", Kind.MOVIE to "🎬 أفلام", Kind.SERIES to "📚 مسلسلات")) {
                val xt = try { if (Store.server.isBlank()) emptyList() else Repo.all(kind) } catch (e: Exception) { emptyList() }
                val c = try { Library.playlists() } catch (e: Exception) { null }
                val loc = (when (kind) { Kind.LIVE -> c?.live; Kind.MOVIE -> c?.movies; else -> c?.series }) ?: emptyList()
                val all = xt + loc
                val hits = withContext(Dispatchers.Default) { all.filter { it.title.contains(t, ignoreCase = true) }.take(60) }
                if (hits.isNotEmpty()) {
                    val a = ArrayObjectAdapter(CardPresenter()); a.addAll(0, hits)
                    rows.add(ListRow(HeaderItem(name), a))
                }
            }
        }
    }
}

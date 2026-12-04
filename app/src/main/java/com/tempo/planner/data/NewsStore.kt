package com.tempo.planner.data

import android.content.Context
import com.tempo.planner.core.Headline
import com.tempo.planner.core.NewsFetcher
import com.tempo.planner.core.NewsParser
import com.tempo.planner.core.NewsTopic
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Duration
import java.time.Instant

/**
 * The last headlines downloaded, kept in the app's private storage so the briefing can show them
 * again when you tap it, even without a connection. Holds only public headline titles and links.
 */
object NewsStore {
    /** Headlines older than this are not shown any more. */
    private val SHOW_FOR: Duration = Duration.ofHours(18)
    /** Newer than this: no need to download again. */
    private val FRESH_FOR: Duration = Duration.ofHours(2)

    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, "news.json")

    data class Cached(val fetchedAt: Instant, val headlines: List<Headline>)

    @Synchronized
    fun load(ctx: Context): Cached? = runCatching {
        val o = JSONObject(file(ctx).readText())
        val arr = o.getJSONArray("h")
        val list = (0 until arr.length()).mapNotNull { i ->
            val h = arr.getJSONObject(i)
            val title = NewsParser.cleanTitle(h.getString("t")) ?: return@mapNotNull null
            Headline(
                title = title,
                link = NewsParser.cleanLink(h.optString("l").takeIf { it.isNotBlank() }),
                source = h.getString("s"),
                topic = runCatching { NewsTopic.valueOf(h.getString("c")) }.getOrDefault(NewsTopic.WORLD),
            )
        }
        Cached(Instant.ofEpochMilli(o.getLong("at")), list)
    }.getOrNull()

    @Synchronized
    private fun save(ctx: Context, list: List<Headline>) {
        val arr = JSONArray()
        list.forEach { h ->
            arr.put(JSONObject().put("t", h.title).put("l", h.link ?: "").put("s", h.source).put("c", h.topic.name))
        }
        runCatching { file(ctx).writeText(JSONObject().put("at", System.currentTimeMillis()).put("h", arr).toString()) }
    }

    /** Headlines recent enough to show, without going online. */
    fun current(ctx: Context): List<Headline> {
        val c = load(ctx) ?: return emptyList()
        return if (Duration.between(c.fetchedAt, Instant.now()) < SHOW_FOR) c.headlines else emptyList()
    }

    fun isFresh(ctx: Context): Boolean {
        val c = load(ctx) ?: return false
        return c.headlines.isNotEmpty() && Duration.between(c.fetchedAt, Instant.now()) < FRESH_FOR
    }

    /**
     * Downloads new headlines (blocking, at most a few seconds; call off the main thread).
     * If that fails, returns the last ones that are still recent, or nothing.
     */
    fun refresh(ctx: Context): List<Headline> {
        if (!Prefs(ctx).newsEnabled) return emptyList()
        if (isFresh(ctx)) return current(ctx)
        val fresh = runCatching { NewsFetcher.fetchHeadlines() }.getOrDefault(emptyList())
        if (fresh.isNotEmpty()) {
            save(ctx, fresh)
            return fresh
        }
        return current(ctx)
    }

    fun clear(ctx: Context) {
        runCatching { file(ctx).delete() }
    }
}

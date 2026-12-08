package com.tempo.planner.data

import android.content.Context
import com.tempo.planner.core.Headline
import com.tempo.planner.core.NewsChoice
import com.tempo.planner.core.NewsFetcher
import com.tempo.planner.core.NewsParser
import com.tempo.planner.core.NewsPicker
import com.tempo.planner.core.NewsTopic
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Duration
import java.time.Instant

/**
 * Headlines kept in the app's private storage: the latest pool downloaded (up to [POOL] per topic,
 * only from the feeds of the topics and region chosen in Settings), the morning briefing's set
 * (as many as chosen, shared between the topics), and which stories you've already been given (so asking again
 * brings the next ones). Holds only public headline titles and links.
 */
object NewsStore {
    private const val POOL = 12
    /** Older than this: not shown any more, and "already given" is forgotten. */
    private val KEEP_FOR: Duration = Duration.ofHours(18)
    /** Asking by voice re-downloads unless the last download is newer than this. */
    private val VOICE_FRESH: Duration = Duration.ofMinutes(5)
    /** The briefing screen reuses this morning's download if it is newer than this. */
    private val BRIEFING_FRESH: Duration = Duration.ofHours(2)

    /** The Day view's headline downloads at most every 2 hours. */
    private val HEADLINE_FRESH: Duration = Duration.ofHours(2)

    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, "news.json")

    private data class State(
        val fetchedAt: Instant = Instant.EPOCH,
        val pool: List<Headline> = emptyList(),
        val briefingAt: Instant = Instant.EPOCH,
        val briefing: List<Headline> = emptyList(),
        /** story key -> when it was given to you */
        val given: Map<String, Instant> = emptyMap(),
        /** NewsChoice.key() the pool was downloaded for; another choice downloads again. */
        val choiceKey: String = "",
    )

    /** What a voice request gets: the next headlines, or none left ([nothingNew]) / no connection ([offline]). */
    data class Page(val headlines: List<Headline>, val nothingNew: Boolean, val offline: Boolean)

    // ---------------- storage ----------------

    private fun headlinesFrom(arr: JSONArray?): List<Headline> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val h = arr.optJSONObject(i) ?: return@mapNotNull null
            val title = NewsParser.cleanTitle(h.optString("t")) ?: return@mapNotNull null
            Headline(
                title = title,
                link = NewsParser.cleanLink(h.optString("l").takeIf { it.isNotBlank() }),
                source = h.optString("s"),
                topic = NewsTopic.parse(h.optString("c")) ?: NewsTopic.TOP,
                published = h.optLong("p", 0L).takeIf { it > 0 }?.let { Instant.ofEpochMilli(it) },
            )
        }
    }

    private fun toJson(list: List<Headline>) = JSONArray().apply {
        list.forEach { h ->
            put(
                JSONObject().put("t", h.title).put("l", h.link ?: "").put("s", h.source).put("c", h.topic.name)
                    .put("p", h.published?.toEpochMilli() ?: 0L),
            )
        }
    }

    @Synchronized
    private fun load(ctx: Context): State = runCatching {
        val o = JSONObject(file(ctx).readText())
        val given = HashMap<String, Instant>()
        o.optJSONObject("g")?.let { g -> g.keys().forEach { k -> given[k] = Instant.ofEpochMilli(g.getLong(k)) } }
        State(
            fetchedAt = Instant.ofEpochMilli(o.optLong("at")),
            pool = headlinesFrom(o.optJSONArray("h")),
            briefingAt = Instant.ofEpochMilli(o.optLong("bat")),
            briefing = headlinesFrom(o.optJSONArray("b")),
            given = given,
            choiceKey = o.optString("k"),
        )
    }.getOrDefault(State())

    @Synchronized
    private fun save(ctx: Context, s: State) {
        val now = Instant.now()
        val g = JSONObject()
        s.given.filterValues { Duration.between(it, now) < KEEP_FOR }.forEach { (k, v) -> g.put(k, v.toEpochMilli()) }
        runCatching {
            file(ctx).writeText(
                JSONObject()
                    .put("at", s.fetchedAt.toEpochMilli()).put("h", toJson(s.pool))
                    .put("bat", s.briefingAt.toEpochMilli()).put("b", toJson(s.briefing))
                    .put("g", g).put("k", s.choiceKey).toString(),
            )
        }
    }

    private fun age(t: Instant) = Duration.between(t, Instant.now())

    /** The pool, downloaded again unless the saved one is newer than [freshFor]. Null = offline and nothing recent saved. */
    private fun pool(ctx: Context, s0: State, freshFor: Duration, choice: NewsChoice): Pair<State, Boolean> {
        // Topics or region changed: the saved headlines are for other feeds, so start again.
        val s = if (s0.choiceKey == choice.key()) s0 else s0.copy(pool = emptyList(), fetchedAt = Instant.EPOCH, briefing = emptyList(), briefingAt = Instant.EPOCH, choiceKey = choice.key())
        if (s.pool.isNotEmpty() && age(s.fetchedAt) < freshFor) return s to true
        val fresh = runCatching { NewsFetcher.fetchHeadlines(sources = choice.sources(), perTopic = POOL) }.getOrDefault(emptyList())
        if (fresh.isNotEmpty()) return s.copy(fetchedAt = Instant.now(), pool = fresh) to true
        val usable = s.pool.isNotEmpty() && age(s.fetchedAt) < KEEP_FOR
        return (if (usable) s else s.copy(pool = emptyList())) to false
    }

    private fun given(s: State): Set<String> = s.given.filterValues { age(it) < KEEP_FOR }.keys

    // ---------------- public ----------------

    /**
     * The briefing's headlines, as many as chosen (blocking, a few seconds at most; call off the main thread).
     * Reuses this morning's set when recent, so the screen matches the notification.
     */
    fun briefing(ctx: Context): List<Headline> {
        if (!Prefs(ctx).newsEnabled) return emptyList()
        val choice = Prefs(ctx).newsChoice
        val s0 = load(ctx)
        if (s0.briefing.isNotEmpty() && age(s0.briefingAt) < BRIEFING_FRESH && s0.choiceKey == choice.key()) return s0.briefing
        val (s, _) = pool(ctx, s0, VOICE_FRESH, choice)
        val set = NewsPicker.pick(s.pool, Instant.now(), plan = choice.split())
        if (set.isEmpty()) {
            save(ctx, s)
            return if (age(s0.briefingAt) < KEEP_FOR && s0.choiceKey == choice.key()) s0.briefing else emptyList()
        }
        val now = Instant.now()
        save(ctx, s.copy(briefingAt = now, briefing = set, given = s.given + set.associate { NewsPicker.key(it.title) to now }))
        return set
    }

    /**
     * "What's the news?" / "more news": downloads fresh headlines (unless just downloaded) and gives
     * the next ones (as many as chosen) you haven't been given yet today.
     */
    fun next(ctx: Context): Page {
        val choice = Prefs(ctx).newsChoice
        val (s, online) = pool(ctx, load(ctx), VOICE_FRESH, choice)
        val set = NewsPicker.pick(s.pool, Instant.now(), plan = choice.split(), exclude = given(s))
        val now = Instant.now()
        save(ctx, s.copy(given = s.given + set.associate { NewsPicker.key(it.title) to now }))
        return Page(set, nothingNew = set.isEmpty() && s.pool.isNotEmpty(), offline = !online && set.isEmpty())
    }

    /**
     * The one headline on the Day view: the top story from the saved headlines, downloaded again
     * only when they are older than [HEADLINE_FRESH]. Not marked as given, so voice news still
     * reads it out. Null when News is off or there is nothing (offline and nothing saved).
     */
    fun top(ctx: Context): Headline? {
        if (!Prefs(ctx).newsEnabled) return null
        val choice = Prefs(ctx).newsChoice
        val s0 = load(ctx)
        val (s, _) = pool(ctx, s0, HEADLINE_FRESH, choice)
        if (s != s0) save(ctx, s)
        return NewsPicker.pick(s.pool, Instant.now(), plan = choice.split(choice.topics.size)).firstOrNull()
    }

    fun clear(ctx: Context) {
        runCatching { file(ctx).delete() }
    }
}

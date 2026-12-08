package com.tempo.planner.core

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

/**
 * Downloads the headline feeds. Plain Java networking, no third-party code.
 *
 *  - HTTPS only, and only to hosts in [NewsSources.allowedHosts], also after a redirect.
 *  - No cookies, no personal data: the request is the same for every Tempo user.
 *  - Short timeouts, a size cap, and an overall deadline: a slow or missing feed never holds up the briefing.
 */
object NewsFetcher {
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 6_000
    private const val MAX_REDIRECTS = 3
    const val USER_AGENT = "Tempo/0.3 (personal briefing; headlines only)" // unchanged: same request for every user

    /** Fetches the feeds in parallel and returns up to [perTopic] picked headlines per topic (empty if nothing arrived in time). */
    fun fetchHeadlines(
        sources: List<NewsSource> = NewsSources.all,
        deadlineMs: Long = 9_000,
        perTopic: Int = 3,
        loader: (String) -> ByteArray? = NewsFetcher::download,
    ): List<Headline> {
        if (sources.isEmpty()) return emptyList()
        val pool = Executors.newFixedThreadPool(minOf(6, sources.size))
        try {
            val futures = sources.map { src -> pool.submit(Callable { loader(src.url)?.let { NewsParser.parse(it, src) } ?: emptyList() }) }
            val end = System.currentTimeMillis() + deadlineMs
            val all = futures.flatMap { f ->
                val left = (end - System.currentTimeMillis()).coerceAtLeast(1)
                runCatching { f.get(left, TimeUnit.MILLISECONDS) }.getOrElse { f.cancel(true); emptyList() }
            }
            return NewsPicker.pick(all, Instant.now(), perTopic = perTopic)
        } finally {
            pool.shutdownNow()
        }
    }

    /** One feed's bytes, or null on any problem. */
    fun download(url: String): ByteArray? {
        var current = url
        repeat(MAX_REDIRECTS + 1) {
            if (!NewsSources.isAllowedFeedUrl(current)) return null
            val conn = (URL(current).openConnection() as? HttpsURLConnection) ?: return null
            try {
                conn.instanceFollowRedirects = false // we check every redirect target ourselves
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS
                conn.useCaches = false
                conn.doInput = true
                conn.requestMethod = "GET"
                conn.setRequestProperty("User-Agent", USER_AGENT)
                conn.setRequestProperty("Accept", "application/rss+xml, application/atom+xml, application/xml;q=0.9, text/xml;q=0.8")
                conn.setRequestProperty("Accept-Encoding", "identity")
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: return null
                    current = URL(URL(current), loc).toString()
                    return@repeat
                }
                if (code != HttpURLConnection.HTTP_OK) return null
                val declared = conn.contentLengthLong
                if (declared > NewsParser.MAX_BYTES) return null
                conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > NewsParser.MAX_BYTES) return null
                    }
                    return out.toByteArray()
                }
            } catch (_: Exception) {
                return null
            } finally {
                conn.disconnect()
            }
        }
        return null
    }
}

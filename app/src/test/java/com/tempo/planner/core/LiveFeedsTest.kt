package com.tempo.planner.core

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Checks the real feeds over the internet. Skipped in normal test runs (they must work offline);
 * run with TEMPO_LIVE_FEEDS=1 to check that every listed feed still works.
 */
class LiveFeedsTest {
    @Test fun everyListedFeedStillWorks() {
        assumeTrue(System.getenv("TEMPO_LIVE_FEEDS") == "1")
        val broken = ArrayList<String>()
        NewsSources.all.forEach { src ->
            val bytes = NewsFetcher.download(src.url)
            val items = bytes?.let { NewsParser.parse(it, src) }.orEmpty()
            println("LIVE ${src.name} ${src.topic} ${src.region}: ${bytes?.size ?: 0} bytes, ${items.size} headlines, ${items.count { it.link != null }} links, ${items.count { it.published != null }} dated; first: ${items.firstOrNull()?.title}")
            if (items.size < 3) broken += src.url
        }
        val picked = NewsFetcher.fetchHeadlines()
        picked.forEach { println("PICK ${it.topic} · ${it.source} · ${it.title} · ${it.link}") }
        assertTrue("Broken feeds: $broken", broken.isEmpty())
        assertTrue("picked ${picked.size}", picked.size == 3 * NewsTopic.values().size)
    }
}

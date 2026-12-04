package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class NewsTest {
    private val bbc = NewsSource("BBC", NewsTopic.ECONOMY, "https://feeds.bbci.co.uk/news/business/rss.xml")
    private val dw = NewsSource("DW", NewsTopic.WORLD, "https://rss.dw.com/rdf/rss-en-world")
    private val now: Instant = Instant.parse("2026-12-04T07:30:00Z")

    private fun b(s: String) = s.toByteArray(Charsets.UTF_8)

    private val rss2 = """<?xml version="1.0" encoding="UTF-8"?>
        <rss version="2.0" xmlns:atom="http://www.w3.org/2005/Atom"><channel>
          <title><![CDATA[BBC News]]></title>
          <item><title><![CDATA[Interest rates held at 4%]]></title><link>https://www.bbc.co.uk/news/articles/abc</link>
            <pubDate>Fri, 04 Dec 2026 06:10:00 GMT</pubDate><description>&lt;img src="x"&gt; Long text</description></item>
          <item><title>Oil &amp; gas prices <![CDATA[<b>fall</b>]]></title><link>https://www.bbc.co.uk/news/articles/def</link>
            <pubDate>Fri, 04 Dec 2026 15:21 GMT</pubDate></item>
          <item><title>Not secure link</title><link>http://example.com/a</link></item>
          <item><title>   </title><link>https://www.bbc.co.uk/x</link></item>
        </channel></rss>"""

    private val rdf = """<?xml version="1.0" encoding="UTF-8"?>
        <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#" xmlns="http://purl.org/rss/1.0/" xmlns:dc="http://purl.org/dc/elements/1.1/">
          <channel rdf:about="https://rss.dw.com/x"><title>DW</title><items><rdf:Seq><rdf:li rdf:resource="https://www.dw.com/a"/></rdf:Seq></items></channel>
          <item rdf:about="https://www.dw.com/a"><title>Summit ends in Brussels</title><link>https://www.dw.com/a</link><dc:date>2026-12-04T05:00:00Z</dc:date></item>
        </rdf:RDF>"""

    private val atom = """<?xml version="1.0" encoding="utf-8"?>
        <feed xmlns="http://www.w3.org/2005/Atom"><title>X</title>
          <entry><title type="html">Markets open higher</title><link rel="alternate" href="https://example.org/m"/><updated>2026-12-04T06:00:00+01:00</updated></entry>
        </feed>"""

    // ---------------- parsing ----------------

    @Test fun parsesRss2TitlesLinksAndDates() {
        val list = NewsParser.parse(b(rss2), bbc)
        assertEquals(listOf("Interest rates held at 4%", "Oil & gas prices fall", "Not secure link"), list.map { it.title })
        assertEquals("https://www.bbc.co.uk/news/articles/abc", list[0].link)
        assertEquals(Instant.parse("2026-12-04T06:10:00Z"), list[0].published)
        assertEquals(Instant.parse("2026-12-04T15:21:00Z"), list[1].published) // CNBC-style date without seconds
        assertNull("http links are never opened", list[2].link)
        assertTrue(list.all { it.source == "BBC" && it.topic == NewsTopic.ECONOMY })
    }

    @Test fun parsesRdfFeeds() {
        val list = NewsParser.parse(b(rdf), dw)
        assertEquals(1, list.size)
        assertEquals("Summit ends in Brussels", list[0].title)
        assertEquals(Instant.parse("2026-12-04T05:00:00Z"), list[0].published)
    }

    @Test fun parsesAtomFeeds() {
        val list = NewsParser.parse(b(atom), dw)
        assertEquals("Markets open higher", list.single().title)
        assertEquals("https://example.org/m", list.single().link)
        assertEquals(Instant.parse("2026-12-04T05:00:00Z"), list.single().published)
    }

    @Test fun rejectsAnythingThatIsNotAFeed() {
        assertTrue(NewsParser.parse(b("<html><body><item><title>Hi there</title></item></body></html>"), bbc).isEmpty())
        assertTrue(NewsParser.parse(b("not xml at all"), bbc).isEmpty())
        assertTrue(NewsParser.parse(ByteArray(0), bbc).isEmpty())
    }

    // ---------------- safety ----------------

    @Test fun refusesExternalEntityAttack() {
        val xxe = """<?xml version="1.0"?><!DOCTYPE rss [<!ENTITY x SYSTEM "file:///etc/passwd">]>
            <rss><channel><item><title>&x;</title><link>https://a.b/c</link></item></channel></rss>"""
        assertTrue(NewsParser.parse(b(xxe), bbc).isEmpty())
    }

    @Test fun refusesEntityExpansionBomb() {
        val bomb = """<?xml version="1.0"?><!DOCTYPE lolz [<!ENTITY lol "lol"><!ENTITY lol2 "&lol;&lol;&lol;&lol;">]>
            <rss><channel><item><title>&lol2;</title></item></channel></rss>"""
        assertTrue(NewsParser.parse(b(bomb), bbc).isEmpty())
    }

    @Test fun refusesLowercaseDoctypeAndUtf16() {
        assertFalse(NewsParser.looksSafe(b("<?xml version='1.0'?><!doctype rss><rss/>")))
        assertFalse(NewsParser.looksSafe("<rss/>".toByteArray(Charsets.UTF_16)))
        assertTrue(NewsParser.looksSafe(b(rss2)))
    }

    @Test fun refusesOversizedFeeds() {
        val big = b(rss2.replace("<title><![CDATA[BBC News]]></title>", "<title>" + "x".repeat(NewsParser.MAX_BYTES) + "</title>"))
        assertTrue(NewsParser.parse(big, bbc).isEmpty())
    }

    @Test fun limitsItemCount() {
        val many = "<rss><channel>" + (1..200).joinToString("") { "<item><title>Story number $it</title></item>" } + "</channel></rss>"
        assertEquals(NewsParser.MAX_ITEMS, NewsParser.parse(b(many), bbc).size)
    }

    @Test fun titlesArePlainTextOnly() {
        assertEquals("Hello world", NewsParser.cleanTitle("Hello <b>world</b>"))
        assertEquals("It’s fine", NewsParser.cleanTitle("It&#8217;s fine"))
        assertEquals("A & B", NewsParser.cleanTitle("A &amp; B"))
        assertEquals("Tab and newline", NewsParser.cleanTitle("Tab\tand\nnewline"))
        assertNull(NewsParser.cleanTitle("  "))
        val long = NewsParser.cleanTitle("word ".repeat(100))!!
        assertTrue(long.length <= NewsParser.MAX_TITLE)
        assertFalse(NewsParser.cleanTitle("&lt;img src=x onerror=alert(1)&gt;Rates")!!.contains("<"))
    }

    @Test fun onlyPlainHttpsLinksAreKept() {
        assertEquals("https://www.ft.com/content/1", NewsParser.cleanLink(" https://www.ft.com/content/1 "))
        assertNull(NewsParser.cleanLink("http://www.ft.com/content/1"))
        assertNull(NewsParser.cleanLink("javascript:alert(1)"))
        assertNull(NewsParser.cleanLink("intent://scan/#Intent;end"))
        assertNull(NewsParser.cleanLink("file:///sdcard/x"))
        assertNull(NewsParser.cleanLink("https://user:pass@evil.com/"))
        assertNull(NewsParser.cleanLink("https://a.com/x y"))
    }

    @Test fun onlyListedNewsSitesAreContacted() {
        NewsSources.all.forEach { assertTrue(it.url, NewsSources.isAllowedFeedUrl(it.url)) }
        assertFalse(NewsSources.isAllowedFeedUrl("http://feeds.bbci.co.uk/news/world/rss.xml"))
        assertFalse(NewsSources.isAllowedFeedUrl("https://evil.example.com/rss"))
        assertFalse(NewsSources.isAllowedFeedUrl("https://feeds.bbci.co.uk.evil.com/rss"))
        assertFalse(NewsSources.isAllowedFeedUrl("https://user@feeds.bbci.co.uk/rss"))
        assertFalse(NewsSources.isAllowedFeedUrl("https://feeds.bbci.co.uk:8443/rss"))
        assertTrue(NewsSources.allSecure())
    }

    @Test fun downloadRefusesUrlsOutsideTheList() {
        assertNull(NewsFetcher.download("https://example.com/rss"))
        assertNull(NewsFetcher.download("http://feeds.bbci.co.uk/news/world/rss.xml"))
    }

    @Test fun sourcesAreBalanced() {
        val economy = NewsSources.all.filter { it.topic == NewsTopic.ECONOMY }
        val world = NewsSources.all.filter { it.topic == NewsTopic.WORLD }
        assertTrue(economy.size >= 3 && world.size >= 3)
        assertTrue(economy.map { it.name }.distinct().size == economy.size)
        assertTrue(world.map { it.name }.distinct().size == world.size)
    }

    // ---------------- picking ----------------

    private fun h(t: String, src: String, topic: NewsTopic, hoursAgo: Long? = 1) =
        Headline(t, "https://x.com/$src", src, topic, hoursAgo?.let { now.minusSeconds(it * 3600) })

    @Test fun picksThreePerTopicOneFromEachOutletFirst() {
        val all = listOf(
            h("BBC econ 1", "BBC", NewsTopic.ECONOMY), h("BBC econ 2", "BBC", NewsTopic.ECONOMY), h("BBC econ 3", "BBC", NewsTopic.ECONOMY),
            h("FT econ 1", "FT", NewsTopic.ECONOMY), h("CNBC econ 1", "CNBC", NewsTopic.ECONOMY),
            h("BBC world 1", "BBC", NewsTopic.WORLD), h("BBC world 2", "BBC", NewsTopic.WORLD),
            h("AJ world 1", "AJ", NewsTopic.WORLD),
        )
        val p = NewsPicker.pick(all, now)
        assertEquals(listOf("BBC econ 1", "FT econ 1", "CNBC econ 1"), p.filter { it.topic == NewsTopic.ECONOMY }.map { it.title })
        assertEquals(listOf("BBC world 1", "AJ world 1", "BBC world 2"), p.filter { it.topic == NewsTopic.WORLD }.map { it.title })
    }

    @Test fun skipsOldStoriesAndRepeats() {
        val all = listOf(
            h("Old news", "BBC", NewsTopic.WORLD, hoursAgo = 60),
            h("Ceasefire agreed", "BBC", NewsTopic.WORLD),
            h("Ceasefire agreed!", "AJ", NewsTopic.WORLD),
            h("Undated story", "DW", NewsTopic.WORLD, hoursAgo = null),
        )
        assertEquals(listOf("Ceasefire agreed", "Undated story"), NewsPicker.pick(all, now).map { it.title })
    }

    @Test fun nothingToPickGivesEmptyList() {
        assertTrue(NewsPicker.pick(emptyList(), now).isEmpty())
    }

    @Test fun fetchNeverWaitsPastTheDeadline() {
        val start = System.currentTimeMillis()
        val result = NewsFetcher.fetchHeadlines(deadlineMs = 300) { Thread.sleep(5_000); null }
        assertTrue(result.isEmpty())
        assertTrue(System.currentTimeMillis() - start < 3_000)
    }

    @Test fun fetchUsesParsedFeeds() {
        val feed = "<rss><channel><item><title>Fresh story</title><link>https://www.bbc.co.uk/a</link></item></channel></rss>"
        val result = NewsFetcher.fetchHeadlines(sources = listOf(bbc), deadlineMs = 2_000) { b(feed) }
        assertEquals(listOf("Fresh story"), result.map { it.title })
    }

    @Test fun futureDatedStoriesAreIgnored() {
        val all = listOf(h("From the future", "BBC", NewsTopic.ECONOMY, hoursAgo = -10), h("Today", "FT", NewsTopic.ECONOMY))
        assertEquals(listOf("Today"), NewsPicker.pick(all, now).map { it.title })
    }

    @Test fun askingAgainGivesTheNextHeadlinesThenNone() {
        val pool = (1..4).flatMap { i ->
            listOf(h("BBC econ $i", "BBC", NewsTopic.ECONOMY), h("FT econ $i", "FT", NewsTopic.ECONOMY), h("World $i", "AJ", NewsTopic.WORLD))
        }
        val given = HashSet<String>()
        fun page() = NewsPicker.pick(pool, now, exclude = given).also { p -> p.forEach { given += NewsPicker.key(it.title) } }.map { it.title }
        assertEquals(listOf("BBC econ 1", "FT econ 1", "BBC econ 2", "World 1", "World 2", "World 3"), page())
        assertEquals(listOf("BBC econ 3", "FT econ 2", "BBC econ 4", "World 4"), page())
        assertEquals(listOf("FT econ 3", "FT econ 4"), page())
        assertTrue("nothing new left", page().isEmpty())
    }

    @Test fun aRepeatedStoryFromAFreshDownloadCountsAsAlreadyGiven() {
        val given = setOf(NewsPicker.key("Ceasefire agreed"))
        val fresh = listOf(h("Ceasefire agreed!", "BBC", NewsTopic.WORLD), h("New story", "AJ", NewsTopic.WORLD))
        assertEquals(listOf("New story"), NewsPicker.pick(fresh, now, exclude = given).map { it.title })
    }

    @Test fun recognisesMoreNews() {
        listOf("more news", "Any more headlines?", "next headlines", "Κι άλλες ειδήσεις", "give me more news")
            .forEach { assertTrue(it, NewsSpeech.isMoreNews(it, afterNews = false)) }
        listOf("more", "Κι άλλα", "anything else?", "what else")
            .forEach {
                assertTrue(it, NewsSpeech.isMoreNews(it, afterNews = true))
                assertFalse(it, NewsSpeech.isMoreNews(it, afterNews = false))
            }
        assertFalse(NewsSpeech.isMoreNews("more time for the Visa call", afterNews = true))
    }

    // ---------------- speech ----------------

    @Test fun recognisesNewsRequestsButNotAppointments() {
        listOf("What's the news?", "what are the headlines", "read me the news", "news", "Headlines please", "Τι νέα;", "Πες μου τις ειδήσεις", "ειδήσεις")
            .forEach { assertTrue(it, NewsSpeech.isNewsRequest(it)) }
        listOf("Call with Fox News tomorrow at 3", "Remind me to read the news report at 9", "what do i have today")
            .forEach { assertFalse(it, NewsSpeech.isNewsRequest(it)) }
    }

    @Test fun speechListsHeadlinesByTopic() {
        val s = NewsSpeech.speech(listOf(h("Rates held.", "BBC", NewsTopic.ECONOMY), h("Summit ends", "DW", NewsTopic.WORLD)), greek = false)
        assertEquals("Here are the headlines. Economy: Rates held. World: Summit ends.", s)
        assertEquals("", NewsSpeech.speech(emptyList(), greek = false))
        assertNotNull(NewsSpeech.speech(listOf(h("x y z", "BBC", NewsTopic.WORLD)), greek = true))
    }
}

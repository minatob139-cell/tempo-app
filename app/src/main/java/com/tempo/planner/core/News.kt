package com.tempo.planner.core

import java.io.ByteArrayInputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

/*
 * News headlines for the morning briefing.
 *
 * Safety rules (all enforced here, and tested in NewsTest):
 *  - Only the fixed feeds below are ever contacted, only over HTTPS.
 *  - Only headline titles and article links are kept. No pictures, no scripts, no page content.
 *  - Feeds with a DOCTYPE or ENTITY declaration are refused before parsing (blocks XML entity attacks).
 *  - Size, item-count and title-length limits.
 *  - Nothing about the user is sent: the request carries no personal data and no cookies.
 */

enum class NewsTopic(val label: String, val labelEl: String) {
    TOP("Top stories", "Κύριες ειδήσεις"),
    ECONOMY("Economy", "Οικονομία"),
    BUSINESS("Business", "Επιχειρήσεις"),
    SPORT("Sport", "Αθλητικά");

    companion object {
        /** Saved names; "WORLD" is what the top stories were called before topics could be chosen. */
        fun parse(name: String?): NewsTopic? = when (name) {
            "WORLD" -> TOP
            null -> null
            else -> values().firstOrNull { it.name == name }
        }
    }
}

/** Where the headlines come from: Greek outlets (in Greek), international outlets (in English), or both. */
enum class NewsRegion(val label: String, val labelEl: String) {
    GREECE("Greece", "Ελλάδα"),
    WORLD("World", "Κόσμος"),
    BOTH("Both", "Και τα δύο");

    fun includes(r: NewsRegion) = this == BOTH || this == r
}

data class NewsSource(val name: String, val topic: NewsTopic, val url: String, val region: NewsRegion = NewsRegion.WORLD)

data class Headline(
    val title: String,
    /** Article link, always https; null if the feed gave none we trust. */
    val link: String?,
    val source: String,
    val topic: NewsTopic,
    val published: Instant? = null,
) {
    /** Written in Greek (Greek outlets): read aloud only by the Greek voice. */
    val greek: Boolean get() = title.count { it in '\u0370'..'\u03FF' || it in '\u1F00'..'\u1FFF' } * 3 >= title.count { it.isLetter() }
}

/**
 * What you chose in Settings → News: which topics (one or more, in this order), from where, and how
 * many headlines in all. The total is shared between the topics, so the spoken brief stays short.
 */
data class NewsChoice(
    val topics: List<NewsTopic> = DEFAULT_TOPICS,
    val region: NewsRegion = NewsRegion.WORLD,
    val count: Int = DEFAULT_COUNT,
) {
    /** The feeds to download for this choice: only these are contacted. */
    fun sources(): List<NewsSource> {
        val chosen = NewsSources.all.filter { it.topic in topics && region.includes(it.region) }
        if (region != NewsRegion.BOTH) return chosen
        // Both: Greek and international outlets take turns, so the round-robin pick mixes them.
        val gr = chosen.filter { it.region == NewsRegion.GREECE }
        val world = chosen.filter { it.region == NewsRegion.WORLD }
        return (0 until maxOf(gr.size, world.size)).flatMap { i -> listOfNotNull(gr.getOrNull(i), world.getOrNull(i)) }
    }

    /** How many headlines each topic gets: [total] shared out in topic order (5 over two topics = 3 + 2). */
    fun split(total: Int = count): Map<NewsTopic, Int> {
        if (topics.isEmpty() || total <= 0) return emptyMap()
        val out = LinkedHashMap<NewsTopic, Int>()
        topics.forEachIndexed { i, t ->
            val n = total / topics.size + if (i < total % topics.size) 1 else 0
            if (n > 0) out[t] = n
        }
        return out
    }

    /** Adds or removes [t]; the last topic can't be removed. New topics go after the ones already chosen. */
    fun toggle(t: NewsTopic): NewsChoice = when {
        t !in topics -> copy(topics = topics + t)
        topics.size == 1 -> this
        else -> copy(topics = topics - t)
    }

    /** Same key = same feeds; a change means the saved headlines are downloaded again. */
    fun key(): String = region.name + ":" + topics.joinToString(",") { it.name }

    fun encode(): String = key() + ":" + count

    companion object {
        val DEFAULT_TOPICS = listOf(NewsTopic.TOP, NewsTopic.ECONOMY)
        const val DEFAULT_COUNT = 5
        val COUNTS = listOf(3, 5, 8)

        /** Reads what [encode] saved; anything unexpected falls back to the defaults. */
        fun decode(s: String?): NewsChoice {
            val parts = s?.split(":") ?: return NewsChoice()
            if (parts.size != 3) return NewsChoice()
            val region = NewsRegion.values().firstOrNull { it.name == parts[0] } ?: NewsRegion.WORLD
            val topics = parts[1].split(",").mapNotNull { NewsTopic.parse(it) }.distinct()
            val count = parts[2].toIntOrNull()?.takeIf { it in COUNTS } ?: DEFAULT_COUNT
            return NewsChoice(topics.ifEmpty { DEFAULT_TOPICS }, region, count)
        }
    }
}

object NewsSources {
    /**
     * Established outlets per topic and region. International: UK and German public broadcasters,
     * US business and public radio, European and Middle East international channels. Greece: the
     * public broadcaster (ERT), national papers and the main business and sports sites. Each URL
     * was checked to return a working feed without DTDs (December 2026). The order is the order
     * they are picked from.
     */
    val all: List<NewsSource> = listOf(
        // International, in English
        NewsSource("BBC", NewsTopic.TOP, "https://feeds.bbci.co.uk/news/world/rss.xml"),
        NewsSource("Al Jazeera", NewsTopic.TOP, "https://www.aljazeera.com/xml/rss/all.xml"),
        NewsSource("DW", NewsTopic.TOP, "https://rss.dw.com/rdf/rss-en-world"),
        NewsSource("France 24", NewsTopic.TOP, "https://www.france24.com/en/rss"),
        NewsSource("NPR", NewsTopic.TOP, "https://feeds.npr.org/1004/rss.xml"),
        NewsSource("BBC", NewsTopic.ECONOMY, "https://feeds.bbci.co.uk/news/business/rss.xml"),
        NewsSource("Financial Times", NewsTopic.ECONOMY, "https://www.ft.com/global-economy?format=rss"),
        NewsSource("CNBC", NewsTopic.ECONOMY, "https://www.cnbc.com/id/20910258/device/rss/rss.html"),
        NewsSource("The Guardian", NewsTopic.ECONOMY, "https://www.theguardian.com/business/economics/rss"),
        NewsSource("DW", NewsTopic.ECONOMY, "https://rss.dw.com/rdf/rss-en-bus"),
        NewsSource("CNBC", NewsTopic.BUSINESS, "https://www.cnbc.com/id/10001147/device/rss/rss.html"),
        NewsSource("The Guardian", NewsTopic.BUSINESS, "https://www.theguardian.com/business/rss"),
        NewsSource("France 24", NewsTopic.BUSINESS, "https://www.france24.com/en/business-tech/rss"),
        NewsSource("NPR", NewsTopic.BUSINESS, "https://feeds.npr.org/1006/rss.xml"),
        NewsSource("BBC Sport", NewsTopic.SPORT, "https://feeds.bbci.co.uk/sport/rss.xml"),
        NewsSource("The Guardian", NewsTopic.SPORT, "https://www.theguardian.com/sport/rss"),
        NewsSource("Sky Sports", NewsTopic.SPORT, "https://www.skysports.com/rss/12040"),
        NewsSource("France 24", NewsTopic.SPORT, "https://www.france24.com/en/sport/rss"),
        NewsSource("DW", NewsTopic.SPORT, "https://rss.dw.com/rdf/rss-en-sports"),
        // Greece, in Greek
        NewsSource("ΕΡΤ", NewsTopic.TOP, "https://www.ertnews.gr/feed/", NewsRegion.GREECE),
        NewsSource("Καθημερινή", NewsTopic.TOP, "https://feeds.feedburner.com/kathimerini/DJpy", NewsRegion.GREECE),
        NewsSource("Ναυτεμπορική", NewsTopic.TOP, "https://www.naftemporiki.gr/feed/", NewsRegion.GREECE),
        NewsSource("Το Βήμα", NewsTopic.TOP, "https://www.tovima.gr/feed/", NewsRegion.GREECE),
        NewsSource("ΣΚΑΪ", NewsTopic.TOP, "https://www.skai.gr/feed.xml", NewsRegion.GREECE),
        NewsSource("ΟΤ", NewsTopic.ECONOMY, "https://www.ot.gr/feed/", NewsRegion.GREECE),
        NewsSource("Το Βήμα", NewsTopic.ECONOMY, "https://www.tovima.gr/category/finance/feed/", NewsRegion.GREECE),
        NewsSource("in.gr", NewsTopic.ECONOMY, "https://www.in.gr/economy/feed/", NewsRegion.GREECE),
        NewsSource("newsit", NewsTopic.ECONOMY, "https://www.newsit.gr/category/oikonomia/feed/", NewsRegion.GREECE),
        NewsSource("Business Daily", NewsTopic.BUSINESS, "https://www.businessdaily.gr/rss.xml", NewsRegion.GREECE),
        NewsSource("mononews", NewsTopic.BUSINESS, "https://www.mononews.gr/feed", NewsRegion.GREECE),
        NewsSource("newmoney", NewsTopic.BUSINESS, "https://www.newmoney.gr/feed/", NewsRegion.GREECE),
        NewsSource("powergame", NewsTopic.BUSINESS, "https://www.powergame.gr/feed/", NewsRegion.GREECE),
        NewsSource("ΕΡΤ Sports", NewsTopic.SPORT, "https://www.ertsports.gr/feed/", NewsRegion.GREECE),
        NewsSource("Gazzetta", NewsTopic.SPORT, "https://www.gazzetta.gr/rss", NewsRegion.GREECE),
        NewsSource("Novasports", NewsTopic.SPORT, "https://www.novasports.gr/feed/", NewsRegion.GREECE),
        NewsSource("Sportime", NewsTopic.SPORT, "https://sportime.gr/feed", NewsRegion.GREECE),
        NewsSource("in.gr", NewsTopic.SPORT, "https://www.in.gr/sports/feed/", NewsRegion.GREECE),
    )

    /** The only hosts Vektor will ever connect to (redirects to any other host are refused). */
    val allowedHosts: Set<String> = all.map { hostOf(it.url)!! }.toSet()

    /** Names for the privacy note in Settings. */
    val outletNames: List<String> = all.map { it.name }.distinct()

    /** The outlets a choice can contact (for the privacy note). */
    fun outletNames(choice: NewsChoice): List<String> = choice.sources().map { it.name }.distinct()

    fun allSecure(): Boolean = all.all { it.url.startsWith("https://") }

    fun isAllowedFeedUrl(url: String): Boolean {
        if (!url.startsWith("https://")) return false
        val host = hostOf(url) ?: return false
        return host in allowedHosts
    }

    fun hostOf(url: String): String? = runCatching {
        val u = java.net.URI(url)
        if (u.userInfo != null) return null // no "user@host" tricks
        if (u.port != -1 && u.port != 443) return null
        u.host?.lowercase(Locale.ROOT)
    }.getOrNull()
}

object NewsParser {
    const val MAX_BYTES = 1_000_000
    const val MAX_ITEMS = 40
    const val MAX_TITLE = 200

    /** Parses an RSS 2.0, RSS 1.0 (RDF) or Atom feed. Returns an empty list for anything unexpected. */
    fun parse(bytes: ByteArray, source: NewsSource): List<Headline> {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return emptyList()
        if (!looksSafe(bytes)) return emptyList()
        val doc = runCatching { newBuilder().parse(ByteArrayInputStream(bytes)) }.getOrNull() ?: return emptyList()
        val root = doc.documentElement ?: return emptyList()
        val rootName = localName(root)
        if (rootName != "rss" && rootName != "RDF" && rootName != "feed") return emptyList()

        val items = elementsNamed(root, setOf("item", "entry")).take(MAX_ITEMS)
        return items.mapNotNull { item ->
            val title = cleanTitle(childText(item, "title") ?: return@mapNotNull null) ?: return@mapNotNull null
            val link = cleanLink(childText(item, "link")?.takeIf { it.isNotBlank() } ?: atomLink(item))
            val date = (childText(item, "pubDate") ?: childText(item, "date") ?: childText(item, "published") ?: childText(item, "updated"))
                ?.let { parseDate(it) }
            Headline(title, link, source.name, source.topic, date)
        }
    }

    /**
     * Refuse DTDs and entity declarations outright: news feeds don't need them, and they are how
     * XML parsers get tricked into reading files or the network. Also refuse UTF-16/32, where
     * this byte-level check would not see the markers.
     */
    fun looksSafe(bytes: ByteArray): Boolean {
        val head = bytes.copyOfRange(0, minOf(bytes.size, 256))
        if (head.size >= 2 && ((head[0] == 0xFE.toByte() && head[1] == 0xFF.toByte()) || (head[0] == 0xFF.toByte() && head[1] == 0xFE.toByte()))) return false
        if (head.any { it == 0.toByte() }) return false
        val text = String(bytes, Charsets.ISO_8859_1).uppercase(Locale.ROOT)
        return "<!DOCTYPE" !in text && "<!ENTITY" !in text
    }

    private fun newBuilder() = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        isValidating = false
        isExpandEntityReferences = false
        isCoalescing = true
        // Defence in depth; not every platform parser knows every switch, so each is optional.
        runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        runCatching { isXIncludeAware = false }
    }.newDocumentBuilder().apply {
        setEntityResolver { _, _ -> throw IllegalStateException("external entities are not allowed") }
        setErrorHandler(null)
    }

    private fun localName(n: Node): String = n.nodeName.substringAfter(':')

    private fun elementsNamed(root: Element, names: Set<String>): List<Element> {
        val out = ArrayList<Element>()
        fun walk(n: Node, depth: Int) {
            if (depth > 6 || out.size >= MAX_ITEMS) return
            val kids = n.childNodes
            for (i in 0 until kids.length) {
                val k = kids.item(i)
                if (k is Element) {
                    if (localName(k) in names) out += k else walk(k, depth + 1)
                }
            }
        }
        walk(root, 0)
        return out
    }

    private fun childText(item: Element, name: String): String? {
        val kids = item.childNodes
        for (i in 0 until kids.length) {
            val k = kids.item(i)
            if (k is Element && localName(k) == name) return k.textContent
        }
        return null
    }

    private fun atomLink(item: Element): String? {
        val kids = item.childNodes
        var any: String? = null
        for (i in 0 until kids.length) {
            val k = kids.item(i)
            if (k is Element && localName(k) == "link") {
                val href = k.getAttribute("href").takeIf { it.isNotBlank() } ?: continue
                val rel = k.getAttribute("rel")
                if (rel.isBlank() || rel == "alternate") return href
                if (any == null) any = href
            }
        }
        return any
    }

    private val TAG = Regex("<[^>]{0,500}>")
    private val NUM_ENTITY = Regex("&#(x?)([0-9a-fA-F]{1,6});")
    private val SPACE = Regex("\\s+")
    private val NAMED = mapOf("&amp;" to "&", "&quot;" to "\"", "&apos;" to "'", "&#39;" to "'", "&lt;" to "<", "&gt;" to ">", "&nbsp;" to " ")

    /** Plain text only: strips any markup, decodes leftover entities, removes control characters. */
    fun cleanTitle(raw: String): String? {
        var s = raw.replace(TAG, " ")
        s = NUM_ENTITY.replace(s) { m ->
            val code = runCatching { m.groupValues[2].toInt(if (m.groupValues[1].isNotEmpty()) 16 else 10) }.getOrNull()
            if (code != null && code in 0x20..0x10FFFF && code !in 0xD800..0xDFFF) String(Character.toChars(code)) else " "
        }
        NAMED.forEach { (k, v) -> s = s.replace(k, v) }
        s = s.replace(TAG, " ") // markup that was hidden behind entities
        s = buildString { s.forEach { append(if (it.isISOControl()) ' ' else it) } }
        s = s.replace(SPACE, " ").trim()
        if (s.length < 3) return null
        if (s.length > MAX_TITLE) s = s.take(MAX_TITLE - 1).trimEnd() + "…"
        return s
    }

    /** Only plain https links; anything else is dropped (the headline still shows, just not tappable). */
    fun cleanLink(raw: String?): String? {
        val s = raw?.trim() ?: return null
        if (!s.startsWith("https://") || s.length > 2000 || s.any { it.isWhitespace() || it.isISOControl() }) return null
        val u = runCatching { java.net.URI(s) }.getOrNull() ?: return null
        if (u.host.isNullOrBlank() || u.userInfo != null) return null
        return s
    }

    private val RFC_FORMATS = listOf(
        "EEE, d MMM yyyy HH:mm:ss Z", "EEE, d MMM yyyy HH:mm:ss z", "EEE, d MMM yyyy HH:mm Z", "EEE, d MMM yyyy HH:mm z",
        "d MMM yyyy HH:mm:ss Z", "d MMM yyyy HH:mm:ss z",
    ).map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

    fun parseDate(raw: String): Instant? {
        val s = raw.trim().replace(SPACE, " ")
        runCatching { return OffsetDateTime.parse(s).toInstant() }
        runCatching { return Instant.parse(s) }
        runCatching { return LocalDateTime.parse(s).toInstant(ZoneOffset.UTC) }
        for (f in RFC_FORMATS) runCatching { return ZonedDateTime.parse(s, f).toInstant() }
        return null
    }
}

object NewsPicker {
    /** [perTopic] headlines for every topic (the pool of saved headlines uses this). */
    fun pick(
        all: List<Headline>,
        now: Instant,
        perTopic: Int = 3,
        maxAgeHours: Long = 36,
        exclude: Set<String> = emptySet(),
    ): List<Headline> = pick(all, now, NewsTopic.values().associateWith { perTopic }, maxAgeHours, exclude)

    /**
     * Picks headlines per topic as [plan] says (topic -> how many, in that order), taking each
     * outlet's top story in turn so no single outlet dominates, skipping repeats and anything older
     * than [maxAgeHours] hours.
     */
    fun pick(
        all: List<Headline>,
        now: Instant,
        plan: Map<NewsTopic, Int>,
        maxAgeHours: Long = 36,
        exclude: Set<String> = emptySet(),
    ): List<Headline> {
        val oldest = now.minusSeconds(maxAgeHours * 3600)
        val out = ArrayList<Headline>()
        val seen = HashSet<String>(exclude)
        for ((topic, wanted) in plan) {
            if (wanted <= 0) continue
            val bySource = LinkedHashMap<String, ArrayDeque<Headline>>()
            all.filter { it.topic == topic && (it.published == null || (it.published.isAfter(oldest) && !it.published.isAfter(now.plusSeconds(3600)))) }
                .forEach { bySource.getOrPut(it.source) { ArrayDeque() }.addLast(it) }
            val chosen = ArrayList<Headline>()
            while (chosen.size < wanted && bySource.values.any { it.isNotEmpty() }) {
                for (q in bySource.values) {
                    if (chosen.size >= wanted) break
                    while (q.isNotEmpty()) {
                        val h = q.removeFirst()
                        if (seen.add(key(h.title))) { chosen += h; break }
                    }
                }
            }
            out += chosen
        }
        return out
    }

    /** Same story, same key (ignores case, punctuation and small endings). */
    fun key(title: String) = title.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }.take(60)
}

object NewsSpeech {
    // Whole-request patterns only, so "Call with Fox News at 3" still creates an appointment.
    private val ASK = Regex(
        "^(?:hey |ok |okay |tempo,? )?(?:" +
            "(?:what'?s|what is|what are) (?:in )?(?:the |today'?s )?(?:news|headlines|top stories)(?: today)?" +
            "|(?:read|tell|give|show) me (?:the |today'?s )?(?:news|headlines|top stories)" +
            "|(?:the |today'?s )?(?:news|headlines|top stories)(?: please| today)?" +
            "|any news" +
            "|(?:πεσ μου |διαβασε μου |δειξε μου )?(?:τισ |τα )?(?:ειδησεισ|νεα|τιτλουσ ειδησεων|πρωτοσελιδα)(?: σημερα)?" +
            "|(?:τι|ποιεσ|ποια) (?:ειναι )?(?:οι |τα )?(?:ειδησεισ|νεα)(?: εχουμε| υπαρχουν)?(?: σημερα)?" +
            "|τι νεα(?: εχουμε)?(?: σημερα)?" +
            ")[.!?]*$",
    )

    // "More news", or a bare "more" / «κι άλλα» right after the headlines.
    private val MORE = Regex(
        "^(?:hey |ok |okay |tempo,? )?(?:" +
            "(?:any |some )?more (?:news|headlines|stories)(?: please)?" +
            "|(?:the )?next (?:news|headlines|stories)" +
            "|(?:read me |give me |tell me )?(?:more|other) (?:news|headlines)" +
            "|(?:κι|και) αλλεσ ειδησεισ|αλλεσ ειδησεισ|περισσοτερεσ ειδησεισ|κι αλλα νεα|και αλλα νεα" +
            ")[.!?]*$",
    )
    private val MORE_SHORT = Regex(
        "^(?:more|any more|anything else|next|what else|(?:κι|και) αλλα|αλλα|τι αλλο|περισσοτερα|επομενα)(?: please)?[.!?]*$",
    )

    fun isNewsRequest(text: String): Boolean = ASK.matches(normalize(text))

    /** [afterNews]: the last thing Tempo showed was headlines, so a bare "more" means more news. */
    fun isMoreNews(text: String, afterNews: Boolean): Boolean {
        val t = normalize(text)
        return MORE.matches(t) || (afterNews && MORE_SHORT.matches(t))
    }

    private fun normalize(t: String): String =
        java.text.Normalizer.normalize(t.lowercase(Locale.ROOT).trim(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace('ς', 'σ')
            .replace(Regex("[,;:]"), "")
            .replace(Regex("\\s+"), " ")

    /**
     * What Vektor says after the schedule. Each voice reads the headlines in its own language (Greek
     * outlets for the Greek voice, international ones for the English voice) and points to the
     * screen for the rest.
     */
    fun speech(headlines: List<Headline>, greek: Boolean): String {
        if (headlines.isEmpty()) return ""
        val mine = headlines.filter { it.greek == greek }
        if (mine.isEmpty()) return if (greek) "Οι τίτλοι ειδήσεων είναι στην οθόνη." else "The headlines are on the screen."
        val parts = NewsTopic.values().mapNotNull { t ->
            val hs = mine.filter { it.topic == t }
            if (hs.isEmpty()) null else "${if (greek) t.labelEl else t.label}: " + hs.joinToString(" ") { it.title.trimEnd('.', ' ') + "." }
        }
        val head = if (greek) "Οι τίτλοι ειδήσεων. " else "Here are the headlines. "
        val rest = if (mine.size < headlines.size) (if (greek) " Περισσότεροι τίτλοι στην οθόνη." else " More headlines are on the screen.") else ""
        return head + parts.joinToString(" ") + rest
    }
}

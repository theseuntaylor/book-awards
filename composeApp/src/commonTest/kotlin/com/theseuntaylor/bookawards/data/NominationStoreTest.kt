package com.theseuntaylor.bookawards.data

import com.russhwolf.settings.MapSettings
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// How the store can go wrong. On start: showing an older cached download over newer bundled data (after an
// app update), or ignoring a newer one; showing a broken or empty cache; sending a stale ETag, so a 304 hides
// newer data; and starting again (on rotation) re-reading files and re-checking. On refresh: checking against
// nothing before anything is loaded; replacing data with a broken, older, same-age or truncated file;
// replacing it without caching it, so the next launch goes back to old data; not remembering the new ETag;
// counting changed entries as new, or new entries as none; dropping an update that only changes entries; and
// losing reading statuses when a book gains a Wikidata ID. After a failed start (the bundled file can't be
// read): staying empty for good, because a later start or refresh never tries loading again.
class NominationStoreTest {

    private val settings = MapSettings()
    private val cache = DownloadCache(settings, "nominationCache")
    private val readingList = ReadingList(settings)
    private val requests = mutableListOf<HttpRequestData>()
    private val responses = ArrayDeque<Pair<HttpStatusCode, Pair<String, String?>>>()

    private lateinit var store: NominationStore
    private var bundledReads = 0
    private var bundledFailures = 0

    private fun storeTest(body: suspend TestScope.() -> Unit) = runTest {
        store = NominationStore(
            RemoteFile(
                mockClient { request ->
                    requests += request
                    val (status, body) = responses.removeFirst()
                    val headers = body.second?.let { headersOf(HttpHeaders.ETag, it) } ?: headersOf()
                    respond(body.first, status, headers)
                },
                "https://example.test/awards.json"
            ),
            cache,
            readingList,
            loadBundledText = {
                bundledReads++
                if (bundledFailures-- > 0) error("bundled file unreadable")
                bundledText
            }
        )
        body()
    }

    private fun respondNext(status: HttpStatusCode, body: String = "", etag: String? = null) {
        responses += status to (body to etag)
    }

    private fun awardsFile(generatedAt: String?, nominations: List<Nomination>): String = buildJsonObject {
        if (generatedAt != null) put("generatedAt", generatedAt)
        put("nominations", Json.encodeToJsonElement(ListSerializer(Nomination.serializer()), nominations))
    }.toString()

    // Stands in for the awards file shipped with the app.
    private val bundledNominations = listOf(
        Nomination(Award.BOOKER, 2025, "Flesh", "David Szalay", NominationStatus.WINNER, "Q1"),
        Nomination(Award.BOOKER, 2025, "The Land in Winter", "Andrew Miller", NominationStatus.SHORTLIST, "Q2"),
        Nomination(Award.PULITZER, 2025, "James", "Percival Everett", NominationStatus.WINNER, "Q3"),
        Nomination(Award.PULITZER, 2025, "Tiny Shoes", "Karen Russell", NominationStatus.FINALIST),
        Nomination(Award.NATIONAL_BOOK_AWARD, 2025, "The True True Story", "Rabih Alameddine", NominationStatus.WINNER),
        Nomination(Award.NATIONAL_BOOK_AWARD, 2025, "Angel Down", "Daniel Kraus", NominationStatus.FINALIST)
    )
    private val bundledAt = "2026-09-27T22:55:01.561Z"
    private val bundledText get() = awardsFile(bundledAt, bundledNominations)
    private fun bundled() = AwardsData(bundledAt, bundledNominations)

    private val later = "9999-01-01T00:00:00.000Z"
    private val evenLater = "9999-06-01T00:00:00.000Z"
    private val earlier = "2000-01-01T00:00:00.000Z"

    private fun newBook(n: Int) = Nomination(Award.BOOKER, 9999, "New book $n", "Author", NominationStatus.LONGLIST)


    @Test
    fun startsWithTheBundledDataWhenNothingIsCached() = storeTest {
        respondNext(HttpStatusCode.NotModified)

        assertEquals(RefreshOutcome.UpToDate, store.start())
        assertEquals(bundled().nominations, store.nominations.value)
        assertNull(requests.single().headers[HttpHeaders.IfNoneMatch])
    }

    @Test
    fun startsWithANewerCachedDownloadAndSendsItsEtag() = storeTest {
        val cached = bundled().nominations + newBook(1)
        cache.write(DownloadCache.Entry(awardsFile(later, cached), "\"cached\""))
        respondNext(HttpStatusCode.NotModified)

        store.start()

        assertEquals(cached, store.nominations.value)
        assertEquals("\"cached\"", requests.single().headers[HttpHeaders.IfNoneMatch])
    }

    @Test
    fun ignoresACachedDownloadOlderThanTheBundledData() = storeTest {
        cache.write(DownloadCache.Entry(awardsFile(earlier, listOf(newBook(1))), "\"old\""))
        respondNext(HttpStatusCode.NotModified)

        store.start()

        assertEquals(bundled().nominations, store.nominations.value)
        assertNull(requests.single().headers[HttpHeaders.IfNoneMatch])
    }

    @Test
    fun ignoresABrokenOrEmptyCache() = storeTest {
        cache.write(DownloadCache.Entry("{\"nominations\": [", "\"broken\""))
        respondNext(HttpStatusCode.NotModified)
        store.start()
        assertEquals(bundled().nominations, store.nominations.value)
        assertNull(requests.single().headers[HttpHeaders.IfNoneMatch])

        val emptyCacheSettings = MapSettings()
        DownloadCache(emptyCacheSettings, "nominationCache").write(DownloadCache.Entry(awardsFile(later, emptyList()), "\"empty\""))
        var sentEtag: String? = "not sent"
        val other = NominationStore(
            RemoteFile(mockClient { request -> sentEtag = request.headers[HttpHeaders.IfNoneMatch]; respond("", HttpStatusCode.NotModified) }, "u"),
            DownloadCache(emptyCacheSettings, "nominationCache"),
            ReadingList(emptyCacheSettings),
            loadBundledText = { bundledText }
        )
        other.start()
        assertEquals(bundled().nominations, other.nominations.value)
        assertNull(sentEtag)
    }

    @Test
    fun startingAgainDoesNothing() = storeTest {
        respondNext(HttpStatusCode.NotModified)
        store.start()

        assertNull(store.start())
        assertEquals(1, requests.size)
        assertEquals(1, bundledReads)
    }

    @Test
    fun aRefreshAfterAFailedStartLoadsTheBundledDataThenChecks() = storeTest {
        bundledFailures = 1
        assertFailsWith<IllegalStateException> { store.start() }
        assertNull(store.nominations.value)
        assertTrue(requests.isEmpty())

        respondNext(HttpStatusCode.NotModified)
        assertEquals(RefreshOutcome.UpToDate, store.refresh())
        assertEquals(bundled().nominations, store.nominations.value)
        assertEquals(1, requests.size)
    }

    @Test
    fun startingAgainAfterAFailedStartLoadsTheBundledData() = storeTest {
        bundledFailures = 1
        assertFailsWith<IllegalStateException> { store.start() }

        respondNext(HttpStatusCode.NotModified)
        assertEquals(RefreshOutcome.UpToDate, store.start())
        assertEquals(bundled().nominations, store.nominations.value)
        assertNull(store.start())
    }

    @Test
    fun aRefreshThatStillCantLoadFailsWithoutARequest() = storeTest {
        bundledFailures = 2
        assertFailsWith<IllegalStateException> { store.start() }

        assertEquals(RefreshOutcome.Failed, store.refresh())
        assertNull(store.nominations.value)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun refreshingBeforeStartLoadsTheDataOnHandBeforeChecking() = storeTest {
        respondNext(HttpStatusCode.NotModified)

        assertEquals(RefreshOutcome.UpToDate, store.refresh())
        assertEquals(bundled().nominations, store.nominations.value)
        assertEquals(1, requests.size)
    }

    @Test
    fun aNewerFileIsShownCachedAndCounted() = storeTest {
        respondNext(HttpStatusCode.NotModified)
        store.start()
        val update = bundled().nominations + newBook(1) + newBook(2)
        val text = awardsFile(later, update)
        respondNext(HttpStatusCode.OK, text, "\"v2\"")

        assertEquals(RefreshOutcome.Updated(2), store.refresh())
        assertEquals(update, store.nominations.value)
        assertEquals(DownloadCache.Entry(text, "\"v2\""), cache.read())

        respondNext(HttpStatusCode.NotModified)
        assertEquals(RefreshOutcome.UpToDate, store.refresh())
        assertEquals("\"v2\"", requests.last().headers[HttpHeaders.IfNoneMatch])
    }

    @Test
    fun aNewerFileThatOnlyChangesEntriesIsShownButNotCountedAsNew() = storeTest {
        respondNext(HttpStatusCode.NotModified)
        store.start()
        val changed = bundled().nominations.mapIndexed { i, n -> if (i == 0) n.copy(status = NominationStatus.LONGLIST) else n }
        respondNext(HttpStatusCode.OK, awardsFile(later, changed), "\"v2\"")

        assertEquals(RefreshOutcome.UpToDate, store.refresh())
        assertEquals(changed, store.nominations.value)
    }

    @Test
    fun aFileNoNewerThanWhatsShownIsIgnored() = storeTest {
        respondNext(HttpStatusCode.NotModified)
        store.start()
        val shown = store.nominations.value
        respondNext(HttpStatusCode.OK, awardsFile(bundled().generatedAt, listOf(newBook(1)) + bundled().nominations), "\"same\"")
        respondNext(HttpStatusCode.OK, awardsFile(null, listOf(newBook(2)) + bundled().nominations), "\"undated\"")

        assertEquals(RefreshOutcome.UpToDate, store.refresh())
        assertEquals(RefreshOutcome.UpToDate, store.refresh())
        assertEquals(shown, store.nominations.value)
        assertNull(cache.read())
    }

    @Test
    fun aTruncatedOrBrokenFileIsRefused() = storeTest {
        respondNext(HttpStatusCode.NotModified)
        store.start()
        val shown = store.nominations.value!!
        respondNext(HttpStatusCode.OK, awardsFile(later, shown.take(shown.size / 3)), "\"short\"")
        respondNext(HttpStatusCode.OK, "<html>Service unavailable</html>", "\"html\"")

        assertEquals(RefreshOutcome.Failed, store.refresh())
        assertEquals(RefreshOutcome.Failed, store.refresh())
        assertEquals(shown, store.nominations.value)
        assertNull(cache.read())
    }

    @Test
    fun aFailedCheckKeepsWhatsShown() = storeTest {
        respondNext(HttpStatusCode.NotModified)
        store.start()
        val shown = store.nominations.value
        respondNext(HttpStatusCode.ServiceUnavailable)

        assertEquals(RefreshOutcome.Failed, store.refresh())
        assertEquals(shown, store.nominations.value)
    }

    @Test
    fun aNewerFileAfterAnUpdateMustBeNewerThanTheUpdate() = storeTest {
        respondNext(HttpStatusCode.NotModified)
        store.start()
        val first = bundled().nominations + newBook(1)
        respondNext(HttpStatusCode.OK, awardsFile(evenLater, first), "\"v2\"")
        store.refresh()
        respondNext(HttpStatusCode.OK, awardsFile(later, first + newBook(2)), "\"stale-cdn\"")

        assertEquals(RefreshOutcome.UpToDate, store.refresh())
        assertEquals(first, store.nominations.value)
    }

    @Test
    fun readingStatusesFollowABookThatGainedAWikidataId() = storeTest {
        val withId = bundled().nominations.first { it.wikidataId != null }
        readingList.set("${withId.title}|${withId.author}", ReadingStatus.READING)
        respondNext(HttpStatusCode.NotModified)

        store.start()

        assertEquals(ReadingStatus.READING, readingList.all.value[withId.wikidataId])
    }
}

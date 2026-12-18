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

// How the shows store can go wrong. On start: showing an older cached download over newer bundled shows, or
// ignoring a newer one; showing a broken or empty cache; sending a stale ETag; and starting again re-reading
// the bundled file or re-checking. On refresh: checking against nothing before anything is loaded; replacing
// the list with a broken, older or empty file; refusing a much shorter file (unlike awards, the list shrinks
// every time runs end); not caching the new file or remembering its ETag; and counting shows already listed
// as new. After a failed start (the bundled file can't be read): staying empty for good, because a later
// start or refresh never tries loading again.
class ShowStoreTest {

    private val settings = MapSettings()
    private val cache = DownloadCache(settings, "showCache")
    private val requests = mutableListOf<HttpRequestData>()
    private val responses = ArrayDeque<Triple<HttpStatusCode, String, String?>>()
    private lateinit var store: ShowStore
    private var bundledReads = 0
    private var bundledFailures = 0

    private fun show(n: Int) = Show(id = "venue:show-$n", title = "Show $n", venue = "Venue", url = "https://example.test/$n")

    private val bundledShows = (1..6).map(::show)
    private val bundledAt = "2026-12-01T00:00:00.000Z"
    private val later = "9999-01-01T00:00:00.000Z"
    private val earlier = "2000-01-01T00:00:00.000Z"

    private fun showsFile(generatedAt: String?, shows: List<Show>): String = buildJsonObject {
        if (generatedAt != null) put("generatedAt", generatedAt)
        put("shows", Json.encodeToJsonElement(ListSerializer(Show.serializer()), shows))
    }.toString()

    private fun respondNext(status: HttpStatusCode, body: String = "", etag: String? = null) {
        responses += Triple(status, body, etag)
    }

    private fun storeTest(body: suspend TestScope.() -> Unit) = runTest {
        store = ShowStore(
            RemoteFile(
                mockClient { request ->
                    requests += request
                    val (status, text, etag) = responses.removeFirst()
                    respond(text, status, etag?.let { headersOf(HttpHeaders.ETag, it) } ?: headersOf())
                },
                "https://example.test/shows.json"
            ),
            cache,
            loadBundledText = {
                bundledReads++
                if (bundledFailures-- > 0) error("bundled file unreadable")
                showsFile(bundledAt, bundledShows)
            }
        )
        body()
    }

    @Test
    fun startsWithTheBundledShowsWhenNothingIsCached() = storeTest {
        respondNext(HttpStatusCode.NotModified)

        assertEquals(RefreshOutcome.UpToDate, store.start())
        assertEquals(bundledShows, store.shows.value)
        assertNull(requests.single().headers[HttpHeaders.IfNoneMatch])
    }

    @Test
    fun startsWithANewerCachedDownloadAndSendsItsEtag() = storeTest {
        cache.write(DownloadCache.Entry(showsFile(later, listOf(show(9))), "\"cached\""))
        respondNext(HttpStatusCode.NotModified)

        store.start()

        assertEquals(listOf(show(9)), store.shows.value)
        assertEquals("\"cached\"", requests.single().headers[HttpHeaders.IfNoneMatch])
    }

    @Test
    fun ignoresAnOlderBrokenOrEmptyCache() = storeTest {
        cache.write(DownloadCache.Entry(showsFile(earlier, listOf(show(9))), "\"old\""))
        respondNext(HttpStatusCode.NotModified)
        store.start()
        assertEquals(bundledShows, store.shows.value)
        assertNull(requests.single().headers[HttpHeaders.IfNoneMatch])

        for (text in listOf("{\"shows\": [", showsFile(later, emptyList()))) {
            val otherSettings = MapSettings()
            DownloadCache(otherSettings, "showCache").write(DownloadCache.Entry(text, "\"bad\""))
            var sentEtag: String? = "not sent"
            val other = ShowStore(
                RemoteFile(mockClient { request -> sentEtag = request.headers[HttpHeaders.IfNoneMatch]; respond("", HttpStatusCode.NotModified) }, "u"),
                DownloadCache(otherSettings, "showCache"),
                loadBundledText = { showsFile(bundledAt, bundledShows) }
            )
            other.start()
            assertEquals(bundledShows, other.shows.value)
            assertNull(sentEtag)
        }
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
    fun aRefreshAfterAFailedStartLoadsTheBundledShowsThenChecks() = storeTest {
        bundledFailures = 1
        assertFailsWith<IllegalStateException> { store.start() }
        assertNull(store.shows.value)

        respondNext(HttpStatusCode.NotModified)
        assertEquals(RefreshOutcome.UpToDate, store.refresh())
        assertEquals(bundledShows, store.shows.value)
        assertEquals(1, requests.size)
    }

    @Test
    fun startingAgainAfterAFailedStartLoadsTheBundledShows() = storeTest {
        bundledFailures = 1
        assertFailsWith<IllegalStateException> { store.start() }

        respondNext(HttpStatusCode.NotModified)
        assertEquals(RefreshOutcome.UpToDate, store.start())
        assertEquals(bundledShows, store.shows.value)
        assertNull(store.start())
    }

    @Test
    fun aRefreshThatStillCantLoadFailsWithoutARequest() = storeTest {
        bundledFailures = 2
        assertFailsWith<IllegalStateException> { store.start() }

        assertEquals(RefreshOutcome.Failed, store.refresh())
        assertNull(store.shows.value)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun refreshingBeforeStartLoadsTheDataOnHandBeforeChecking() = storeTest {
        respondNext(HttpStatusCode.NotModified)

        assertEquals(RefreshOutcome.UpToDate, store.refresh())
        assertEquals(bundledShows, store.shows.value)
        assertEquals(1, requests.size)
    }

    @Test
    fun aMuchShorterNewerListIsAcceptedCachedAndCountsOnlyNewShows() = storeTest {
        respondNext(HttpStatusCode.NotModified)
        store.start()
        val update = listOf(show(1), show(7))
        val text = showsFile(later, update)
        respondNext(HttpStatusCode.OK, text, "\"v2\"")

        assertEquals(RefreshOutcome.Updated(1), store.refresh())
        assertEquals(update, store.shows.value)
        assertEquals(DownloadCache.Entry(text, "\"v2\""), cache.read())

        respondNext(HttpStatusCode.NotModified)
        assertEquals(RefreshOutcome.UpToDate, store.refresh())
        assertEquals("\"v2\"", requests.last().headers[HttpHeaders.IfNoneMatch])
    }

    @Test
    fun aNewerListWithNothingNewIsShownButSaysUpToDate() = storeTest {
        respondNext(HttpStatusCode.NotModified)
        store.start()
        val update = bundledShows.drop(2)
        respondNext(HttpStatusCode.OK, showsFile(later, update), "\"v2\"")

        assertEquals(RefreshOutcome.UpToDate, store.refresh())
        assertEquals(update, store.shows.value)
    }

    @Test
    fun anOlderUndatedEmptyOrBrokenFileIsRefused() = storeTest {
        respondNext(HttpStatusCode.NotModified)
        store.start()
        respondNext(HttpStatusCode.OK, showsFile(earlier, listOf(show(8))), "\"older\"")
        respondNext(HttpStatusCode.OK, showsFile(bundledAt, listOf(show(8))), "\"same\"")
        respondNext(HttpStatusCode.OK, showsFile(null, listOf(show(8))), "\"undated\"")
        respondNext(HttpStatusCode.OK, showsFile(later, emptyList()), "\"empty\"")
        respondNext(HttpStatusCode.OK, "<html>Service unavailable</html>", "\"html\"")
        respondNext(HttpStatusCode.ServiceUnavailable)

        assertEquals(RefreshOutcome.UpToDate, store.refresh())
        assertEquals(RefreshOutcome.UpToDate, store.refresh())
        assertEquals(RefreshOutcome.UpToDate, store.refresh())
        assertEquals(RefreshOutcome.Failed, store.refresh())
        assertEquals(RefreshOutcome.Failed, store.refresh())
        assertEquals(RefreshOutcome.Failed, store.refresh())
        assertEquals(bundledShows, store.shows.value)
        assertNull(cache.read())
    }
}

package com.theseuntaylor.bookawards.data

import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

// How the published-file check can go wrong: not sending the saved ETag, so every check downloads the whole
// file; sending a stale or empty If-None-Match when there's no ETag; reading a 304 as an update or a failure;
// losing the ETag of a fresh download; treating an error page (404, 500) as new data; a network error
// escaping as an exception instead of a failed check; and swallowing cancellation, so leaving the screen
// doesn't stop the check.
class RemoteFileTest {

    private val url = "https://example.test/awards.json"
    private val requests = mutableListOf<HttpRequestData>()

    private fun TestScope.remote(handler: suspend MockRequestHandleScope.() -> HttpResponseData) =
        RemoteFile(mockClient { request -> requests += request; handler() }, url)

    @Test
    fun sendsTheSavedEtag() = runTest {
        remote { respond("", HttpStatusCode.NotModified) }.fetchLatest("\"v1\"")

        assertEquals(url, requests.single().url.toString())
        assertEquals("\"v1\"", requests.single().headers[HttpHeaders.IfNoneMatch])
    }

    @Test
    fun sendsNoEtagWhenNoneIsSaved() = runTest {
        remote { respond("{}", HttpStatusCode.OK) }.fetchLatest(null)

        assertNull(requests.single().headers[HttpHeaders.IfNoneMatch])
    }

    @Test
    fun notModifiedMeansNoChange() = runTest {
        assertEquals(RemoteResult.NotModified, remote { respond("", HttpStatusCode.NotModified) }.fetchLatest("\"v1\""))
    }

    @Test
    fun aFreshDownloadKeepsItsBodyAndEtag() = runTest {
        val result = remote { respond("""{"nominations": []}""", HttpStatusCode.OK, headersOf(HttpHeaders.ETag, "\"v2\"")) }
            .fetchLatest("\"v1\"")

        assertEquals(RemoteResult.Updated("""{"nominations": []}""", "\"v2\""), result)
    }

    @Test
    fun aDownloadWithoutAnEtagHasNone() = runTest {
        assertEquals(RemoteResult.Updated("x", null), remote { respond("x", HttpStatusCode.OK) }.fetchLatest(null))
    }

    @Test
    fun errorResponsesAreFailures() = runTest {
        assertEquals(RemoteResult.Failed, remote { respondError(HttpStatusCode.NotFound, "<html>404</html>") }.fetchLatest(null))
        assertEquals(RemoteResult.Failed, remote { respondError(HttpStatusCode.InternalServerError) }.fetchLatest(null))
    }

    @Test
    fun aNetworkErrorIsAFailure() = runTest {
        assertEquals(RemoteResult.Failed, remote { throw IllegalStateException("offline") }.fetchLatest(null))
    }

    @Test
    fun cancellationIsNotSwallowed() = runTest {
        assertFailsWith<CancellationException> { remote { throw CancellationException("left the screen") }.fetchLatest(null) }
    }
}

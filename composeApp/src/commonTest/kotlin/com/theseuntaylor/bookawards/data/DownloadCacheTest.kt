package com.theseuntaylor.bookawards.data

import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// How the download cache can go wrong: claiming a cached download when nothing was saved; losing the text
// or ETag on the way back out; keeping an older download's ETag when a newer one has none, so the next check
// asks for "not modified" against the wrong copy; treating a lone ETag as a cached download; the awards and
// shows caches overwriting each other; and the awards cache moving off the keys it was saved under before
// shows existed, so an update throws away the last good download.
class DownloadCacheTest {

    private val settings = MapSettings()
    private val cache = DownloadCache(settings, "nominationCache")

    @Test
    fun nothingSavedReadsAsNoEntry() {
        assertNull(cache.read())
    }

    @Test
    fun readsBackTheTextAndEtagItWrote() {
        cache.write(DownloadCache.Entry("""{"nominations": []}""", "\"abc\""))

        assertEquals(DownloadCache.Entry("""{"nominations": []}""", "\"abc\""), DownloadCache(settings, "nominationCache").read())
    }

    @Test
    fun aDownloadWithoutAnEtagClearsTheOldOne() {
        cache.write(DownloadCache.Entry("old", "\"old-etag\""))
        cache.write(DownloadCache.Entry("new", null))

        assertEquals(DownloadCache.Entry("new", null), cache.read())
    }

    @Test
    fun anEtagWithoutTextIsNoEntry() {
        settings.putString("nominationCache.etag", "\"orphan\"")

        assertNull(cache.read())
    }

    @Test
    fun eachFileKeepsItsOwnDownload() {
        val shows = DownloadCache(settings, "showCache")
        cache.write(DownloadCache.Entry("awards", "\"a\""))
        shows.write(DownloadCache.Entry("shows", null))

        assertEquals(DownloadCache.Entry("awards", "\"a\""), cache.read())
        assertEquals(DownloadCache.Entry("shows", null), shows.read())
    }

    @Test
    fun readsAnAwardsDownloadSavedBeforeShowsExisted() {
        settings.putString("nominationCache.text", "saved by an older version")
        settings.putString("nominationCache.etag", "\"old\"")

        assertEquals(DownloadCache.Entry("saved by an older version", "\"old\""), cache.read())
    }
}

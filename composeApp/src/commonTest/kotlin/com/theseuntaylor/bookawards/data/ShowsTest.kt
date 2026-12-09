package com.theseuntaylor.bookawards.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate

// How reading a shows file can go wrong: one listing this version can't read (bad date, missing title)
// rejecting the whole file; open-ended runs (no start or no end) being dropped; duplicate IDs reaching the
// list; a listing without the "Likely to watch" flag failing or counting as a pick; a file without
// `generatedAt` failing; and something that isn't a shows file (an awards file, an error page) passing as
// an empty one.
class ShowsTest {

    private fun listing(id: String = "bush:shifters", extra: String = "") =
        """{"id": "$id", "title": "Shifters", "venue": "Bush Theatre", "url": "https://example.test/$id"$extra}"""

    @Test
    fun readsTheTimestampAndAFullListing() {
        val data = parseShows("""{"generatedAt": "2026-12-01T00:00:00.000Z", "shows": [${listing(extra = """,
            "credits": "By Benedict Lombe", "startDate": "2026-11-14", "endDate": "2026-12-19",
            "imageUrl": "https://example.test/i.jpg", "description": "d", "note": "n", "likelyToWatch": true""")}]}""")

        assertEquals("2026-12-01T00:00:00.000Z", data.generatedAt)
        assertEquals(
            Show(
                id = "bush:shifters", title = "Shifters", credits = "By Benedict Lombe", venue = "Bush Theatre",
                startDate = LocalDate(2026, 11, 14), endDate = LocalDate(2026, 12, 19), url = "https://example.test/bush:shifters",
                imageUrl = "https://example.test/i.jpg", description = "d", note = "n", likelyToWatch = true
            ),
            data.shows.single()
        )
    }

    @Test
    fun keepsOpenEndedRunsAndDefaultsToNotAPick() {
        val shows = parseShows("""{"shows": [
            ${listing("a:until", """, "endDate": "2026-12-19"""")},
            ${listing("a:from", """, "startDate": "2027-01-05"""")}
        ]}""").shows

        assertEquals(listOf("a:until", "a:from"), shows.map { it.id })
        assertNull(shows[0].startDate)
        assertNull(shows[1].endDate)
        assertFalse(shows.any { it.likelyToWatch })
    }

    @Test
    fun skipsListingsThisVersionCantReadAndDuplicateIds() {
        val shows = parseShows("""{"shows": [
            ${listing("a:bad-date", """, "startDate": "14 Nov"""")},
            {"id": "a:no-title", "venue": "Bush Theatre", "url": "u"},
            ${listing("a:kept")},
            ${listing("a:kept", """, "likelyToWatch": true""")}
        ]}""").shows

        assertEquals(listOf("a:kept"), shows.map { it.id })
        assertFalse(shows.single().likelyToWatch)
    }

    @Test
    fun aFileWithoutATimestampStillParses() {
        assertNull(parseShows("""{"shows": [${listing()}]}""").generatedAt)
    }

    @Test
    fun textThatIsntAShowsFileThrows() {
        assertFailsWith<Exception> { parseShows("""{"nominations": []}""") }
        assertFailsWith<Exception> { parseShows("<html>Not found</html>") }
    }
}

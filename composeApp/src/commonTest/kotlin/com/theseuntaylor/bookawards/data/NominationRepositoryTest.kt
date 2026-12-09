package com.theseuntaylor.bookawards.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// How reading and accepting awards files can go wrong: one entry this version can't read (a new award, a
// new status, a missing field) rejecting the whole file; duplicate IDs reaching the list, which keys on them;
// a file without `generatedAt` failing to parse; something that isn't an awards file passing as an empty one,
// so it replaces good data with nothing; an undated, equal or older file counting as newer; and an empty or
// heavily truncated publish being accepted, or a normal-sized one refused.
class NominationRepositoryTest {

    private fun entry(award: String = "BOOKER", year: Int = 2025, title: String = "Flesh", status: String = "WINNER") =
        """{"award": "$award", "year": $year, "title": "$title", "author": "David Szalay", "status": "$status"}"""

    private fun nomination(title: String) =
        Nomination(Award.BOOKER, 2025, title, "Author", NominationStatus.LONGLIST)

    @Test
    fun readsTheTimestampAndEntries() {
        val data = parseAwards("""{"generatedAt": "2026-09-27T22:55:01.561Z", "nominations": [${entry()}]}""")

        assertEquals("2026-09-27T22:55:01.561Z", data.generatedAt)
        assertEquals(listOf(Nomination(Award.BOOKER, 2025, "Flesh", "David Szalay", NominationStatus.WINNER)), data.nominations)
    }

    @Test
    fun aFileWithoutATimestampStillParses() {
        val data = parseAwards("""{"nominations": [${entry()}]}""")

        assertNull(data.generatedAt)
        assertEquals(1, data.nominations.size)
    }

    @Test
    fun skipsEntriesThisVersionCantReadAndKeepsTheRest() {
        val text = """{"nominations": [
            ${entry(award = "WOMENS_PRIZE", title = "Unknown award")},
            ${entry(status = "LONGLIST_PLUS", title = "Unknown status")},
            {"award": "BOOKER", "year": 2025, "status": "WINNER", "author": "No title"},
            ${entry(title = "Kept")}
        ]}"""

        assertEquals(listOf("Kept"), parseAwards(text).nominations.map { it.title })
    }

    @Test
    fun keepsTheFirstOfDuplicateIds() {
        val text = """{"nominations": [${entry(status = "WINNER")}, ${entry(status = "SHORTLIST")}]}"""

        assertEquals(listOf(NominationStatus.WINNER), parseAwards(text).nominations.map { it.status })
    }

    @Test
    fun ignoresFieldsItDoesntKnow() {
        val text = """{"nominations": [{"award": "BOOKER", "year": 2025, "title": "Flesh", "author": "David Szalay",
            "status": "WINNER", "rating": 4.5}]}"""

        assertEquals(1, parseAwards(text).nominations.size)
    }

    @Test
    fun textThatIsntAnAwardsFileThrows() {
        assertFailsWith<Exception> { parseAwards("""{"shows": []}""") }
        assertFailsWith<Exception> { parseAwards("<html>Not found</html>") }
        assertFailsWith<Exception> { parseAwards("[]") }
    }

    @Test
    fun onlyAStrictlyLaterTimestampIsNewer() {
        assertTrue(isNewer("2026-09-28T00:00:00.000Z", "2026-09-27T22:55:01.561Z"))
        assertFalse(isNewer("2026-09-27T22:55:01.561Z", "2026-09-27T22:55:01.561Z"))
        assertFalse(isNewer("2026-09-01T00:00:00.000Z", "2026-09-27T22:55:01.561Z"))
    }

    @Test
    fun anUndatedFileNeverReplacesADatedOne() {
        assertFalse(isNewer(null, "2026-09-27T22:55:01.561Z"))
        assertFalse(isNewer(null, null))
        assertTrue(isNewer("2026-09-27T22:55:01.561Z", null))
    }

    @Test
    fun refusesAnEmptyOrMoreThanHalvedUpdate() {
        val current = List(10) { nomination("Book $it") }

        assertFalse(isPlausibleUpdate(emptyList(), current))
        assertFalse(isPlausibleUpdate(List(4) { nomination("Book $it") }, current))
        assertTrue(isPlausibleUpdate(List(5) { nomination("Book $it") }, current))
        assertTrue(isPlausibleUpdate(List(12) { nomination("Book $it") }, current))
        assertTrue(isPlausibleUpdate(listOf(nomination("First")), emptyList()))
    }
}

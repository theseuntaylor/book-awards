package com.theseuntaylor.bookawards.data

import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json

// How saved reading statuses can go wrong (the key migration itself is in ReadingListTest): a status not
// surviving a restart; clearing one clearing others; adopting new keys losing statuses or not saving the move;
// unreadable saved data crashing the app on launch; and one status from a newer version wiping the rest,
// or being lost the next time a status is saved (after going back to an older version, say); and a status
// moved to a book's new Wikidata ID overwriting a newer version's status already saved under that ID.
class ReadingListStorageTest {

    private val settings = MapSettings()
    private val jamesWithId = Nomination(Award.PULITZER, 2025, "James", "Percival Everett", NominationStatus.WINNER, "Q9")

    @Test
    fun statusesSurviveARestart() {
        ReadingList(settings).apply {
            set("Q9", ReadingStatus.READING)
            set("Q1", ReadingStatus.READ)
            set("Q1", null)
        }

        assertEquals(mapOf("Q9" to ReadingStatus.READING), ReadingList(settings).all.value)
    }

    @Test
    fun adoptingWikidataIdsIsSaved() {
        ReadingList(settings).apply {
            set("James|Percival Everett", ReadingStatus.WANT_TO_READ)
            adoptCurrentKeys(listOf(jamesWithId))
        }

        assertEquals(mapOf("Q9" to ReadingStatus.WANT_TO_READ), ReadingList(settings).all.value)
    }

    @Test
    fun unreadableSavedDataStartsEmpty() {
        settings.putString("readingStatuses", "not json")

        assertEquals(emptyMap(), ReadingList(settings).all.value)
    }

    @Test
    fun aStatusFromANewerVersionIsKeptButNotShown() {
        settings.putString("readingStatuses", """{"Q9": "ABANDONED", "Q1": "READ"}""")

        val list = ReadingList(settings)
        assertEquals(mapOf("Q1" to ReadingStatus.READ), list.all.value)

        list.set("Q2", ReadingStatus.READING)
        assertSavedJson("""{"Q9":"ABANDONED","Q1":"READ","Q2":"READING"}""", settings.getString("readingStatuses", ""))
    }

    @Test
    fun aNewerVersionsStatusUnderTheWikidataIdWinsOverAMovedOne() {
        settings.putString("readingStatuses", """{"Q9": "ABANDONED", "James|Percival Everett": "READ"}""")

        val list = ReadingList(settings)
        list.adoptCurrentKeys(listOf(jamesWithId))

        assertEquals(emptyMap(), list.all.value)
        assertSavedJson("""{"Q9": "ABANDONED"}""", settings.getString("readingStatuses", ""))
    }

    @Test
    fun settingOrClearingABookReplacesItsUnknownStatus() {
        settings.putString("readingStatuses", """{"Q9": "ABANDONED", "Q8": "ABANDONED"}""")

        ReadingList(settings).apply {
            set("Q9", ReadingStatus.READ)
            set("Q8", null)
        }

        assertSavedJson("""{"Q9":"READ"}""", settings.getString("readingStatuses", ""))
    }

    // Key order in the saved text doesn't matter: every reader decodes it into a map.
    private fun assertSavedJson(expected: String, actual: String) =
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(actual))
}

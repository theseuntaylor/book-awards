package com.theseuntaylor.bookawards.data

import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals

// How saved reading statuses can go wrong (the key migration itself is in ReadingListTest): a status not
// surviving a restart; clearing one clearing others; adopting new keys losing statuses or not saving the move;
// unreadable saved data crashing the app on launch; and one status from a newer version wiping the rest,
// or being lost the next time a status is saved (after going back to an older version, say).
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
        assertEquals("""{"Q9":"ABANDONED","Q1":"READ","Q2":"READING"}""", settings.getString("readingStatuses", ""))
    }

    @Test
    fun settingOrClearingABookReplacesItsUnknownStatus() {
        settings.putString("readingStatuses", """{"Q9": "ABANDONED", "Q8": "ABANDONED"}""")

        ReadingList(settings).apply {
            set("Q9", ReadingStatus.READ)
            set("Q8", null)
        }

        assertEquals("""{"Q9":"READ"}""", settings.getString("readingStatuses", ""))
    }
}

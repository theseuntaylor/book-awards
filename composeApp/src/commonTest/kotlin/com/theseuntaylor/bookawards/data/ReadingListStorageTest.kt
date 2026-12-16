package com.theseuntaylor.bookawards.data

import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals

// How saved reading statuses can go wrong (the key migration itself is in ReadingListTest): a status not
// surviving a restart; clearing one clearing others; adopting new keys losing statuses or not saving the move;
// and unreadable saved data (a status from a newer version, say) crashing the app on launch.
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
        settings.putString("readingStatuses", """{"Q9": "ABANDONED"}""")

        assertEquals(emptyMap(), ReadingList(settings).all.value)
    }
}

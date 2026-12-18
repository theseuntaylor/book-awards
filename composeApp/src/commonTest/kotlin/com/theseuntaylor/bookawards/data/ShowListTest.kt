package com.theseuntaylor.bookawards.data

import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json

// How saved show statuses can go wrong: a status not surviving a restart; clearing one show's status
// clearing others, or not being saved; changing a status leaving the old one behind; the flow not updating
// so the UI shows stale chips; unreadable saved data crashing the app on launch; and one status from a newer
// version wiping the rest, or being lost the next time a status is saved.
class ShowListTest {

    private val settings = MapSettings()

    @Test
    fun startsEmpty() {
        assertEquals(emptyMap(), ShowList(settings).all.value)
    }

    @Test
    fun statusesSurviveARestart() {
        ShowList(settings).apply {
            set("royal-court:afronauts", ShowStatus.BOOKED)
            set("bush:shifters", ShowStatus.WANT_TO_SEE)
        }

        assertEquals(
            mapOf("royal-court:afronauts" to ShowStatus.BOOKED, "bush:shifters" to ShowStatus.WANT_TO_SEE),
            ShowList(settings).all.value
        )
    }

    @Test
    fun changingAStatusReplacesIt() {
        val list = ShowList(settings)
        list.set("bush:shifters", ShowStatus.BOOKED)
        list.set("bush:shifters", ShowStatus.SEEN)

        assertEquals(mapOf("bush:shifters" to ShowStatus.SEEN), list.all.value)
    }

    @Test
    fun clearingOneStatusKeepsTheOthersAndIsSaved() {
        ShowList(settings).apply {
            set("royal-court:afronauts", ShowStatus.BOOKED)
            set("bush:shifters", ShowStatus.SEEN)
            set("royal-court:afronauts", null)
        }

        assertEquals(mapOf("bush:shifters" to ShowStatus.SEEN), ShowList(settings).all.value)
    }

    @Test
    fun aStatusFromANewerVersionIsKeptButNotShown() {
        settings.putString("showStatuses", """{"bush:shifters": "LEFT_EARLY", "royal-court:afronauts": "SEEN"}""")

        val list = ShowList(settings)
        assertEquals(mapOf("royal-court:afronauts" to ShowStatus.SEEN), list.all.value)

        list.set("almeida:x", ShowStatus.BOOKED)
        list.set("bush:y", ShowStatus.BOOKED)
        list.set("bush:y", null)
        assertSavedJson("""{"bush:shifters":"LEFT_EARLY","royal-court:afronauts":"SEEN","almeida:x":"BOOKED"}""", settings.getString("showStatuses", ""))
    }

    @Test
    fun clearingAShowReplacesItsUnknownStatus() {
        settings.putString("showStatuses", """{"bush:shifters": "LEFT_EARLY"}""")

        ShowList(settings).set("bush:shifters", null)

        assertSavedJson("{}", settings.getString("showStatuses", ""))
    }

    @Test
    fun unreadableSavedDataStartsEmpty() {
        settings.putString("showStatuses", "not json")

        assertEquals(emptyMap(), ShowList(settings).all.value)
    }

    // Key order in the saved text doesn't matter: every reader decodes it into a map.
    private fun assertSavedJson(expected: String, actual: String) =
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(actual))
}

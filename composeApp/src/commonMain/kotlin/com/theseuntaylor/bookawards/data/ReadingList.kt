package com.theseuntaylor.bookawards.data

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

// @Serializable matters on iOS: without it only the JVM finds a serializer (by reflection) when saving.
@Serializable
enum class ReadingStatus(val label: String) {
    WANT_TO_READ("Want to read"),
    READING("Reading"),
    READ("Read")
}

/** Reading status per book, keyed by [Nomination.bookKey] so it follows the book across awards and years. */
class ReadingList(private val settings: Settings) {
    private val saved = SavedStatuses(ReadingStatus.serializer(), settings.getStringOrNull(KEY))
    private val statuses = MutableStateFlow(saved.known)

    val all: StateFlow<Map<String, ReadingStatus>> = statuses.asStateFlow()

    fun set(bookKey: String, status: ReadingStatus?) {
        saved.forget(bookKey)
        statuses.update { current -> if (status == null) current - bookKey else current + (bookKey to status) }
        save()
    }

    /** Call after loading new data, so statuses on hand-added books survive them gaining a Wikidata ID. */
    fun adoptCurrentKeys(nominations: List<Nomination>) {
        // A newer version's status under the ID counts as already saved there, so it isn't overwritten.
        val updated = statuses.value.withCurrentBookKeys(nominations, saved.unknownKeys)
        if (updated != statuses.value) {
            statuses.value = updated
            save()
        }
    }

    // Statuses this version can't read (from a newer version, say) aren't shown but are saved back as they were.
    private fun save() = settings.putString(KEY, saved.encode(statuses.value))

    private companion object {
        const val KEY = "readingStatuses"
    }
}

/**
 * Moves statuses saved under a book's title|author fallback key to its Wikidata ID once the data has one.
 * A status already saved under the ID wins, including one in [alsoSaved] (keys saved with statuses this
 * version can't read).
 */
fun Map<String, ReadingStatus>.withCurrentBookKeys(
    nominations: List<Nomination>,
    alsoSaved: Set<String> = emptySet()
): Map<String, ReadingStatus> {
    val idByFallbackKey = nominations
        .filter { it.wikidataId != null }
        .associate { it.copy(wikidataId = null).bookKey to it.bookKey }
    val moved = filterKeys { it in idByFallbackKey && idByFallbackKey.getValue(it).let { id -> id !in this && id !in alsoSaved } }
        .mapKeys { (fallbackKey, _) -> idByFallbackKey.getValue(fallbackKey) }
    return filterKeys { it !in idByFallbackKey } + moved
}

package com.theseuntaylor.bookawards.data

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

// @Serializable for the same reason as ReadingStatus: iOS finds no serializer by reflection.
@Serializable
enum class ShowStatus(val label: String) {
    WANT_TO_SEE("Want to see"),
    BOOKED("Booked"),
    SEEN("Seen")
}

/** Your status per show, keyed by [Show.id] (`venue:slug`, stable across pipeline runs). */
class ShowList(private val settings: Settings) {
    private val saved = SavedStatuses(ShowStatus.serializer(), settings.getStringOrNull(KEY))
    private val statuses = MutableStateFlow(saved.known)

    val all: StateFlow<Map<String, ShowStatus>> = statuses.asStateFlow()

    fun set(showId: String, status: ShowStatus?) {
        saved.forget(showId)
        statuses.update { current -> if (status == null) current - showId else current + (showId to status) }
        // Statuses this version can't read (from a newer version, say) aren't shown but are saved back as they were.
        settings.putString(KEY, saved.encode(statuses.value))
    }

    private companion object {
        const val KEY = "showStatuses"
    }
}

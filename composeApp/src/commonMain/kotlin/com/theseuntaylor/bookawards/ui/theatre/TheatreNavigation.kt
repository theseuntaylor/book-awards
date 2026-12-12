package com.theseuntaylor.bookawards.ui.theatre

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.theseuntaylor.bookawards.AppDependencies
import com.theseuntaylor.bookawards.DataRefresh
import com.theseuntaylor.bookawards.data.Show
import com.theseuntaylor.bookawards.data.ShowStatus
import com.theseuntaylor.bookawards.data.showsLaunchMessage
import com.theseuntaylor.bookawards.data.showsMessage
import com.theseuntaylor.bookawards.data.today
import com.theseuntaylor.bookawards.notifications.ShowRemindersState
import com.theseuntaylor.bookawards.notifications.rememberShowReminders
import com.theseuntaylor.bookawards.rememberDataRefresh
import kotlinx.serialization.Serializable

@Serializable
internal object TheatreRoute

@Serializable
private data class ShowRoute(val showId: String)

/** Everything the theatre screens share, held for the app's lifetime so the filters survive switching tabs. */
class TheatreState internal constructor(
    shows: State<List<Show>?>,
    statuses: State<Map<String, ShowStatus>>,
    val refresh: DataRefresh,
    val reminders: ShowRemindersState
) {
    val shows by shows
    val statuses by statuses
    val today = today()
    var hiddenVenues by mutableStateOf(emptySet<String>())
    var likelyToWatchOnly by mutableStateOf(false)
}

/** Loads and refreshes the listings and keeps reminders in step. Only called when the theatre flag is on. */
@Composable
fun rememberTheatreState(snackbarHostState: SnackbarHostState): TheatreState {
    val store = AppDependencies.showStore
    val shows = store.shows.collectAsState()
    val statuses = AppDependencies.showList.all.collectAsState()
    val refresh = rememberDataRefresh(store, snackbarHostState, { it.showsMessage() }, { it.showsLaunchMessage() })
    val reminders = rememberShowReminders(snackbarHostState, shows.value, statuses.value)
    return remember(shows, statuses, refresh, reminders) { TheatreState(shows, statuses, refresh, reminders) }
}

/** The Theatre tab and the show screen it opens. */
fun NavGraphBuilder.theatreDestinations(
    theatre: TheatreState,
    navController: NavController,
    snackbarHostState: SnackbarHostState,
    bottomBar: @Composable () -> Unit
) {
    composable<TheatreRoute> {
        TheatreScreen(
            shows = theatre.shows,
            today = theatre.today,
            likelyToWatchOnly = theatre.likelyToWatchOnly,
            onToggleLikelyToWatch = { theatre.likelyToWatchOnly = !theatre.likelyToWatchOnly },
            hiddenVenues = theatre.hiddenVenues,
            onToggleVenue = { venue ->
                theatre.hiddenVenues = if (venue in theatre.hiddenVenues) theatre.hiddenVenues - venue else theatre.hiddenVenues + venue
            },
            statuses = theatre.statuses,
            onOpenShow = { navController.navigate(ShowRoute(it.id)) },
            remindersOn = theatre.reminders.enabled,
            onToggleReminders = { theatre.reminders.toggle(theatre.shows.orEmpty(), theatre.statuses) },
            refreshing = theatre.refresh.refreshing,
            onRefresh = theatre.refresh::refreshNow,
            snackbarHostState = snackbarHostState,
            bottomBar = bottomBar
        )
    }
    composable<ShowRoute> { entry ->
        val id = entry.toRoute<ShowRoute>().showId
        val show = theatre.shows?.find { it.id == id } ?: return@composable
        ShowScreen(
            show = show,
            today = theatre.today,
            status = theatre.statuses[show.id],
            onStatusChange = { AppDependencies.showList.set(show.id, it) },
            onBack = { navController.popBackStack() }
        )
    }
}

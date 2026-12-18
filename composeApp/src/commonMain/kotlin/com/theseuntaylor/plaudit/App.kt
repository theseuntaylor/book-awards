package com.theseuntaylor.plaudit

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.ktor3.KtorNetworkFetcherFactory
import com.theseuntaylor.plaudit.data.Award
import com.theseuntaylor.plaudit.data.currentYear
import com.theseuntaylor.plaudit.data.forHome
import com.theseuntaylor.plaudit.data.forLibrary
import com.theseuntaylor.plaudit.data.toggle
import com.theseuntaylor.plaudit.notifications.CancelShowReminders
import com.theseuntaylor.plaudit.notifications.rememberAnnouncementReminders
import com.theseuntaylor.plaudit.theme.PlauditTheme
import com.theseuntaylor.plaudit.ui.book.BookScreen
import com.theseuntaylor.plaudit.ui.library.LibraryScreen
import com.theseuntaylor.plaudit.ui.list.ListScreen
import com.theseuntaylor.plaudit.ui.navigation.AppNavigationBar
import com.theseuntaylor.plaudit.ui.navigation.AppTab
import com.theseuntaylor.plaudit.ui.theatre.TheatreRoute
import com.theseuntaylor.plaudit.ui.theatre.rememberTheatreState
import com.theseuntaylor.plaudit.ui.theatre.theatreDestinations
import kotlinx.serialization.Serializable

@Serializable
private object HomeRoute

@Serializable
private object LibraryRoute

@Serializable
private data class BookRoute(val nominationId: String)

@OptIn(ExperimentalCoilApi::class)
@Composable
fun App() {
    setSingletonImageLoaderFactory { context ->
        ImageLoader.Builder(context)
            .components { add(KtorNetworkFetcherFactory(AppDependencies.httpClient)) }
            .build()
    }

    PlauditTheme {
        val navController = rememberNavController()
        val readingList = AppDependencies.readingList
        val store = AppDependencies.nominationStore
        val nominations by store.nominations.collectAsState()
        var selectedAwards by remember { mutableStateOf(Award.entries.toSet()) }
        var winnersOnly by remember { mutableStateOf(false) }
        val readingStatuses by readingList.all.collectAsState()
        val snackbarHostState = remember { SnackbarHostState() }
        val dataRefresh = rememberDataRefresh(store, snackbarHostState)
        val reminders = rememberAnnouncementReminders(snackbarHostState)
        val year = remember { currentYear() }
        val theatre = if (FeatureFlags.theatre) rememberTheatreState(snackbarHostState) else null
        if (theatre == null) CancelShowReminders()
        val selectTab = { tab: AppTab -> navController.selectTab(tab) }

        NavHost(navController, startDestination = HomeRoute) {
            composable<HomeRoute> {
                ListScreen(
                    nominations = remember(nominations, year) { nominations?.forHome(year) },
                    selectedAwards = selectedAwards,
                    onToggleAward = { selectedAwards = selectedAwards.toggle(it) },
                    winnersOnly = winnersOnly,
                    onToggleWinners = { winnersOnly = !winnersOnly },
                    readingStatuses = readingStatuses,
                    onOpenNomination = { navController.navigate(BookRoute(it.id)) },
                    onOpenLibrary = { selectTab(AppTab.LIBRARY) },
                    remindersOn = reminders.enabled,
                    onToggleReminders = reminders::toggle,
                    refreshing = dataRefresh.refreshing,
                    onRefresh = dataRefresh::refreshNow,
                    snackbarHostState = snackbarHostState,
                    bottomBar = { AppNavigationBar(AppTab.HOME, selectTab) }
                )
            }
            composable<LibraryRoute> {
                LibraryScreen(
                    nominations = remember(nominations, year) { nominations?.forLibrary(year) },
                    selectedAwards = selectedAwards,
                    onToggleAward = { selectedAwards = selectedAwards.toggle(it) },
                    winnersOnly = winnersOnly,
                    onToggleWinners = { winnersOnly = !winnersOnly },
                    readingStatuses = readingStatuses,
                    onOpenNomination = { navController.navigate(BookRoute(it.id)) },
                    snackbarHostState = snackbarHostState,
                    bottomBar = { AppNavigationBar(AppTab.LIBRARY, selectTab) }
                )
            }
            if (theatre != null) {
                theatreDestinations(theatre, navController, snackbarHostState) { AppNavigationBar(AppTab.THEATRE, selectTab) }
            }
            composable<BookRoute> { entry ->
                val id = entry.toRoute<BookRoute>().nominationId
                val all = nominations ?: return@composable
                val nomination = all.find { it.id == id } ?: return@composable
                BookScreen(
                    nomination = nomination,
                    allNominations = all,
                    readingStatus = readingStatuses[nomination.bookKey],
                    onReadingStatusChange = { readingList.set(nomination.bookKey, it) },
                    onOpenNomination = { navController.navigate(BookRoute(it.id)) },
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}

/** Standard bottom-navigation behaviour: one copy of each tab, each keeping its own scroll position. */
private fun NavController.selectTab(tab: AppTab) {
    val route: Any = when (tab) {
        AppTab.HOME -> HomeRoute
        AppTab.LIBRARY -> LibraryRoute
        AppTab.THEATRE -> TheatreRoute
    }
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

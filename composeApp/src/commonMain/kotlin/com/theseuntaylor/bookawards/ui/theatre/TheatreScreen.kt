package com.theseuntaylor.bookawards.ui.theatre

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.theseuntaylor.bookawards.data.Show
import com.theseuntaylor.bookawards.data.ShowStatus
import com.theseuntaylor.bookawards.data.likelyToWatch
import com.theseuntaylor.bookawards.data.sections
import com.theseuntaylor.bookawards.data.upcoming
import com.theseuntaylor.bookawards.data.venues
import com.theseuntaylor.bookawards.data.withoutVenues
import com.theseuntaylor.bookawards.ui.common.FilterTopBar
import kotlinx.datetime.LocalDate

/** Upcoming London theatre, with the curated picks tagged: on now, opening in the next month, and later. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TheatreScreen(
    shows: List<Show>?,
    today: LocalDate,
    likelyToWatchOnly: Boolean,
    onToggleLikelyToWatch: () -> Unit,
    hiddenVenues: Set<String>,
    onToggleVenue: (String) -> Unit,
    statuses: Map<String, ShowStatus>,
    onOpenShow: (Show) -> Unit,
    remindersOn: Boolean,
    onToggleReminders: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    snackbarHostState: SnackbarHostState,
    bottomBar: @Composable () -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val running = shows?.upcoming(today).orEmpty()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = bottomBar,
        topBar = {
            FilterTopBar(
                title = "Theatre",
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = onToggleReminders) {
                        Icon(
                            imageVector = if (remindersOn) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                            contentDescription = if (remindersOn) "Turn off show reminders" else "Remind me about shows I want to see"
                        )
                    }
                }
            ) {
                VenueFilterRow(likelyToWatchOnly, onToggleLikelyToWatch, running.venues(), hiddenVenues, onToggleVenue)
            }
        }
    ) { padding ->
        if (shows == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = onRefresh,
                modifier = Modifier.padding(top = padding.calculateTopPadding())
            ) {
                val groups = running.likelyToWatch(likelyToWatchOnly).withoutVenues(hiddenVenues).sections(today)
                if (groups.isEmpty()) {
                    // Scrollable so pull to refresh still works on an empty list.
                    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp), contentAlignment = Alignment.TopCenter) {
                        Text("No shows listed right now", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp + padding.calculateBottomPadding())) {
                        groups.forEach { group ->
                            stickyHeader(key = group.section) { ShowSectionHeader(group.section) }
                            items(group.shows, key = { it.id }) { show ->
                                ShowListItem(show, statuses[show.id], today, onClick = { onOpenShow(show) })
                            }
                        }
                    }
                }
            }
        }
    }
}

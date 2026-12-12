package com.theseuntaylor.bookawards.notifications

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.theseuntaylor.bookawards.AppDependencies
import com.theseuntaylor.bookawards.data.Show
import com.theseuntaylor.bookawards.data.ShowStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Compose state over [ShowReminderScheduler], reporting results in a snackbar. */
class ShowRemindersState internal constructor(
    private val scheduler: ShowReminderScheduler,
    private val scope: CoroutineScope,
    private val snackbarHostState: SnackbarHostState
) {
    var enabled by mutableStateOf(scheduler.enabled)
        private set

    fun toggle(shows: List<Show>, statuses: Map<String, ShowStatus>) {
        scope.launch {
            val message = scheduler.toggle(shows, statuses)
            enabled = scheduler.enabled
            snackbarHostState.showSnackbar(message)
        }
    }
}

/** Reschedules whenever the shows or your statuses change, so extended or dropped runs stay right. */
@Composable
fun rememberShowReminders(
    snackbarHostState: SnackbarHostState,
    shows: List<Show>?,
    statuses: Map<String, ShowStatus>
): ShowRemindersState {
    val notifier = rememberAnnouncementNotifier()
    val scope = rememberCoroutineScope()
    val scheduler = remember(notifier) { ShowReminderScheduler(notifier, AppDependencies.showReminderPreferences) }
    val state = remember(scheduler, snackbarHostState) { ShowRemindersState(scheduler, scope, snackbarHostState) }
    LaunchedEffect(scheduler, shows, statuses) { if (shows != null) scheduler.reschedule(shows, statuses) }
    return state
}

/** What a build with the theatre flag off runs in place of [rememberShowReminders]. */
@Composable
fun CancelShowReminders() {
    val notifier = rememberAnnouncementNotifier()
    LaunchedEffect(notifier) {
        ShowReminderScheduler(notifier, AppDependencies.showReminderPreferences).cancelScheduled()
    }
}

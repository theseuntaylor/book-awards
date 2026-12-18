package com.theseuntaylor.bookawards

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.theseuntaylor.bookawards.data.RefreshOutcome
import com.theseuntaylor.bookawards.data.RefreshingStore
import com.theseuntaylor.bookawards.data.launchMessage
import com.theseuntaylor.bookawards.data.message
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Pull to refresh and the launch check for one store; [describe] words the outcome for that data. */
class DataRefresh internal constructor(
    private val store: RefreshingStore,
    private val scope: CoroutineScope,
    private val snackbarHostState: SnackbarHostState,
    private val describe: (RefreshOutcome) -> String,
    private val describeOnLaunch: (RefreshOutcome) -> String?,
    private val holdLaunchMessage: Boolean
) {
    var refreshing by mutableStateOf(false)
        private set

    /** The launch check's message, kept for its own screen when [holdLaunchMessage] is set. */
    var pendingLaunchMessage by mutableStateOf<String?>(null)
        private set

    /** Hands over the held launch message, once. */
    fun takePendingLaunchMessage(): String? = pendingLaunchMessage.also { pendingLaunchMessage = null }

    fun refreshNow() {
        if (refreshing) return
        // Set before launching: a second tap can come before the coroutine runs.
        refreshing = true
        scope.launch {
            // A store that throws (a failed settings write, say) counts as a failed check, and the spinner always
            // stops, so the next pull can run.
            val outcome = try {
                store.refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RefreshOutcome.Failed
            } finally {
                refreshing = false
            }
            snackbarHostState.showSnackbar(describe(outcome))
        }
    }

    internal suspend fun start() {
        // A store that can't start (a failed settings write, say) mustn't crash the app; the launch check
        // stays quiet about failures anyway, and pull to refresh still works.
        val outcome = try {
            store.start()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RefreshOutcome.Failed
        }
        val message = outcome?.let(describeOnLaunch) ?: return
        if (holdLaunchMessage) pendingLaunchMessage = message else snackbarHostState.showSnackbar(message)
    }
}

@Composable
fun rememberDataRefresh(
    store: RefreshingStore,
    snackbarHostState: SnackbarHostState,
    describe: (RefreshOutcome) -> String = { it.message() },
    describeOnLaunch: (RefreshOutcome) -> String? = { it.launchMessage() },
    holdLaunchMessage: Boolean = false
): DataRefresh {
    val scope = rememberCoroutineScope()
    val refresh = remember(store, snackbarHostState) { DataRefresh(store, scope, snackbarHostState, describe, describeOnLaunch, holdLaunchMessage) }
    LaunchedEffect(refresh) { refresh.start() }
    return refresh
}

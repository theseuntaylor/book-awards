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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Pull to refresh and the launch check for one store; [describe] words the outcome for that data. */
class DataRefresh internal constructor(
    private val store: RefreshingStore,
    private val scope: CoroutineScope,
    private val snackbarHostState: SnackbarHostState,
    private val describe: (RefreshOutcome) -> String,
    private val describeOnLaunch: (RefreshOutcome) -> String?
) {
    var refreshing by mutableStateOf(false)
        private set

    fun refreshNow() {
        if (refreshing) return
        scope.launch {
            refreshing = true
            val outcome = store.refresh()
            refreshing = false
            snackbarHostState.showSnackbar(describe(outcome))
        }
    }

    internal suspend fun start() {
        store.start()?.let(describeOnLaunch)?.let { snackbarHostState.showSnackbar(it) }
    }
}

@Composable
fun rememberDataRefresh(
    store: RefreshingStore,
    snackbarHostState: SnackbarHostState,
    describe: (RefreshOutcome) -> String = { it.message() },
    describeOnLaunch: (RefreshOutcome) -> String? = { it.launchMessage() }
): DataRefresh {
    val scope = rememberCoroutineScope()
    val refresh = remember(store, snackbarHostState) { DataRefresh(store, scope, snackbarHostState, describe, describeOnLaunch) }
    LaunchedEffect(refresh) { refresh.start() }
    return refresh
}

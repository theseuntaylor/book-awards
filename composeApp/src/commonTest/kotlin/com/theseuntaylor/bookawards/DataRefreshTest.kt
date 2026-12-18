package com.theseuntaylor.bookawards

import androidx.compose.material3.SnackbarHostState
import com.theseuntaylor.bookawards.data.RefreshOutcome
import com.theseuntaylor.bookawards.data.RefreshingStore
import com.theseuntaylor.bookawards.data.launchMessage
import com.theseuntaylor.bookawards.data.message
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

// How the refresh controls can go wrong: a manual refresh that shows no message, or the wrong data's
// message; the spinner staying on after the check; two quick pulls starting two checks (and two messages);
// the launch check showing a message when there was nothing new; a held launch message (for the Theatre
// tab) shown straight away, or handed over twice; and a store that throws leaving the spinner on for good
// (blocking every later pull) or crashing the app instead of saying the check failed; and the launch check
// crashing the app when the store can't start.
class DataRefreshTest {

    private class FakeStore(var startOutcome: RefreshOutcome?, var refreshOutcome: RefreshOutcome) : RefreshingStore {
        var refreshes = 0
        var gate: CompletableDeferred<Unit>? = null
        var failure: Exception? = null
        var startFailure: Exception? = null
        override suspend fun start(): RefreshOutcome? {
            startFailure?.let { throw it }
            return startOutcome
        }
        override suspend fun refresh(): RefreshOutcome {
            refreshes++
            gate?.await()
            failure?.let { throw it }
            return refreshOutcome
        }
    }

    private val snackbar = SnackbarHostState()

    private fun TestScope.refresh(store: RefreshingStore, hold: Boolean = false) =
        DataRefresh(store, backgroundScope, snackbar, { it.message() }, { it.launchMessage() }, hold)

    private fun TestScope.started(refresh: DataRefresh) {
        backgroundScope.launch { refresh.start() }
        runCurrent()
    }

    @Test
    fun theLaunchCheckStaysQuietWhenNothingIsNew() = runTest {
        started(refresh(FakeStore(RefreshOutcome.UpToDate, RefreshOutcome.UpToDate)))

        assertNull(snackbar.currentSnackbarData)
    }

    @Test
    fun theLaunchCheckSaysWhatsNew() = runTest {
        started(refresh(FakeStore(RefreshOutcome.Updated(2), RefreshOutcome.UpToDate)))

        assertEquals("2 new nominations", snackbar.currentSnackbarData?.visuals?.message)
    }

    @Test
    fun aLaunchCheckThatThrowsStaysQuietAndPullToRefreshStillWorks() = runTest {
        val store = FakeStore(null, RefreshOutcome.UpToDate).apply { startFailure = IllegalStateException("bundled file missing") }
        val refresh = refresh(store)
        started(refresh)

        assertNull(snackbar.currentSnackbarData)

        refresh.refreshNow()
        runCurrent()
        assertEquals(1, store.refreshes)
        assertEquals("You're up to date", snackbar.currentSnackbarData?.visuals?.message)
    }

    @Test
    fun aHeldLaunchMessageWaitsAndIsHandedOverOnce() = runTest {
        val refresh = refresh(FakeStore(RefreshOutcome.Updated(1), RefreshOutcome.UpToDate), hold = true)
        started(refresh)

        assertNull(snackbar.currentSnackbarData)
        assertEquals("1 new nomination", refresh.takePendingLaunchMessage())
        assertNull(refresh.takePendingLaunchMessage())
    }

    @Test
    fun aManualRefreshSaysWhatHappenedAndStopsSpinning() = runTest {
        val refresh = refresh(FakeStore(null, RefreshOutcome.Failed))

        refresh.refreshNow()
        runCurrent()

        assertFalse(refresh.refreshing)
        assertEquals("Couldn't check for new nominations", snackbar.currentSnackbarData?.visuals?.message)
    }

    @Test
    fun theSpinnerIsOnWhileTheCheckRuns() = runTest {
        val store = FakeStore(null, RefreshOutcome.UpToDate).apply { gate = CompletableDeferred() }
        val refresh = refresh(store)

        refresh.refreshNow()
        runCurrent()
        assertTrue(refresh.refreshing)

        store.gate!!.complete(Unit)
        runCurrent()
        assertFalse(refresh.refreshing)
    }

    @Test
    fun aStoreThatThrowsSaysTheCheckFailedAndAllowsAnotherPull() = runTest {
        val store = FakeStore(null, RefreshOutcome.UpToDate).apply { failure = IllegalStateException("settings write failed") }
        val refresh = refresh(store)

        refresh.refreshNow()
        runCurrent()

        assertFalse(refresh.refreshing)
        assertEquals("Couldn't check for new nominations", snackbar.currentSnackbarData?.visuals?.message)

        snackbar.currentSnackbarData?.dismiss()
        store.failure = null
        refresh.refreshNow()
        runCurrent()
        assertEquals(2, store.refreshes)
    }

    @Test
    fun twoQuickPullsStartOneCheck() = runTest {
        val store = FakeStore(null, RefreshOutcome.UpToDate)
        val refresh = refresh(store)

        refresh.refreshNow()
        refresh.refreshNow()
        runCurrent()

        assertEquals(1, store.refreshes)
    }
}

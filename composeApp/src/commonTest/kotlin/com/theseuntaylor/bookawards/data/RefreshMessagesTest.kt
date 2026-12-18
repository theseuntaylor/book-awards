package com.theseuntaylor.bookawards.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// How refresh messages can go wrong: "1 new nominations" or "1 new shows"; a manual refresh that says
// nothing (looks broken); the Theatre tab talking about nominations; and the launch check interrupting with
// "up to date" or a failure the user didn't ask about.
class RefreshMessagesTest {

    @Test
    fun aManualRefreshAlwaysSaysSomething() {
        assertEquals("1 new nomination", RefreshOutcome.Updated(1).message())
        assertEquals("3 new nominations", RefreshOutcome.Updated(3).message())
        assertEquals("You're up to date", RefreshOutcome.UpToDate.message())
        assertEquals("Couldn't check for new nominations", RefreshOutcome.Failed.message())
    }

    @Test
    fun theTheatreTabTalksAboutShows() {
        assertEquals("1 new show", RefreshOutcome.Updated(1).showsMessage())
        assertEquals("4 new shows", RefreshOutcome.Updated(4).showsMessage())
        assertEquals("You're up to date", RefreshOutcome.UpToDate.showsMessage())
        assertEquals("Couldn't check for new shows", RefreshOutcome.Failed.showsMessage())
    }

    @Test
    fun theLaunchCheckOnlySpeaksUpForSomethingNew() {
        assertEquals("2 new nominations", RefreshOutcome.Updated(2).launchMessage())
        assertNull(RefreshOutcome.UpToDate.launchMessage())
        assertNull(RefreshOutcome.Failed.launchMessage())
        assertEquals("2 new shows", RefreshOutcome.Updated(2).showsLaunchMessage())
        assertNull(RefreshOutcome.UpToDate.showsLaunchMessage())
        assertNull(RefreshOutcome.Failed.showsLaunchMessage())
    }
}

package com.theseuntaylor.plaudit.ios

import com.theseuntaylor.plaudit.AppDependencies
import com.theseuntaylor.plaudit.FeatureFlags
import com.theseuntaylor.plaudit.data.Award
import com.theseuntaylor.plaudit.data.BookInfo
import com.theseuntaylor.plaudit.data.Nomination
import com.theseuntaylor.plaudit.data.ReadingStatus
import com.theseuntaylor.plaudit.data.Show
import com.theseuntaylor.plaudit.data.ShowGroup
import com.theseuntaylor.plaudit.data.ShowStatus
import com.theseuntaylor.plaudit.data.currentYear
import com.theseuntaylor.plaudit.data.filterByAwards
import com.theseuntaylor.plaudit.data.forHome
import com.theseuntaylor.plaudit.data.forLibrary
import com.theseuntaylor.plaudit.data.launchMessage
import com.theseuntaylor.plaudit.data.message
import com.theseuntaylor.plaudit.data.nominationsForBook
import com.theseuntaylor.plaudit.data.otherBooksByAuthor
import com.theseuntaylor.plaudit.data.dateLabel
import com.theseuntaylor.plaudit.data.theatreSections
import com.theseuntaylor.plaudit.data.shelvesByYear
import com.theseuntaylor.plaudit.data.showsLaunchMessage
import com.theseuntaylor.plaudit.data.showsMessage
import com.theseuntaylor.plaudit.data.today
import com.theseuntaylor.plaudit.data.upcoming
import com.theseuntaylor.plaudit.data.venues
import com.theseuntaylor.plaudit.data.withoutVenues
import com.theseuntaylor.plaudit.notifications.IosAnnouncementNotifier
import com.theseuntaylor.plaudit.notifications.ReminderScheduler
import com.theseuntaylor.plaudit.notifications.ShowReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

data class YearGroup(val year: Int, val nominations: List<Nomination>)

class Subscription internal constructor(private val job: Job) {
    fun cancel() = job.cancel()
}

/**
 * The shared data layer shaped for SwiftUI: flows become main-thread callbacks, and every suspend function
 * catches its own errors so Swift only sees `async` calls that return a value.
 */
class PlauditModel {
    private val scope = MainScope()
    private val store = AppDependencies.nominationStore
    private val readingList = AppDependencies.readingList
    private val reminders = ReminderScheduler(IosAnnouncementNotifier(), AppDependencies.notificationPreferences)
    private val year = currentYear()
    private val showStore = AppDependencies.showStore
    private val showList = AppDependencies.showList
    private val showReminders = ShowReminderScheduler(IosAnnouncementNotifier(), AppDependencies.showReminderPreferences)
    // Read fresh each time, so a list left open overnight moves on a day (AppModel redraws at midnight).
    private val today get() = today()

    fun observeNominations(onChange: (List<Nomination>?) -> Unit): Subscription =
        Subscription(scope.launch { store.nominations.collect(onChange) })

    fun observeReadingStatuses(onChange: (Map<String, ReadingStatus>) -> Unit): Subscription =
        Subscription(scope.launch { readingList.all.collect(onChange) })

    /** Loads data and checks for new nominations once; returns a message only if something new arrived. */
    suspend fun start(): String? {
        reminders.reschedule()
        if (!theatreEnabled) showReminders.cancelScheduled()
        return try {
            store.start()?.launchMessage()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    suspend fun refresh(): String = store.refresh().message()

    fun homeYears(all: List<Nomination>, awards: Set<Award>, winnersOnly: Boolean): List<YearGroup> =
        all.forHome(year).filterByAwards(awards, winnersOnly).groupBy { it.year }.map { (year, books) -> YearGroup(year, books) }

    fun libraryShelves(all: List<Nomination>, awards: Set<Award>, winnersOnly: Boolean): List<YearGroup> =
        all.forLibrary(year).filterByAwards(awards, winnersOnly).shelvesByYear().map { (year, books) -> YearGroup(year, books) }

    fun nominationsForBook(all: List<Nomination>, nomination: Nomination): List<Nomination> =
        all.nominationsForBook(nomination.bookKey)

    fun otherBooksByAuthor(all: List<Nomination>, nomination: Nomination): List<Nomination> =
        all.otherBooksByAuthor(nomination)

    fun setReadingStatus(nomination: Nomination, status: ReadingStatus?) = readingList.set(nomination.bookKey, status)

    /** Null when Open Library has nothing or can't be reached. */
    suspend fun lookUpBook(nomination: Nomination): BookInfo? = try {
        AppDependencies.openLibrary.lookup(nomination.title, nomination.author)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    val remindersEnabled: Boolean get() = reminders.enabled

    suspend fun toggleReminders(): String = reminders.toggle()

    // Theatre: call the rest of these only when theatreEnabled.

    val theatreEnabled: Boolean get() = FeatureFlags.theatre

    fun observeShows(onChange: (List<Show>?) -> Unit): Subscription =
        Subscription(scope.launch { showStore.shows.collect(onChange) })

    fun observeShowStatuses(onChange: (Map<String, ShowStatus>) -> Unit): Subscription =
        Subscription(scope.launch { showList.all.collect(onChange) })

    /** Loads the theatre listings and checks for new ones once; returns a message only if something new arrived. */
    suspend fun startShows(): String? = try {
        showStore.start()?.showsLaunchMessage()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    suspend fun refreshShows(): String = showStore.refresh().showsMessage()

    fun theatreSections(all: List<Show>, likelyToWatchOnly: Boolean, hiddenVenues: Set<String>): List<ShowGroup> =
        all.upcoming(today).withoutVenues(hiddenVenues).theatreSections(today, likelyToWatchOnly)

    fun theatreVenues(all: List<Show>): List<String> = all.upcoming(today).venues()

    fun dateLabel(show: Show): String = show.dateLabel(today)

    fun setShowStatus(show: Show, status: ShowStatus?) = showList.set(show.id, status)

    val showRemindersEnabled: Boolean get() = showReminders.enabled

    suspend fun toggleShowReminders(all: List<Show>, statuses: Map<String, ShowStatus>): String =
        showReminders.toggle(all, statuses)

    /** Call when shows or statuses change, so reminders follow extended, dropped or re-marked runs. */
    fun rescheduleShowReminders(all: List<Show>, statuses: Map<String, ShowStatus>) {
        showReminders.reschedule(all, statuses)
    }
}

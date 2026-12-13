package com.theseuntaylor.bookawards.ios

import com.theseuntaylor.bookawards.AppDependencies
import com.theseuntaylor.bookawards.FeatureFlags
import com.theseuntaylor.bookawards.data.Award
import com.theseuntaylor.bookawards.data.AwardGroup
import com.theseuntaylor.bookawards.data.BookInfo
import com.theseuntaylor.bookawards.data.Nomination
import com.theseuntaylor.bookawards.data.ReadingStatus
import com.theseuntaylor.bookawards.data.Show
import com.theseuntaylor.bookawards.data.ShowGroup
import com.theseuntaylor.bookawards.data.ShowStatus
import com.theseuntaylor.bookawards.data.currentYear
import com.theseuntaylor.bookawards.data.filterByAwards
import com.theseuntaylor.bookawards.data.forHome
import com.theseuntaylor.bookawards.data.forLibrary
import com.theseuntaylor.bookawards.data.groupByAward
import com.theseuntaylor.bookawards.data.launchMessage
import com.theseuntaylor.bookawards.data.message
import com.theseuntaylor.bookawards.data.nominationsForBook
import com.theseuntaylor.bookawards.data.otherBooksByAuthor
import com.theseuntaylor.bookawards.data.dateLabel
import com.theseuntaylor.bookawards.data.theatreSections
import com.theseuntaylor.bookawards.data.shelvesByYear
import com.theseuntaylor.bookawards.data.showsLaunchMessage
import com.theseuntaylor.bookawards.data.showsMessage
import com.theseuntaylor.bookawards.data.today
import com.theseuntaylor.bookawards.data.upcoming
import com.theseuntaylor.bookawards.data.venues
import com.theseuntaylor.bookawards.data.withoutVenues
import com.theseuntaylor.bookawards.notifications.IosAnnouncementNotifier
import com.theseuntaylor.bookawards.notifications.ReminderScheduler
import com.theseuntaylor.bookawards.notifications.ShowReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

data class YearGroup(val year: Int, val nominations: List<Nomination>) {
    /** The year's books under one heading per award, in the list's order. */
    val awards: List<AwardGroup> get() = nominations.groupByAward()
}

class Subscription internal constructor(private val job: Job) {
    fun cancel() = job.cancel()
}

/**
 * The shared data layer shaped for SwiftUI: flows become main-thread callbacks, and every suspend function
 * catches its own errors so Swift only sees `async` calls that return a value.
 */
class BookAwardsModel {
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

    fun homeYears(all: List<Nomination>, awards: Set<Award>): List<YearGroup> =
        all.forHome(year).filterByAwards(awards).groupBy { it.year }.map { (year, books) -> YearGroup(year, books) }

    fun libraryShelves(all: List<Nomination>, awards: Set<Award>): List<YearGroup> =
        all.forLibrary(year).filter { it.award in awards }.shelvesByYear().map { (year, books) -> YearGroup(year, books) }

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

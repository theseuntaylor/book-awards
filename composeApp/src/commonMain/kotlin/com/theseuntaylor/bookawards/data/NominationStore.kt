package com.theseuntaylor.bookawards.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface RefreshOutcome {
    data class Updated(val newNominations: Int) : RefreshOutcome
    data object UpToDate : RefreshOutcome
    data object Failed : RefreshOutcome
}

/** A data file shown from what's on hand, then refreshed from GitHub. */
interface RefreshingStore {
    /** Loads once per process and checks for new data the first time; later calls do nothing and return null. */
    suspend fun start(): RefreshOutcome?

    suspend fun refresh(): RefreshOutcome
}

/**
 * Shows the newest data on hand immediately, then swaps in the published file when it's newer still.
 * [loadBundledText] reads the awards file shipped with the app; unit tests pass their own.
 */
class NominationStore(
    private val remote: RemoteFile,
    private val cache: DownloadCache,
    private val readingList: ReadingList,
    private val loadBundledText: suspend () -> String = ::loadBundledNominationsText
) : RefreshingStore {
    private val state = MutableStateFlow<List<Nomination>?>(null)
    val nominations: StateFlow<List<Nomination>?> = state.asStateFlow()

    private val lock = Mutex()
    private var generatedAt: String? = null
    private var etag: String? = null
    private var startedRefresh = false

    override suspend fun start(): RefreshOutcome? {
        lock.withLock {
            if (startedRefresh) return null
            // Marked started only once data is on hand: if loading throws, a later start or refresh tries again.
            if (state.value == null) loadOnHand()
            startedRefresh = true
        }
        return refresh()
    }

    override suspend fun refresh(): RefreshOutcome = lock.withLock {
        if (state.value == null) runCatching { loadOnHand() }
        val current = state.value ?: return RefreshOutcome.Failed
        when (val result = remote.fetchLatest(etag)) {
            RemoteResult.NotModified -> RefreshOutcome.UpToDate
            RemoteResult.Failed -> RefreshOutcome.Failed
            is RemoteResult.Updated -> {
                val update = runCatching { parseAwards(result.text) }.getOrNull()
                    ?: return RefreshOutcome.Failed
                if (!isNewer(update.generatedAt, generatedAt)) return RefreshOutcome.UpToDate
                if (!isPlausibleUpdate(update.nominations, current)) return RefreshOutcome.Failed
                cache.write(DownloadCache.Entry(result.text, result.etag))
                etag = result.etag
                val known = current.mapTo(HashSet()) { it.id }
                publish(update)
                val added = update.nominations.count { it.id !in known }
                if (added > 0) RefreshOutcome.Updated(added) else RefreshOutcome.UpToDate
            }
        }
    }

    /** Shows the newest data on hand: the cached download when it's newer than the bundled file. Can throw. */
    private suspend fun loadOnHand() {
        val bundled = parseAwards(loadBundledText())
        val cachedEntry = cache.read()
        val cached = cachedEntry?.let { runCatching { parseAwards(it.text) }.getOrNull() }
        if (cached != null && cached.nominations.isNotEmpty() && isNewer(cached.generatedAt, bundled.generatedAt)) {
            etag = cachedEntry.etag
            publish(cached)
        } else {
            publish(bundled)
        }
    }

    private fun publish(data: AwardsData) {
        readingList.adoptCurrentKeys(data.nominations)
        generatedAt = data.generatedAt
        state.value = data.nominations
    }
}

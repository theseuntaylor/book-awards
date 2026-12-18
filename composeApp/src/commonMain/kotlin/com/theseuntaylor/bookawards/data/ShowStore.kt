package com.theseuntaylor.bookawards.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Like [NominationStore], for data/shows.json: the newest data on hand first, then the published file when
 * it's newer. Any non-empty file is plausible, since the list shrinks every time a run ends.
 */
class ShowStore(
    private val remote: RemoteFile,
    private val cache: DownloadCache,
    /** Reads the shows file shipped with the app; unit tests pass their own. */
    private val loadBundledText: suspend () -> String = ::loadBundledShowsText
) : RefreshingStore {
    private val state = MutableStateFlow<List<Show>?>(null)
    val shows: StateFlow<List<Show>?> = state.asStateFlow()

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
                val update = runCatching { parseShows(result.text) }.getOrNull() ?: return RefreshOutcome.Failed
                if (!isNewer(update.generatedAt, generatedAt)) return RefreshOutcome.UpToDate
                if (update.shows.isEmpty()) return RefreshOutcome.Failed
                cache.write(DownloadCache.Entry(result.text, result.etag))
                etag = result.etag
                val known = current.mapTo(HashSet()) { it.id }
                publish(update)
                val added = update.shows.count { it.id !in known }
                if (added > 0) RefreshOutcome.Updated(added) else RefreshOutcome.UpToDate
            }
        }
    }

    /** Shows the newest data on hand: the cached download when it's newer than the bundled file. Can throw. */
    private suspend fun loadOnHand() {
        val bundled = parseShows(loadBundledText())
        val cachedEntry = cache.read()
        val cached = cachedEntry?.let { runCatching { parseShows(it.text) }.getOrNull() }
        if (cached != null && cached.shows.isNotEmpty() && isNewer(cached.generatedAt, bundled.generatedAt)) {
            etag = cachedEntry.etag
            publish(cached)
        } else {
            publish(bundled)
        }
    }

    private fun publish(data: ShowsData) {
        generatedAt = data.generatedAt
        state.value = data.shows
    }
}

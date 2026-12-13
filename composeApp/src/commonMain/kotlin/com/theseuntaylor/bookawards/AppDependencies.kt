package com.theseuntaylor.bookawards

import com.russhwolf.settings.Settings
import com.theseuntaylor.bookawards.data.DownloadCache
import com.theseuntaylor.bookawards.data.NominationStore
import com.theseuntaylor.bookawards.data.OpenLibrary
import com.theseuntaylor.bookawards.data.ReadingList
import com.theseuntaylor.bookawards.data.RemoteFile
import com.theseuntaylor.bookawards.data.ShowList
import com.theseuntaylor.bookawards.data.ShowStore
import com.theseuntaylor.bookawards.data.awardsDataUrl
import com.theseuntaylor.bookawards.data.showsDataUrl
import com.theseuntaylor.bookawards.notifications.NotificationPreferences
import com.theseuntaylor.bookawards.notifications.ShowReminderPreferences
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent

object AppDependencies {
    val httpClient by lazy {
        HttpClient {
            // Open Library asks clients to identify themselves.
            install(UserAgent) { agent = "book-awards/0.1 (https://github.com/theseuntaylor/book-awards)" }
            // Per-request timeouts are ignored (and throw) unless the plugin is installed.
            install(HttpTimeout)
        }
    }
    val openLibrary by lazy { OpenLibrary(httpClient) }

    private val settings by lazy { Settings() }
    val readingList by lazy { ReadingList(settings) }
    val notificationPreferences by lazy { NotificationPreferences(settings) }
    val nominationStore by lazy {
        NominationStore(RemoteFile(httpClient, awardsDataUrl), DownloadCache(settings, "nominationCache"), readingList)
    }
    val showList by lazy { ShowList(settings) }
    val showReminderPreferences by lazy { ShowReminderPreferences(settings) }
    val showStore by lazy { ShowStore(RemoteFile(httpClient, showsDataUrl), DownloadCache(settings, "showCache")) }
}

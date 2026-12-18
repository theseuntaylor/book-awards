package com.theseuntaylor.plaudit

import com.russhwolf.settings.Settings
import com.theseuntaylor.plaudit.data.DownloadCache
import com.theseuntaylor.plaudit.data.NominationStore
import com.theseuntaylor.plaudit.data.OpenLibrary
import com.theseuntaylor.plaudit.data.ReadingList
import com.theseuntaylor.plaudit.data.RemoteFile
import com.theseuntaylor.plaudit.data.ShowList
import com.theseuntaylor.plaudit.data.ShowStore
import com.theseuntaylor.plaudit.data.awardsDataUrl
import com.theseuntaylor.plaudit.data.showsDataUrl
import com.theseuntaylor.plaudit.notifications.NotificationPreferences
import com.theseuntaylor.plaudit.notifications.ShowReminderPreferences
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent

object AppDependencies {
    val httpClient by lazy {
        HttpClient {
            // Open Library asks clients to identify themselves.
            install(UserAgent) { agent = "plaudit/0.1 (https://github.com/theseuntaylor/plaudit)" }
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

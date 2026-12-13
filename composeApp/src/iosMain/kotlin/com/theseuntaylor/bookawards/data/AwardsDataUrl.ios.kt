package com.theseuntaylor.bookawards.data

import kotlin.experimental.ExperimentalNativeApi
import platform.Foundation.NSUserDefaults

actual val awardsDataUrl: String = PUBLISHED_AWARDS_DATA_URL

// Debug builds take `-showsDataUrl <url>` as a launch argument (it lands in user defaults), so the UI test can
// serve its own shows, like Android's -PshowsDataUrl. Release builds always use the published file.
@OptIn(ExperimentalNativeApi::class)
actual val showsDataUrl: String =
    NSUserDefaults.standardUserDefaults.stringForKey("showsDataUrl")?.takeIf { Platform.isDebugBinary }
        ?: PUBLISHED_SHOWS_DATA_URL

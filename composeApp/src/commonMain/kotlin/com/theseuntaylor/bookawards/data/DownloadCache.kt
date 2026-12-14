package com.theseuntaylor.bookawards.data

import com.russhwolf.settings.Settings

/**
 * The last good download of one data file, saved under [prefix]. A store only uses it when it's newer than
 * the bundled data. Awards keep the prefix "nominationCache" so caches saved before shows existed still load.
 */
class DownloadCache(private val settings: Settings, private val prefix: String) {

    data class Entry(val text: String, val etag: String?)

    fun read(): Entry? {
        val text = settings.getStringOrNull("$prefix.text") ?: return null
        return Entry(text, settings.getStringOrNull("$prefix.etag"))
    }

    fun write(entry: Entry) {
        settings.putString("$prefix.text", entry.text)
        if (entry.etag != null) settings.putString("$prefix.etag", entry.etag) else settings.remove("$prefix.etag")
    }
}

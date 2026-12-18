package com.theseuntaylor.bookawards.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Statuses saved as a JSON object of key to status name. [unknown] holds entries this version can't read
 * (a status added in a newer version, say), kept as written so saving doesn't lose them.
 */
internal class SavedStatuses<S : Any>(private val serializer: KSerializer<S>, text: String?) {
    val known: Map<String, S>
    private var unknown: Map<String, JsonElement>

    init {
        val saved = text?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }.orEmpty()
        val known = mutableMapOf<String, S>()
        val unknown = mutableMapOf<String, JsonElement>()
        for ((key, value) in saved) {
            runCatching { Json.decodeFromJsonElement(serializer, value) }
                .onSuccess { known[key] = it }
                .onFailure { unknown[key] = value }
        }
        this.known = known
        this.unknown = unknown
    }

    /** Keys whose saved status this version can't read. */
    val unknownKeys: Set<String> get() = unknown.keys

    /** The user chose a status (or none) for [key], so whatever unreadable status it had is replaced. */
    fun forget(key: String) {
        unknown = unknown - key
    }

    fun encode(known: Map<String, S>): String =
        JsonObject((unknown - known.keys) + known.mapValues { Json.encodeToJsonElement(serializer, it.value) }).toString()
}

package com.theseuntaylor.bookawards.data

/** A shop's search results for one book, shown under "Where to buy". */
data class ShopLink(val shop: String, val url: String)

/**
 * The shops we link to. We don't store ISBNs, so each link searches the shop for the title and author;
 * the shop's results page then shows its editions and prices.
 */
private val shopSearches = listOf(
    "Waterstones" to "https://www.waterstones.com/books/search/term/",
    "Amazon" to "https://www.amazon.co.uk/s?i=stripbooks&k=",
    "Daunt Books" to "https://dauntbooks.co.uk/?s="
)

val Nomination.shopLinks: List<ShopLink>
    get() {
        // Shops list subtitles inconsistently ("Headshot: A Novel"), so search on the main title only.
        val query = percentEncode("${title.substringBefore(": ")} $author")
        return shopSearches.map { (shop, prefix) -> ShopLink(shop, prefix + query) }
    }

/** Percent-encodes everything but unreserved characters, as UTF-8, so the query is safe in a path or a parameter. */
internal fun percentEncode(text: String): String = buildString {
    for (byte in text.encodeToByteArray()) {
        val c = byte.toInt() and 0xFF
        if (c.toChar().isLetterOrDigit() && c < 0x80 || c.toChar() in "-._~") {
            append(c.toChar())
        } else {
            append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 0xF])
        }
    }
}

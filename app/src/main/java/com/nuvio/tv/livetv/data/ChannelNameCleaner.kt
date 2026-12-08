package com.nuvio.tv.livetv.data

import java.text.Normalizer
import java.util.Locale

/**
 * Tidies a provider's channel name ("UK| TNT SPORTS 1 ᴴᴰ ★") for guide matching only; the name
 * on screen never changes. The country is kept, so a German channel never picks up a British
 * guide's listings.
 */
internal object ChannelNameCleaner {

    /** [key]: the tidied name. [loose]: the same with "sports" read as "sport". */
    data class Cleaned(val key: String, val loose: String, val country: String?)

    private val COUNTRIES = mapOf(
        "uk" to "uk", "gb" to "uk", "ie" to "ie", "us" to "us", "usa" to "us", "ca" to "ca",
        "de" to "de", "ger" to "de", "at" to "at", "ch" to "ch", "it" to "it", "ita" to "it",
        "fr" to "fr", "es" to "es", "esp" to "es", "nl" to "nl", "be" to "be", "pt" to "pt",
        "pl" to "pl", "se" to "se", "no" to "no", "dk" to "dk", "fi" to "fi", "au" to "au",
        "nz" to "nz", "za" to "za", "ng" to "ng", "tr" to "tr", "gr" to "gr", "ro" to "ro"
    )

    /** Labels providers put in front of the country ("VIP | UK | …"). */
    private val LEADING_LABELS = setOf("vip", "4k", "uhd", "fhd", "hd")

    private val MARKS = Regex("\\p{M}+")
    private val BRACKETED = Regex("""\[[^\]]*]|\([^)]*\)""")
    private val LEADING_SYMBOLS = Regex("""^[^a-z0-9]+""")
    private val FIRST_WORD = Regex("""^([a-z0-9]{2,3})(?![a-z0-9])(.*)$""")
    private val SEPARATOR = Regex("""^\s*[^a-z0-9\s+&]""")
    private val NOISE = Regex(
        """(?<![a-z0-9])(fhd|uhd|hd|sd|4k|8k|hevc|h\.?26[45]|raw|backup|vip|hq|lq|multi|(?:50|60) ?fps|(?:2160|1080|720|576|480)[pi]?|3840p)(?![a-z0-9])"""
    )

    fun clean(name: String): Cleaned {
        // NFKD turns raised letters (ᴴᴰ, ᴿᴬᵂ) into ordinary ones.
        var s = Normalizer.normalize(name, Normalizer.Form.NFKD).replace(MARKS, "").lowercase(Locale.ROOT)
        var country: String? = null
        // "[UK] …", "|UK| …", "UK: …", "UK - …", "UK ★ …", "VIP | DE | …"
        for (i in 0 until 3) {
            s = s.replace(LEADING_SYMBOLS, "")
            val m = FIRST_WORD.find(s) ?: break
            val word = m.groupValues[1]
            val rest = m.groupValues[2]
            val code = COUNTRIES[word]
            val separated = SEPARATOR.containsMatchIn(rest)
            if (code != null && (separated || word == "uk" || word == "usa")) {
                country = code
                s = rest
            } else if (word in LEADING_LABELS && separated) {
                s = rest
            } else break
        }
        s = s.replace(BRACKETED, " ").replace(NOISE, " ").replace("+", " plus ").replace("&", " and ")
        val words = s.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        return Cleaned(
            key = words.joinToString(""),
            loose = words.joinToString("") { if (it == "sports") "sport" else it },
            country = country
        )
    }

    /** A guide channel id ("TNT.Sports.1.uk"): its name and country. */
    fun cleanId(id: String): Cleaned {
        val suffix = COUNTRIES[id.substringAfterLast('.', "").lowercase(Locale.ROOT)]
        val stem = if (suffix != null) id.substringBeforeLast('.') else id
        val c = clean(stem.replace('.', ' '))
        return c.copy(country = suffix ?: c.country)
    }

    /** The country of a guide file named like "epg_ripper_DE1.xml.gz". */
    fun countryOfGuide(url: String): String? =
        Regex("""_([A-Za-z]{2})\d*\.xml""").find(url)?.let { COUNTRIES[it.groupValues[1].lowercase(Locale.ROOT)] }

    /**
     * Whether a playlist channel and a guide channel are the same. Countries must agree when both
     * are known; a channel with no country only takes British (or unmarked) listings; "sport" and
     * "sports" only count as the same within one known country.
     */
    fun same(channel: Cleaned, guide: Cleaned): Boolean {
        if (channel.loose.length < 3 || channel.loose != guide.loose) return false
        val a = channel.country
        val b = guide.country
        if (a != null && b != null && a != b) return false
        if (a == null && b != null && b != "uk") return false
        return channel.key == guide.key || (a != null && a == b)
    }
}

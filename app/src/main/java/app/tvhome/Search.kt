package app.tvhome

import android.net.Uri
import java.text.Normalizer

/**
 * Google closes its TV search at once when another app than its own home screen opens it,
 * so the home screen has a search page of its own that hands the words to the apps.
 */
object Search {
    /** Apps that take a search from outside, best first. */
    private val LINKS = linkedMapOf(
        "com.google.android.youtube.tv" to "https://www.youtube.com/results?search_query=",
        "com.disney.disneyplus" to "https://www.disneyplus.com/search?q=",
        "com.amazon.amazonvideo.livingroom" to "https://app.primevideo.com/search?phrase=",
        "com.android.vending" to "market://search?q=",
    )
    val apps get() = LINKS.keys

    fun link(pkg: String, words: String): Uri = Uri.parse(LINKS.getValue(pkg) + Uri.encode(words.trim()))

    private fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).lowercase().filter { it.isLetterOrDigit() || it == '+' }

    /** Titles that the words may be the beginning of, for finishing them with one press: those that start with them first. */
    fun endings(words: String, titles: List<String>, most: Int = 6): List<String> = if (words.isBlank()) emptyList() else
        titles.filter { val k = rank(it, words); k == 1 || k == 2 }.distinctBy { plain(it) }.sortedBy { rank(it, words) }.take(most)

    /** 0 for the very title, 1 if it starts with the words, 2 if they are in it, else 3. */
    fun rank(name: String, words: String): Int { val n = plain(name); val w = plain(words); return if (n == w) 0 else if (n.startsWith(w)) 1 else if (w in n) 2 else 3 }

    /** The very title that was typed comes first, the rest stays in its order. */
    fun <T> exactFirst(all: List<T>, words: String, name: (T) -> String): List<T> = all.sortedBy { if (rank(name(it), words) == 0) 0 else 1 }

    /** Ignores capitals, accents and spaces: "you tube" finds YouTube. */
    fun matches(name: String, words: String) = plain(words).let { it.isNotEmpty() && it in plain(name) }
}

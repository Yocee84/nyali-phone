package hu.jozsi.phone.search

import java.text.Collator
import java.util.Locale

/** A contact as the search sees it. Pure data, filled from ContactsContract on the device. */
data class SearchContact(
    val id: Long,
    val displayName: String,
    val givenName: String? = null,
    val familyName: String? = null,
    val organization: String? = null,
    val note: String? = null,
    val numbers: List<String> = emptyList(),
    val emails: List<String> = emptyList(),
    val starred: Boolean = false,
    /** How many times this contact appears in the call log (frequency ranking). */
    val callCount: Int = 0,
    /** ContactsContract lookup key (for edit/delete through the lookup URI). */
    val lookupKey: String? = null,
)

enum class MatchKind { NAME_WORD_START, INITIALS, ORG_OR_NOTE, NUMBER }

data class SearchHit(val contact: SearchContact, val kind: MatchKind, val matchedNumber: String? = null)

/**
 * Contact search for the text field and for the T9 keypad.
 *
 * Text: every query word must be a prefix of some word of the name (given/family in either order),
 * accent-insensitive; failing that, of name + organization + note words. Digit queries also match
 * phone numbers (digits only, +36 / 06 equivalent).
 *
 * T9: the digit string must match, after Hungarian accent folding and keypad encoding, the start of
 * any name word, or the start of the words joined from any word on (either name order), or the
 * joined initials. Plain number substring matches come last.
 *
 * Ranking: match kind (word start first), then starred, then call-log frequency, then Hungarian
 * alphabetical order.
 */
class ContactSearch(contacts: List<SearchContact>) {

    private class Indexed(
        val c: SearchContact,
        val nameWords: List<String>,
        val otherWords: List<String>,
        val t9Starts: List<String>,
        val t9Initials: List<String>,
        val numbers: List<Pair<String, String>>, // raw -> normalized
        val allDigits: List<String>,
    )

    private val collator: Collator = Collator.getInstance(Locale.forLanguageTag("hu")).apply {
        strength = Collator.SECONDARY
    }

    private val index: List<Indexed> = contacts.map { index(it) }

    /** All contacts, Hungarian alphabetical order. */
    val all: List<SearchContact> = contacts.sortedWith { a, b -> collator.compare(a.displayName, b.displayName) }

    private fun index(c: SearchContact): Indexed {
        val display = TextFold.words(c.displayName)
        val given = TextFold.words(c.givenName)
        val family = TextFold.words(c.familyName)
        val nameWords = (display + given + family).distinct()

        // Word sequences in both name orders (e.g. "csoti gabor" and "gabor csoti").
        val orders = buildList {
            add(display)
            add(display.reversed())
            if (given.isNotEmpty() && family.isNotEmpty()) {
                add(given + family)
                add(family + given)
            }
        }.filter { it.isNotEmpty() }.distinct()

        val t9Starts = buildSet {
            for (order in orders) {
                val enc = order.map { T9.encode(it) }
                for (i in enc.indices) add(enc.subList(i, enc.size).joinToString(""))
            }
        }.toList()
        val t9Initials = orders.map { o -> T9.encode(o.joinToString("") { it.take(1) }) }.distinct()

        val other = (TextFold.words(c.organization) + TextFold.words(c.note)).distinct()
        val nums = c.numbers.map { it to PhoneNumbers.normalize(it) }
        return Indexed(c, nameWords, other, t9Starts, t9Initials, nums, c.numbers.map { PhoneNumbers.digits(it) })
    }

    private fun comparator(): Comparator<SearchHit> = Comparator { a, b ->
        val k = a.kind.ordinal.compareTo(b.kind.ordinal)
        if (k != 0) return@Comparator k
        val s = b.contact.starred.compareTo(a.contact.starred)
        if (s != 0) return@Comparator s
        val f = b.contact.callCount.compareTo(a.contact.callCount)
        if (f != 0) return@Comparator f
        collator.compare(a.contact.displayName, b.contact.displayName)
    }

    /** Free-text search (contacts tab). */
    fun searchText(query: String): List<SearchHit> {
        val q = query.trim()
        if (q.isEmpty()) return all.map { SearchHit(it, MatchKind.NAME_WORD_START) }
        val tokens = TextFold.words(q)
        val looksNumeric = q.all { it.isDigit() || it in "+ -()/" } && q.any { it.isDigit() }
        val hits = ArrayList<SearchHit>()
        for (ix in index) {
            if (tokens.isNotEmpty() && tokens.all { t -> ix.nameWords.any { it.startsWith(t) } }) {
                hits += SearchHit(ix.c, MatchKind.NAME_WORD_START)
                continue
            }
            if (tokens.isNotEmpty() && !looksNumeric &&
                tokens.all { t -> ix.nameWords.any { it.startsWith(t) } || ix.otherWords.any { it.startsWith(t) } }
            ) {
                hits += SearchHit(ix.c, MatchKind.ORG_OR_NOTE)
                continue
            }
            if (looksNumeric) numberMatch(ix, q)?.let { hits += SearchHit(ix.c, MatchKind.NUMBER, it) }
        }
        return hits.sortedWith(comparator())
    }

    /** Keypad (T9) search. Non-digit characters (* #) in the input are ignored. */
    fun searchT9(input: String): List<SearchHit> {
        val q = input.filter { it.isDigit() }
        if (q.isEmpty()) return emptyList()
        val hits = ArrayList<SearchHit>()
        for (ix in index) {
            when {
                ix.t9Starts.any { it.startsWith(q) } -> hits += SearchHit(ix.c, MatchKind.NAME_WORD_START)
                q.length >= 2 && ix.t9Initials.any { it.startsWith(q) } -> hits += SearchHit(ix.c, MatchKind.INITIALS)
                else -> numberMatch(ix, input)?.let { hits += SearchHit(ix.c, MatchKind.NUMBER, it) }
            }
        }
        return hits.sortedWith(comparator())
    }

    /** Number substring match; needs at least 3 digits to avoid matching everything. */
    private fun numberMatch(ix: Indexed, query: String): String? {
        val qDigits = PhoneNumbers.digits(query)
        if (qDigits.length < 3) return null
        val qNorm = PhoneNumbers.normalize(query)
        ix.numbers.forEachIndexed { i, (raw, norm) ->
            if (ix.allDigits[i].contains(qDigits)) return raw
            if (qNorm.length >= 3 && norm.contains(qNorm)) return raw
        }
        return null
    }
}

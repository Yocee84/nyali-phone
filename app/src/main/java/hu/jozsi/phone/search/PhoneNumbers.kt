package hu.jozsi.phone.search

/** Hungarian-aware phone number helpers. Pure Kotlin. */
object PhoneNumbers {
    /** Digits only ("+36 30 123-4567" -> "36301234567"). */
    fun digits(s: String): String = s.filter { it.isDigit() }

    /**
     * Canonical national form so that +36..., 0036... and 06... compare equal:
     * "+36 30 123 4567", "06301234567", "0036301234567" -> "301234567".
     * Other numbers are returned as plain digits.
     */
    fun normalize(s: String): String {
        val trimmed = s.trim()
        val d = digits(trimmed)
        return when {
            trimmed.startsWith("+36") -> d.removePrefix("36")
            d.startsWith("0036") -> d.removePrefix("0036")
            d.startsWith("06") -> d.removePrefix("06")
            trimmed.startsWith("+") -> "00$d" // other country: keep distinct from national numbers
            else -> d
        }
    }

    /** True if both numbers denote the same line (exact canonical match, or same last 9 digits). */
    fun same(a: String, b: String): Boolean {
        val na = normalize(a)
        val nb = normalize(b)
        if (na.isEmpty() || nb.isEmpty()) return false
        if (na == nb) return true
        return na.length >= 9 && nb.length >= 9 && na.takeLast(9) == nb.takeLast(9)
    }

    /** Display formatting for Hungarian numbers ("+36 30 123 4567"); others returned as given. */
    fun format(raw: String): String {
        val trimmed = raw.trim()
        val isHu = trimmed.startsWith("+36") || trimmed.startsWith("06") || digits(trimmed).startsWith("0036")
        if (!isHu) return trimmed
        val n = normalize(trimmed)
        return when {
            n.startsWith("1") && n.length == 8 -> "+36 1 ${n.substring(1, 4)} ${n.substring(4)}"
            n.length == 9 -> "+36 ${n.substring(0, 2)} ${n.substring(2, 5)} ${n.substring(5)}"
            n.length == 8 -> "+36 ${n.substring(0, 2)} ${n.substring(2, 5)} ${n.substring(5)}"
            else -> trimmed
        }
    }

    // --- extraction from free text (calendar title / description / location) -------------------

    /** Dates like "2026.12.13", "2026. 12. 13.", "2026-12-13" and times "14:30" are blanked first. */
    private val datePattern = Regex("""\b\d{4}\s?[./-]\s?\d{1,2}\s?[./-]\s?\d{1,2}\.?""")
    private val timePattern = Regex("""\b\d{1,2}:\d{2}\b""")
    /** Digit groups joined by up to 3 separator characters (space - / . ( )), optional leading +. */
    private val candidatePattern = Regex("""\+?\(?\d(?:[ \-/.()]{0,3}\d)*""")
    private val groupPattern = Regex("""\d+""")
    private val moneyAfter = Regex("""^\s*(ft\b|huf\b|forint|eur\b|€|\$)""", RegexOption.IGNORE_CASE)

    /**
     * National significant number of a digit window, or null when it does not look like a phone
     * number. Hungarian numbers need 8 or 9 significant digits; other countries (only with +)
     * 8..15 digits and are returned as "00" + digits, matching [normalize].
     */
    private fun significant(digits: String, plus: Boolean): String? {
        val nat = when {
            plus && digits.startsWith("36") -> digits.substring(2)
            plus -> return if (digits.length in 8..15) "00$digits" else null
            digits.startsWith("0036") -> digits.substring(4)
            digits.startsWith("06") -> digits.substring(2)
            digits.startsWith("36") && digits.length in 10..11 -> digits.substring(2)
            digits.startsWith("0") -> return null
            else -> digits
        }
        return if (nat.length in 8..9 && !nat.startsWith("0")) nat else null
    }

    /**
     * All phone-number-like digit runs in [text], as normalized national numbers ("205550142").
     * Accepts "+36 20 555 0142", "06-20/555-0142", "0036205550142", "20 555 0142", "205550142";
     * ignores dates, times, prices ("45 000 Ft") and short ids (postcodes, 6-digit order numbers).
     * A run holding several numbers ("06 20 555 0142 06 30 123 4567") is split greedily.
     */
    fun extractAll(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        val cleaned = timePattern.replace(datePattern.replace(text) { " ".repeat(it.value.length) }) { " ".repeat(it.value.length) }
        val out = LinkedHashSet<String>()
        for (cand in candidatePattern.findAll(cleaned)) {
            val after = cleaned.substring(cand.range.last + 1)
            val groups = groupPattern.findAll(cand.value).toList()
            val plus = cand.value.startsWith("+")
            var i = 0
            while (i < groups.size) {
                var taken = -1
                for (j in groups.size - 1 downTo i) {
                    val digits = (i..j).joinToString("") { groups[it].value }
                    if (digits.length > 15) continue
                    // a price ends right before "Ft"/"EUR": skip a window that reaches the end of such a run
                    if (j == groups.size - 1 && moneyAfter.containsMatchIn(after)) continue
                    val sig = significant(digits, plus && i == 0) ?: continue
                    out += sig
                    taken = j
                    break
                }
                i = if (taken >= 0) taken + 1 else i + 1
            }
        }
        return out.toList()
    }

    /** True if [text] mentions [number] (same line, see [same]). */
    fun mentionedIn(text: String?, number: String): Boolean {
        if (normalize(number).length < 8) return false
        return extractAll(text).any { same(it, number) }
    }
}

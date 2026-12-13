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
}

package hu.jozsi.phone.search

/** Nokia-style keypad letter mapping, applied after accent folding (á->2, é->3, ő->6, ű->8, ...). */
object T9 {
    private val map: Map<Char, Char> = buildMap {
        "abc".forEach { put(it, '2') }
        "def".forEach { put(it, '3') }
        "ghi".forEach { put(it, '4') }
        "jkl".forEach { put(it, '5') }
        "mno".forEach { put(it, '6') }
        "pqrs".forEach { put(it, '7') }
        "tuv".forEach { put(it, '8') }
        "wxyz".forEach { put(it, '9') }
        ('0'..'9').forEach { put(it, it) }
    }

    /** Encode text to keypad digits. Characters without a key are dropped. */
    fun encode(text: String): String {
        val folded = TextFold.fold(text)
        val sb = StringBuilder(folded.length)
        for (c in folded) map[c]?.let { sb.append(it) }
        return sb.toString()
    }

    fun keyFor(c: Char): Char? = map[TextFold.fold(c.toString()).firstOrNull() ?: return null]
}

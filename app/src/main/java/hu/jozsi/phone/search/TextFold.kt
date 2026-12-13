package hu.jozsi.phone.search

import java.text.Normalizer

/** Accent folding and word splitting. Pure Kotlin, no Android dependencies. */
object TextFold {
    private val combining = Regex("\\p{Mn}+")
    private val nonWord = Regex("[^\\p{L}\\p{N}]+")

    /** Lowercase, decompose (NFD) and strip combining marks: "Csóti Ő Ű" -> "csoti o u". */
    fun fold(s: String): String {
        val lower = s.lowercase()
        // ő/ű decompose to o/u + U+030B, which \p{Mn} strips; a few letters that do not decompose:
        val pre = lower
            .replace('ø', 'o').replace('ł', 'l').replace('đ', 'd').replace('ß', 's')
        return Normalizer.normalize(pre, Normalizer.Form.NFD).replace(combining, "")
    }

    /** Folded words of a text (letters/digits only). */
    fun words(s: String?): List<String> =
        if (s.isNullOrBlank()) emptyList() else fold(s).split(nonWord).filter { it.isNotEmpty() }
}

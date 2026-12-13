package hu.jozsi.phone.search

/** One letter section of the alphabetical contact list. */
data class AlphaSection(val label: String, val start: Int, val count: Int)

/**
 * Letter buckets for the A-Z rail of the contact list.
 *
 * Accented letters go under their base letter (Á -> A, Ö/Ő -> O, Ü/Ű -> U). Hungarian digraphs
 * (CS, GY, LY, NY, SZ, TY, ZS) get their own entry only when the list's sort order (the collator
 * that sorted it) keeps them in one contiguous block after the base letter; otherwise they fold into
 * the base letter. Names starting with a digit or symbol go under "#". This keeps the rail and the
 * list order consistent whatever the collator on the device does.
 */
object AlphaIndex {
    val DIGRAPHS = listOf("CS", "GY", "LY", "NY", "SZ", "TY", "ZS")

    /** Bucket label of a name; [digraphs] = the digraphs allowed as own entries. */
    fun label(name: String, digraphs: Collection<String> = DIGRAPHS): String {
        val folded = TextFold.fold(name.trim()).uppercase()
        val first = folded.firstOrNull() ?: return "#"
        if (!first.isLetter()) return "#"
        val two = folded.take(2)
        if (two.length == 2 && two in digraphs) return two
        return first.toString()
    }

    /** Sections for an already sorted list of names. */
    fun build(sortedNames: List<String>): List<AlphaSection> {
        // 1) decide which digraphs form contiguous blocks in this order
        val allowed = DIGRAPHS.filter { d -> contiguous(sortedNames.map { label(it, listOf(d)) }, d) }.toSet()
        // and the digraph block must come after every plain base-letter name (C ... CS, as a letter of
        // its own); English-like orders put "Csaba" before "Cukor", which would make CS precede C
        val ok = allowed.filter { d ->
            val labels = sortedNames.map { label(it, listOf(d)) }
            val base = d.substring(0, 1)
            labels.lastIndexOf(base) < labels.indexOf(d).let { if (it < 0) Int.MAX_VALUE else it }
        }.toSet()
        // 2) runs of equal labels
        val labels = sortedNames.map { label(it, ok) }
        val out = ArrayList<AlphaSection>()
        var i = 0
        while (i < labels.size) {
            var j = i
            while (j + 1 < labels.size && labels[j + 1] == labels[i]) j++
            out += AlphaSection(labels[i], i, j - i + 1)
            i = j + 1
        }
        return out
    }

    /** Rail entries: distinct labels in list order (first occurrence). */
    fun railLabels(sections: List<AlphaSection>): List<String> = sections.map { it.label }.distinct()

    private fun contiguous(labels: List<String>, target: String): Boolean {
        var seen = false
        var ended = false
        for (l in labels) {
            if (l == target) {
                if (ended) return false
                seen = true
            } else if (seen) ended = true
        }
        return true
    }
}

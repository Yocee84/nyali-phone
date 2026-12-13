package hu.jozsi.phone.search

/** A calendar event instance as read from CalendarContract.Instances. */
data class EventInfo(
    val eventId: Long,
    val title: String,
    val description: String?,
    val beginMillis: Long,
    val attendeeEmails: List<String> = emptyList(),
)

/** Pure rules deciding which calendar events belong to a caller. */
object CallerContextMatcher {
    const val DAY = 24L * 60 * 60 * 1000
    const val LAST_WINDOW_DAYS = 90L
    const val NEXT_WINDOW_DAYS = 60L

    /**
     * An event is related when one of its attendees has one of the contact's emails, or when its
     * title or description contains the contact's family name as a whole word (accent-insensitive).
     * Family names shorter than 3 letters are ignored for text matching (too noisy).
     */
    fun related(e: EventInfo, contactEmails: List<String>, familyName: String?): Boolean {
        val mails = contactEmails.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        if (e.attendeeEmails.any { it.trim().lowercase() in mails }) return true
        val fam = TextFold.words(familyName)
        if (fam.isEmpty() || fam.joinToString("").length < 3) return false
        val textWords = TextFold.words(e.title) + TextFold.words(e.description)
        // every word of a multi-word family name must appear ("Kovács-Nagy" -> kovacs, nagy)
        return fam.all { it in textWords }
    }

    /** Last related event within 90 days before [now], next one within 60 days after. */
    fun lastAndNext(
        events: List<EventInfo>,
        contactEmails: List<String>,
        familyName: String?,
        now: Long,
    ): Pair<EventInfo?, EventInfo?> {
        val rel = events.filter { related(it, contactEmails, familyName) }
        val last = rel.filter { it.beginMillis < now && it.beginMillis >= now - LAST_WINDOW_DAYS * DAY }
            .maxByOrNull { it.beginMillis }
        val next = rel.filter { it.beginMillis >= now && it.beginMillis <= now + NEXT_WINDOW_DAYS * DAY }
            .minByOrNull { it.beginMillis }
        return last to next
    }

    /** First [max] characters of an SMS body, single line. */
    fun smsPreview(body: String, max: Int = 120): String {
        val one = body.replace(Regex("\\s+"), " ").trim()
        return if (one.length <= max) one else one.take(max).trimEnd() + "…"
    }
}

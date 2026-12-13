package hu.jozsi.phone.search

/** A calendar event instance as read from CalendarContract.Instances. */
data class EventInfo(
    val eventId: Long,
    val title: String,
    val description: String?,
    val beginMillis: Long,
    val attendeeEmails: List<String> = emptyList(),
    val location: String? = null,
)

/** Why an event belongs to the caller; declared strongest first. */
enum class EventMatchReason { NUMBER, EMAIL, NAME }

data class EventMatch(val event: EventInfo, val reason: EventMatchReason)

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

    /** True when the caller's number appears in the event's title, description or location. */
    fun mentionsNumber(e: EventInfo, callerNumber: String?): Boolean =
        !callerNumber.isNullOrBlank() && (
            PhoneNumbers.mentionedIn(e.title, callerNumber) ||
                PhoneNumbers.mentionedIn(e.description, callerNumber) ||
                PhoneNumbers.mentionedIn(e.location, callerNumber)
            )

    /** Strongest reason this event belongs to the caller, or null. Number beats email beats name. */
    fun reason(e: EventInfo, contactEmails: List<String>, familyName: String?, callerNumber: String?): EventMatchReason? {
        if (mentionsNumber(e, callerNumber)) return EventMatchReason.NUMBER
        val mails = contactEmails.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        if (e.attendeeEmails.any { it.trim().lowercase() in mails }) return EventMatchReason.EMAIL
        if (related(e, emptyList(), familyName)) return EventMatchReason.NAME
        return null
    }

    /**
     * Last related event within 90 days before [now], next one within 60 days after.
     * Related = number in title/description/location (works for unknown callers too), attendee email,
     * or family name. Each event is kept once with its strongest reason; the closest in time wins,
     * and at equal start time a number match wins.
     */
    fun lastAndNext(
        events: List<EventInfo>,
        contactEmails: List<String>,
        familyName: String?,
        now: Long,
        callerNumber: String? = null,
    ): Pair<EventMatch?, EventMatch?> {
        val rel = events
            .mapNotNull { e -> reason(e, contactEmails, familyName, callerNumber)?.let { EventMatch(e, it) } }
            .distinctBy { it.event.eventId to it.event.beginMillis }
        val last = rel.filter { it.event.beginMillis < now && it.event.beginMillis >= now - LAST_WINDOW_DAYS * DAY }
            .minWithOrNull(compareByDescending<EventMatch> { it.event.beginMillis }.thenBy { it.reason.ordinal })
        val next = rel.filter { it.event.beginMillis >= now && it.event.beginMillis <= now + NEXT_WINDOW_DAYS * DAY }
            .minWithOrNull(compareBy<EventMatch> { it.event.beginMillis }.thenBy { it.reason.ordinal })
        return last to next
    }

    /** First [max] characters of an SMS body, single line. */
    fun smsPreview(body: String, max: Int = 120): String {
        val one = body.replace(Regex("\\s+"), " ").trim()
        return if (one.length <= max) one else one.take(max).trimEnd() + "…"
    }
}

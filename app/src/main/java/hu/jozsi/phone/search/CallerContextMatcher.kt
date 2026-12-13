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
     * title or description contains EVERY word of the contact's name (accent-insensitive).
     *
     * [name] is the full display name. Hungarian names are written family-first, and Android's
     * name parser often stores the given name as the family name ("Tóthné Teréz" -> family
     * "Teréz"), so a single name word would match every other Teréz. Requiring all words
     * avoids that. A married-name word "Tóthné" also matches a plain "Tóth" in the text.
     * Names shorter than 3 letters in total are ignored for text matching (too noisy).
     *
     * When the event text contains phone numbers but none of them is the caller's, the event is
     * about someone else and a name match is not accepted.
     */
    fun related(e: EventInfo, contactEmails: List<String>, name: String?, callerNumber: String? = null): Boolean {
        val mails = contactEmails.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        if (e.attendeeEmails.any { it.trim().lowercase() in mails }) return true
        val nameWords = TextFold.words(name)
        if (nameWords.isEmpty() || nameWords.joinToString("").length < 3) return false
        if (!callerNumber.isNullOrBlank() && mentionsOtherNumberOnly(e, callerNumber)) return false
        val textWords = (TextFold.words(e.title) + TextFold.words(e.description)).toSet()
        return nameWords.all { w -> w in textWords || (w.endsWith("ne") && w.length > 4 && w.dropLast(2) in textWords) }
    }

    /** True when the event text names at least one phone number and none of them is the caller's. */
    fun mentionsOtherNumberOnly(e: EventInfo, callerNumber: String): Boolean {
        val found = listOf(e.title, e.description, e.location).flatMap { PhoneNumbers.extractAll(it) }
        return found.isNotEmpty() && !mentionsNumber(e, callerNumber)
    }

    /** True when the caller's number appears in the event's title, description or location. */
    fun mentionsNumber(e: EventInfo, callerNumber: String?): Boolean =
        !callerNumber.isNullOrBlank() && (
            PhoneNumbers.mentionedIn(e.title, callerNumber) ||
                PhoneNumbers.mentionedIn(e.description, callerNumber) ||
                PhoneNumbers.mentionedIn(e.location, callerNumber)
            )

    /** Strongest reason this event belongs to the caller, or null. Number beats email beats name. */
    fun reason(e: EventInfo, contactEmails: List<String>, name: String?, callerNumber: String?): EventMatchReason? {
        if (mentionsNumber(e, callerNumber)) return EventMatchReason.NUMBER
        val mails = contactEmails.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        if (e.attendeeEmails.any { it.trim().lowercase() in mails }) return EventMatchReason.EMAIL
        if (related(e, emptyList(), name, callerNumber)) return EventMatchReason.NAME
        return null
    }

    /**
     * Last related event within 90 days before [now], next one within 60 days after.
     * Related = number in title/description/location (works for unknown callers too), attendee email,
     * or full name. Each event is kept once with its strongest reason; the closest in time wins,
     * and at equal start time a number match wins.
     */
    fun lastAndNext(
        events: List<EventInfo>,
        contactEmails: List<String>,
        name: String?,
        now: Long,
        callerNumber: String? = null,
    ): Pair<EventMatch?, EventMatch?> {
        val rel = events
            .mapNotNull { e -> reason(e, contactEmails, name, callerNumber)?.let { EventMatch(e, it) } }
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

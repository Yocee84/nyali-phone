package hu.jozsi.phone.data

import android.Manifest
import android.content.Context
import android.provider.CalendarContract
import android.provider.Telephony
import android.util.Log
import hu.jozsi.phone.search.CallerContextMatcher
import hu.jozsi.phone.search.EventInfo
import hu.jozsi.phone.search.EventMatch
import hu.jozsi.phone.search.PhoneNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SmsInfo(val date: Long, val preview: String, val incoming: Boolean)

/** Everything the call screen shows about the other party. Null fields = unknown / not permitted. */
data class CallerContext(
    val number: String,
    val name: String? = null,
    val contactId: Long? = null,
    val organization: String? = null,
    val known: Boolean = false,
    val lastEvent: EventMatch? = null,
    val nextEvent: EventMatch? = null,
    val lastSms: SmsInfo? = null,
    val insights: List<String> = emptyList(),
    /** Hungarian hints for features that are off because a permission is missing. */
    val hints: List<String> = emptyList(),
)

class CallerContextLoader(
    private val ctx: Context,
    private val insightProvider: CallerInsightProvider = NoopCallerInsightProvider,
) {
    private val contacts = ContactsRepository(ctx)

    /** Fast part: name + company (one or two small queries). */
    suspend fun loadBasic(number: String): CallerContext = withContext(Dispatchers.IO) {
        val hints = mutableListOf<String>()
        if (!Perms.has(ctx, Manifest.permission.READ_CONTACTS)) hints += "Névjegy-engedély nélkül a hívó neve nem látszik."
        val hit = contacts.lookup(number)
        val det = hit?.let { contacts.details(it.contactId) }
        CallerContext(
            number = number,
            name = hit?.name,
            contactId = hit?.contactId,
            organization = det?.organization,
            known = hit != null,
            hints = hints,
        )
    }

    /** Slow part: calendar, SMS and external insights. */
    suspend fun loadFull(number: String): CallerContext = withContext(Dispatchers.IO) {
        val basic = loadBasic(number)
        val hints = basic.hints.toMutableList()
        val det = contacts.lookup(number)?.let { contacts.details(it.contactId) }

        var last: EventMatch? = null
        var next: EventMatch? = null
        if (Perms.has(ctx, Manifest.permission.READ_CALENDAR)) {
            // Runs for unknown callers too: the number itself may be written in an event.
            if (det != null || PhoneNumbers.normalize(number).length >= 8) {
                val now = System.currentTimeMillis()
                val emails = det?.emails ?: emptyList()
                val events = readEvents(now, emails)
                val pair = CallerContextMatcher.lastAndNext(events, emails, det?.familyName, now, number)
                last = pair.first; next = pair.second
            }
        } else hints += "Naptár-engedély nélkül nincs esemény."

        val sms = if (Perms.has(ctx, Manifest.permission.READ_SMS)) lastSms(number) else {
            hints += "SMS-engedély nélkül nincs utolsó SMS."
            null
        }

        val insights = try {
            insightProvider.insightsFor(number, basic.name)
        } catch (e: Exception) {
            Log.w(TAG, "insight provider failed", e); emptyList()
        }

        basic.copy(lastEvent = last, nextEvent = next, lastSms = sms, insights = insights, hints = hints)
    }

    private fun readEvents(now: Long, emails: List<String>): List<EventInfo> {
        val day = CallerContextMatcher.DAY
        val begin = now - CallerContextMatcher.LAST_WINDOW_DAYS * day
        val end = now + CallerContextMatcher.NEXT_WINDOW_DAYS * day
        val cr = ctx.contentResolver

        // event ids where one of the contact's emails is an attendee
        val attendeeOf = HashMap<Long, MutableList<String>>()
        val mails = emails.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
        if (mails.isNotEmpty()) try {
            val sel = mails.joinToString(" OR ") { "LOWER(${CalendarContract.Attendees.ATTENDEE_EMAIL})=?" }
            cr.query(
                CalendarContract.Attendees.CONTENT_URI,
                arrayOf(CalendarContract.Attendees.EVENT_ID, CalendarContract.Attendees.ATTENDEE_EMAIL),
                sel, mails.toTypedArray(), null,
            )?.use { c ->
                while (c.moveToNext()) attendeeOf.getOrPut(c.getLong(0)) { mutableListOf() } += (c.getString(1) ?: "")
            }
        } catch (e: Exception) {
            Log.w(TAG, "attendee query failed", e)
        }

        val out = ArrayList<EventInfo>()
        try {
            CalendarContract.Instances.query(
                cr,
                arrayOf(
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.DESCRIPTION,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.EVENT_LOCATION,
                ),
                begin, end,
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    out += EventInfo(
                        id, c.getString(1) ?: "", c.getString(2), c.getLong(3),
                        attendeeOf[id] ?: emptyList(), c.getString(4),
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "instances query failed", e)
        }
        return out
    }

    private fun lastSms(number: String): SmsInfo? {
        val norm = PhoneNumbers.normalize(number)
        if (norm.length < 3) return null
        val tail = norm.takeLast(7)
        return try {
            ctx.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE),
                "${Telephony.Sms.ADDRESS} LIKE ?", arrayOf("%$tail"),
                "${Telephony.Sms.DATE} DESC",
            )?.use { c ->
                var found: SmsInfo? = null
                var scanned = 0
                while (found == null && c.moveToNext() && scanned++ < 500) {
                    val addr = c.getString(0) ?: continue
                    if (!PhoneNumbers.same(addr, number)) continue
                    found = SmsInfo(
                        date = c.getLong(2),
                        preview = CallerContextMatcher.smsPreview(c.getString(1) ?: ""),
                        incoming = c.getInt(3) == Telephony.Sms.MESSAGE_TYPE_INBOX,
                    )
                }
                found
            }
        } catch (e: Exception) {
            Log.w(TAG, "sms query failed", e)
            null
        }
    }

    companion object { private const val TAG = "NyaliCallerCtx" }
}

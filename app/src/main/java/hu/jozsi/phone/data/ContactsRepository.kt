package hu.jozsi.phone.data

import android.Manifest
import android.content.Context
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds
import android.util.Log
import hu.jozsi.phone.search.PhoneNumbers
import hu.jozsi.phone.search.SearchContact

/** Reads contacts (names, numbers, org, note, email, starred) and call-log frequencies. */
class ContactsRepository(private val ctx: Context) {

    fun loadAll(): List<SearchContact> {
        if (!Perms.has(ctx, Manifest.permission.READ_CONTACTS)) return emptyList()
        data class B(
            var name: String = "", var given: String? = null, var family: String? = null,
            var org: String? = null, var note: String? = null, var starred: Boolean = false, var lookup: String? = null,
            val numbers: MutableList<String> = mutableListOf(), val emails: MutableList<String> = mutableListOf(),
        )
        val map = HashMap<Long, B>()
        try {
            ctx.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.CONTACT_ID,
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.Data.DISPLAY_NAME_PRIMARY,
                    ContactsContract.Data.STARRED,
                    ContactsContract.Data.DATA1,
                    ContactsContract.Data.DATA2,
                    ContactsContract.Data.DATA3,
                    ContactsContract.Data.LOOKUP_KEY,
                ),
                "${ContactsContract.Data.MIMETYPE} IN (?,?,?,?,?)",
                arrayOf(
                    CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
                    CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
                    CommonDataKinds.Organization.CONTENT_ITEM_TYPE,
                    CommonDataKinds.Note.CONTENT_ITEM_TYPE,
                    CommonDataKinds.Email.CONTENT_ITEM_TYPE,
                ),
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val b = map.getOrPut(id) { B() }
                    c.getString(2)?.let { if (b.name.isEmpty()) b.name = it }
                    if (c.getInt(3) == 1) b.starred = true
                    if (b.lookup == null) b.lookup = c.getString(7)
                    val d1 = c.getString(4)
                    when (c.getString(1)) {
                        CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> {
                            b.given = c.getString(5)   // GIVEN_NAME = DATA2
                            b.family = c.getString(6)  // FAMILY_NAME = DATA3
                        }
                        CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> if (!d1.isNullOrBlank() &&
                            b.numbers.none { PhoneNumbers.same(it, d1) }) b.numbers += d1
                        CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> if (!d1.isNullOrBlank()) b.org = d1
                        CommonDataKinds.Note.CONTENT_ITEM_TYPE -> if (!d1.isNullOrBlank()) b.note = d1
                        CommonDataKinds.Email.CONTENT_ITEM_TYPE -> if (!d1.isNullOrBlank()) b.emails += d1
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "contacts query failed", e)
        }
        val freq = callCounts()
        return map.filter { it.value.name.isNotBlank() }.map { (id, b) ->
            SearchContact(
                id = id, displayName = b.name, givenName = b.given, familyName = b.family,
                organization = b.org, note = b.note, numbers = b.numbers, emails = b.emails,
                starred = b.starred,
                lookupKey = b.lookup,
                callCount = b.numbers.sumOf { freq[PhoneNumbers.normalize(it).takeLast(9)] ?: 0 },
            )
        }
    }

    /** Call-log entry count keyed by the last 9 digits of the normalized number. */
    private fun callCounts(): Map<String, Int> {
        if (!Perms.has(ctx, Manifest.permission.READ_CALL_LOG)) return emptyMap()
        val out = HashMap<String, Int>()
        try {
            ctx.contentResolver.query(
                CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.NUMBER), null, null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val n = c.getString(0) ?: continue
                    val k = PhoneNumbers.normalize(n).takeLast(9)
                    if (k.isNotEmpty()) out[k] = (out[k] ?: 0) + 1
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "call log count failed", e)
        }
        return out
    }

    data class Lookup(val contactId: Long, val name: String, val photoUri: String?)

    /** Contact for a phone number via PhoneLookup, or null. */
    fun lookup(number: String): Lookup? {
        if (number.isBlank() || !Perms.has(ctx, Manifest.permission.READ_CONTACTS)) return null
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            ctx.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.PhoneLookup._ID,
                    ContactsContract.PhoneLookup.DISPLAY_NAME,
                    ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI,
                ),
                null, null, null,
            )?.use { c -> if (c.moveToFirst()) Lookup(c.getLong(0), c.getString(1) ?: "", c.getString(2)) else null }
        } catch (e: Exception) {
            Log.w(TAG, "phone lookup failed", e)
            null
        }
    }

    /** Full details of a single contact (org, emails, family name...). */
    fun details(contactId: Long): SearchContact? =
        loadOne(contactId)

    private fun loadOne(contactId: Long): SearchContact? {
        if (!Perms.has(ctx, Manifest.permission.READ_CONTACTS)) return null
        var name = ""; var given: String? = null; var family: String? = null
        var org: String? = null; var note: String? = null; var starred = false
        val nums = mutableListOf<String>(); val mails = mutableListOf<String>()
        try {
            ctx.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.MIMETYPE, ContactsContract.Data.DISPLAY_NAME_PRIMARY,
                    ContactsContract.Data.STARRED, ContactsContract.Data.DATA1,
                    ContactsContract.Data.DATA2, ContactsContract.Data.DATA3,
                ),
                "${ContactsContract.Data.CONTACT_ID}=?", arrayOf(contactId.toString()), null,
            )?.use { c ->
                while (c.moveToNext()) {
                    c.getString(1)?.let { if (name.isEmpty()) name = it }
                    if (c.getInt(2) == 1) starred = true
                    val d1 = c.getString(3)
                    when (c.getString(0)) {
                        CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> { given = c.getString(4); family = c.getString(5) }
                        CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> if (!d1.isNullOrBlank()) nums += d1
                        CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> if (!d1.isNullOrBlank()) org = d1
                        CommonDataKinds.Note.CONTENT_ITEM_TYPE -> if (!d1.isNullOrBlank()) note = d1
                        CommonDataKinds.Email.CONTENT_ITEM_TYPE -> if (!d1.isNullOrBlank()) mails += d1
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "contact details failed", e)
            return null
        }
        if (name.isEmpty()) return null
        return SearchContact(contactId, name, given, family, org, note, nums, mails, starred)
    }

    companion object { private const val TAG = "NyaliContacts" }
}

package hu.jozsi.phone.data

import android.Manifest
import android.content.Context
import android.provider.CallLog
import android.util.Log
import hu.jozsi.phone.search.PhoneNumbers

data class RecentGroup(
    val number: String,
    val name: String?,
    val type: Int,          // CallLog.Calls.*_TYPE of the newest entry
    val date: Long,         // newest entry
    val count: Int,         // consecutive entries collapsed into this row
)

/** Reads the call log and groups consecutive calls with the same number (and same type family). */
class CallLogRepository(private val ctx: Context) {

    fun recent(limit: Int = 300): List<RecentGroup> {
        if (!Perms.has(ctx, Manifest.permission.READ_CALL_LOG)) return emptyList()
        val out = ArrayList<RecentGroup>()
        try {
            ctx.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE),
                null, null, "${CallLog.Calls.DATE} DESC",
            )?.use { c ->
                var rows = 0
                while (c.moveToNext() && rows < limit * 3) {
                    rows++
                    val num = c.getString(0) ?: ""
                    val name = c.getString(1)
                    val type = c.getInt(2)
                    val date = c.getLong(3)
                    val last = out.lastOrNull()
                    if (last != null && PhoneNumbers.same(last.number, num) && missed(last.type) == missed(type)) {
                        out[out.size - 1] = last.copy(count = last.count + 1)
                    } else {
                        if (out.size >= limit) break
                        out += RecentGroup(num, name?.takeIf { it.isNotBlank() }, type, date, 1)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("NyaliCallLog", "call log query failed", e)
        }
        return out
    }

    private fun missed(t: Int) = t == CallLog.Calls.MISSED_TYPE || t == CallLog.Calls.REJECTED_TYPE
}

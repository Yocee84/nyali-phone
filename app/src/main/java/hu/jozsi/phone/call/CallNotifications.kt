package hu.jozsi.phone.call

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.telecom.Call
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
import hu.jozsi.phone.R
import hu.jozsi.phone.data.ContactsRepository
import hu.jozsi.phone.data.Perms
import hu.jozsi.phone.data.PhotoLoader
import hu.jozsi.phone.search.PhoneNumbers

object CallNotifications {
    /** v2: channel settings cannot be changed after creation, so 0.2.0 uses a new id. */
    private const val CH_INCOMING = "incoming_calls_v2"
    private const val CH_INCOMING_OLD = "incoming_calls"
    private const val CH_ONGOING = "ongoing_calls"
    private const val ID = 4242
    private const val TAG = "NyaliNotif"

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH_INCOMING_OLD) != null) nm.deleteNotificationChannel(CH_INCOMING_OLD)
        nm.createNotificationChannel(
            NotificationChannel(CH_INCOMING, "Bejövő hívások", NotificationManager.IMPORTANCE_HIGH).apply {
                // Telecom plays the ringtone; the notification itself stays silent
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setBypassDnd(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ONGOING, "Folyamatban lévő hívás", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
    }

    private fun canPost(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || Perms.has(ctx, Manifest.permission.POST_NOTIFICATIONS)

    /** True when the system lets us show the incoming call full screen (Android 14+ can revoke it). */
    fun canUseFullScreen(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 34 || ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    private fun pi(ctx: Context, code: Int, intent: Intent, activity: Boolean): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (activity) PendingIntent.getActivity(ctx, code, intent, flags)
        else PendingIntent.getBroadcast(ctx, code, intent, flags)
    }

    fun showIncoming(ctx: Context, number: String) {
        post(ctx, buildIncoming(ctx, number, PhoneNumbers.format(number).ifBlank { "Ismeretlen szám" }, null))
        // fill in the contact name and photo off the main thread, then refresh if still ringing
        Thread {
            val hit = ContactsRepository(ctx).lookup(number)
            if (hit != null && CallManager.primary()?.state == Call.STATE_RINGING) {
                val photo = PhotoLoader.loadBlocking(ctx, hit.contactId, hi = false)
                post(ctx, buildIncoming(ctx, number, hit.name, photo))
            }
        }.start()
    }

    private fun buildIncoming(ctx: Context, number: String, title: String, photo: Bitmap?): android.app.Notification {
        val full = pi(ctx, 1, CallActivity.intent(ctx), activity = true)
        val answer = pi(ctx, 2, CallActivity.intent(ctx).setAction(CallActivity.ACTION_ANSWER), activity = true)
        val decline = pi(ctx, 3, Intent(ctx, CallActionReceiver::class.java).setAction(CallActionReceiver.ACTION_DECLINE), activity = false)
        val text = "Bejövő hívás" + if (title != number && number.isNotBlank()) " · ${PhoneNumbers.format(number)}" else ""

        if (Build.VERSION.SDK_INT >= 31) {
            val person = android.app.Person.Builder().setName(title).setImportant(true)
                .apply { photo?.let { setIcon(Icon.createWithBitmap(it)) } }
                .build()
            return android.app.Notification.Builder(ctx, CH_INCOMING)
                .setSmallIcon(R.drawable.ic_call)
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(android.app.Notification.CATEGORY_CALL)
                .setVisibility(android.app.Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setContentIntent(full)
                .setFullScreenIntent(full, true)
                .setStyle(android.app.Notification.CallStyle.forIncomingCall(person, decline, answer))
                .build()
        }

        val person = Person.Builder().setName(title).setImportant(true)
            .apply { photo?.let { setIcon(IconCompat.createWithBitmap(it)) } }
            .build()
        return NotificationCompat.Builder(ctx, CH_INCOMING)
            .setSmallIcon(R.drawable.ic_call)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(full)
            .setFullScreenIntent(full, true)
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(person, decline, answer))
            .build()
    }

    fun showOngoing(ctx: Context, number: String, state: Int) {
        val open = pi(ctx, 4, CallActivity.intent(ctx), activity = true)
        val hang = pi(ctx, 5, Intent(ctx, CallActionReceiver::class.java).setAction(CallActionReceiver.ACTION_HANGUP), activity = false)
        val status = when (state) {
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "Hívás..."
            Call.STATE_HOLDING -> "Tartásban"
            else -> "Folyamatban lévő hívás"
        }
        val n = NotificationCompat.Builder(ctx, CH_ONGOING)
            .setSmallIcon(R.drawable.ic_call)
            .setContentTitle(PhoneNumbers.format(number).ifBlank { "Hívás" })
            .setContentText(status)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setUsesChronometer(state == Call.STATE_ACTIVE)
            .setContentIntent(open)
            .addAction(0, "Bontás", hang)
            .build()
        post(ctx, n)
    }

    @Suppress("MissingPermission")
    private fun post(ctx: Context, n: android.app.Notification) {
        if (!canPost(ctx)) return
        try {
            NotificationManagerCompat.from(ctx).notify(ID, n)
        } catch (e: Exception) {
            Log.w(TAG, "notify failed", e)
        }
    }

    fun cancel(ctx: Context) {
        NotificationManagerCompat.from(ctx).cancel(ID)
    }
}

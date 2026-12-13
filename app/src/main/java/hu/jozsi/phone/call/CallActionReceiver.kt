package hu.jozsi.phone.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Notification buttons: decline an incoming call or hang up the current one. */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_DECLINE -> CallManager.reject()
            ACTION_HANGUP -> CallManager.hangup()
        }
    }

    companion object {
        const val ACTION_DECLINE = "hu.jozsi.phone.DECLINE"
        const val ACTION_HANGUP = "hu.jozsi.phone.HANGUP"
    }
}

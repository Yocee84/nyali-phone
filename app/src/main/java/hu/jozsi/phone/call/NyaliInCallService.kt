package hu.jozsi.phone.call

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.InCallService
import android.util.Log
import androidx.annotation.RequiresApi

/**
 * Bound by Telecom while this app holds the dialer role. Feeds CallManager and shows our call UI.
 * Ringing is played by Telecom itself (we do not declare IN_CALL_SERVICE_RINGING).
 */
class NyaliInCallService : InCallService() {

    private var lastNotifiedState = -1
    private var lastNotifiedCall: Call? = null

    override fun onCreate() {
        super.onCreate()
        CallManager.service = this
        CallNotifications.ensureChannels(this)
    }

    override fun onDestroy() {
        if (CallManager.service === this) CallManager.service = null
        CallNotifications.cancel(this)
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.add(call)
        // Start the call screen directly for incoming AND outgoing calls. For a ringing call the
        // full-screen-intent notification (posted via onCallsChanged) stays as the fallback in case
        // the OEM blocks the background activity start.
        try {
            startActivity(CallActivity.intent(this))
        } catch (e: Exception) {
            Log.w("NyaliInCall", "cannot start call screen", e)
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallManager.remove(call)
    }

    /** Called by CallManager on every state change: keeps the notification in sync. */
    fun onCallsChanged() {
        val p = CallManager.primary()
        if (p == null) {
            CallNotifications.cancel(this)
            lastNotifiedCall = null; lastNotifiedState = -1
            return
        }
        if (p.call === lastNotifiedCall && p.state == lastNotifiedState) return
        lastNotifiedCall = p.call; lastNotifiedState = p.state
        if (p.state == Call.STATE_RINGING) CallNotifications.showIncoming(this, p.number)
        else CallNotifications.showOngoing(this, p.number, p.state)
    }

    @Deprecated("Deprecated in API 34")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        @Suppress("DEPRECATION")
        super.onCallAudioStateChanged(audioState)
        audioState ?: return
        CallManager.setMutedState(audioState.isMuted)
        CallManager.setSpeakerState(audioState.route == CallAudioState.ROUTE_SPEAKER)
    }

    @RequiresApi(34)
    override fun onMuteStateChanged(isMuted: Boolean) {
        super.onMuteStateChanged(isMuted)
        CallManager.setMutedState(isMuted)
    }

    @RequiresApi(34)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        CallManager.setSpeakerState(callEndpoint.endpointType == CallEndpoint.TYPE_SPEAKER)
    }

    @RequiresApi(34)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: MutableList<CallEndpoint>) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        CallManager.availableEndpoints = availableEndpoints.toList()
    }
}

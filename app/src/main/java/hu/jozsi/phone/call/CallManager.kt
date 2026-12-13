package hu.jozsi.phone.call

import android.os.Build
import android.os.OutcomeReceiver
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.VideoProfile
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors

/** Snapshot of one call for the UI. */
data class CallInfo(
    val call: Call,
    val number: String,
    val state: Int,
    val connectTimeMillis: Long,
    val conference: Boolean,
)

/** Process-wide call state shared by the InCallService, the call screen and notifications. */
object CallManager {
    private const val TAG = "NyaliCalls"

    private val _calls = MutableStateFlow<List<CallInfo>>(emptyList())
    val calls: StateFlow<List<CallInfo>> = _calls

    private val _muted = MutableStateFlow(false)
    val muted: StateFlow<Boolean> = _muted

    private val _speaker = MutableStateFlow(false)
    val speaker: StateFlow<Boolean> = _speaker

    @Volatile var service: NyaliInCallService? = null
    @Volatile var availableEndpoints: List<CallEndpoint> = emptyList()

    private val raw = mutableListOf<Call>()

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) { publish() }
        override fun onDetailsChanged(call: Call, details: Call.Details) { publish() }
    }

    @Suppress("DEPRECATION")
    fun stateOf(call: Call): Int =
        if (Build.VERSION.SDK_INT >= 31) call.details.state else call.state

    fun numberOf(call: Call): String =
        call.details?.handle?.schemeSpecificPart
            ?: call.details?.gatewayInfo?.originalAddress?.schemeSpecificPart
            ?: ""

    @Synchronized fun add(call: Call) {
        if (call !in raw) {
            raw += call
            call.registerCallback(callback)
        }
        publish()
    }

    @Synchronized fun remove(call: Call) {
        call.unregisterCallback(callback)
        raw -= call
        publish()
    }

    @Synchronized private fun publish() {
        _calls.value = raw.map {
            CallInfo(
                call = it,
                number = numberOf(it),
                state = stateOf(it),
                connectTimeMillis = it.details?.connectTimeMillis ?: 0L,
                conference = it.details?.hasProperty(Call.Details.PROPERTY_CONFERENCE) == true,
            )
        }
        service?.onCallsChanged()
    }

    /** The call the screen should focus on: ringing first, then active/dialing, then held. */
    fun primary(list: List<CallInfo> = _calls.value): CallInfo? {
        val live = list.filter { it.state != Call.STATE_DISCONNECTED }
        return live.firstOrNull { it.state == Call.STATE_RINGING }
            ?: live.firstOrNull {
                it.state == Call.STATE_ACTIVE || it.state == Call.STATE_DIALING ||
                    it.state == Call.STATE_CONNECTING || it.state == Call.STATE_PULLING_CALL
            }
            ?: live.firstOrNull()
    }

    fun answer() { primaryRinging()?.answer(VideoProfile.STATE_AUDIO_ONLY) }

    fun reject() { primaryRinging()?.reject(false, null) }

    fun hangup() {
        val p = primary() ?: return
        if (p.state == Call.STATE_RINGING) p.call.reject(false, null) else p.call.disconnect()
    }

    private fun primaryRinging(): Call? = _calls.value.firstOrNull { it.state == Call.STATE_RINGING }?.call

    fun dtmfDown(c: Char) { primary()?.call?.playDtmfTone(c) }
    fun dtmfUp() { primary()?.call?.stopDtmfTone() }

    fun toggleMute() { service?.setMuted(!_muted.value) }

    @Suppress("DEPRECATION")
    fun toggleSpeaker() {
        val svc = service ?: return
        val wantSpeaker = !_speaker.value
        if (Build.VERSION.SDK_INT >= 34 && availableEndpoints.isNotEmpty()) {
            val target = if (wantSpeaker) {
                availableEndpoints.firstOrNull { it.endpointType == CallEndpoint.TYPE_SPEAKER }
            } else {
                availableEndpoints.firstOrNull { it.endpointType == CallEndpoint.TYPE_BLUETOOTH }
                    ?: availableEndpoints.firstOrNull { it.endpointType == CallEndpoint.TYPE_WIRED_HEADSET }
                    ?: availableEndpoints.firstOrNull { it.endpointType == CallEndpoint.TYPE_EARPIECE }
            }
            if (target != null) {
                svc.requestCallEndpointChange(target, Executors.newSingleThreadExecutor(),
                    object : OutcomeReceiver<Void, CallEndpointException> {
                        override fun onResult(result: Void?) {}
                        override fun onError(error: CallEndpointException) { Log.w(TAG, "endpoint change failed", error) }
                    })
                return
            }
        }
        svc.setAudioRoute(if (wantSpeaker) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE)
    }

    internal fun setMutedState(m: Boolean) { _muted.value = m }
    internal fun setSpeakerState(s: Boolean) { _speaker.value = s }
}

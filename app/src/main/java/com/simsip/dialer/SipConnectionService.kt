package com.simsip.dialer

import android.telecom.CallAudioState
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.DisconnectCause
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager

/**
 * ডায়ালারের কল-অ্যাকাউন্ট পিকার থেকে "SIP" বেছে নিলে সিস্টেম এই সার্ভিস ডাকে,
 * আর কলটা Linphone দিয়ে SIP সার্ভারে যায়। শুধু বের হওয়া কল।
 */
class SipConnectionService : ConnectionService() {

    override fun onCreateOutgoingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ): Connection {
        return try {
            create(request)
        } catch (e: Throwable) {
            // কোনো কারণে ব্যর্থ হলে অ্যাপ ক্র্যাশ না করে কলটা ব্যর্থ দেখাবে
            SipManager.telecomConn = null
            try {
                SipManager.hangup()
            } catch (e2: Throwable) {
                // ignore
            }
            Connection.createFailedConnection(
                DisconnectCause(DisconnectCause.ERROR, "SIP কল শুরু করা যায়নি")
            )
        }
    }

    private fun create(request: ConnectionRequest?): Connection {
        val addr = request?.address
        val num = CallActions.clean(addr?.schemeSpecificPart ?: "")
        if (num.isEmpty()) {
            return Connection.createFailedConnection(DisconnectCause(DisconnectCause.ERROR))
        }
        if (SipManager.isActive) {
            return Connection.createFailedConnection(DisconnectCause(DisconnectCause.BUSY))
        }
        val conn = SipConnection()
        conn.setAddress(addr, TelecomManager.PRESENTATION_ALLOWED)
        conn.setDialing()
        SipManager.telecomConn = conn
        OverlayBump.show(this)
        try {
            startActivity(
                android.content.Intent(this, ForegroundBumpActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION)
            )
        } catch (e: Exception) {
            // ব্যাকগ্রাউন্ড থেকে অ্যাক্টিভিটি খুলতে না দিলে নিচের সার্ভিস-চেষ্টাই ভরসা
        }
        if (!CallActions.startSip(applicationContext, num)) {
            SipManager.telecomConn = null
            return Connection.createFailedConnection(
                DisconnectCause(DisconnectCause.ERROR, "SIP অ্যাকাউন্ট বা মাইক্রোফোনের অনুমতি নেই")
            )
        }
        // অ্যাপ "দৃশ্যমান" ধরা পড়ার পর মাইক-সার্ভিস আবার চেষ্টা (কল চালু থাকলে)
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        for (d in longArrayOf(400, 1500)) {
            h.postDelayed({ if (SipManager.isActive) SipCallService.start(applicationContext) }, d)
        }
        return conn
    }
}

class SipConnection : Connection() {
    init {
        setAudioModeIsVoip(true)
        setConnectionCapabilities(CAPABILITY_HOLD or CAPABILITY_SUPPORT_HOLD or CAPABILITY_MUTE)
    }

    /** SipManager কল শেষ হলে এটা ডাকে। */
    fun finish(code: Int) {
        setDisconnected(DisconnectCause(code))
        destroy()
    }

    override fun onDisconnect() {
        SipManager.hangup()
    }

    override fun onAbort() {
        SipManager.hangup()
    }

    override fun onHold() {
        SipManager.setHold(true)
        setOnHold()
    }

    override fun onUnhold() {
        SipManager.setHold(false)
        setActive()
    }

    override fun onPlayDtmfTone(c: Char) {
        SipManager.sendDtmf(c)
    }

    override fun onStopDtmfTone() {}

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onCallAudioStateChanged(state: CallAudioState?) {
        if (state == null) return
        SipManager.setMuted(state.isMuted)
        SipManager.setSpeaker(state.route == CallAudioState.ROUTE_SPEAKER)
    }
}

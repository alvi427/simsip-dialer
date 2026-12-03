package com.simsip.dialer

import android.content.Intent
import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.VideoProfile
import android.view.View

/** সিস্টেম টেলিকমের মাধ্যমে আসা কলের ফুল স্ক্রিন ইন্টারফেস (অ্যাপ ডিফল্ট ডায়ালার হলে)। */
class CallActivity : BaseCallActivity() {

    private fun isSipCall(call: Call?): Boolean =
        call?.details?.accountHandle?.componentName?.className == SipConnectionService::class.java.name

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        btnAnswer.setOnClickListener {
            CallHolder.current()?.answer(VideoProfile.STATE_AUDIO_ONLY)
        }
        btnEnd.setOnClickListener {
            CallHolder.current()?.let {
                if (it.state == Call.STATE_RINGING) it.reject(false, null) else it.disconnect()
            }
        }
        ctlMute.setOnClickListener {
            CallService.instance?.let { s -> s.setMuted(!s.callAudioState.isMuted) }
        }
        ctlSpeaker.setOnClickListener {
            CallService.instance?.let { s ->
                val spk = s.callAudioState.route == CallAudioState.ROUTE_SPEAKER
                s.setAudioRoute(if (spk) CallAudioState.ROUTE_EARPIECE else CallAudioState.ROUTE_SPEAKER)
                if (spk) AudioBoost.off(this) else AudioBoost.on(this)
            }
        }
        // রেকর্ড শুধু SIP কলে। সিম কলে বাটন লুকানো থাকে।
        ctlRecord.setOnClickListener {
            if (isSipCall(CallHolder.current())) {
                SipManager.toggleRecord()
                render()
            }
        }
        ctlHold.setOnClickListener {
            CallHolder.current()?.let { if (it.state == Call.STATE_HOLDING) it.unhold() else it.hold() }
        }
        ctlAdd.setOnClickListener {
            startActivity(Intent(this, DialerActivity::class.java))
        }
    }

    override fun onStart() {
        super.onStart()
        CallHolder.listener = { render() }
    }

    override fun onStop() {
        CallHolder.listener = null
        super.onStop()
    }

    override fun onDtmf(c: Char) {
        CallHolder.current()?.let { call ->
            call.playDtmfTone(c)
            ui.postDelayed({ call.stopDtmfTone() }, 150)
        }
    }

    override fun render() {
        val call = CallHolder.current()
        if (call == null) {
            finish()
            return
        }
        showContact(call.details.handle?.schemeSpecificPart ?: "")
        if (tvName.text.isNullOrEmpty()) tvName.text = "অজানা নম্বর"
        val ringing = call.state == Call.STATE_RINGING
        tvState.text = when (call.state) {
            Call.STATE_RINGING -> "ইনকামিং কল"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "কল হচ্ছে…"
            Call.STATE_ACTIVE -> "কথা চলছে"
            Call.STATE_HOLDING -> "হোল্ডে"
            Call.STATE_DISCONNECTING -> "শেষ হচ্ছে…"
            else -> ""
        }
        val connectedAt = call.details.connectTimeMillis
        tvTimer.text =
            if (call.state == Call.STATE_ACTIVE && connectedAt > 0)
                fmtDuration(System.currentTimeMillis() - connectedAt)
            else ""
        btnAnswer.visibility = if (ringing) View.VISIBLE else View.GONE
        boxControls.visibility = if (ringing) View.GONE else View.VISIBLE
        val cs = CallService.instance?.callAudioState
        val muted = cs?.isMuted == true
        ctlMute.setEmoji(if (muted) "🔇" else "🎤")
        ctlMute.setOn(muted)
        ctlSpeaker.setOn(cs?.route == CallAudioState.ROUTE_SPEAKER)
        val sip = isSipCall(call)
        ctlRecord.visibility = if (sip) View.VISIBLE else View.INVISIBLE
        if (sip) ctlRecord.setOn(SipManager.isRecording())
        ctlHold.setOn(call.state == Call.STATE_HOLDING)
        updateKeypadState()
    }
}

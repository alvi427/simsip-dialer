package com.simsip.dialer

import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.Toast

/** SIP কলের ফুল স্ক্রিন ইন্টারফেস। */
class SipCallActivity : BaseCallActivity() {
    private var finishScheduled = false
    private val statusCb: (String) -> Unit = { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        btnAnswer.visibility = View.GONE
        ctlMute.setOnClickListener { SipManager.toggleMute() }
        ctlSpeaker.setOnClickListener { SipManager.toggleSpeaker() }
        ctlRecord.setOnClickListener { SipManager.toggleRecord() }
        ctlHold.setOnClickListener { SipManager.toggleHold() }
        ctlAdd.setOnClickListener {
            Toast.makeText(this, "SIP কলে অ্যাড কল সমর্থিত নয়", Toast.LENGTH_SHORT).show()
        }
        btnEnd.setOnClickListener { SipManager.hangup() }
    }

    override fun onStart() {
        super.onStart()
        SipManager.onStatus = statusCb
    }

    override fun onStop() {
        if (SipManager.onStatus === statusCb) SipManager.onStatus = null
        super.onStop()
    }

    override fun onDtmf(c: Char) = SipManager.sendDtmf(c)

    override fun render() {
        showContact(SipManager.currentNumber)
        tvState.text = SipManager.lastStatus
        tvTimer.text =
            if (SipManager.isActive && SipManager.connectedAt > 0)
                fmtDuration(SystemClock.elapsedRealtime() - SipManager.connectedAt)
            else ""
        val muted = SipManager.isMuted()
        ctlMute.setEmoji(if (muted) "🔇" else "🎤")
        ctlMute.setOn(muted)
        ctlSpeaker.setOn(SipManager.isSpeaker())
        ctlRecord.setOn(SipManager.isRecording())
        ctlHold.setOn(SipManager.isHeld())
        updateKeypadState()
        if (!SipManager.isActive && !finishScheduled) {
            finishScheduled = true
            ui.postDelayed({ finish() }, 1200)
        }
    }
}

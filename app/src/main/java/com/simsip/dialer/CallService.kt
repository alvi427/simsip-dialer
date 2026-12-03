package com.simsip.dialer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService

/** সিস্টেম শুধু কল চলার সময় এটাকে চালায়। কল না থাকলে এটা বন্ধ, ব্যাটারি খরচ নেই। */
class CallService : InCallService() {

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallHolder.add(call)
        if (call.state == Call.STATE_RINGING) {
            notifyIncoming()
            try {
                openUi()
            } catch (e: Exception) {
                // সরাসরি খোলা না গেলে ফুল-স্ক্রিন নোটিফিকেশন কাজ করবে
            }
        } else {
            openUi()
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallHolder.remove(call)
        getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
        if (CallHolder.current() == null) AudioBoost.off(this)
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        CallHolder.listener?.invoke()
    }

    private fun openUi() {
        startActivity(Intent(this, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun notifyIncoming() {
        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CHANNEL, "ইনকামিং কল", NotificationManager.IMPORTANCE_HIGH)
        ch.setSound(null, null)
        nm.createNotificationChannel(ch)
        val pi = PendingIntent.getActivity(
            this, 0,
            Intent(this, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle("ইনকামিং কল")
            .setCategory(Notification.CATEGORY_CALL)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .setOngoing(true)
            .build()
        nm.notify(NOTIF_ID, n)
    }

    companion object {
        private const val CHANNEL = "incoming_call"
        private const val NOTIF_ID = 2
        var instance: CallService? = null
    }
}

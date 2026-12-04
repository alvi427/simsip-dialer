package com.simsip.dialer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder

/** শুধু চলমান SIP কলের সময় চলে (মাইক্রোফোন ব্যাকগ্রাউন্ডে চালু রাখার জন্য)। কল শেষে বন্ধ হয়। */
class SipCallService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HANGUP) {
            SipManager.hangup()
            return START_NOT_STICKY
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "SIP কল", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val hang = PendingIntent.getService(
            this, 1, Intent(this, SipCallService::class.java).setAction(ACTION_HANGUP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle("SIP কল চলছে")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "কেটে দিন", hang).build())
            .setOngoing(true)
            .build()

        // মাইক-টাইপ আগে (এটা ছাড়া ব্যাকগ্রাউন্ডে মাইকে আওয়াজ আসে না)। ব্যর্থ হলে শেষে শুধু phoneCall।
        val types = listOf(
            "microphone+phoneCall" to (ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL),
            "microphone" to ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            "phoneCall" to ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
        )
        var started = false
        val errors = StringBuilder()
        for ((name, t) in types) {
            try {
                startForeground(1, n, t)
                CrashLog.note(
                    this, "fgs",
                    "চালু: $name" + if (errors.isNotEmpty()) " | আগে ব্যর্থ: $errors" else ""
                )
                started = true
                break
            } catch (e: Exception) {
                errors.append(name).append('=').append(e.javaClass.simpleName)
                    .append(':').append((e.message ?: "").take(90)).append(" ; ")
            }
        }
        if (!started) {
            CrashLog.note(this, "fgs", "ব্যর্থ: $errors")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL = "sip_call"
        const val ACTION_HANGUP = "com.simsip.dialer.HANGUP"

        fun start(ctx: Context) {
            try {
                ctx.startForegroundService(Intent(ctx, SipCallService::class.java))
            } catch (e: Exception) {
                // ব্যাকগ্রাউন্ড থেকে শুরু করতে না দিলে সার্ভিস ছাড়াই চলবে
            }
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, SipCallService::class.java))
        }
    }
}

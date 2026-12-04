package com.simsip.dialer

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * অন্য ডায়ালার থেকে SIP কল শুরু হলে অ্যাপ ব্যাকগ্রাউন্ডে থাকে, তাই অ্যান্ড্রয়েড মাইক-সার্ভিস চালু করতে দেয় না।
 * "অন্য অ্যাপের ওপর দেখানো" অনুমতি থাকলে এক পিক্সেলের স্বচ্ছ উইন্ডো কয়েক সেকেন্ড দেখিয়ে
 * অ্যাপকে "দৃশ্যমান" ধরানো হয়, সেই ফাঁকে মাইক-সার্ভিস চালু হয়।
 */
object OverlayBump {
    fun show(ctx: Context): Boolean {
        return try {
            if (!Settings.canDrawOverlays(ctx)) {
                CrashLog.note(ctx, "overlay", "অনুমতি নেই")
                return false
            }
            val wm = ctx.getSystemService(WindowManager::class.java)
            val v = View(ctx)
            val lp = WindowManager.LayoutParams(
                1, 1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            )
            lp.gravity = Gravity.TOP or Gravity.START
            wm.addView(v, lp)
            CrashLog.note(ctx, "overlay", "দেখানো হয়েছে")
            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    wm.removeView(v)
                } catch (e: Exception) {
                    // ignore
                }
            }, 3500)
            true
        } catch (e: Throwable) {
            CrashLog.note(ctx, "overlay", "ব্যর্থ: " + e.javaClass.simpleName)
            false
        }
    }
}

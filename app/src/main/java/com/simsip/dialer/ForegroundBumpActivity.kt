package com.simsip.dialer

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper

/**
 * স্বচ্ছ, প্রায় অদৃশ্য অ্যাক্টিভিটি। অন্য ডায়ালার থেকে SIP কল শুরু হলে অ্যাপ ব্যাকগ্রাউন্ডে থাকে,
 * আর তখন অ্যান্ড্রয়েড মাইক বন্ধ করে দেয়। এটা মুহূর্তের জন্য অ্যাপকে সামনে এনে মাইক-সার্ভিস চালু করে
 * ফেলে, তারপর নিজে বন্ধ হয়। সার্ভিস একবার চালু হয়ে গেলে কলের বাকি সময় মাইক খোলা থাকে।
 */
class ForegroundBumpActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.note(this, "bump", "চালু হয়েছে")
        SipCallService.start(this)
        Handler(Looper.getMainLooper()).postDelayed({ finish() }, 800)
    }
}

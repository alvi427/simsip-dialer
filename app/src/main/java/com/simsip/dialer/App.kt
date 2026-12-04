package com.simsip.dialer

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** অ্যাপ ক্র্যাশ করলে স্ট্যাক ট্রেস ফাইলে রাখে, যাতে সেটিংস থেকে দেখা ও পাঠানো যায়। */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                CrashLog.save(this, t, e)
            } catch (x: Throwable) {
                // রিপোর্ট লেখা ব্যর্থ হলেও আসল ক্র্যাশ চলতে দেব
            }
            prev?.uncaughtException(t, e)
        }
    }
}

object CrashLog {
    private fun file(ctx: Context) = File(ctx.filesDir, "crash.txt")

    fun save(ctx: Context, t: Thread, e: Throwable) {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val entry = buildString {
            append("=== ").append(ts).append(" ===\n")
            append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
            append(" | Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
            append("Thread: ").append(t.name).append('\n')
            append(Log.getStackTraceString(e)).append("\n\n")
        }
        val old = if (file(ctx).exists()) file(ctx).readText() else ""
        file(ctx).writeText((entry + old).take(30000))
    }

    fun read(ctx: Context): String? = file(ctx).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }

    fun clear(ctx: Context) {
        file(ctx).delete()
        ctx.getSharedPreferences("diag", Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** ছোট ডায়াগনস্টিক নোট (যেমন মাইক-সার্ভিস চালু হয়েছে কিনা)। */
    fun note(ctx: Context, key: String, value: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        ctx.getSharedPreferences("diag", Context.MODE_PRIVATE).edit().putString(key, "$value ($ts)").apply()
    }

    fun diag(ctx: Context): String =
        ctx.getSharedPreferences("diag", Context.MODE_PRIVATE).all.entries
            .sortedBy { it.key }.joinToString("\n") { "${it.key}: ${it.value}" }
}

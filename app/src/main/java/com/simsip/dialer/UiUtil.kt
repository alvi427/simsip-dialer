package com.simsip.dialer

import android.content.Context
import android.graphics.Color
import android.media.AudioManager
import android.text.SpannableString
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.widget.GridLayout
import android.widget.TextView

fun fmtDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

private val LETTERS = mapOf(
    "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL",
    "6" to "MNO", "7" to "PQRS", "8" to "TUV", "9" to "WXYZ"
)

/** নিজস্ব গোল নম্বর প্যাড। সিস্টেম কীবোর্ড লাগে না। "0" চেপে ধরলে "+"। */
fun buildDialpad(grid: GridLayout, onKey: (String) -> Unit) {
    val ctx = grid.context
    val d = ctx.resources.displayMetrics.density
    grid.removeAllViews()
    grid.columnCount = 3
    for (k in listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#")) {
        val letters = LETTERS[k]
        val sp = SpannableString(if (letters != null) "$k\n$letters" else k)
        if (letters != null) sp.setSpan(RelativeSizeSpan(0.4f), k.length + 1, sp.length, 0)
        val t = TextView(ctx)
        t.text = sp
        t.textSize = 26f
        t.gravity = Gravity.CENTER
        t.setTextColor(Color.WHITE)
        t.setBackgroundResource(R.drawable.key_bg)
        t.isClickable = true
        t.setOnClickListener { onKey(k) }
        if (k == "0") t.setOnLongClickListener { onKey("+"); true }
        val lp = GridLayout.LayoutParams(
            GridLayout.spec(GridLayout.UNDEFINED, 1, GridLayout.CENTER, 1f),
            GridLayout.spec(GridLayout.UNDEFINED, 1, GridLayout.CENTER, 1f)
        )
        lp.width = (72 * d).toInt()
        lp.height = (72 * d).toInt()
        lp.setMargins((6 * d).toInt(), (6 * d).toInt(), (6 * d).toInt(), (6 * d).toInt())
        grid.addView(t, lp)
    }
}

/** স্পিকার চালু থাকলে কলের ভলিউম সর্বোচ্চ করে, বন্ধ হলে আগের ভলিউম ফেরত দেয়। */
object AudioBoost {
    private var prev = -1

    fun on(ctx: Context) {
        val am = ctx.getSystemService(AudioManager::class.java)
        if (prev < 0) prev = am.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
        am.setStreamVolume(
            AudioManager.STREAM_VOICE_CALL,
            am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL), 0
        )
    }

    fun off(ctx: Context) {
        if (prev < 0) return
        val am = ctx.getSystemService(AudioManager::class.java)
        am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, prev, 0)
        prev = -1
    }
}

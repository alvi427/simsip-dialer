package com.simsip.dialer

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** শুধু SIP কল রেকর্ডের ফাইল সামলায়। */
object RecorderUtil {
    fun newFile(ctx: Context, prefix: String, ext: String): File {
        val base = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        val dir = File(base, "Recordings").apply { mkdirs() }
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(dir, "${prefix}_$ts.$ext")
    }

    /** ফাইলটা /storage/emulated/0/Music ফোল্ডারে কপি করে (MediaStore দিয়ে, বাড়তি অনুমতি ছাড়াই)। */
    fun publish(ctx: Context, f: File, mime: String) {
        try {
            if (!f.exists()) return
            if (f.length() < 2048) {
                f.delete()
                return
            }
            val v = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, f.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Music")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v) ?: return
            ctx.contentResolver.openOutputStream(uri)?.use { out ->
                f.inputStream().use { it.copyTo(out) }
            }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            ctx.contentResolver.update(uri, done, null, null)
            f.delete()
        } catch (e: Exception) {
            // ব্যর্থ হলে ফাইল অ্যাপের নিজস্ব ফোল্ডারেই থাকবে
        }
    }
}

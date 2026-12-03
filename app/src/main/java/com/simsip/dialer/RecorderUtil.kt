package com.simsip.dialer

import android.content.ContentValues
import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object RecorderUtil {
    private var mr: MediaRecorder? = null
    private var micFile: File? = null

    fun newFile(ctx: Context, prefix: String, ext: String): File {
        val base = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        val dir = File(base, "Recordings").apply { mkdirs() }
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(dir, "${prefix}_$ts.$ext")
    }

    fun isMicRecording() = mr != null

    /** সিম কলের জন্য: মাইক থেকে রেকর্ড। অনেক ফোনে অন্য পাশের আওয়াজ আসে না। */
    @Suppress("DEPRECATION")
    fun startMic(ctx: Context): Boolean {
        return try {
            val f = newFile(ctx, "SIM", "m4a")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64000)
            r.setAudioSamplingRate(44100)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            mr = r
            micFile = f
            true
        } catch (e: Exception) {
            mr?.release()
            mr = null
            false
        }
    }

    fun stopMic(ctx: Context) {
        val r = mr ?: return
        try {
            r.stop()
        } catch (e: Exception) {
            // খুব ছোট রেকর্ডিংয়ে stop() ব্যর্থ হতে পারে
        }
        r.release()
        mr = null
        micFile?.let { publish(ctx, it, "audio/mp4") }
        micFile = null
    }

    /** ফাইলটা Music/CallRecordings ফোল্ডারে কপি করে, যাতে গ্যালারি/ফাইল ম্যানেজার থেকে পাওয়া যায়। */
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
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Music/CallRecordings")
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

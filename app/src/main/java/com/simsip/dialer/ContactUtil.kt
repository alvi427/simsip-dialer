package com.simsip.dialer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.PhoneLookup

data class ContactInfo(val name: String?, val photo: Uri?)

object ContactUtil {
    private val cache = HashMap<String, ContactInfo>()

    fun clearCache() = cache.clear()

    fun lookup(ctx: Context, number: String): ContactInfo {
        if (number.isBlank()) return ContactInfo(null, null)
        cache[number]?.let { return it }
        var info = ContactInfo(null, null)
        if (ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            try {
                val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
                ctx.contentResolver.query(
                    uri, arrayOf(PhoneLookup.DISPLAY_NAME, PhoneLookup.PHOTO_URI), null, null, null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        info = ContactInfo(c.getString(0), c.getString(1)?.let { Uri.parse(it) })
                    }
                }
            } catch (e: Exception) {
                // ignore
            }
        }
        cache[number] = info
        return info
    }
}

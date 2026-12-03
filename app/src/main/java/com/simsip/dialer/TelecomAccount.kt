package com.simsip.dialer

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager

/**
 * ডায়ালারের "কল করুন..." অ্যাকাউন্ট তালিকায় SIP দেখানোর জন্য কল-প্রোভাইডার PhoneAccount।
 * (সেলফ-ম্যানেজড অ্যাকাউন্ট ওই তালিকায় আসে না, তাই সাধারণ কল-প্রোভাইডার ব্যবহার করা হয়েছে।)
 */
object TelecomAccount {
    private const val ID = "sip_account"

    fun handle(ctx: Context) =
        PhoneAccountHandle(ComponentName(ctx, SipConnectionService::class.java), ID)

    fun register(ctx: Context): Boolean {
        return try {
            val tm = ctx.getSystemService(TelecomManager::class.java)
            val p = ctx.getSharedPreferences("sip", Context.MODE_PRIVATE)
            val user = p.getString("user", "") ?: ""
            val server = p.getString("server", "") ?: ""
            val b = PhoneAccount.builder(handle(ctx), "SIP • সুপার কলিং প্লাস")
                .setCapabilities(PhoneAccount.CAPABILITY_CALL_PROVIDER)
                .addSupportedUriScheme(PhoneAccount.SCHEME_TEL)
                .addSupportedUriScheme(PhoneAccount.SCHEME_SIP)
                .setIcon(Icon.createWithResource(ctx, R.drawable.ic_launcher_foreground))
                .setHighlightColor(0xFFE50000.toInt())
                .setShortDescription("SIP কল")
            if (user.isNotEmpty() && server.isNotEmpty()) b.setAddress(Uri.parse("sip:$user@$server"))
            val extras = Bundle()
            extras.putBoolean(PhoneAccount.EXTRA_ALWAYS_USE_VOIP_AUDIO_MODE, true)
            b.setExtras(extras)
            tm.registerPhoneAccount(b.build())
            true
        } catch (e: Exception) {
            false
        }
    }

    fun unregister(ctx: Context) {
        try {
            ctx.getSystemService(TelecomManager::class.java).unregisterPhoneAccount(handle(ctx))
        } catch (e: Exception) {
            // ignore
        }
    }

    /** ইউজার সিস্টেম সেটিংসে অ্যাকাউন্টটা চালু করেছে কিনা। */
    fun isEnabled(ctx: Context): Boolean {
        return try {
            ctx.getSystemService(TelecomManager::class.java).getPhoneAccount(handle(ctx))?.isEnabled == true
        } catch (e: Exception) {
            false
        }
    }
}

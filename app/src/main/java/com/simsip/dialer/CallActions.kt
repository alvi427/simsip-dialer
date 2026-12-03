package com.simsip.dialer

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.widget.Toast
import org.linphone.core.TransportType

object CallActions {
    fun clean(s: String) = s.filter { it.isDigit() || it in "+*#" }

    private fun has(a: Activity, p: String) =
        a.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    fun callSim(act: Activity, num: String, sim: PhoneAccountHandle?) {
        if (!has(act, Manifest.permission.CALL_PHONE)) {
            Toast.makeText(act, "ফোনের অনুমতি দিন", Toast.LENGTH_SHORT).show()
            return
        }
        val tm = act.getSystemService(TelecomManager::class.java)
        val extras = Bundle()
        if (sim != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, sim)
        tm.placeCall(Uri.fromParts("tel", num, null), extras)
    }

    fun callSip(act: Activity, num: String) {
        if (SipManager.isActive) {
            act.startActivity(Intent(act, SipCallActivity::class.java))
            return
        }
        if (!has(act, Manifest.permission.RECORD_AUDIO)) {
            Toast.makeText(act, "মাইক্রোফোনের অনুমতি দিন", Toast.LENGTH_SHORT).show()
            return
        }
        val p = act.getSharedPreferences("sip", Context.MODE_PRIVATE)
        val server = p.getString("server", "") ?: ""
        val user = p.getString("user", "") ?: ""
        val pass = p.getString("pass", "") ?: ""
        if (server.isEmpty() || user.isEmpty()) {
            Toast.makeText(act, "সেটিংসে SIP অ্যাকাউন্ট দিন", Toast.LENGTH_SHORT).show()
            return
        }
        val port = p.getString("port", "5060")?.toIntOrNull() ?: 5060
        val transport = when (p.getInt("transport", 0)) {
            1 -> TransportType.Tcp
            2 -> TransportType.Tls
            else -> TransportType.Udp
        }
        SipCallService.start(act)
        SipManager.call(act.applicationContext, server, port, transport, user, pass, num)
        act.startActivity(Intent(act, SipCallActivity::class.java))
    }
}

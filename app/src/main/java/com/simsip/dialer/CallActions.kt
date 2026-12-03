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
import androidx.appcompat.app.AlertDialog
import org.linphone.core.TransportType

object CallActions {
    fun clean(s: String) = s.filter { it.isDigit() || it in "+*#" }

    private fun has(ctx: Context, p: String) =
        ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    /** সিমের কল-অ্যাকাউন্টগুলো (আমাদের SIP টেলিকম অ্যাকাউন্ট বাদে)। */
    fun simAccounts(act: Activity): List<PhoneAccountHandle> = try {
        act.getSystemService(TelecomManager::class.java).callCapablePhoneAccounts
            .filter { it.componentName.className != SipConnectionService::class.java.name }
    } catch (e: SecurityException) {
        emptyList()
    }

    private fun simLabels(act: Activity, sims: List<PhoneAccountHandle>): List<String> {
        val tm = act.getSystemService(TelecomManager::class.java)
        return sims.mapIndexed { i, h ->
            val l = try { tm.getPhoneAccount(h)?.label?.toString() } catch (e: SecurityException) { null }
            "📶 সিম ${i + 1}" + if (l.isNullOrBlank()) "" else " ($l)"
        }
    }

    /** রিসেন্ট কল থেকে কল দিতে: সিম ১, সিম ২ বা SIP বেছে নেওয়ার ডায়ালগ। */
    fun chooseAndCall(act: Activity, num: String) {
        val sims = simAccounts(act)
        val items = (simLabels(act, sims) + "🌐 SIP কল").toTypedArray()
        AlertDialog.Builder(act)
            .setTitle("$num\nকোন মাধ্যমে কল করবেন?")
            .setItems(items) { _, which ->
                if (which < sims.size) callSim(act, num, sims[which]) else callSip(act, num)
            }
            .show()
    }

    /** শুধু সিম বাছাই। একটা সিম হলে সরাসরি কল। */
    fun callSimPick(act: Activity, num: String) {
        val sims = simAccounts(act)
        if (sims.size <= 1) {
            callSim(act, num, sims.firstOrNull())
            return
        }
        AlertDialog.Builder(act)
            .setTitle("কোন সিম দিয়ে কল করবেন?")
            .setItems(simLabels(act, sims).toTypedArray()) { _, which -> callSim(act, num, sims[which]) }
            .show()
    }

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

    /** UI ছাড়া SIP কল শুরু করে। সফল হলে true। */
    fun startSip(ctx: Context, num: String): Boolean {
        if (SipManager.isActive) return false
        if (!has(ctx, Manifest.permission.RECORD_AUDIO)) return false
        val p = ctx.getSharedPreferences("sip", Context.MODE_PRIVATE)
        val server = p.getString("server", "") ?: ""
        val user = p.getString("user", "") ?: ""
        val pass = p.getString("pass", "") ?: ""
        if (server.isEmpty() || user.isEmpty()) return false
        val port = p.getString("port", "5060")?.toIntOrNull() ?: 5060
        val transport = when (p.getInt("transport", 0)) {
            1 -> TransportType.Tcp
            2 -> TransportType.Tls
            else -> TransportType.Udp
        }
        return try {
            SipCallService.start(ctx)
            SipManager.call(ctx.applicationContext, server, port, transport, user, pass, num)
            true
        } catch (e: Throwable) {
            try {
                SipManager.hangup()
            } catch (e2: Throwable) {
                // ignore
            }
            false
        }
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
        if (!startSip(act, num)) {
            Toast.makeText(act, "সেটিংসে SIP অ্যাকাউন্ট দিন", Toast.LENGTH_SHORT).show()
            return
        }
        act.startActivity(Intent(act, SipCallActivity::class.java))
    }
}

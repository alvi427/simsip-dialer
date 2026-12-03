package com.simsip.dialer

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** একটা নম্বরের কল হিস্ট্রি, সময়কাল, বিস্তারিত তথ্য, নম্বর কপি, আর কল মোছা। */
class CallDetailsActivity : AppCompatActivity() {
    private var number = ""
    private val items = mutableListOf<Recent>()
    private lateinit var adapter: HistoryAdapter
    private lateinit var header: View
    private var contactName: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_call_details)
        number = intent.getStringExtra("number") ?: ""

        val lv = findViewById<ListView>(R.id.lvHistory)
        header = layoutInflater.inflate(R.layout.header_call_details, lv, false)
        lv.addHeaderView(header, null, false)
        adapter = HistoryAdapter()
        lv.adapter = adapter

        val info = ContactUtil.lookup(this, number)
        contactName = info.name
        val tvNumber = header.findViewById<TextView>(R.id.tvNumber)
        header.findViewById<TextView>(R.id.tvName).text =
            info.name ?: number.ifEmpty { "অজানা নম্বর" }
        tvNumber.text = if (info.name != null || number.isEmpty()) number else ""
        tvNumber.visibility = if (tvNumber.text.isNullOrEmpty()) View.GONE else View.VISIBLE
        val iv = header.findViewById<android.widget.ImageView>(R.id.ivAvatar)
        if (info.photo != null) iv.setImageURI(info.photo) else iv.setImageResource(R.drawable.ic_avatar)

        val clean = CallActions.clean(number)
        header.findViewById<CtlButton>(R.id.ctlCallSim).setOnClickListener {
            if (clean.isNotEmpty()) CallActions.callSimPick(this, clean)
        }
        header.findViewById<CtlButton>(R.id.ctlCallSip).setOnClickListener {
            if (clean.isNotEmpty()) CallActions.callSip(this, clean)
        }
        header.findViewById<CtlButton>(R.id.ctlCopy).setOnClickListener { copyNumber() }
        header.findViewById<CtlButton>(R.id.ctlOpenDialer).setOnClickListener {
            startActivity(Intent(this, DialerActivity::class.java).putExtra("number", number))
        }
        tvNumber.setOnLongClickListener { copyNumber(); true }
        header.findViewById<View>(R.id.btnDeleteAll).setOnClickListener {
            if (items.isNotEmpty()) confirmDelete(items.toList(), "এই নম্বরের সব ${items.size}টি কল মুছবেন?")
        }
        lv.setOnItemLongClickListener { _, _, pos, _ ->
            val idx = pos - lv.headerViewsCount
            if (idx in items.indices) confirmDelete(listOf(items[idx]), "এই কলটা মুছবেন?")
            true
        }
        reload()
    }

    private fun reload() {
        val k = numberKey(number)
        items.clear()
        items.addAll(RecentLoader.load(this).filter { numberKey(it.number) == k })
        header.findViewById<View>(R.id.tvEmptyHistory).visibility =
            if (items.isEmpty()) View.VISIBLE else View.GONE
        header.findViewById<View>(R.id.btnDeleteAll).visibility =
            if (items.isEmpty()) View.GONE else View.VISIBLE
        header.findViewById<TextView>(R.id.tvInfo).text = buildInfo(items, contactName)
        adapter.notifyDataSetChanged()
    }

    private fun confirmDelete(victims: List<Recent>, title: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setPositiveButton("মুছুন") { _, _ ->
                val res = RecentStore.delete(this, victims)
                if (res.needsPermission) {
                    requestPermissions(arrayOf(Manifest.permission.WRITE_CALL_LOG), 0)
                    Toast.makeText(
                        this, "সিম কল মুছতে কল লগের অনুমতি দিন, তারপর আবার চেষ্টা করুন", Toast.LENGTH_LONG
                    ).show()
                } else {
                    Toast.makeText(this, "${res.deleted}টি কল মুছেছে", Toast.LENGTH_SHORT).show()
                }
                reload()
            }
            .setNegativeButton("না", null)
            .show()
    }

    private fun copyNumber() {
        if (number.isEmpty()) {
            Toast.makeText(this, "কপি করার মতো নম্বর নেই", Toast.LENGTH_SHORT).show()
            return
        }
        getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("number", number))
        // অ্যান্ড্রয়েড ১৩+ নিজেই কপির বার্তা দেখায়
        if (Build.VERSION.SDK_INT < 33) {
            Toast.makeText(this, "নম্বর কপি হয়েছে", Toast.LENGTH_SHORT).show()
        }
    }

    private fun fmtDate(ms: Long): String =
        SimpleDateFormat("d MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(ms))

    private fun buildInfo(items: List<Recent>, name: String?): String {
        if (items.isEmpty()) return "কন্টাক্ট: " + (name ?: "সেভ করা নেই")
        val out = items.count { it.type == CallLog.Calls.OUTGOING_TYPE }
        val inc = items.count { it.type == CallLog.Calls.INCOMING_TYPE }
        val miss = items.count {
            it.type == CallLog.Calls.MISSED_TYPE || it.type == CallLog.Calls.REJECTED_TYPE
        }
        val sim = items.count { it.via == "SIM" }
        val sip = items.count { it.via == "SIP" }
        val totalSec = items.sumOf { it.durationSec }
        val last = items.maxByOrNull { it.date }!!
        val first = items.minByOrNull { it.date }!!
        return buildString {
            append("কন্টাক্ট: ").append(name ?: "সেভ করা নেই").append('\n')
            append("মোট কল: ").append(items.size)
            append(" (আউটগোয়িং ").append(out)
            append(" • ইনকামিং ").append(inc)
            append(" • মিসড/ব্যর্থ ").append(miss).append(")\n")
            append("মাধ্যম: সিম ").append(sim).append(" • SIP ").append(sip).append('\n')
            append("মোট কথা বলা: ")
            append(if (totalSec > 0) fmtDuration(totalSec * 1000) else "—").append('\n')
            append("শেষ কল: ").append(fmtDate(last.date)).append('\n')
            append("প্রথম কল: ").append(fmtDate(first.date))
            append("\n\n(একটা কল মুছতে সেটা চেপে ধরুন)")
        }
    }

    private inner class HistoryAdapter : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = convertView
                ?: LayoutInflater.from(this@CallDetailsActivity).inflate(R.layout.item_history, parent, false)
            val r = items[position]
            val bad = r.type == CallLog.Calls.MISSED_TYPE || r.type == CallLog.Calls.REJECTED_TYPE
            val arrow = v.findViewById<TextView>(R.id.tvArrow)
            arrow.text = when (r.type) {
                CallLog.Calls.INCOMING_TYPE -> "↙"
                CallLog.Calls.OUTGOING_TYPE -> "↗"
                else -> "✖"
            }
            arrow.setTextColor(if (bad) 0xFFFF5555.toInt() else 0xFF22E05A.toInt())
            val label = when (r.type) {
                CallLog.Calls.INCOMING_TYPE -> "ইনকামিং"
                CallLog.Calls.OUTGOING_TYPE -> "আউটগোয়িং"
                CallLog.Calls.MISSED_TYPE -> if (r.via == "SIP") "কল হয়নি" else "মিসড কল"
                CallLog.Calls.REJECTED_TYPE -> "রিজেক্টেড"
                CallLog.Calls.BLOCKED_TYPE -> "ব্লকড"
                else -> "অন্যান্য"
            }
            v.findViewById<TextView>(R.id.tvTitle).text = "$label • ${r.via}"
            v.findViewById<TextView>(R.id.tvWhen).text = fmtDate(r.date)
            v.findViewById<TextView>(R.id.tvDur).text =
                if (r.durationSec > 0) fmtDuration(r.durationSec * 1000) else "—"
            return v
        }
    }
}

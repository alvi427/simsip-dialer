package com.simsip.dialer

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.provider.CallLog
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.TextView
import org.json.JSONArray

data class Recent(
    val number: String,
    val date: Long,
    val durationSec: Long,
    val type: Int,
    val via: String,
    val id: Long = -1L
)

/** +880… আর 01… একই নম্বর ধরতে শেষ ১০ সংখ্যা দিয়ে মেলানো হয়। */
fun numberKey(n: String): String {
    val d = n.filter { it.isDigit() }
    return if (d.length > 10) d.takeLast(10) else d
}

/** SIP কল সিস্টেম কল লগে ঢোকে না, তাই নিজস্ব লগ রাখা হয়। */
object SipLog {
    private const val PREF = "calllog"
    private const val KEY = "log"

    fun add(ctx: Context, number: String, date: Long, durationSec: Long) {
        val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val arr = try { JSONArray(p.getString(KEY, "[]")) } catch (e: Exception) { JSONArray() }
        arr.put(JSONArray().put(number).put(date).put(durationSec))
        val out = JSONArray()
        val start = (arr.length() - 200).coerceAtLeast(0)
        for (i in start until arr.length()) out.put(arr.get(i))
        p.edit().putString(KEY, out.toString()).apply()
    }

    fun all(ctx: Context): List<Recent> {
        val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val arr = try { JSONArray(p.getString(KEY, "[]")) } catch (e: Exception) { return emptyList() }
        val list = mutableListOf<Recent>()
        for (i in 0 until arr.length()) {
            val a = arr.getJSONArray(i)
            val dur = a.getLong(2)
            list.add(
                Recent(
                    a.getString(0), a.getLong(1), dur,
                    if (dur > 0) CallLog.Calls.OUTGOING_TYPE else CallLog.Calls.MISSED_TYPE, "SIP"
                )
            )
        }
        return list
    }

    /** (নম্বর, সময়) মিলিয়ে মোছে। কতগুলো মুছেছে তা ফেরত দেয়। */
    fun remove(ctx: Context, items: Collection<Recent>): Int {
        val del = items.map { it.number to it.date }.toSet()
        val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val arr = try { JSONArray(p.getString(KEY, "[]")) } catch (e: Exception) { return 0 }
        val out = JSONArray()
        var removed = 0
        for (i in 0 until arr.length()) {
            val a = arr.getJSONArray(i)
            if ((a.getString(0) to a.getLong(1)) in del) removed++ else out.put(a)
        }
        p.edit().putString(KEY, out.toString()).apply()
        return removed
    }
}

data class DeleteResult(val deleted: Int, val needsPermission: Boolean)

object RecentStore {
    /** সিম কল সিস্টেম কল লগ থেকে (WRITE_CALL_LOG লাগে), SIP কল নিজস্ব লগ থেকে মোছে। */
    fun delete(ctx: Context, list: Collection<Recent>): DeleteResult {
        var n = 0
        var perm = false
        val sim = list.filter { it.via == "SIM" && it.id >= 0 }
        if (sim.isNotEmpty()) {
            if (ctx.checkSelfPermission(Manifest.permission.WRITE_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
                perm = true
            } else {
                try {
                    sim.map { it.id.toString() }.chunked(50).forEach { chunk ->
                        val ph = chunk.joinToString(",") { "?" }
                        n += ctx.contentResolver.delete(
                            CallLog.Calls.CONTENT_URI, "${CallLog.Calls._ID} IN ($ph)", chunk.toTypedArray()
                        )
                    }
                } catch (e: SecurityException) {
                    perm = true
                }
            }
        }
        val sip = list.filter { it.via == "SIP" }
        if (sip.isNotEmpty()) n += SipLog.remove(ctx, sip)
        return DeleteResult(n, perm)
    }
}

object RecentLoader {
    fun load(ctx: Context): List<Recent> {
        val out = mutableListOf<Recent>()
        if (ctx.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) {
            try {
                val args = Bundle().apply {
                    putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${CallLog.Calls.DATE} DESC")
                    putInt(ContentResolver.QUERY_ARG_LIMIT, 100)
                }
                ctx.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    arrayOf(
                        CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.DURATION,
                        CallLog.Calls.TYPE, CallLog.Calls.PHONE_ACCOUNT_COMPONENT_NAME, CallLog.Calls._ID
                    ),
                    args, null
                )?.use { c ->
                    while (c.moveToNext()) {
                        if (c.getString(4)?.endsWith("SipConnectionService") == true) continue
                        out.add(
                            Recent(c.getString(0) ?: "", c.getLong(1), c.getLong(2), c.getInt(3), "SIM", c.getLong(5))
                        )
                    }
                }
            } catch (e: Exception) {
                // ignore
            }
        }
        out.addAll(SipLog.all(ctx))
        return out.sortedByDescending { it.date }
    }
}

class RecentAdapter(
    private val ctx: Context,
    private val items: List<Recent>,
    private val onCall: (Recent) -> Unit,
    private val isSelectMode: () -> Boolean = { false },
    private val isSelected: (Recent) -> Boolean = { false },
    private val onToggle: (Recent) -> Unit = {}
) : BaseAdapter() {
    override fun getCount() = items.size
    override fun getItem(position: Int) = items[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val v = convertView ?: LayoutInflater.from(ctx).inflate(R.layout.item_recent, parent, false)
        val r = items[position]
        val info = ContactUtil.lookup(ctx, r.number)
        v.findViewById<TextView>(R.id.tvName).text =
            info.name ?: r.number.ifEmpty { "অজানা নম্বর" }
        val arrow = when (r.type) {
            CallLog.Calls.INCOMING_TYPE -> "↙"
            CallLog.Calls.OUTGOING_TYPE -> "↗"
            else -> "✖"
        }
        val time = DateUtils.getRelativeTimeSpanString(
            r.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
        )
        val numPart = if (info.name != null) "${r.number} • " else ""
        val sub = v.findViewById<TextView>(R.id.tvSub)
        sub.text = "$arrow $numPart${r.via} • $time"
        sub.setTextColor(
            if (r.type == CallLog.Calls.MISSED_TYPE || r.type == CallLog.Calls.REJECTED_TYPE) 0xFFFF5555.toInt()
            else 0xFFAAAAAA.toInt()
        )
        val iv = v.findViewById<ImageView>(R.id.ivAvatar)
        if (info.photo != null) iv.setImageURI(info.photo) else iv.setImageResource(R.drawable.ic_avatar)

        val sel = isSelectMode()
        val checked = sel && isSelected(r)
        v.setBackgroundColor(if (checked) 0x33E50000 else Color.TRANSPARENT)
        val call = v.findViewById<TextView>(R.id.tvCall)
        call.text = if (sel) (if (checked) "✅" else "⬜") else "📞"
        call.setOnClickListener { if (sel) onToggle(r) else onCall(r) }
        return v
    }
}

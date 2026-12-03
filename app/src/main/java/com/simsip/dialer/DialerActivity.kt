package com.simsip.dialer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.GridLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

/** নিজস্ব নম্বর প্যাডসহ ডায়ালার। সিস্টেম কীবোর্ড আসে না। */
class DialerActivity : AppCompatActivity() {
    private lateinit var etNumber: EditText
    private lateinit var spSim: Spinner
    private lateinit var rbSim: RadioButton
    private lateinit var tvSipInfo: TextView
    private var sims: List<PhoneAccountHandle> = emptyList()

    private val contactsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            r.data?.getStringExtra("number")?.let { setNumber(it) }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dialer)
        etNumber = findViewById(R.id.etNumber)
        spSim = findViewById(R.id.spSim)
        rbSim = findViewById(R.id.rbSim)
        tvSipInfo = findViewById(R.id.tvSipInfo)
        etNumber.showSoftInputOnFocus = false

        buildDialpad(findViewById<GridLayout>(R.id.gridDial)) { k ->
            etNumber.append(k)
            etNumber.setSelection(etNumber.text.length)
        }
        findViewById<Button>(R.id.btnBack).apply {
            setOnClickListener {
                val t = etNumber.text.toString()
                if (t.isNotEmpty()) setNumber(t.dropLast(1))
            }
            setOnLongClickListener { setNumber(""); true }
        }
        findViewById<Button>(R.id.btnContacts).setOnClickListener {
            contactsLauncher.launch(Intent(this, ContactsActivity::class.java))
        }
        findViewById<Button>(R.id.btnCall).setOnClickListener { onCall() }
        findViewById<RadioGroup>(R.id.rgMode).setOnCheckedChangeListener { _, id ->
            val sim = id == R.id.rbSim
            spSim.visibility = if (sim) View.VISIBLE else View.GONE
            tvSipInfo.visibility = if (sim) View.GONE else View.VISIBLE
        }
        handleIntent(intent)
        loadSims()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        val user = getSharedPreferences("sip", Context.MODE_PRIVATE).getString("user", "") ?: ""
        tvSipInfo.text = if (user.isEmpty()) "সেটিংসে SIP অ্যাকাউন্ট দিন" else "SIP অ্যাকাউন্ট: $user"
    }

    private fun setNumber(s: String) {
        etNumber.setText(s)
        etNumber.setSelection(etNumber.text.length)
    }

    private fun handleIntent(i: Intent?) {
        i?.getStringExtra("number")?.let { setNumber(it) }
        val d = i?.data
        if (d != null && d.scheme == "tel") setNumber(d.schemeSpecificPart ?: "")
    }

    private fun loadSims() {
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            spSim.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("ডিফল্ট সিম"))
            return
        }
        val tm = getSystemService(TelecomManager::class.java)
        sims = try { tm.callCapablePhoneAccounts } catch (e: SecurityException) { emptyList() }
        val labels = sims.mapIndexed { i, h ->
            val l = try { tm.getPhoneAccount(h)?.label?.toString() } catch (e: SecurityException) { null }
            "সিম ${i + 1}" + if (l.isNullOrBlank()) "" else " ($l)"
        }
        spSim.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            labels.ifEmpty { listOf("ডিফল্ট সিম") }
        )
    }

    private fun onCall() {
        val num = CallActions.clean(etNumber.text.toString())
        if (num.isEmpty()) return
        if (rbSim.isChecked) {
            CallActions.callSim(this, num, sims.getOrNull(spSim.selectedItemPosition))
        } else {
            CallActions.callSip(this, num)
        }
    }
}

package com.simsip.dialer

import android.Manifest
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.telecom.TelecomManager
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat

/** হোম: রিসেন্ট কলস আর সেটিংস। ডায়াল করতে নিচের লাল বাটন। */
class MainActivity : AppCompatActivity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var etSearch: EditText
    private lateinit var lvRecent: ListView
    private lateinit var panelRecent: View
    private lateinit var panelSettings: View
    private lateinit var tabRecent: TextView
    private lateinit var tabSettings: TextView
    private lateinit var etServer: EditText
    private lateinit var etPort: EditText
    private lateinit var etUser: EditText
    private lateinit var etPass: EditText
    private lateinit var spTransport: Spinner
    private lateinit var swTelecom: SwitchCompat
    private lateinit var tvTelecomStatus: TextView
    private lateinit var btnTelecomSettings: Button
    private var ignoreSwitch = false
    private lateinit var boxSearch: View
    private lateinit var boxSelect: View
    private lateinit var tvSelCount: TextView
    private var selectMode = false
    private val selectedKeys = HashSet<String>()
    private val all = mutableListOf<Recent>()
    private val shown = mutableListOf<Recent>()
    private lateinit var adapter: RecentAdapter

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            loadRecents()
        }
    private val roleLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    private val contactsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            r.data?.getStringExtra("number")?.let { openDialer(it) }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = getSharedPreferences("sip", Context.MODE_PRIVATE)

        etSearch = findViewById(R.id.etSearch)
        lvRecent = findViewById(R.id.lvRecent)
        panelRecent = findViewById(R.id.panelRecent)
        panelSettings = findViewById(R.id.panelSettings)
        tabRecent = findViewById(R.id.tabRecent)
        tabSettings = findViewById(R.id.tabSettings)
        etServer = findViewById(R.id.etServer)
        etPort = findViewById(R.id.etPort)
        etUser = findViewById(R.id.etUser)
        etPass = findViewById(R.id.etPass)
        spTransport = findViewById(R.id.spTransport)

        adapter = RecentAdapter(
            this, shown, { redial(it) }, { selectMode },
            { selectedKeys.contains(numberKey(it.number)) }, { toggleSel(it) }
        )
        lvRecent.adapter = adapter
        lvRecent.emptyView = findViewById(R.id.tvEmpty)
        lvRecent.setOnItemClickListener { _, _, pos, _ ->
            val r = shown[pos]
            if (selectMode) toggleSel(r)
            else startActivity(Intent(this, CallDetailsActivity::class.java).putExtra("number", r.number))
        }
        lvRecent.setOnItemLongClickListener { _, _, pos, _ ->
            if (!selectMode) enterSelect(shown[pos]) else toggleSel(shown[pos])
            true
        }
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = applyFilter()
        })

        spTransport.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, listOf("UDP", "TCP", "TLS")
        )
        etServer.setText(prefs.getString("server", "103.170.231.10"))
        etPort.setText(prefs.getString("port", "5060"))
        spTransport.setSelection(prefs.getInt("transport", 0))
        etUser.setText(prefs.getString("user", ""))
        etPass.setText(prefs.getString("pass", ""))

        tabRecent.setOnClickListener { selectTab(false) }
        tabSettings.setOnClickListener { selectTab(true) }
        findViewById<View>(R.id.fabDial).setOnClickListener { openDialer(null) }
        findViewById<Button>(R.id.btnContacts).setOnClickListener {
            contactsLauncher.launch(Intent(this, ContactsActivity::class.java))
        }
        findViewById<Button>(R.id.btnSaveSip).setOnClickListener { saveSip() }
        findViewById<Button>(R.id.btnDev).setOnClickListener {
            startActivity(Intent(this, DeveloperActivity::class.java))
        }
        findViewById<Button>(R.id.btnAdvanced).setOnClickListener { showAdvanced() }

        boxSearch = findViewById(R.id.boxSearch)
        boxSelect = findViewById(R.id.boxSelect)
        tvSelCount = findViewById(R.id.tvSelCount)
        findViewById<View>(R.id.btnSelAll).setOnClickListener { selectAll() }
        findViewById<View>(R.id.btnSelDelete).setOnClickListener { deleteSelected() }
        findViewById<View>(R.id.btnSelCancel).setOnClickListener { exitSelect() }

        swTelecom = findViewById(R.id.swTelecom)
        tvTelecomStatus = findViewById(R.id.tvTelecomStatus)
        btnTelecomSettings = findViewById(R.id.btnTelecomSettings)
        ignoreSwitch = true
        swTelecom.isChecked = prefs.getBoolean("telecom", false)
        ignoreSwitch = false
        if (swTelecom.isChecked) TelecomAccount.register(this)
        swTelecom.setOnCheckedChangeListener { _, on -> if (!ignoreSwitch) onTelecomToggled(on) }
        btnTelecomSettings.setOnClickListener {
            try {
                startActivity(Intent(TelecomManager.ACTION_CHANGE_PHONE_ACCOUNTS))
            } catch (e: Exception) {
                Toast.makeText(this, "সেটিংস খোলা যায়নি। ফোনের সেটিংসে Calls → Calling accounts দেখুন", Toast.LENGTH_LONG).show()
            }
        }
        updateTelecomUi()

        selectTab(false)
        requestPerms()
    }

    override fun onResume() {
        super.onResume()
        updateTelecomUi()
        loadRecents()
    }

    private fun selectTab(settings: Boolean) {
        panelRecent.visibility = if (settings) View.GONE else View.VISIBLE
        panelSettings.visibility = if (settings) View.VISIBLE else View.GONE
        tabRecent.setBackgroundResource(if (settings) 0 else R.drawable.tab_selected)
        tabSettings.setBackgroundResource(if (settings) R.drawable.tab_selected else 0)
        tabRecent.setTextColor(if (settings) Color.GRAY else Color.WHITE)
        tabSettings.setTextColor(if (settings) Color.WHITE else Color.GRAY)
    }

    private fun loadRecents() {
        ContactUtil.clearCache()
        all.clear()
        all.addAll(RecentLoader.load(this))
        applyFilter()
    }

    private fun applyFilter() {
        val q = etSearch.text.toString().trim().lowercase()
        shown.clear()
        shown.addAll(
            if (q.isEmpty()) all
            else all.filter { r ->
                r.number.contains(q) ||
                    ContactUtil.lookup(this, r.number).name?.lowercase()?.contains(q) == true
            }
        )
        adapter.notifyDataSetChanged()
    }

    private fun openDialer(number: String?) {
        val i = Intent(this, DialerActivity::class.java)
        if (!number.isNullOrEmpty()) i.putExtra("number", number)
        startActivity(i)
    }

    private fun redial(r: Recent) {
        val num = CallActions.clean(r.number)
        if (num.isEmpty()) return
        CallActions.chooseAndCall(this, num)
    }

    // ---- নম্বর বেছে মোছা ----
    private fun enterSelect(r: Recent) {
        selectMode = true
        selectedKeys.add(numberKey(r.number))
        updateSelUi()
    }

    private fun toggleSel(r: Recent) {
        val k = numberKey(r.number)
        if (!selectedKeys.add(k)) selectedKeys.remove(k)
        if (selectedKeys.isEmpty()) exitSelect() else updateSelUi()
    }

    private fun selectAll() {
        shown.forEach { selectedKeys.add(numberKey(it.number)) }
        updateSelUi()
    }

    private fun exitSelect() {
        selectMode = false
        selectedKeys.clear()
        updateSelUi()
    }

    private fun updateSelUi() {
        boxSelect.visibility = if (selectMode) View.VISIBLE else View.GONE
        boxSearch.visibility = if (selectMode) View.GONE else View.VISIBLE
        tvSelCount.text = "${selectedKeys.size}টি নম্বর নির্বাচিত"
        adapter.notifyDataSetChanged()
    }

    private fun deleteSelected() {
        val victims = all.filter { selectedKeys.contains(numberKey(it.number)) }
        if (victims.isEmpty()) return
        AlertDialog.Builder(this)
            .setTitle("${selectedKeys.size}টি নম্বরের ${victims.size}টি কল মুছবেন?")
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
                exitSelect()
                loadRecents()
            }
            .setNegativeButton("না", null)
            .show()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (selectMode) exitSelect() else super.onBackPressed()
    }

    /** কম ব্যবহৃত অপশনগুলো এক জায়গায়, বর্তমান অবস্থাসহ। */
    private fun showAdvanced() {
        val rm = getSystemService(RoleManager::class.java)
        val pm = getSystemService(android.os.PowerManager::class.java)
        val isDialer = rm.isRoleAvailable(RoleManager.ROLE_DIALER) && rm.isRoleHeld(RoleManager.ROLE_DIALER)
        val items = arrayOf(
            if (isDialer) "✅ ডিফল্ট ডায়ালার: চালু" else "⚠️ ডিফল্ট ডায়ালার সেট করুন",
            if (pm.isIgnoringBatteryOptimizations(packageName)) "✅ ব্যাটারি বিধিনিষেধ: তোলা আছে"
            else "⚠️ ব্যাটারি বিধিনিষেধ তুলুন (কলের অডিওর জন্য)",
            if (android.provider.Settings.canDrawOverlays(this)) "✅ অন্য অ্যাপের উপর দেখানো: চালু"
            else "⚠️ অন্য অ্যাপের উপর দেখানোর অনুমতি (কলের মাইকের জন্য)",
            "🛠 ক্র্যাশ ও ডায়াগনস্টিক"
        )
        AlertDialog.Builder(this)
            .setTitle("উন্নত সেটিংস")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> requestDialerRole()
                    1 -> askBatteryExemption()
                    2 -> askOverlay()
                    3 -> showCrashReport()
                }
            }
            .setNegativeButton("বন্ধ করুন", null)
            .show()
    }

    private fun askOverlay() {
        if (android.provider.Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "ইতিমধ্যে চালু আছে", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            startActivity(
                Intent(
                    android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:$packageName")
                )
            )
        } catch (e: Exception) {
            Toast.makeText(this, "সেটিংস খোলা যায়নি", Toast.LENGTH_SHORT).show()
        }
    }

    private fun askBatteryExemption() {
        val pm = getSystemService(android.os.PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            Toast.makeText(this, "ইতিমধ্যে চালু আছে", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            startActivity(
                Intent(
                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.parse("package:$packageName")
                )
            )
        } catch (e: Exception) {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (e2: Exception) {
                Toast.makeText(this, "সেটিংস খোলা যায়নি", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showCrashReport() {
        val diag = CrashLog.diag(this)
        val crash = CrashLog.read(this)
        if (diag.isEmpty() && crash == null) {
            Toast.makeText(this, "কোনো ক্র্যাশ বা ডায়াগনস্টিক তথ্য নেই", Toast.LENGTH_SHORT).show()
            return
        }
        val rep = (if (diag.isNotEmpty()) "ডায়াগনস্টিক:\n$diag\n\n" else "") + (crash ?: "কোনো ক্র্যাশ নেই")
        AlertDialog.Builder(this)
            .setTitle("ক্র্যাশ ও ডায়াগনস্টিক")
            .setMessage(rep.take(1500))
            .setPositiveButton("ডাউনলোডে সেভ") { _, _ -> saveCrashToDownloads(rep) }
            .setNegativeButton("কপি") { _, _ ->
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("crash", rep))
                Toast.makeText(this, "কপি হয়েছে", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("মুছুন") { _, _ -> CrashLog.clear(this) }
            .show()
    }

    private fun saveCrashToDownloads(text: String) {
        try {
            val v = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "crash_report_${System.currentTimeMillis()}.txt")
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Download")
            }
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)
            if (uri == null) {
                Toast.makeText(this, "সেভ করা যায়নি", Toast.LENGTH_SHORT).show()
                return
            }
            contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
            Toast.makeText(this, "Download ফোল্ডারে সেভ হয়েছে", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "সেভ করা যায়নি", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveSip() {
        val server = etServer.text.toString().trim()
        val port = etPort.text.toString().toIntOrNull() ?: 5060
        val user = etUser.text.toString().trim()
        if (server.isEmpty() || user.isEmpty()) {
            Toast.makeText(this, "সার্ভার আর ইউজারনেম দিন", Toast.LENGTH_SHORT).show()
            return
        }
        prefs.edit()
            .putString("server", server)
            .putString("port", port.toString())
            .putInt("transport", spTransport.selectedItemPosition)
            .putString("user", user)
            .putString("pass", etPass.text.toString())
            .apply()
        if (prefs.getBoolean("telecom", false)) TelecomAccount.register(this)
        Toast.makeText(this, "SIP অ্যাকাউন্ট সেভ হয়েছে", Toast.LENGTH_SHORT).show()
    }

    private fun onTelecomToggled(on: Boolean) {
        if (on) {
            if (!TelecomAccount.register(this)) {
                ignoreSwitch = true
                swTelecom.isChecked = false
                ignoreSwitch = false
                prefs.edit().putBoolean("telecom", false).apply()
                Toast.makeText(this, "এই ফোন অ্যাকাউন্ট রেজিস্টার করতে দিচ্ছে না", Toast.LENGTH_LONG).show()
                updateTelecomUi()
                return
            }
        } else {
            TelecomAccount.unregister(this)
        }
        prefs.edit().putBoolean("telecom", on).apply()
        updateTelecomUi()
    }

    private fun updateTelecomUi() {
        val on = swTelecom.isChecked
        tvTelecomStatus.visibility = if (on) View.VISIBLE else View.GONE
        btnTelecomSettings.visibility = if (on) View.VISIBLE else View.GONE
        if (on) {
            tvTelecomStatus.text =
                if (TelecomAccount.isEnabled(this)) "✅ ডায়ালারের অ্যাকাউন্ট তালিকায় চালু আছে"
                else "⚠️ রেজিস্টার হয়েছে, কিন্তু সিস্টেম সেটিংসে (কলিং অ্যাকাউন্ট) এটা চালু করতে হবে"
        }
    }

    private fun requestPerms() {
        val list = mutableListOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.WRITE_CALL_LOG
        )
        if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
        val need = list.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) permLauncher.launch(need.toTypedArray())
    }

    private fun requestDialerRole() {
        val rm = getSystemService(RoleManager::class.java)
        if (!rm.isRoleAvailable(RoleManager.ROLE_DIALER)) {
            Toast.makeText(this, "এই ফোনে ডিফল্ট ডায়ালার সেট করা যায় না", Toast.LENGTH_SHORT).show()
        } else if (rm.isRoleHeld(RoleManager.ROLE_DIALER)) {
            Toast.makeText(this, "এই অ্যাপ ইতিমধ্যে ডিফল্ট ডায়ালার", Toast.LENGTH_SHORT).show()
        } else {
            roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER))
        }
    }
}

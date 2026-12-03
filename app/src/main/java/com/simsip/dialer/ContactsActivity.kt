package com.simsip.dialer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.text.Editable
import android.text.TextWatcher
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ListView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class ContactsActivity : AppCompatActivity() {
    private data class Contact(val name: String, val number: String)

    private val all = mutableListOf<Contact>()
    private val shown = mutableListOf<Contact>()
    private lateinit var adapter: ArrayAdapter<String>

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) load() else {
                Toast.makeText(this, "কন্ট্যাক্টের অনুমতি দিন", Toast.LENGTH_SHORT).show()
                finish()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_contacts)
        val lv = findViewById<ListView>(R.id.lvContacts)
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf<String>())
        lv.adapter = adapter
        lv.setOnItemClickListener { _, _, pos, _ ->
            setResult(RESULT_OK, Intent().putExtra("number", shown[pos].number))
            finish()
        }
        findViewById<EditText>(R.id.etSearch).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = filter(s?.toString().orEmpty())
        })
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
            == PackageManager.PERMISSION_GRANTED
        ) load() else permLauncher.launch(Manifest.permission.READ_CONTACTS)
    }

    private fun load() {
        val seen = HashSet<String>()
        contentResolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER),
            null, null,
            "${Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC"
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue
                val num = c.getString(1) ?: continue
                val digits = num.filter { it.isDigit() }
                if (seen.add("$name|$digits")) all.add(Contact(name, num))
            }
        }
        filter("")
    }

    private fun filter(q: String) {
        val t = q.trim().lowercase()
        val td = t.filter { it.isDigit() }
        shown.clear()
        shown.addAll(all.filter {
            t.isEmpty() || it.name.lowercase().contains(t) ||
                (td.isNotEmpty() && it.number.filter { ch -> ch.isDigit() }.contains(td))
        })
        adapter.clear()
        adapter.addAll(shown.map { "${it.name}\n${it.number}" })
    }
}

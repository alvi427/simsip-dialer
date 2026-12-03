package com.simsip.dialer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class DeveloperActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_developer)
        val ver = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (e: Exception) {
            "1.0"
        }
        findViewById<TextView>(R.id.tvVersion).text = "App Version $ver"
        findViewById<android.view.View>(R.id.btnWhatsapp).setOnClickListener {
            open("https://wa.me/8801711255427")
        }
        findViewById<android.view.View>(R.id.btnFacebook).setOnClickListener {
            open("https://www.facebook.com/share/1FFZnKk9qx/")
        }
    }

    private fun open(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            Toast.makeText(this, "লিংক খোলা যায়নি", Toast.LENGTH_SHORT).show()
        }
    }
}

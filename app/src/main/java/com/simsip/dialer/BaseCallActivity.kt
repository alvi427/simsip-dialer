package com.simsip.dialer

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/** সিম আর SIP দুই কলের একই ডিজাইনের ফুল স্ক্রিন ইন্টারফেসের কমন অংশ। */
abstract class BaseCallActivity : AppCompatActivity() {
    protected lateinit var ivAvatar: ImageView
    protected lateinit var tvName: TextView
    protected lateinit var tvNumber: TextView
    protected lateinit var tvState: TextView
    protected lateinit var tvTimer: TextView
    protected lateinit var btnAnswer: TextView
    protected lateinit var btnEnd: TextView
    protected lateinit var ctlMute: CtlButton
    protected lateinit var ctlKeypad: CtlButton
    protected lateinit var ctlSpeaker: CtlButton
    protected lateinit var ctlRecord: CtlButton
    protected lateinit var ctlHold: CtlButton
    protected lateinit var ctlAdd: CtlButton
    protected lateinit var gridPad: GridLayout
    protected lateinit var boxControls: View
    protected val ui = Handler(Looper.getMainLooper())
    private var shownNumber: String? = null

    private val tick = object : Runnable {
        override fun run() {
            render()
            ui.postDelayed(this, 1000)
        }
    }

    abstract fun render()
    abstract fun onDtmf(c: Char)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        setContentView(R.layout.activity_call)
        ivAvatar = findViewById(R.id.ivAvatar)
        tvName = findViewById(R.id.tvName)
        tvNumber = findViewById(R.id.tvNumber)
        tvState = findViewById(R.id.tvState)
        tvTimer = findViewById(R.id.tvTimer)
        btnAnswer = findViewById(R.id.btnAnswer)
        btnEnd = findViewById(R.id.btnEnd)
        ctlMute = findViewById(R.id.ctlMute)
        ctlKeypad = findViewById(R.id.ctlKeypad)
        ctlSpeaker = findViewById(R.id.ctlSpeaker)
        ctlRecord = findViewById(R.id.ctlRecord)
        ctlHold = findViewById(R.id.ctlHold)
        ctlAdd = findViewById(R.id.ctlAdd)
        gridPad = findViewById(R.id.gridPad)
        boxControls = findViewById(R.id.boxControls)

        buildDialpad(gridPad) { k -> onDtmf(k[0]) }
        ctlKeypad.setOnClickListener {
            gridPad.visibility = if (gridPad.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            render()
        }
    }

    override fun onStart() {
        super.onStart()
        ui.post(tick)
    }

    override fun onStop() {
        ui.removeCallbacks(tick)
        super.onStop()
    }

    protected fun showContact(number: String) {
        if (number == shownNumber) return
        shownNumber = number
        val info = ContactUtil.lookup(this, number)
        tvName.text = info.name ?: number
        tvNumber.text = if (info.name != null) number else ""
        if (info.photo != null) ivAvatar.setImageURI(info.photo) else ivAvatar.setImageResource(R.drawable.ic_avatar)
    }

    protected fun updateKeypadState() {
        ctlKeypad.setOn(gridPad.visibility == View.VISIBLE)
    }
}

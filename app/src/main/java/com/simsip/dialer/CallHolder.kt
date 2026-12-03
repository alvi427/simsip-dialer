package com.simsip.dialer

import android.telecom.Call

object CallHolder {
    private val calls = mutableListOf<Call>()
    var listener: (() -> Unit)? = null

    private val cb = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            listener?.invoke()
        }
    }

    fun add(c: Call) {
        calls.add(c)
        c.registerCallback(cb)
        listener?.invoke()
    }

    fun remove(c: Call) {
        c.unregisterCallback(cb)
        calls.remove(c)
        listener?.invoke()
    }

    fun current(): Call? =
        calls.firstOrNull { it.state == Call.STATE_RINGING } ?: calls.lastOrNull()
}

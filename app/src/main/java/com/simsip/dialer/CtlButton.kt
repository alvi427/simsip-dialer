package com.simsip.dialer

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

/** গোল ইমোজি বাটন + নিচে লেখা। চালু থাকলে উজ্জ্বল সবুজ। */
class CtlButton @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) :
    LinearLayout(ctx, attrs) {

    private val circle = TextView(ctx)
    private val lbl = TextView(ctx)

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        isClickable = true
        val d = resources.displayMetrics.density
        circle.gravity = Gravity.CENTER
        circle.textSize = 26f
        circle.setBackgroundResource(R.drawable.circle_off)
        lbl.textSize = 13f
        lbl.gravity = Gravity.CENTER
        lbl.setTextColor(Color.WHITE)
        addView(circle, LayoutParams((64 * d).toInt(), (64 * d).toInt()))
        val lp = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
        lp.topMargin = (4 * d).toInt()
        addView(lbl, lp)
        if (attrs != null) {
            val a = ctx.obtainStyledAttributes(attrs, R.styleable.CtlButton)
            circle.text = a.getString(R.styleable.CtlButton_ctlEmoji)
            lbl.text = a.getString(R.styleable.CtlButton_ctlLabel)
            a.recycle()
        }
    }

    fun setOn(on: Boolean) {
        circle.setBackgroundResource(if (on) R.drawable.circle_on else R.drawable.circle_off)
    }

    fun setEmoji(e: String) {
        circle.text = e
    }
}

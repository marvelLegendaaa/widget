package ru.schedule.widget

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import java.time.ZonedDateTime

class MainActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var tvStatus: TextView
    private lateinit var tvCurrent: TextView
    private lateinit var tvCountdown: TextView
    private lateinit var tvNext: TextView
    private lateinit var weekBox: LinearLayout
    private var lastKey = ""

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun card(bg: Int = Color.WHITE): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = GradientDrawable().apply {
            setColor(bg)
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), Color.parseColor("#DDDDDD"))
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) }
    }

    private fun text(s: String, size: Float, color: String, bold: Boolean = false) =
        TextView(this).apply {
            this.text = s
            textSize = size
            setTextColor(Color.parseColor(color))
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(20))
        }

        // Верхняя карточка: время + текущий/следующий урок
        val top = card()
        val clockRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        tvStatus = text("", 14f, "#757575").apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val clock = TextClock(this).apply {
            format12Hour = "HH:mm"
            format24Hour = "HH:mm"
            textSize = 34f
            setTextColor(Color.parseColor("#212121"))
            setTypeface(typeface, Typeface.BOLD)
        }
        clockRow.addView(tvStatus)
        clockRow.addView(clock)
        tvCurrent = text("", 26f, "#212121", true)
        tvCountdown = text("", 16f, "#424242")
        tvNext = text("", 16f, "#757575").apply { setPadding(0, dp(10), 0, 0) }
        top.addView(clockRow)
        top.addView(tvCurrent)
        top.addView(tvCountdown)
        top.addView(tvNext)
        root.addView(top)

        weekBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(weekBox)

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
        ScheduleWidget.update(this)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    private fun refresh() {
        val now = ZonedDateTime.now()
        val st = Schedule.compute(now)

        tvStatus.text = st.status
        tvCurrent.text = st.current
        tvNext.text = "Далее: ${st.next}"
        if (st.targetMillis != null) {
            val sec = ((st.targetMillis - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
            val time = if (sec >= 3600)
                "%d:%02d:%02d".format(sec / 3600, (sec % 3600) / 60, sec % 60)
            else "%d:%02d".format(sec / 60, sec % 60)
            tvCountdown.text = "$time ${st.countdownLabel}"
        } else {
            tvCountdown.text = ""
        }

        val key = "${st.dayIndex}/${st.lessonIndex}"
        if (key != lastKey) {
            lastKey = key
            buildWeek(st)
        }
    }

    private fun buildWeek(st: State) {
        weekBox.removeAllViews()
        for (d in Schedule.week.indices) {
            val isToday = d == st.dayIndex
            val c = card(if (isToday) Color.parseColor("#E6E6E6") else Color.WHITE)
            c.addView(text(Schedule.dayNames[d], 17f, "#212121", true).apply {
                setPadding(0, 0, 0, dp(6))
            })
            for ((i, name) in Schedule.week[d].withIndex()) {
                val current = isToday && i == st.lessonIndex
                val color = if (current) "#000000" else "#424242"
                val row = LinearLayout(this).apply {
                    setPadding(0, dp(3), 0, dp(3))
                }
                row.addView(text("${i + 1}", 14f, "#9E9E9E", current).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(22), ViewGroup.LayoutParams.WRAP_CONTENT)
                })
                val b = Schedule.bells[i]
                row.addView(text("${Schedule.fmt(b.first)}–${Schedule.fmt(b.second)}", 14f, "#757575", current).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(92), ViewGroup.LayoutParams.WRAP_CONTENT)
                })
                row.addView(text(name, 15f, color, current).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                c.addView(row)
            }
            weekBox.addView(c)
        }
    }
}

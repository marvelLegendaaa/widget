package ru.schedule.widget

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var pal: Palette
    private var lang = "ru"
    private var builtKey = ""
    private var weekKey = ""

    private lateinit var tvDate: TextView
    private lateinit var tvLabel: TextView
    private lateinit var tvFocus: TextView
    private lateinit var tvTime: TextView
    private lateinit var tvCountdown: TextView
    private lateinit var rowTime: Array<TextView>
    private lateinit var rowName: Array<TextView>
    private lateinit var weekBox: LinearLayout

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000)
        }
    }

    private val match = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

    private fun dp(v: Int) = Ui.dp(this, v)
    private fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)
    private fun round(color: Int, r: Int, line: Int? = null) = Ui.round(this, color, r, line)

    private fun tv(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun currentKey() =
        Prefs.lang(this) + "|" + Prefs.theme(this) + "|" + resources.configuration.uiMode

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
    }

    override fun onResume() {
        super.onResume()
        if (currentKey() != builtKey) buildUi()
        handler.post(tick)
        ScheduleWidget.update(this)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    private fun buildUi() {
        pal = Palettes.resolve(this)
        lang = Prefs.lang(this)
        builtKey = currentKey()
        weekKey = ""
        Ui.applyWindow(this, pal)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }

        // Шапка: время, дата и кнопка настроек
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val headLeft = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = lp(0, wrap, 1f)
        }
        val clock = TextClock(this).apply {
            format12Hour = "HH:mm"
            format24Hour = "HH:mm"
            textSize = 40f
            setTextColor(pal.text)
            setTypeface(typeface, Typeface.BOLD)
        }
        tvDate = tv("", 14f, pal.sub)
        headLeft.addView(clock)
        headLeft.addView(tvDate)
        val gear = GearView(this, pal.text).apply {
            layoutParams = lp(dp(44), dp(44))
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }
        header.addView(headLeft)
        header.addView(gear)
        root.addView(header)

        // Верхняя карточка: главный урок слева, «Дальше» справа
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = round(pal.surface, 26, pal.line)
            layoutParams = lp(match, wrap).apply {
                topMargin = dp(16)
                bottomMargin = dp(14)
            }
        }

        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = lp(0, wrap, 1.2f)
        }
        tvLabel = tv("", 11f, pal.sub).apply { letterSpacing = 0.05f }
        tvFocus = tv("", 20f, pal.text, true).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(4), 0, 0)
        }
        tvTime = tv("", 32f, pal.text, true)
        tvCountdown = tv("", 15f, pal.accent, true).apply { setPadding(0, dp(2), 0, 0) }
        left.addView(tvLabel)
        left.addView(tvFocus)
        left.addView(tvTime)
        left.addView(tvCountdown)

        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = round(pal.surface2, 20)
            layoutParams = lp(0, wrap, 1f).apply { marginStart = dp(12) }
        }
        right.addView(tv(tr(lang, "ДАЛЬШЕ", "LATER"), 11f, pal.sub).apply { letterSpacing = 0.05f })
        rowTime = Array(3) { tv("", 12f, pal.sub).apply { minWidth = dp(42) } }
        rowName = Array(3) {
            tv("", 14f, pal.text, true).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = lp(0, wrap, 1f)
            }
        }
        for (i in 0..2) {
            val r = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, 0)
            }
            r.addView(rowTime[i])
            r.addView(rowName[i])
            right.addView(r)
        }

        top.addView(left)
        top.addView(right)
        root.addView(top)

        weekBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(weekBox)

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        })
    }

    private fun refresh() {
        val now = ZonedDateTime.now()
        val st = Schedule.compute(now, lang)

        tvDate.text = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag(lang))
            .format(now).replaceFirstChar { it.uppercase() }

        tvLabel.text = st.label
        tvFocus.text = st.focus.name
        tvTime.text = st.focus.range
        if (st.targetMillis != null) {
            val sec = ((st.targetMillis - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
            val time = if (sec >= 3600)
                "%d:%02d:%02d".format(sec / 3600, (sec % 3600) / 60, sec % 60)
            else "%d:%02d".format(sec / 60, sec % 60)
            tvCountdown.text = "$time  ${st.countdownLabel}"
        } else {
            tvCountdown.text = st.focus.day
        }

        for (i in 0..2) {
            val slot = st.later.getOrNull(i)
            rowName[i].text = slot?.name ?: ""
            rowTime[i].text =
                if (slot == null) "" else if (slot.isToday) slot.start else "${slot.shortDay} ${slot.start}"
        }

        val key = "${st.dayIndex}/${st.lessonIndex}"
        if (key != weekKey) {
            weekKey = key
            buildWeek(st)
        }
    }

    private fun buildWeek(st: State) {
        weekBox.removeAllViews()
        for (d in Schedule.week.indices) {
            val isToday = d == st.dayIndex
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(12))
                background = round(if (isToday) pal.surface2 else pal.surface, 22, pal.line)
                layoutParams = lp(match, wrap).apply { bottomMargin = dp(12) }
            }
            c.addView(tv(Schedule.dayName(d, lang), 17f, pal.text, true).apply {
                setPadding(0, 0, 0, dp(6))
            })
            for ((i, ruName) in Schedule.week[d].withIndex()) {
                val current = isToday && i == st.lessonIndex
                val row = LinearLayout(this).apply { setPadding(0, dp(4), 0, dp(4)) }
                row.addView(tv("${i + 1}", 14f, pal.sub, current).apply {
                    layoutParams = lp(dp(22), wrap)
                })
                val b = Schedule.bells[i]
                row.addView(tv("${Schedule.fmt(b.first)}–${Schedule.fmt(b.second)}", 14f, pal.sub, current).apply {
                    layoutParams = lp(dp(94), wrap)
                })
                row.addView(tv(Schedule.name(ruName, lang), 15f, pal.text, current).apply {
                    layoutParams = lp(0, wrap, 1f)
                })
                c.addView(row)
            }
            weekBox.addView(c)
        }
    }
}

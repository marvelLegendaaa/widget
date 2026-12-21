package ru.schedule.widget

import android.app.Activity
import android.app.TimePickerDialog
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Время начала и конца каждого урока. Изменения сохраняются сразу. */
class BellsActivity : Activity() {

    private lateinit var pal: Palette
    private var lang = "ru"
    private lateinit var box: LinearLayout
    private var list = mutableListOf<Pair<Int, Int>>()

    private val match = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

    private fun dp(v: Int) = Ui.dp(this, v)

    private fun tv(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun btn(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 16f
        gravity = Gravity.CENTER
        setTextColor(pal.text)
        setTypeface(typeface, Typeface.BOLD)
        background = Ui.glass(this@BellsActivity, pal, 16, false)
        setPadding(dp(12), dp(14), dp(12), dp(14))
        layoutParams = LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(10) }
        setOnClickListener { onClick() }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    /** Меньше уроков, чем в расписании, быть не может. */
    private fun minCount() = maxOf(1, Schedule.week.maxOf { it.size })

    private fun persist() {
        Prefs.setBells(this, list)
        Schedule.load(this)
        ScheduleWidget.update(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pal = Palettes.resolve(this)
        lang = Prefs.lang(this)
        Ui.applyWindow(this, pal)
        Schedule.load(this)
        list = Schedule.bells.toMutableList()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }

        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = dp(12) }
        }
        header.addView(tv("←", 28f, pal.text).apply {
            gravity = Gravity.CENTER
            background = Ui.glass(this@BellsActivity, pal, 22, false)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(12) }
            setOnClickListener { finish() }
        })
        header.addView(tv(tr(lang, "Время уроков", "Lesson times"), 24f, pal.text, true))
        root.addView(header)

        root.addView(
            tv(
                tr(
                    lang,
                    "Нажмите на время, чтобы изменить его. Расписание на виджете и в приложении подстроится.",
                    "Tap a time to change it. The widget and the app will follow."
                ),
                13f, pal.sub
            ).apply { setPadding(dp(4), 0, dp(4), dp(12)) }
        )

        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(box)

        root.addView(btn(tr(lang, "Добавить урок", "Add a lesson")) {
            if (list.size >= ScheduleParser.MAX_LESSONS) {
                toast(tr(lang, "Больше ${ScheduleParser.MAX_LESSONS} уроков нельзя", "No more than ${ScheduleParser.MAX_LESSONS} lessons"))
            } else {
                list = Schedule.extend(list, list.size + 1).toMutableList()
                persist()
                render()
            }
        })
        root.addView(btn(tr(lang, "Убрать последний урок", "Remove the last lesson")) {
            if (list.size <= minCount()) {
                toast(tr(lang, "В расписании есть уроки с такими номерами", "Your schedule uses these lesson numbers"))
            } else {
                list.removeAt(list.size - 1)
                persist()
                render()
            }
        })
        root.addView(btn(tr(lang, "Вернуть стандартное время", "Restore default times")) {
            Prefs.setBells(this, null)
            Schedule.load(this)
            list = Schedule.bells.toMutableList()
            ScheduleWidget.update(this)
            render()
        })

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        })
        render()
    }

    private fun render() {
        box.removeAllViews()
        for (i in list.indices) {
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = Ui.glass(this@BellsActivity, pal, 18, false)
                layoutParams = LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = dp(10) }
            }
            row.addView(tv("${i + 1}", 14f, pal.text, true).apply {
                gravity = Gravity.CENTER
                background = Ui.glass(this@BellsActivity, pal, 8, false)
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(14) }
            })
            row.addView(timeChip(i, true))
            row.addView(tv("–", 18f, pal.sub).apply {
                setPadding(dp(10), 0, dp(10), 0)
            })
            row.addView(timeChip(i, false))
            box.addView(row)
        }
    }

    private fun timeChip(i: Int, isStart: Boolean) = tv(
        Schedule.fmt(if (isStart) list[i].first else list[i].second), 18f, pal.text, true
    ).apply {
        gravity = Gravity.CENTER
        setPadding(dp(14), dp(8), dp(14), dp(8))
        background = Ui.glass(this@BellsActivity, pal, 12, true)
        setOnClickListener { pickTime(i, isStart) }
    }

    private fun pickTime(i: Int, isStart: Boolean) {
        val cur = if (isStart) list[i].first else list[i].second
        TimePickerDialog(this, { _, h, m ->
            val v = h * 60 + m
            val ns = if (isStart) v else list[i].first
            val ne = if (isStart) list[i].second else v
            if (ne <= ns) {
                toast(tr(lang, "Конец урока должен быть позже начала", "The end must be after the start"))
            } else {
                list[i] = ns to ne
                persist()
                render()
            }
        }, cur / 60, cur % 60, true).show()
    }
}

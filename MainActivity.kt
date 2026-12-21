package ru.schedule.widget

import android.app.Activity
import android.content.Intent
import android.graphics.Outline
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.ImageView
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
    private lateinit var tvTile: TextView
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

    private fun tv(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    /** Стеклянная плитка с короткой надписью (номер урока / день недели). */
    private fun tile(size: Int, textSize: Float, strong: Boolean = false) = TextView(this).apply {
        gravity = Gravity.CENTER
        this.textSize = textSize
        setTextColor(pal.text)
        setTypeface(typeface, Typeface.BOLD)
        background = Ui.glass(this@MainActivity, pal, 8, strong)
        layoutParams = lp(dp(size), dp(size))
    }

    /** Ключ, при смене которого интерфейс нужно собрать заново. */
    private fun currentKey() =
        Prefs.lang(this) + "|" + Prefs.theme(this) + "|" + resources.configuration.uiMode +
            "|" + (Prefs.customSchedule(this)?.hashCode() ?: 0) +
            "|" + Prefs.bellsKey(this) +
            "|" + Prefs.imageFile(this).lastModified()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Schedule.load(this)
        buildUi()
    }

    override fun onResume() {
        super.onResume()
        Schedule.load(this)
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
            background = Ui.glass(this@MainActivity, pal, 22, false)
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }
        header.addView(headLeft)
        header.addView(gear)
        root.addView(header)

        // Верхняя карточка: главный урок слева, «Дальше» справа
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = Ui.glass(this@MainActivity, pal, 26, true)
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
        tvTile = tile(30, 14f)
        tvFocus = tv("", 19f, pal.text, true).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = lp(0, wrap, 1f).apply { marginStart = dp(10) }
        }
        val focusRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, 0)
        }
        focusRow.addView(tvTile)
        focusRow.addView(tvFocus)
        tvTime = tv("", 30f, pal.text, true)
        tvCountdown = tv("", 15f, pal.accent, true).apply { setPadding(0, dp(2), 0, 0) }
        left.addView(tvLabel)
        left.addView(focusRow)
        left.addView(tvTime)
        left.addView(tvCountdown)

        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = Ui.glass(this@MainActivity, pal, 20, false)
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
        tvTime.textSize = 30f
        when {
            st.noSchedule -> {
                tvTile.text = "+"
                tvFocus.text = Schedule.emptyTitle(lang)
                tvTime.textSize = 22f
                tvTime.text = Schedule.emptyHint(lang)
                tvCountdown.text = ""
            }
            st.dayOff -> {
                // Выходной: день недели в плитке, «Сегодня выходной» и «Отдыхай!»
                tvTile.text = Schedule.shortDayName(now.dayOfWeek.value - 1, lang)
                tvFocus.text = Schedule.offTitle(lang)
                tvTime.text = Schedule.offCheer(lang)
                tvCountdown.text = Schedule.offNext(st, lang)
            }
            st.done -> {
                // Последний урок закончился
                tvTile.text = Schedule.shortDayName(now.dayOfWeek.value - 1, lang)
                tvFocus.text = Schedule.doneTitle(lang)
                tvTime.textSize = 22f
                tvTime.text = Schedule.doneCheer(lang) + " " + Schedule.doneHome(lang)
                tvCountdown.text = Schedule.offNext(st, lang)
            }
            else -> {
                tvTile.text = st.focus.num.toString()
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
            }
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
        val week = Schedule.week
        val bells = Schedule.bells

        if (Schedule.isEmpty) {
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(18), dp(18), dp(18))
                background = Ui.glass(this@MainActivity, pal, 22, true)
                layoutParams = lp(match, wrap).apply { bottomMargin = dp(12) }
            }
            c.addView(tv(tr(lang, "Расписания пока нет", "No schedule yet"), 18f, pal.text, true))
            c.addView(tv(
                tr(
                    lang,
                    "Введите его вручную или загрузите из txt-файла. После этого оно появится и здесь, и на виджете.",
                    "Type it in or load a txt file. After that it will appear here and on the widget."
                ), 14f, pal.sub
            ).apply { setPadding(0, dp(6), 0, dp(14)) })
            c.addView(TextView(this).apply {
                text = tr(lang, "Добавить расписание", "Add a schedule")
                textSize = 16f
                gravity = Gravity.CENTER
                setTextColor(pal.text)
                setTypeface(typeface, Typeface.BOLD)
                background = Ui.glass(this@MainActivity, pal, 16, true)
                setPadding(dp(12), dp(14), dp(12), dp(14))
                setOnClickListener { startActivity(Intent(this@MainActivity, ScheduleEditActivity::class.java)) }
            })
            weekBox.addView(c)
        }
        for (d in week.indices) {
            if (Schedule.isEmpty) break
            val isToday = d == st.dayIndex
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(12))
                background = Ui.glass(this@MainActivity, pal, 22, isToday)
                layoutParams = lp(match, wrap).apply { bottomMargin = dp(12) }
            }
            c.addView(tv(Schedule.dayName(d, lang), 17f, pal.text, true).apply {
                setPadding(0, 0, 0, dp(6))
            })
            if (week[d].isEmpty()) {
                c.addView(tv(tr(lang, "Уроков нет", "No lessons"), 14f, pal.sub).apply {
                    setPadding(0, dp(4), 0, dp(4))
                })
            }
            for ((i, ruName) in week[d].withIndex()) {
                val current = isToday && i == st.lessonIndex
                val row = LinearLayout(this).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(4), 0, dp(4))
                }
                row.addView(tile(26, 12f, current).apply {
                    text = "${i + 1}"
                    layoutParams = lp(dp(26), dp(26)).apply { marginEnd = dp(10) }
                })
                val b = bells[i]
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

        // Фото расписания, если пользователь его добавил
        val img = Prefs.imageFile(this)
        val bmp = if (img.exists()) ImageStore.load(img, 1080) else null
        if (bmp != null) {
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(16))
                background = Ui.glass(this@MainActivity, pal, 22, false)
                layoutParams = lp(match, wrap).apply { bottomMargin = dp(12) }
                setOnClickListener { startActivity(Intent(this@MainActivity, ImageActivity::class.java)) }
            }
            c.addView(tv(tr(lang, "Фото расписания", "Schedule photo"), 17f, pal.text, true).apply {
                setPadding(0, 0, 0, dp(10))
            })
            c.addView(ImageView(this).apply {
                setImageBitmap(bmp)
                adjustViewBounds = true
                maxHeight = dp(320)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = lp(match, wrap)
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, dp(12).toFloat())
                    }
                }
                clipToOutline = true
            })
            c.addView(tv(tr(lang, "Нажмите, чтобы открыть", "Tap to open"), 12f, pal.sub).apply {
                setPadding(0, dp(8), 0, 0)
            })
            weekBox.addView(c)
        }
    }
}

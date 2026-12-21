package ru.schedule.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.time.ZonedDateTime

class ScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        update(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, manager, appWidgetId, newOptions)
        update(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> update(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "ru.schedule.widget.REFRESH"

        fun update(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ScheduleWidget::class.java))
            if (ids.isEmpty()) return

            Schedule.load(context)
            val now = ZonedDateTime.now()
            val lang = Prefs.lang(context)
            val pal = Palettes.resolve(context)
            val st = Schedule.compute(now, lang)

            for (id in ids) {
                manager.updateAppWidget(id, build(context, manager, id, st, lang, pal))
            }
            scheduleNext(context, Schedule.nextRefreshMillis(now, st))
        }

        private fun build(
            context: Context, manager: AppWidgetManager, id: Int,
            st: State, lang: String, pal: Palette
        ): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_schedule)
            val rest = st.dayOff || st.done   // выходной или уроки уже закончились
            val dow = ZonedDateTime.now().dayOfWeek.value - 1

            // ---- «Стекло»: рисуем фон под реальный размер виджета ----
            val dens = context.resources.displayMetrics.density
            val o = manager.getAppWidgetOptions(id)
            val wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320).coerceAtLeast(120)
            val hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 130).coerceAtLeast(70)
            val k = dens * minOf(1f, 1000f / (wDp * dens))          // dp -> px (с ограничением размера)

            val panel = Glass.panel((wDp * k).toInt(), (hDp * k).toInt(), 24 * k, 1.6f * k, pal)
            v.setImageViewBitmap(R.id.w_bg, panel)

            val cardW = ((wDp - 24 - 2 - 10) / 2.2f).coerceAtLeast(60f)
            val cardH = (hDp - 24).toFloat().coerceAtLeast(40f)
            v.setImageViewBitmap(
                R.id.w_card_bg,
                Glass.card((cardW * k).toInt(), (cardH * k).toInt(), 18 * k, 1.2f * k, pal)
            )
            v.setImageViewBitmap(
                R.id.w_tile_bg,
                Glass.card((26 * k).toInt(), (26 * k).toInt(), 8 * k, 1.1f * k, pal)
            )

            // ---- Левая часть ----
            v.setTextViewText(R.id.w_label, st.label)
            v.setTextColor(R.id.w_label, pal.sub)
            // В покое (выходной / уроки окончены) в плитке — день недели
            v.setTextViewText(
                R.id.w_tile_num,
                if (rest) Schedule.shortDayName(dow, lang) else st.focus.num.toString()
            )
            v.setTextColor(R.id.w_tile_num, pal.text)
            v.setTextViewText(
                R.id.w_current,
                when {
                    st.dayOff -> Schedule.offShort(lang)
                    st.done -> Schedule.doneCheer(lang)
                    else -> st.focus.name
                }
            )
            v.setTextColor(R.id.w_current, pal.text)
            v.setTextViewText(
                R.id.w_time,
                when {
                    st.dayOff -> Schedule.offCheer(lang)
                    st.done -> Schedule.doneHome(lang)
                    else -> st.focus.range
                }
            )
            if (st.done) v.setTextViewTextSize(R.id.w_time, TypedValue.COMPLEX_UNIT_SP, 20f)
            v.setTextColor(R.id.w_time, pal.text)
            v.setTextColor(R.id.w_timer, pal.accent)
            v.setTextColor(R.id.w_timer_label, pal.sub)

            if (st.noSchedule) {
                // Расписание ещё не добавлено: одна подсказка вместо урока и таймера
                v.setViewVisibility(R.id.w_row, View.GONE)
                v.setViewVisibility(R.id.w_time, View.GONE)
                v.setViewVisibility(R.id.w_timer_row, View.GONE)
                v.setViewVisibility(R.id.w_msg, View.VISIBLE)
                v.setTextViewText(R.id.w_msg, Schedule.emptyWidget(lang))
                v.setTextColor(R.id.w_msg, pal.text)
                v.setChronometer(R.id.w_timer, SystemClock.elapsedRealtime(), null, false)
            } else if (st.targetMillis != null) {
                val base = SystemClock.elapsedRealtime() + (st.targetMillis - System.currentTimeMillis())
                v.setChronometerCountDown(R.id.w_timer, true)
                v.setChronometer(R.id.w_timer, base, null, true)
                v.setViewVisibility(R.id.w_timer, View.VISIBLE)
                v.setTextViewText(R.id.w_timer_label, st.countdownLabel)
            } else {
                v.setChronometer(R.id.w_timer, SystemClock.elapsedRealtime(), null, false)
                v.setViewVisibility(R.id.w_timer, View.GONE)
                v.setTextViewText(
                    R.id.w_timer_label,
                    if (rest) Schedule.offNext(st, lang) else st.focus.day
                )
            }

            // ---- Правая карточка ----
            v.setTextViewText(R.id.w_later_title, tr(lang, "ДАЛЬШЕ", "LATER"))
            v.setTextColor(R.id.w_later_title, pal.sub)
            v.setTextColor(R.id.w_clock, pal.text)

            val names = intArrayOf(R.id.r1_name, R.id.r2_name, R.id.r3_name)
            val times = intArrayOf(R.id.r1_time, R.id.r2_time, R.id.r3_time)
            for (i in 0..2) {
                val slot = st.later.getOrNull(i)
                v.setTextViewText(names[i], slot?.name ?: "")
                v.setTextViewText(
                    times[i],
                    if (slot == null) "" else if (slot.isToday) slot.start else "${slot.shortDay} ${slot.start}"
                )
                v.setTextColor(names[i], pal.text)
                v.setTextColor(times[i], pal.sub)
            }

            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            v.setOnClickPendingIntent(R.id.w_root, open)
            return v
        }

        private fun scheduleNext(context: Context, atMillis: Long) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(
                context, 1,
                Intent(context, ScheduleWidget::class.java).setAction(ACTION_REFRESH),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val canExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            }
        }
    }
}

/** Рисует «стеклянные» фоны: градиент, блик, свечение и градиентную обводку. */
object Glass {

    private val WHITE0 = Color.argb(0, 255, 255, 255)

    private fun a(alpha: Int, c: Int) = Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c))

    private fun strokeColors(pal: Palette, strong: Boolean): IntArray =
        if (pal.light) intArrayOf(
            Color.argb(255, 255, 255, 255),
            Color.argb(if (strong) 28 else 22, 0, 0, 0),
            Color.argb(if (strong) 75 else 55, 0, 0, 0)
        ) else intArrayOf(
            Color.argb(if (strong) 230 else 190, 255, 255, 255),
            Color.argb(28, 255, 255, 255),
            Color.argb(if (strong) 125 else 95, 255, 255, 255)
        )

    private fun stroke(c: Canvas, p: Paint, rect: RectF, r: Float, sw: Float, pal: Palette, strong: Boolean) {
        p.shader = LinearGradient(
            0f, 0f, rect.right + sw / 2, rect.bottom + sw / 2,
            strokeColors(pal, strong), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        p.style = Paint.Style.STROKE
        p.strokeWidth = sw
        c.drawRoundRect(rect, r, r, p)
    }

    /** Большая панель виджета. */
    fun panel(w: Int, h: Int, r: Float, sw: Float, pal: Palette): Bitmap {
        val bmp = Bitmap.createBitmap(w.coerceAtLeast(2), h.coerceAtLeast(2), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val fw = bmp.width.toFloat()
        val fh = bmp.height.toFloat()
        val rect = RectF(sw / 2, sw / 2, fw - sw / 2, fh - sw / 2)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // основа: полупрозрачный диагональный градиент
        p.shader = LinearGradient(0f, 0f, fw, fh, a(0xCC, pal.g1), a(0xC0, pal.g2), Shader.TileMode.CLAMP)
        c.drawRoundRect(rect, r, r, p)

        val clip = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
        c.save()
        c.clipPath(clip)
        // блик сверху
        p.shader = LinearGradient(
            0f, 0f, 0f, fh * 0.6f,
            Color.argb(if (pal.light) 140 else 60, 255, 255, 255), WHITE0, Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, fw, fh, p)
        // мягкое свечение в левом верхнем углу
        if (!pal.light) {
            p.shader = RadialGradient(fw * 0.15f, 0f, fw * 0.6f, Color.argb(75, 255, 255, 255), WHITE0, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, fw, fh, p)
        }
        // лёгкая тень снизу
        p.shader = LinearGradient(
            0f, fh * 0.5f, 0f, fh,
            Color.argb(0, 0, 0, 0), Color.argb(if (pal.light) 22 else 50, 0, 0, 0), Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, fw, fh, p)
        c.restore()

        stroke(c, p, rect, r, sw, pal, true)
        return bmp
    }

    /** Вложенная карточка / плитка с номером урока. */
    fun card(w: Int, h: Int, r: Float, sw: Float, pal: Palette): Bitmap {
        val bmp = Bitmap.createBitmap(w.coerceAtLeast(2), h.coerceAtLeast(2), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val fw = bmp.width.toFloat()
        val fh = bmp.height.toFloat()
        val rect = RectF(sw / 2, sw / 2, fw - sw / 2, fh - sw / 2)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        p.shader = if (pal.light)
            LinearGradient(0f, 0f, fw, fh, a(0xB8, pal.surface2), a(0x80, pal.surface2), Shader.TileMode.CLAMP)
        else
            LinearGradient(0f, 0f, fw, fh, Color.argb(0x3A, 255, 255, 255), Color.argb(0x14, 255, 255, 255), Shader.TileMode.CLAMP)
        c.drawRoundRect(rect, r, r, p)

        val clip = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
        c.save()
        c.clipPath(clip)
        p.shader = LinearGradient(
            0f, 0f, 0f, fh * 0.55f,
            Color.argb(if (pal.light) 110 else 45, 255, 255, 255), WHITE0, Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, fw, fh, p)
        c.restore()

        stroke(c, p, rect, r, sw, pal, false)
        return bmp
    }
}

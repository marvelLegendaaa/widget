package ru.schedule.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.time.ZonedDateTime

class ScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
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

            val now = ZonedDateTime.now()
            val lang = Prefs.lang(context)
            val pal = Palettes.resolve(context)
            val st = Schedule.compute(now, lang)

            val v = RemoteViews(context.packageName, R.layout.widget_schedule)

            // Цвета темы
            v.setInt(R.id.w_bg, "setColorFilter", pal.surface)
            v.setInt(R.id.w_card_bg, "setColorFilter", pal.surface2)

            // Левая часть
            v.setTextViewText(R.id.w_label, st.label)
            v.setTextColor(R.id.w_label, pal.sub)
            v.setTextViewText(R.id.w_current, st.focus.name)
            v.setTextColor(R.id.w_current, pal.text)
            v.setTextViewText(R.id.w_time, st.focus.range)
            v.setTextColor(R.id.w_time, pal.text)
            v.setTextColor(R.id.w_timer, pal.accent)
            v.setTextColor(R.id.w_timer_label, pal.sub)

            if (st.targetMillis != null) {
                val base = SystemClock.elapsedRealtime() + (st.targetMillis - System.currentTimeMillis())
                v.setChronometerCountDown(R.id.w_timer, true)
                v.setChronometer(R.id.w_timer, base, null, true)
                v.setViewVisibility(R.id.w_timer, View.VISIBLE)
                v.setTextViewText(R.id.w_timer_label, st.countdownLabel)
            } else {
                v.setChronometer(R.id.w_timer, SystemClock.elapsedRealtime(), null, false)
                v.setViewVisibility(R.id.w_timer, View.GONE)
                v.setTextViewText(R.id.w_timer_label, st.focus.day)
            }

            // Правая карточка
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

            manager.updateAppWidget(ids, v)
            scheduleNext(context, Schedule.nextRefreshMillis(now, st))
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

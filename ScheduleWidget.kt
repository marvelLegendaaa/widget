package ru.schedule.widget

import java.time.LocalDate
import java.time.ZonedDateTime

/** Одна строка «Дальше»: название и время (с днём, если не сегодня). */
data class Slot(val name: String, val time: String, val day: String)

data class State(
    val status: String,
    val current: String,
    val next: String,
    val countdownLabel: String,
    val targetMillis: Long?,   // когда закончится текущее состояние (для таймера)
    val dayIndex: Int,         // 0 = пн ... 4 = пт, -1 = выходной
    val lessonIndex: Int,      // номер текущего урока (с 0) или -1
    // --- для виджета ---
    val label: String,         // «СЕЙЧАС · 3 УРОК» / «СЛЕДУЮЩИЙ УРОК»
    val focus: Slot,           // главный урок (текущий или ближайший)
    val later: List<Slot>      // три урока после него
)

object Schedule {

    val dayNames = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница")

    private fun t(h: Int, m: Int) = h * 60 + m

    /** Звонки: начало и конец урока в минутах от полуночи. */
    val bells = listOf(
        t(8, 45) to t(9, 25),
        t(9, 30) to t(10, 10),
        t(10, 25) to t(10, 55),
        t(11, 15) to t(11, 55),
        t(12, 5) to t(12, 45),
        t(12, 50) to t(13, 30),
        t(13, 35) to t(14, 15),
        t(14, 20) to t(15, 0)
    )

    /** Расписание. Чтобы что-то поменять, правьте названия здесь. */
    val week: List<List<String>> = listOf(
        // Понедельник
        listOf("Внеурочка", "Английский", "ОБЗР", "Алгебра", "Русский", "Литература", "Физика", "Физкультура"),
        // Вторник
        listOf("Биология", "Английский", "Ест. / Фин. грамотность", "Труд", "Информатика", "Геометрия", "История", "Юный химик"),
        // Среда
        listOf("География", "История", "Химия", "Русский", "Алгебра", "Вероятность и статистика", "Физкультура", "Конструирование и моделирование"),
        // Четверг
        listOf("Английский", "Биология", "Геометрия", "Россия — мои горизонты", "Русский", "Физика", "География", "Волейбол"),
        // Пятница
        listOf("История", "Алгебра", "Химия", "Литература", "Л/А", "Музыка", "Информатика")
    )

    private fun millisAt(now: ZonedDateTime, secOfDay: Int): Long =
        now.toLocalDate().atStartOfDay(now.zone).plusSeconds(secOfDay.toLong())
            .toInstant().toEpochMilli()

    private fun dayLabel(d: LocalDate, today: LocalDate) = when (d) {
        today -> "Сегодня"
        today.plusDays(1) -> "Завтра"
        else -> dayNames[d.dayOfWeek.value - 1]
    }

    /** [count] уроков подряд, начиная с урока [startIdx] даты [from] (выходные пропускаются). */
    private fun slotsFrom(from: LocalDate, today: LocalDate, startIdx: Int, count: Int): List<Slot> {
        val out = mutableListOf<Slot>()
        var d = from
        var i = startIdx
        while (out.size < count) {
            if (d.dayOfWeek.value <= 5) {
                val lessons = week[d.dayOfWeek.value - 1]
                while (i < lessons.size && out.size < count) {
                    val b = bells[i]
                    out.add(Slot(lessons[i], "${fmt(b.first)} – ${fmt(b.second)}", dayLabel(d, today)))
                    i++
                }
            }
            d = d.plusDays(1)
            i = 0
        }
        return out
    }

    fun compute(now: ZonedDateTime = ZonedDateTime.now()): State {
        val today = now.toLocalDate()
        val day = now.dayOfWeek.value - 1
        val sod = now.toLocalTime().toSecondOfDay()

        if (day in 0..4) {
            val lessons = week[day]
            for (i in lessons.indices) {
                val s = bells[i].first * 60
                val e = bells[i].second * 60
                if (sod < s) {
                    val slots = slotsFrom(today, today, i, 4)
                    return State(
                        if (i == 0) "До начала уроков" else "Перемена",
                        "—", lessons[i], "до начала урока",
                        millisAt(now, s), day, -1,
                        "СЛЕДУЮЩИЙ УРОК", slots[0], slots.drop(1)
                    )
                }
                if (sod < e) {
                    val next = lessons.getOrNull(i + 1) ?: "уроки закончатся"
                    val slots = slotsFrom(today, today, i, 4)
                    return State(
                        "Сейчас · ${i + 1} урок",
                        lessons[i], next, "до конца урока",
                        millisAt(now, e), day, i,
                        "СЕЙЧАС · ${i + 1} УРОК", slots[0], slots.drop(1)
                    )
                }
            }
        }

        // Уроки закончились или выходной — показываем ближайший учебный день
        var d = today
        do { d = d.plusDays(1) } while (d.dayOfWeek.value > 5)
        val idx = d.dayOfWeek.value - 1
        val slots = slotsFrom(d, today, 0, 4)
        return State(
            if (day in 0..4) "Уроки закончились" else "Выходной",
            "—", "${dayNames[idx]}: ${week[idx][0]}", "",
            null, day, -1,
            "СЛЕДУЮЩИЙ УРОК", slots[0], slots.drop(1)
        )
    }

    /** Когда в следующий раз нужно обновить виджет. */
    fun nextRefreshMillis(now: ZonedDateTime, state: State): Long =
        state.targetMillis
            ?: now.toLocalDate().plusDays(1).atStartOfDay(now.zone).plusMinutes(1)
                .toInstant().toEpochMilli()

    fun fmt(minutes: Int) = "%d:%02d".format(minutes / 60, minutes % 60)
}

package ru.schedule.widget

import java.time.LocalDate
import java.time.ZonedDateTime

/** Один урок для показа: название, время, день. */
data class Slot(
    val name: String,
    val range: String,      // «8:45 – 9:25»
    val start: String,      // «8:45»
    val day: String,        // «Сегодня» / «Завтра» / «Среда»
    val shortDay: String,   // «Ср»
    val isToday: Boolean,
    val num: Int            // номер урока (с 1)
)

data class State(
    val label: String,          // «СЕЙЧАС · 3 УРОК» / «СЛЕДУЮЩИЙ УРОК»
    val countdownLabel: String, // «до конца урока»
    val targetMillis: Long?,    // момент, до которого идёт таймер
    val dayIndex: Int,          // 0 = пн ... 4 = пт, -1 = выходной
    val lessonIndex: Int,       // идущий урок (с 0) или -1
    val focus: Slot,            // главный урок
    val later: List<Slot>       // три урока после него
)

object Schedule {

    private val dayRu = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница")
    private val dayEn = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday")
    private val shortRu = listOf("Пн", "Вт", "Ср", "Чт", "Пт")
    private val shortEn = listOf("Mon", "Tue", "Wed", "Thu", "Fri")

    fun dayName(i: Int, lang: String) = if (lang == "en") dayEn[i] else dayRu[i]
    private fun shortName(i: Int, lang: String) = if (lang == "en") shortEn[i] else shortRu[i]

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

    /** Расписание (названия по-русски). Чтобы что-то поменять, правьте здесь. */
    val week: List<List<String>> = listOf(
        listOf("Внеурочка", "Английский", "ОБЗР", "Алгебра", "Русский", "Литература", "Физика", "Физкультура"),
        listOf("Биология", "Английский", "Ест. / Фин. грамотность", "Труд", "Информатика", "Геометрия", "История", "Юный химик"),
        listOf("География", "История", "Химия", "Русский", "Алгебра", "Вероятность и статистика", "Физкультура", "Конструирование и моделирование"),
        listOf("Английский", "Биология", "Геометрия", "Россия — мои горизонты", "Русский", "Физика", "География", "Волейбол"),
        listOf("История", "Алгебра", "Химия", "Литература", "Л/А", "Музыка", "Информатика")
    )

    /** Английские названия предметов. */
    private val en = mapOf(
        "Внеурочка" to "Extracurricular",
        "Английский" to "English",
        "ОБЗР" to "Life Safety (OBZR)",
        "Алгебра" to "Algebra",
        "Русский" to "Russian",
        "Литература" to "Literature",
        "Физика" to "Physics",
        "Физкультура" to "PE",
        "Биология" to "Biology",
        "Ест. / Фин. грамотность" to "Science / Fin. literacy",
        "Труд" to "Technology",
        "Информатика" to "Computer Science",
        "Геометрия" to "Geometry",
        "История" to "History",
        "Юный химик" to "Young Chemist",
        "География" to "Geography",
        "Химия" to "Chemistry",
        "Вероятность и статистика" to "Probability & Statistics",
        "Конструирование и моделирование" to "Design & Modeling",
        "Россия — мои горизонты" to "Russia: My Horizons",
        "Волейбол" to "Volleyball",
        "Л/А" to "L/A",
        "Музыка" to "Music"
    )

    fun name(ru: String, lang: String) = if (lang == "en") (en[ru] ?: ru) else ru

    private fun millisAt(now: ZonedDateTime, secOfDay: Int): Long =
        now.toLocalDate().atStartOfDay(now.zone).plusSeconds(secOfDay.toLong())
            .toInstant().toEpochMilli()

    private fun dayLabel(d: LocalDate, today: LocalDate, lang: String) = when (d) {
        today -> tr(lang, "Сегодня", "Today")
        today.plusDays(1) -> tr(lang, "Завтра", "Tomorrow")
        else -> dayName(d.dayOfWeek.value - 1, lang)
    }

    /** [count] уроков подряд, начиная с урока [startIdx] даты [from] (выходные пропускаются). */
    private fun slotsFrom(from: LocalDate, today: LocalDate, startIdx: Int, count: Int, lang: String): List<Slot> {
        val out = mutableListOf<Slot>()
        var d = from
        var i = startIdx
        while (out.size < count) {
            if (d.dayOfWeek.value <= 5) {
                val di = d.dayOfWeek.value - 1
                val lessons = week[di]
                while (i < lessons.size && out.size < count) {
                    val b = bells[i]
                    out.add(
                        Slot(
                            name(lessons[i], lang),
                            "${fmt(b.first)} – ${fmt(b.second)}",
                            fmt(b.first),
                            dayLabel(d, today, lang),
                            shortName(di, lang),
                            d == today,
                            i + 1
                        )
                    )
                    i++
                }
            }
            d = d.plusDays(1)
            i = 0
        }
        return out
    }

    fun compute(now: ZonedDateTime, lang: String): State {
        val today = now.toLocalDate()
        val day = now.dayOfWeek.value - 1
        val sod = now.toLocalTime().toSecondOfDay()
        val nextLabel = tr(lang, "СЛЕДУЮЩИЙ УРОК", "NEXT LESSON")

        if (day in 0..4) {
            val lessons = week[day]
            for (i in lessons.indices) {
                val s = bells[i].first * 60
                val e = bells[i].second * 60
                if (sod < s) {
                    val slots = slotsFrom(today, today, i, 4, lang)
                    return State(
                        nextLabel, tr(lang, "до начала урока", "until start"),
                        millisAt(now, s), day, -1, slots[0], slots.drop(1)
                    )
                }
                if (sod < e) {
                    val slots = slotsFrom(today, today, i, 4, lang)
                    return State(
                        tr(lang, "СЕЙЧАС · ${i + 1} УРОК", "NOW · LESSON ${i + 1}"),
                        tr(lang, "до конца урока", "until end"),
                        millisAt(now, e), day, i, slots[0], slots.drop(1)
                    )
                }
            }
        }

        // Уроки закончились или выходной — показываем ближайший учебный день
        var d = today
        do { d = d.plusDays(1) } while (d.dayOfWeek.value > 5)
        val slots = slotsFrom(d, today, 0, 4, lang)
        return State(nextLabel, "", null, day, -1, slots[0], slots.drop(1))
    }

    /** Когда в следующий раз нужно обновить виджет. */
    fun nextRefreshMillis(now: ZonedDateTime, state: State): Long =
        state.targetMillis
            ?: now.toLocalDate().plusDays(1).atStartOfDay(now.zone).plusMinutes(1)
                .toInstant().toEpochMilli()

    fun fmt(minutes: Int) = "%d:%02d".format(minutes / 60, minutes % 60)
}

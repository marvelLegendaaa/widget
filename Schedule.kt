package ru.schedule.widget

import android.content.Context
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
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
    val label: String,          // «СЕЙЧАС · 3 УРОК» / «СЛЕДУЮЩИЙ УРОК» / «СУББОТА»
    val countdownLabel: String, // «до конца урока»
    val targetMillis: Long?,    // момент, до которого идёт таймер
    val dayIndex: Int,          // 0 = пн ... 6 = вс
    val lessonIndex: Int,       // идущий урок (с 0) или -1
    val focus: Slot,            // главный урок (в выходной — первый ближайший)
    val later: List<Slot>,      // три урока после него
    val dayOff: Boolean = false,      // сегодня нет уроков (сб, вс или пустой день)
    val done: Boolean = false,        // сегодняшние уроки уже закончились
    val noSchedule: Boolean = false   // расписание ещё не добавлено
)

object Schedule {

    private val dayRu = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")
    private val dayEn = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    private val shortRu = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    private val shortEn = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    fun dayName(i: Int, lang: String) = if (lang == "en") dayEn[i] else dayRu[i]
    fun shortDayName(i: Int, lang: String) = if (lang == "en") shortEn[i] else shortRu[i]
    private fun shortName(i: Int, lang: String) = shortDayName(i, lang)

    private fun t(h: Int, m: Int) = h * 60 + m

    /** Звонки по умолчанию: начало и конец урока в минутах от полуночи. */
    val defaultBells = listOf(
        t(8, 45) to t(9, 25),
        t(9, 30) to t(10, 10),
        t(10, 25) to t(10, 55),
        t(11, 15) to t(11, 55),
        t(12, 5) to t(12, 45),
        t(12, 50) to t(13, 30),
        t(13, 35) to t(14, 15),
        t(14, 20) to t(15, 0)
    )

    /** Неделя и звонки хранятся вместе и подменяются целиком, чтобы читатели видели согласованную пару. */
    private class Data(val week: List<List<String>>, val bells: List<Pair<Int, Int>>)

    private val emptyWeek: List<List<String>> = List(5) { emptyList<String>() }

    @Volatile private var data = Data(emptyWeek, defaultBells)

    /** Текущие расписание и звонки. Пока пользователь ничего не добавил, расписание пустое. */
    val week: List<List<String>> get() = data.week
    val bells: List<Pair<Int, Int>> get() = data.bells
    val isEmpty: Boolean get() = data.week.all { it.isEmpty() }

    /** Дополняет звонки до [n] уроков: каждый следующий — через 10 минут после предыдущего, 45 минут. */
    fun extend(base: List<Pair<Int, Int>>, n: Int): List<Pair<Int, Int>> {
        val out = base.toMutableList()
        while (out.size < n) {
            val s = ((out.lastOrNull()?.second ?: (8 * 60 + 35)) + 10).coerceAtMost(23 * 60 + 14)
            out.add(s to s + 45)
        }
        return out
    }

    /** Подхватить из настроек расписание (если добавлено и разбирается) и звонки (свои или стандартные). */
    fun load(ctx: Context) {
        val parsed = Prefs.customSchedule(ctx)?.let { ScheduleParser.parse(it) }
        val week = if (parsed is ScheduleParser.Result.Ok) parsed.week else emptyWeek
        val n = maxOf(1, week.maxOf { it.size })
        data = Data(week, extend(Prefs.bells(ctx) ?: defaultBells, n))
    }

    /** Английские названия предметов. Неизвестные (свои) остаются как есть. */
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
        "Музыка" to "Music",
        "Окно" to "Free period"
    )

    fun name(ru: String, lang: String) = if (lang == "en") (en[ru] ?: ru) else ru

    // ---- Тексты для выходного ----

    fun offTitle(lang: String) = tr(lang, "Сегодня выходной", "Day off today")
    fun offShort(lang: String) = tr(lang, "Выходной", "Day off")
    fun offCheer(lang: String) = tr(lang, "Отдыхай!", "Rest up!")
    fun doneTitle(lang: String) = tr(lang, "Уроки окончены", "Lessons are over")
    fun doneCheer(lang: String) = tr(lang, "Отдыхай!", "Rest up!")
    fun doneHome(lang: String) = tr(lang, "Иди домой!", "Go home!")
    fun emptyTitle(lang: String) = tr(lang, "Расписание пусто", "Schedule is empty")
    fun emptyHint(lang: String) = tr(lang, "Добавьте расписание", "Add a schedule")
    fun emptyWidget(lang: String) =
        tr(lang, "Сначала добавьте расписание в приложении", "First add your schedule in the app")

    fun offNext(st: State, lang: String) =
        tr(lang, "Далее: ", "Next: ") + "${st.focus.shortDay} ${st.focus.start}"

    private fun millisAt(now: ZonedDateTime, secOfDay: Int): Long =
        now.toLocalDate().atStartOfDay(now.zone).plusSeconds(secOfDay.toLong())
            .toInstant().toEpochMilli()

    private fun dayLabel(d: LocalDate, today: LocalDate, lang: String) = when (d) {
        today -> tr(lang, "Сегодня", "Today")
        today.plusDays(1) -> tr(lang, "Завтра", "Tomorrow")
        else -> dayName(d.dayOfWeek.value - 1, lang)
    }

    /** [count] уроков подряд, начиная с урока [startIdx] даты [from] (выходные и пустые дни пропускаются). */
    private fun slotsFrom(from: LocalDate, today: LocalDate, startIdx: Int, count: Int, lang: String): List<Slot> {
        val week = data.week
        val bells = data.bells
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
        val week = data.week
        val bells = data.bells
        val today = now.toLocalDate()
        val day = now.dayOfWeek.value - 1
        val sod = now.toLocalTime().toSecondOfDay()
        val nextLabel = tr(lang, "СЛЕДУЮЩИЙ УРОК", "NEXT LESSON")

        if (week.all { it.isEmpty() }) {
            return State(
                tr(lang, "НЕТ РАСПИСАНИЯ", "NO SCHEDULE"), "", null, day, -1,
                Slot("", "", "", "", "", false, 0), emptyList(), noSchedule = true
            )
        }

        val lessons = if (day in 0..4) week[day] else emptyList()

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

        // Уроки закончились или сегодня их нет — показываем ближайший учебный день
        var d = today
        do { d = d.plusDays(1) } while (d.dayOfWeek.value > 5)
        val slots = slotsFrom(d, today, 0, 4, lang)

        // Выходной: суббота, воскресенье или будний день вообще без уроков
        if (lessons.isEmpty()) {
            return State(
                dayName(day, lang).uppercase(), "", null, day, -1,
                slots[0], slots.take(3), dayOff = true
            )
        }
        // Последний урок закончился
        return State(
            tr(lang, "УРОКИ ОКОНЧЕНЫ", "LESSONS ARE OVER"), "", null, day, -1,
            slots[0], slots.take(3), done = true
        )
    }

    /** Когда в следующий раз нужно обновить виджет. */
    fun nextRefreshMillis(now: ZonedDateTime, state: State): Long =
        state.targetMillis?.let { it + 1000 }
            ?: now.toLocalDate().plusDays(1).atStartOfDay(now.zone).plusMinutes(1)
                .toInstant().toEpochMilli()

    fun fmt(minutes: Int) = "%d:%02d".format(minutes / 60, minutes % 60)
}

/**
 * Разбор своего расписания из текста (.txt).
 *
 * Формат:
 *   Понедельник
 *   Алгебра
 *   Русский
 *   8:45-9:25 Физика      ← время необязательно, задаёт звонок для этого номера урока
 *   Вторник
 *   1. История            ← номер в начале строки тоже можно
 *   -                     ← «Окно» (пустой урок)
 * Дни: Пн/Понедельник/Mon/Monday и т.д. Суббота и воскресенье пропускаются.
 * Строки, начинающиеся с «//», считаются комментариями.
 */
object ScheduleParser {

    sealed class Result {
        class Ok(
            val week: List<List<String>>,
            val customBells: Map<Int, Pair<Int, Int>>, // время уроков, указанное прямо в файле
            val lessons: Int,
            val maxLessons: Int
        ) : Result()
        class Error(val ru: String, val en: String) : Result()
    }

    const val MAX_LESSONS = 12

    private val days: Map<String, Int> = HashMap<String, Int>().apply {
        val names = listOf(
            listOf("понедельник", "пн", "monday", "mon", "mo"),
            listOf("вторник", "вт", "tuesday", "tue", "tu"),
            listOf("среда", "ср", "wednesday", "wed", "we"),
            listOf("четверг", "чт", "thursday", "thu", "th"),
            listOf("пятница", "пт", "friday", "fri", "fr")
        )
        for ((i, l) in names.withIndex()) for (n in l) put(n, i)
        for (n in listOf("суббота", "сб", "saturday", "sat", "sa", "воскресенье", "вс", "sunday", "sun", "su")) put(n, -1)
    }

    private val timeRe = Regex("""^(\d{1,2})[:.](\d{2})\s*[-–—]\s*(\d{1,2})[:.](\d{2})\s*(.*)$""")
    private val numRe = Regex("""^\d{1,2}\s*[.)\]:]\s*""")
    private val gapRe = Regex("""^[-–—]+$""")

    /** Отделяет время в начале строки: «8:45-9:25 Физика» → (8:45..9:25, «Физика»). */
    private fun splitTime(line: String): Pair<Pair<Int, Int>?, String> {
        val m = timeRe.matchEntire(line) ?: return null to line
        val s = m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
        val e = m.groupValues[3].toInt() * 60 + m.groupValues[4].toInt()
        val ok = s in 0 until 24 * 60 && e in 0..24 * 60 && e > s
        return (if (ok) s to e else null) to m.groupValues[5].trim()
    }

    fun parse(text: String): Result {
        val lessons = List(5) { mutableListOf<String>() }
        val custom = HashMap<Int, Pair<Int, Int>>()
        var cur = -2 // -2: день ещё не встретился, -1: суббота/воскресенье (пропуск)
        var headers = 0

        for (raw in text.replace("\uFEFF", "").lines()) {
            var line = raw.trim()
            if (line.isEmpty() || line.startsWith("//")) continue

            val key = line.trimStart('#', '-', '*', '=', ' ').trimEnd(':', ' ', '=').lowercase()
            val dayIdx = days[key]
            if (dayIdx != null) {
                cur = dayIdx
                headers++
                continue
            }
            if (cur == -2) continue
            if (cur == -1) continue

            if (!gapRe.matches(line)) line = line.trimStart('-', '–', '—', '*', '•', ' ')

            // Сначала время («8:45-9:25 Физика»), и только потом номер урока («1. Физика»)
            var (range, rest) = splitTime(line)
            if (range == null && !timeRe.matches(line)) {
                val noNum = line.replace(numRe, "")
                val r2 = splitTime(noNum)
                range = r2.first
                rest = r2.second
            }
            line = rest.replace(numRe, "").trim()
            if (line.isEmpty()) continue
            if (gapRe.matches(line)) line = "Окно"

            val list = lessons[cur]
            if (list.size >= MAX_LESSONS) {
                return Result.Error(
                    "В дне больше $MAX_LESSONS уроков — это слишком много.",
                    "More than $MAX_LESSONS lessons in a day is too many."
                )
            }
            range?.let { custom.putIfAbsent(list.size, it) }
            list.add(line)
        }

        if (headers == 0) {
            return Result.Error(
                "Не нашёл названий дней (Понедельник, Вторник…). Проверьте формат.",
                "No day names found (Monday, Tuesday…). Check the format."
            )
        }
        val total = lessons.sumOf { it.size }
        if (total == 0) {
            return Result.Error(
                "Не нашёл ни одного урока. Проверьте формат.",
                "No lessons found. Check the format."
            )
        }

        return Result.Ok(lessons, custom, total, lessons.maxOf { it.size })
    }

    /** Шаблон для кнопки «Скопировать шаблон». */
    const val TEMPLATE = """Понедельник
Алгебра
Русский
Физика

Вторник
История
Английский
-
Химия

Среда
Литература
Геометрия

Четверг
Биология
Информатика

Пятница
Музыка
Физкультура

// Время звонков (необязательно): пишите перед названием,
// время берётся по номеру урока из первого дня, где оно указано:
// 8:45-9:25 Алгебра
"""
}

/** Чтение файла и сохранение расписания — общее для настроек и редактора. */
object ScheduleIO {

    /** Текст в UTF-8 / UTF-16 (с BOM); если не получилось — как windows-1251. */
    fun decode(b: ByteArray): String {
        if (b.size >= 2 && ((b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) ||
                (b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()))
        ) return String(b, Charsets.UTF_16)
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(b)).toString()
        } catch (e: CharacterCodingException) {
            String(b, Charset.forName("windows-1251"))
        }
    }

    /** Читает выбранный файл. null — не удалось прочитать или он слишком большой. */
    fun read(ctx: Context, uri: Uri): String? {
        val bytes = try {
            ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (e: Exception) {
            null
        }
        if (bytes == null || bytes.size > 200_000) return null
        return decode(bytes)
    }

    /** Разбирает текст и, если всё хорошо, сохраняет расписание (и время уроков из файла), обновляет виджет. */
    fun save(ctx: Context, text: String): ScheduleParser.Result {
        val r = ScheduleParser.parse(text)
        if (r is ScheduleParser.Result.Ok) {
            if (r.customBells.isNotEmpty()) {
                val m = Schedule.extend(Prefs.bells(ctx) ?: Schedule.defaultBells, r.maxLessons).toMutableList()
                for ((i, b) in r.customBells) if (i < m.size) m[i] = b
                Prefs.setBells(ctx, m)
            }
            Prefs.setCustomSchedule(ctx, text)
            Schedule.load(ctx)
            ScheduleWidget.update(ctx)
        }
        return r
    }
}

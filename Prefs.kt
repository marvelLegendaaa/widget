package ru.schedule.widget

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import java.io.File
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** Ссылка на проект (внизу настроек). Замените на адрес своего репозитория. */
const val GITHUB_URL = "https://github.com/marvelLegendaaa"

/** Выбор строки по языку. */
fun tr(lang: String, ru: String, en: String) = if (lang == "en") en else ru

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun lang(c: Context): String =
        sp(c).getString("lang", null) ?: if (Locale.getDefault().language == "ru") "ru" else "en"

    fun setLang(c: Context, v: String) {
        sp(c).edit().putString("lang", v).apply()
    }

    /** system | light | dark | astra | blood | ocean | tropic */
    fun theme(c: Context): String {
        val t = sp(c).getString("theme", null) ?: "system"
        return if (t == "gray") "system" else t   // серо-белую тему убрали
    }

    fun setTheme(c: Context, v: String) {
        sp(c).edit().putString("theme", v).apply()
    }

    /** Текст своего расписания (из .txt) или null, если используется стандартное. */
    fun customSchedule(c: Context): String? = sp(c).getString("custom_schedule", null)

    fun setCustomSchedule(c: Context, v: String?) {
        sp(c).edit().apply { if (v == null) remove("custom_schedule") else putString("custom_schedule", v) }.apply()
    }

    /** Свои звонки: список (начало, конец) в минутах от полуночи, либо null — стандартные. */
    fun bells(c: Context): List<Pair<Int, Int>>? {
        val raw = sp(c).getString("bells", null) ?: return null
        val out = ArrayList<Pair<Int, Int>>()
        for (part in raw.split(';')) {
            val ab = part.split('-')
            if (ab.size != 2) continue
            val a = ab[0].toIntOrNull() ?: continue
            val b = ab[1].toIntOrNull() ?: continue
            if (a in 0..1439 && b in 1..1439 && b > a) out.add(a to b)
        }
        return if (out.isEmpty()) null else out
    }

    fun setBells(c: Context, v: List<Pair<Int, Int>>?) {
        sp(c).edit().apply {
            if (v == null) remove("bells") else putString("bells", v.joinToString(";") { "${it.first}-${it.second}" })
        }.apply()
    }

    /** Для сравнения «изменились ли звонки» (пересборка экрана). */
    fun bellsKey(c: Context): String = sp(c).getString("bells", "") ?: ""

    /** Файл с фото расписания (лежит во внутреннем хранилище приложения). */
    fun imageFile(c: Context) = File(c.filesDir, "schedule_image.jpg")
}

class Palette(
    val screen: Int,    // фон экрана приложения
    val surface: Int,   // карточки / фон виджета
    val surface2: Int,  // вложенные карточки, «сегодня»
    val text: Int,
    val sub: Int,
    val accent: Int,
    val line: Int,
    val light: Boolean,
    val g1: Int = surface,  // градиент «стекла» виджета: верх-лево
    val g2: Int = surface   // низ-право
)

object Palettes {
    private fun c(s: String) = Color.parseColor(s)

    val LIGHT = Palette(c("#ECEDF0"), c("#FFFFFF"), c("#EFF0F4"), c("#111214"), c("#6C6F78"), c("#111214"), c("#DCDEE3"), true, c("#FFFFFF"), c("#E6E9F0"))
    val DARK = Palette(c("#0E0E10"), c("#1E1E21"), c("#2D2D31"), c("#F4F4F5"), c("#9C9CA4"), c("#FFFFFF"), c("#38383D"), false, c("#3C3C44"), c("#16161A"))
    val ASTRA = Palette(c("#180F30"), c("#33226A"), c("#4C3A93"), c("#FFFFFF"), c("#C9BCF4"), c("#D6C8FF"), c("#5A47A5"), false, c("#7C5BEE"), c("#AA4FC2"))
    // Кровавая: тёмно-красные тона
    val BLOOD = Palette(c("#1A0508"), c("#4A0E16"), c("#6B1822"), c("#FFFFFF"), c("#F2B8BE"), c("#FFB4BA"), c("#8A2330"), false, c("#B3202F"), c("#6E0D1A"))
    // Океаническая: сине-голубые тона
    val OCEAN = Palette(c("#04182B"), c("#0B3A5E"), c("#155C8A"), c("#FFFFFF"), c("#B5DDF5"), c("#8FE3FF"), c("#1F6E9E"), false, c("#1C6FD1"), c("#22B8E6"))
    // Тропическая: зелёные тона
    val TROPIC = Palette(c("#04200F"), c("#0D4A24"), c("#17703A"), c("#FFFFFF"), c("#B8EBC7"), c("#8CFFB0"), c("#1F8A4A"), false, c("#1FAF5A"), c("#0E7A5F"))

    fun byKey(ctx: Context, key: String): Palette = when (key) {
        "light" -> LIGHT
        "dark" -> DARK
        "astra" -> ASTRA
        "blood" -> BLOOD
        "ocean" -> OCEAN
        "tropic" -> TROPIC
        else -> {
            val night = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            if (night) DARK else LIGHT
        }
    }

    fun resolve(ctx: Context): Palette = byKey(ctx, Prefs.theme(ctx))
}

object Ui {
    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    fun round(c: Context, color: Int, radius: Int, line: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(c, radius).toFloat()
        if (line != null) setStroke(dp(c, 1), line)
    }

    /** «Стекло» как в виджете: [strong] = большая панель, иначе вложенная карточка / плитка. */
    fun glass(c: Context, pal: Palette, radius: Int, strong: Boolean = true): Drawable =
        GlassDrawable(pal, radius.toFloat(), strong, c.resources.displayMetrics.density)

    fun mix(a: Int, b: Int, t: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
    )

    /** Цвета диагонального фона экрана: левый верх → правый низ. */
    fun screenStart(pal: Palette) = mix(pal.screen, pal.g1, if (pal.light) 0.5f else 0.25f)
    fun screenEnd(pal: Palette) = mix(pal.screen, pal.g2, if (pal.light) 0.6f else 0.05f)

    fun screenBg(pal: Palette) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR, intArrayOf(screenStart(pal), screenEnd(pal))
    )

    @Suppress("DEPRECATION")
    fun applyWindow(a: Activity, pal: Palette) {
        val w = a.window
        w.statusBarColor = screenStart(pal)
        w.navigationBarColor = screenEnd(pal)
        w.setBackgroundDrawable(screenBg(pal))
        w.decorView.systemUiVisibility =
            if (pal.light) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            else 0
    }
}

/** Фон-«стекло» для любых View: картинка из [Glass], перерисованная под размер View. */
class GlassDrawable(
    private val pal: Palette,
    private val radiusDp: Float,
    private val strong: Boolean,
    private val density: Float
) : Drawable() {
    private var bmp: Bitmap? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    override fun onBoundsChange(b: Rect) {
        bmp = if (b.width() < 4 || b.height() < 4) null else {
            val s = minOf(1f, 900f / b.width())   // не рисуем в слишком больших битмапах
            val w = (b.width() * s).toInt()
            val h = (b.height() * s).toInt()
            val r = radiusDp * density * s
            val sw = (if (strong) 1.6f else 1.2f) * density * s
            if (strong) Glass.panel(w, h, r, sw, pal) else Glass.card(w, h, r, sw, pal)
        }
    }

    override fun draw(canvas: Canvas) {
        bmp?.let { canvas.drawBitmap(it, null, bounds, paint) }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Кнопка-шестерёнка, нарисованная кодом (без эмодзи и картинок). */
class GearView(ctx: Context, private val color: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f * 0.62f
        p.color = color
        p.strokeWidth = r * 0.24f
        c.drawCircle(cx, cy, r * 0.56f, p)
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val cs = cos(a).toFloat()
            val sn = sin(a).toFloat()
            c.drawLine(cx + cs * r * 0.84f, cy + sn * r * 0.84f, cx + cs * r * 1.12f, cy + sn * r * 1.12f, p)
        }
    }
}

package ru.schedule.widget

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** Ссылка на проект (внизу настроек). Замените на адрес своего репозитория. */
const val GITHUB_URL = "https://github.com/marvelLegendaaa/widget"

/** Выбор строки по языку. */
fun tr(lang: String, ru: String, en: String) = if (lang == "en") en else ru

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun lang(c: Context): String =
        sp(c).getString("lang", null) ?: if (Locale.getDefault().language == "ru") "ru" else "en"

    fun setLang(c: Context, v: String) {
        sp(c).edit().putString("lang", v).apply()
    }

    /** system | light | dark | astra | gray */
    fun theme(c: Context): String = sp(c).getString("theme", null) ?: "system"

    fun setTheme(c: Context, v: String) {
        sp(c).edit().putString("theme", v).apply()
    }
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
    val GRAY = Palette(c("#E8E8E8"), c("#F5F5F5"), c("#E0E0E0"), c("#212121"), c("#757575"), c("#424242"), c("#CFCFCF"), true, c("#FBFBFB"), c("#D9D9D9"))

    fun byKey(ctx: Context, key: String): Palette = when (key) {
        "light" -> LIGHT
        "dark" -> DARK
        "astra" -> ASTRA
        "gray" -> GRAY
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

    @Suppress("DEPRECATION")
    fun applyWindow(a: Activity, pal: Palette) {
        val w = a.window
        w.statusBarColor = pal.screen
        w.navigationBarColor = pal.screen
        w.setBackgroundDrawable(ColorDrawable(pal.screen))
        w.decorView.systemUiVisibility =
            if (pal.light) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            else 0
    }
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

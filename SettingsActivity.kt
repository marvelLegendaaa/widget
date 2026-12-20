package ru.schedule.widget

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class SettingsActivity : Activity() {

    private lateinit var pal: Palette
    private var lang = "ru"

    private val match = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

    private fun dp(v: Int) = Ui.dp(this, v)

    private fun tv(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        build()
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = Ui.round(this@SettingsActivity, pal.surface, 22, pal.line)
        layoutParams = LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = dp(20) }
    }

    private fun sectionTitle(s: String) = tv(s, 12f, pal.sub).apply {
        letterSpacing = 0.06f
        setPadding(dp(6), 0, 0, dp(8))
    }

    private fun divider() = View(this).apply {
        setBackgroundColor(pal.line)
        layoutParams = LinearLayout.LayoutParams(match, dp(1)).apply { marginStart = dp(16) }
    }

    private fun option(label: String, selected: Boolean, swatch: Palette?, onClick: () -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            setOnClickListener { onClick() }
        }
        if (swatch != null) {
            row.addView(View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(swatch.surface)
                    setStroke(dp(4), swatch.surface2)
                }
                layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginEnd = dp(14) }
            })
        }
        row.addView(tv(label, 16f, pal.text).apply {
            layoutParams = LinearLayout.LayoutParams(0, wrap, 1f)
        })
        row.addView(View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                if (selected) {
                    setColor(pal.accent)
                    setStroke(dp(2), pal.accent)
                } else {
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(2), pal.sub)
                }
            }
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
        })
        return row
    }

    private fun changed() {
        ScheduleWidget.update(this)
        recreate()
    }

    private fun build() {
        pal = Palettes.resolve(this)
        lang = Prefs.lang(this)
        Ui.applyWindow(this, pal)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }

        // Шапка
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = dp(16) }
        }
        header.addView(tv("←", 28f, pal.text).apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            setOnClickListener { finish() }
        })
        header.addView(tv(tr(lang, "Настройки", "Settings"), 24f, pal.text, true))
        root.addView(header)

        // Язык
        root.addView(sectionTitle(tr(lang, "ЯЗЫК", "LANGUAGE")))
        val langCard = card()
        langCard.addView(option("Русский", lang == "ru", null) { Prefs.setLang(this, "ru"); changed() })
        langCard.addView(divider())
        langCard.addView(option("English", lang == "en", null) { Prefs.setLang(this, "en"); changed() })
        root.addView(langCard)

        // Тема
        root.addView(sectionTitle(tr(lang, "ТЕМА", "THEME")))
        val themeCard = card()
        val current = Prefs.theme(this)
        val themes = listOf(
            "system" to tr(lang, "Системная", "System"),
            "light" to tr(lang, "Светлая", "Light"),
            "dark" to tr(lang, "Тёмная", "Dark"),
            "astra" to tr(lang, "Астра", "Astra"),
            "gray" to tr(lang, "Серо-белая", "Gray & white")
        )
        for ((i, t) in themes.withIndex()) {
            if (i > 0) themeCard.addView(divider())
            themeCard.addView(option(t.second, current == t.first, Palettes.byKey(this, t.first)) {
                Prefs.setTheme(this, t.first)
                changed()
            })
        }
        root.addView(themeCard)

        // Пружина, чтобы ссылка была внизу экрана
        root.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(match, 0, 1f) })

        // Ссылка на GitHub
        val gh = card().apply {
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_URL)))
            }
        }
        gh.addView(tv(tr(lang, "Проект на GitHub", "Project on GitHub"), 16f, pal.text, true))
        gh.addView(tv(GITHUB_URL.removePrefix("https://"), 13f, pal.sub).apply { setPadding(0, dp(3), 0, 0) })
        root.addView(gh)

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        })
    }
}

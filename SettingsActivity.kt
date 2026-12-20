package ru.schedule.widget

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import android.widget.Toast
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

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
        background = Ui.glass(this@SettingsActivity, pal, 22, true)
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

    /** Строка-кнопка: заголовок и (необязательно) пояснение под ним. */
    private fun action(title: String, sub: String? = null, onClick: (() -> Unit)? = null): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            if (onClick != null) setOnClickListener { onClick() }
        }
        row.addView(tv(title, 16f, pal.text))
        if (sub != null) row.addView(tv(sub, 13f, pal.sub).apply { setPadding(0, dp(3), 0, 0) })
        return row
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun changed() {
        Schedule.load(this)
        ScheduleWidget.update(this)
        recreate()
    }

    // ---------- Выбор файлов ----------

    private fun pickText() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/plain", "text/*", "application/octet-stream"))
        }
        try {
            startActivityForResult(i, REQ_TEXT)
        } catch (e: ActivityNotFoundException) {
            toast(tr(lang, "Не нашлось приложения для выбора файлов", "No file picker found"))
        }
    }

    private fun pickImage() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        try {
            startActivityForResult(i, REQ_IMAGE)
        } catch (e: ActivityNotFoundException) {
            toast(tr(lang, "Не нашлось приложения для выбора файлов", "No file picker found"))
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            REQ_TEXT -> importText(uri)
            REQ_IMAGE -> {
                if (ImageStore.import(this, uri)) {
                    toast(tr(lang, "Фото добавлено", "Photo added"))
                    recreate()
                } else {
                    toast(tr(lang, "Не удалось открыть изображение", "Couldn't open the image"))
                }
            }
        }
    }

    /** Читает текст в UTF-8 / UTF-16 (с BOM); если не получилось — как windows-1251. */
    private fun decode(b: ByteArray): String {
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

    private fun importText(uri: Uri) {
        val bytes = try {
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (e: Exception) {
            null
        }
        if (bytes == null) {
            toast(tr(lang, "Не удалось прочитать файл", "Couldn't read the file"))
            return
        }
        if (bytes.size > 200_000) {
            toast(tr(lang, "Файл слишком большой для расписания", "The file is too large for a schedule"))
            return
        }
        val text = decode(bytes)
        when (val r = ScheduleParser.parse(text)) {
            is ScheduleParser.Result.Ok -> {
                Prefs.setCustomSchedule(this, text)
                toast(
                    tr(
                        lang,
                        "Расписание загружено: уроков в неделю — ${r.lessons}",
                        "Schedule loaded: ${r.lessons} lessons per week"
                    )
                )
                changed()
            }
            is ScheduleParser.Result.Error -> toast(tr(lang, r.ru, r.en))
        }
    }

    private fun showHelp() {
        val help = tr(
            lang,
            "Каждый день — отдельной строкой с названием (Понедельник, Вторник… или Пн, Вт…), " +
                "под ним по одному уроку в строке. Знак «-» вместо названия — окно. " +
                "Суббота и воскресенье не нужны.\n\n" +
                "Время звонков указывать не обязательно. Если нужно — пишите перед названием: " +
                "8:45-9:25 Алгебра.\n\n" +
                "Совет: отправьте фото своего расписания любому ИИ-помощнику и попросите оформить его в таком виде.\n\n" +
                "Пример:\n\n",
            "Put each day on its own line (Monday, Tuesday… or Mon, Tue…), then one lesson per line below it. " +
                "A lone \"-\" is a free period. Saturday and Sunday aren't needed.\n\n" +
                "Bell times are optional. To set them, write the time before the name: 8:45-9:25 Algebra.\n\n" +
                "Tip: send a photo of your timetable to any AI assistant and ask it to write it in this format.\n\n" +
                "Example:\n\n"
        )
        AlertDialog.Builder(this)
            .setTitle(tr(lang, "Как оформить файл", "File format"))
            .setMessage(help + ScheduleParser.TEMPLATE)
            .setPositiveButton(tr(lang, "Скопировать шаблон", "Copy template")) { _, _ ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("schedule", ScheduleParser.TEMPLATE))
                toast(tr(lang, "Шаблон скопирован", "Template copied"))
            }
            .setNegativeButton(tr(lang, "Закрыть", "Close"), null)
            .show()
    }

    // ---------- Экран ----------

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
            background = Ui.glass(this@SettingsActivity, pal, 22, false)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(12) }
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

        // Расписание из txt
        val hasCustom = Prefs.customSchedule(this) != null
        root.addView(sectionTitle(tr(lang, "РАСПИСАНИЕ", "SCHEDULE")))
        val schCard = card()
        schCard.addView(
            action(
                if (hasCustom) tr(lang, "Своё расписание", "Custom schedule")
                else tr(lang, "Стандартное расписание", "Default schedule"),
                if (hasCustom) tr(lang, "Загружено из txt-файла", "Loaded from a txt file")
                else tr(lang, "Можно загрузить своё из txt-файла", "You can load your own from a txt file")
            )
        )
        schCard.addView(divider())
        schCard.addView(action(tr(lang, "Загрузить из txt-файла", "Load from a txt file")) { pickText() })
        schCard.addView(divider())
        schCard.addView(action(tr(lang, "Как оформить файл", "File format")) { showHelp() })
        if (hasCustom) {
            schCard.addView(divider())
            schCard.addView(action(tr(lang, "Вернуть стандартное", "Restore default")) {
                Prefs.setCustomSchedule(this, null)
                toast(tr(lang, "Вернул стандартное расписание", "Default schedule restored"))
                changed()
            })
        }
        root.addView(schCard)

        // Фото расписания
        val hasImage = Prefs.imageFile(this).exists()
        root.addView(sectionTitle(tr(lang, "ФОТО РАСПИСАНИЯ", "SCHEDULE PHOTO")))
        val imgCard = card()
        imgCard.addView(
            action(
                tr(lang, "Выбрать изображение", "Choose an image"),
                if (hasImage) tr(lang, "Фото добавлено — оно на главном экране", "Photo added — it's on the main screen")
                else tr(lang, "Покажется на главном экране", "Will be shown on the main screen")
            ) { pickImage() }
        )
        if (hasImage) {
            imgCard.addView(divider())
            imgCard.addView(action(tr(lang, "Открыть", "Open")) {
                startActivity(Intent(this, ImageActivity::class.java))
            })
            imgCard.addView(divider())
            imgCard.addView(action(tr(lang, "Удалить фото", "Delete photo")) {
                ImageStore.delete(this)
                recreate()
            })
        }
        root.addView(imgCard)
        root.addView(
            tv(
                tr(
                    lang,
                    "Фото только показывается в приложении. Виджет берёт расписание из txt-файла.",
                    "The photo is only shown in the app. The widget uses the schedule from the txt file."
                ),
                12f, pal.sub
            ).apply {
                setPadding(dp(6), 0, dp(6), dp(20))
                layoutParams = LinearLayout.LayoutParams(match, wrap).apply { topMargin = -dp(8) }
            }
        )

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

    private companion object {
        const val REQ_TEXT = 101
        const val REQ_IMAGE = 102
    }
}

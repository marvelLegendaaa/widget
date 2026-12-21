package ru.schedule.widget

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Ввод расписания текстом: можно набрать руками, вставить или подгрузить из txt-файла. */
class ScheduleEditActivity : Activity() {

    private lateinit var pal: Palette
    private var lang = "ru"
    private lateinit var edit: EditText

    private val match = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

    private fun dp(v: Int) = Ui.dp(this, v)

    private fun tv(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun btn(label: String, strong: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 16f
        gravity = Gravity.CENTER
        setTextColor(pal.text)
        setTypeface(typeface, Typeface.BOLD)
        background = Ui.glass(this@ScheduleEditActivity, pal, 16, strong)
        setPadding(dp(12), dp(14), dp(12), dp(14))
        setOnClickListener { onClick() }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pal = Palettes.resolve(this)
        lang = Prefs.lang(this)
        Ui.applyWindow(this, pal)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }

        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = dp(12) }
        }
        header.addView(tv("←", 28f, pal.text).apply {
            gravity = Gravity.CENTER
            background = Ui.glass(this@ScheduleEditActivity, pal, 22, false)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(12) }
            setOnClickListener { finish() }
        })
        header.addView(tv(tr(lang, "Расписание", "Schedule"), 24f, pal.text, true))
        root.addView(header)

        root.addView(
            tv(
                tr(
                    lang,
                    "Название дня отдельной строкой (Понедельник, Вторник…), под ним по уроку в строке. " +
                        "«-» — окно. Время каждого урока можно поменять в настройках («Время уроков»).",
                    "Put a day name on its own line (Monday, Tuesday…), then one lesson per line. " +
                        "\"-\" is a free period. You can change each lesson's time in Settings (\"Lesson times\")."
                ),
                13f, pal.sub
            ).apply { setPadding(dp(4), 0, dp(4), dp(12)) }
        )

        edit = EditText(this).apply {
            setText(Prefs.customSchedule(this@ScheduleEditActivity) ?: "")
            hint = "Понедельник\nАлгебра\nРусский\n\nВторник\nИстория\n…"
            setHintTextColor(pal.sub)
            setTextColor(pal.text)
            textSize = 15f
            gravity = Gravity.TOP or Gravity.START
            minLines = 12
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            background = Ui.glass(this@ScheduleEditActivity, pal, 18, false)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(match, wrap)
        }
        root.addView(edit)

        val row = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(12) }
        }
        row.addView(btn(tr(lang, "Из файла", "From file"), false) { pickFile() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, wrap, 1f).apply { marginEnd = dp(6) }
        })
        row.addView(btn(tr(lang, "Шаблон", "Template"), false) { insertTemplate() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = dp(6) }
        })
        root.addView(row)

        root.addView(btn(tr(lang, "Сохранить", "Save"), true) { save() }.apply {
            layoutParams = LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(12) }
        })

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        })
    }

    private fun pickFile() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/plain", "text/*", "application/octet-stream"))
        }
        try {
            startActivityForResult(i, REQ_FILE)
        } catch (e: ActivityNotFoundException) {
            toast(tr(lang, "Не нашлось приложения для выбора файлов", "No file picker found"))
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != REQ_FILE || resultCode != RESULT_OK || uri == null) return
        val text = ScheduleIO.read(this, uri)
        if (text == null) {
            toast(tr(lang, "Не удалось прочитать файл", "Couldn't read the file"))
        } else {
            edit.setText(text)
            toast(tr(lang, "Файл загружен — нажмите «Сохранить»", "File loaded — tap Save"))
        }
    }

    private fun insertTemplate() {
        if (edit.text.isBlank()) {
            edit.setText(ScheduleParser.TEMPLATE)
            return
        }
        AlertDialog.Builder(this)
            .setMessage(tr(lang, "Заменить написанное шаблоном?", "Replace the current text with the template?"))
            .setPositiveButton(tr(lang, "Заменить", "Replace")) { _, _ -> edit.setText(ScheduleParser.TEMPLATE) }
            .setNegativeButton(tr(lang, "Отмена", "Cancel"), null)
            .show()
    }

    private fun save() {
        when (val r = ScheduleIO.save(this, edit.text.toString())) {
            is ScheduleParser.Result.Ok -> {
                toast(
                    tr(
                        lang,
                        "Расписание сохранено: уроков в неделю — ${r.lessons}",
                        "Schedule saved: ${r.lessons} lessons per week"
                    )
                )
                finish()
            }
            is ScheduleParser.Result.Error -> toast(tr(lang, r.ru, r.en))
        }
    }

    private companion object {
        const val REQ_FILE = 201
    }
}

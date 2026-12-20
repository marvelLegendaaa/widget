package ru.schedule.widget

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import java.io.File

/** Сохранение и чтение фото расписания. */
object ImageStore {

    /** Читает файл с уменьшением (длинная сторона не больше ~[maxSide] px). */
    fun load(file: File, maxSide: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply {
            inSampleSize = sample(maxOf(bounds.outWidth, bounds.outHeight), maxSide)
        })
    } catch (e: Throwable) {
        null
    }

    private fun sample(side: Int, maxSide: Int): Int {
        var s = 1
        while (side / (s * 2) >= maxSide) s *= 2
        return s
    }

    private fun rotation(exif: ExifInterface): Float =
        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }

    /** Копирует выбранную картинку во внутреннее хранилище (JPEG, до 2400 px). true — получилось. */
    fun import(ctx: Context, uri: Uri): Boolean {
        return try {
            val cr = ctx.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample(maxOf(bounds.outWidth, bounds.outHeight), 2400)
            }
            val src = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return false
            val rot = cr.openInputStream(uri)?.use { rotation(ExifInterface(it)) } ?: 0f

            var bmp = src
            if (rot != 0f) {
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rot) }, true)
            }
            if (bmp.hasAlpha()) {
                // JPEG не хранит прозрачность — кладём на белый фон
                val flat = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(bmp, 0f, 0f, null) }
                bmp = flat
            }
            Prefs.imageFile(ctx).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            true
        } catch (e: Throwable) {
            false
        }
    }

    fun delete(ctx: Context) {
        Prefs.imageFile(ctx).delete()
    }
}

/** Полноэкранный просмотр фото расписания: щипок — масштаб, перетаскивание, двойной тап — сброс/увеличение. */
class ImageActivity : Activity() {

    private lateinit var iv: ImageView
    private var bmp: Bitmap? = null
    private val m = Matrix()
    private var minScale = 1f
    private val vals = FloatArray(9)

    private fun scale(): Float {
        m.getValues(vals)
        return vals[Matrix.MSCALE_X]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pal = Palettes.resolve(this)
        Ui.applyWindow(this, pal)

        val b = ImageStore.load(Prefs.imageFile(this), 2400)
        if (b == null) {
            finish()
            return
        }
        bmp = b

        iv = ImageView(this).apply {
            scaleType = ImageView.ScaleType.MATRIX
            setImageBitmap(b)
        }

        val scaleDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean {
                val cur = scale()
                val target = (cur * d.scaleFactor).coerceIn(minScale, minScale * 6f)
                val f = target / cur
                m.postScale(f, f, d.focusX, d.focusY)
                applyMatrix()
                return true
            }
        })
        val gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true

            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
                if (scaleDetector.isInProgress) return false
                m.postTranslate(-dx, -dy)
                applyMatrix()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (scale() > minScale * 1.05f) {
                    fit()
                } else {
                    val f = (minScale * 2.5f) / scale()
                    m.postScale(f, f, e.x, e.y)
                    applyMatrix()
                }
                return true
            }
        })
        iv.setOnTouchListener { _, e ->
            scaleDetector.onTouchEvent(e)
            gestures.onTouchEvent(e)
            true
        }
        iv.addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
            if (r - l != oldR - oldL || b - t != oldB - oldT) fit()
        }

        val back = TextView(this).apply {
            text = "←"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(pal.text)
            background = Ui.glass(this@ImageActivity, pal, 22, false)
            layoutParams = FrameLayout.LayoutParams(Ui.dp(this@ImageActivity, 44), Ui.dp(this@ImageActivity, 44)).apply {
                topMargin = Ui.dp(this@ImageActivity, 12)
                marginStart = Ui.dp(this@ImageActivity, 12)
            }
            setOnClickListener { finish() }
        }

        setContentView(FrameLayout(this).apply {
            addView(iv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            addView(back)
        })
    }

    /** Вписать картинку целиком и по центру. */
    private fun fit() {
        val b = bmp ?: return
        val vw = iv.width.toFloat()
        val vh = iv.height.toFloat()
        if (vw <= 0f || vh <= 0f) return
        minScale = minOf(vw / b.width, vh / b.height)
        m.reset()
        m.postScale(minScale, minScale)
        m.postTranslate((vw - b.width * minScale) / 2f, (vh - b.height * minScale) / 2f)
        iv.imageMatrix = m
    }

    /** Не даём «уехать» за край, а если картинка меньше экрана — держим по центру. */
    private fun applyMatrix() {
        val b = bmp ?: return
        val r = RectF(0f, 0f, b.width.toFloat(), b.height.toFloat())
        m.mapRect(r)
        val vw = iv.width.toFloat()
        val vh = iv.height.toFloat()
        val dx = if (r.width() <= vw) (vw - r.width()) / 2f - r.left
        else if (r.left > 0f) -r.left else if (r.right < vw) vw - r.right else 0f
        val dy = if (r.height() <= vh) (vh - r.height()) / 2f - r.top
        else if (r.top > 0f) -r.top else if (r.bottom < vh) vh - r.bottom else 0f
        m.postTranslate(dx, dy)
        iv.imageMatrix = m
    }
}

package com.iebot

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView

/** Рисует поверх игры сетку и точки, куда бот собирается нажимать (для проверки калибровки). */
class MarkerView(ctx: Context, private val c: Calib, private val n: Int) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val loc = IntArray(2)

    private fun dot(cv: Canvas, rx: Float, ry: Float, r: Float, color: Int) {
        val p = c.pt(rx, ry)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = color
        cv.drawCircle(p.x, p.y, r, paint)
        paint.style = Paint.Style.FILL
        cv.drawCircle(p.x, p.y, 3f, paint)
    }

    override fun onDraw(cv: Canvas) {
        getLocationOnScreen(loc)
        cv.translate(-loc[0].toFloat(), -loc[1].toFloat())
        val s = c.size / Geo.REF_SIZE

        // поле и сетка
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = Color.argb(110, 255, 255, 255)
        for (i in 0..n) {
            val t = c.size * i / n
            cv.drawLine(c.x0 + t, c.y0, c.x0 + t, c.y0 + c.size, paint)
            cv.drawLine(c.x0, c.y0 + t, c.x0 + c.size, c.y0 + t, paint)
        }
        paint.strokeWidth = 4f
        paint.color = Color.RED
        cv.drawRect(c.x0, c.y0, c.x0 + c.size, c.y0 + c.size, paint)

        // палитра и инструменты
        val cyan = Color.CYAN
        for (r in Geo.palY.indices) for (k in Geo.palX.indices) dot(cv, Geo.palX[k], Geo.palY[r], 18f * s, cyan)
        val yellow = Color.YELLOW
        for (x in Geo.brushX) dot(cv, x, Geo.BRUSH_Y, 18f * s, yellow)
        dot(cv, Geo.BUCKET_X, Geo.BUCKET_Y, 18f * s, yellow)
        dot(cv, Geo.UNDO_X, Geo.UNDO_Y, 18f * s, yellow)
        dot(cv, Geo.REDO_X, Geo.REDO_Y, 18f * s, yellow)
        dot(cv, Geo.ERASER_X, Geo.ERASER_Y, 18f * s, yellow)
        dot(cv, Geo.DONE_X, Geo.DONE_Y, 18f * s, yellow)

        // окно «Пользовательский цвет»
        val orange = Color.rgb(255, 150, 0)
        val a = c.pt(Geo.GRID_X0, Geo.GRID_Y0)
        val b = c.pt(Geo.GRID_X0 + Geo.GRID_COLS * Geo.GRID_CW, Geo.GRID_Y0 + Geo.GRID_ROWS * Geo.GRID_CH)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = orange
        cv.drawRect(a.x, a.y, b.x, b.y, paint)
        for (x in Geo.grayX) dot(cv, x, Geo.GRAY_Y, 14f * s, orange)
        dot(cv, Geo.DLG_DONE_X, Geo.DLG_DONE_Y, 18f * s, orange)
    }
}

/** Ручная калибровка: два касания — левый верхний и правый нижний угол поля. */
class CalibView(ctx: Context, private val onDone: (Calib?) -> Unit) : FrameLayout(ctx) {
    private val pts = ArrayList<PointF>()
    private val msg = TextView(ctx)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val loc = IntArray(2)

    init {
        setWillNotDraw(false)
        setBackgroundColor(Color.argb(60, 0, 0, 0))
        val d = ctx.resources.displayMetrics.density

        msg.text = "1/2: коснись ЛЕВОГО ВЕРХНЕГО угла клетчатого поля"
        msg.setTextColor(Color.WHITE)
        msg.textSize = 15f
        msg.setBackgroundColor(Color.argb(210, 20, 24, 40))
        msg.setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
        addView(msg, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))

        val cancel = TextView(ctx)
        cancel.text = "Отмена"
        cancel.setTextColor(Color.WHITE)
        cancel.textSize = 15f
        cancel.setBackgroundColor(Color.argb(230, 160, 30, 30))
        cancel.setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
        cancel.setOnClickListener { onDone(null) }
        addView(cancel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END))
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP) {
            pts.add(PointF(e.rawX, e.rawY))
            invalidate()
            if (pts.size == 1) {
                msg.text = "2/2: коснись ПРАВОГО НИЖНЕГО угла клетчатого поля"
            } else if (pts.size >= 2) {
                val a = pts[0]
                val b = pts[1]
                val size = ((b.x - a.x) + (b.y - a.y)) / 2f
                if (size > 80f) {
                    onDone(Calib(a.x, a.y, size))
                } else {
                    pts.clear()
                    msg.text = "Не вышло. Ещё раз: ЛЕВЫЙ ВЕРХНИЙ угол поля"
                    invalidate()
                }
            }
        }
        return true
    }

    override fun dispatchDraw(cv: Canvas) {
        super.dispatchDraw(cv)
        getLocationOnScreen(loc)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = Color.RED
        for (p in pts) {
            val x = p.x - loc[0]
            val y = p.y - loc[1]
            cv.drawLine(x - 30f, y, x + 30f, y, paint)
            cv.drawLine(x, y - 30f, x, y + 30f, paint)
        }
    }
}

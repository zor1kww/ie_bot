package com.iebot

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/** Плавающая панель управления поверх игры. */
class Panel(private val svc: BotService) {
    private val wm = svc.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val main = Handler(Looper.getMainLooper())
    private val d = svc.resources.displayMetrics.density

    private var root: LinearLayout? = null
    private var body: LinearLayout? = null
    private var statusTv: TextView? = null
    private var barTv: TextView? = null
    private var bar: ProgressBar? = null
    private var sizeBtn: TextView? = null
    private var startBtn: TextView? = null
    private var stopBtn: TextView? = null
    private var collapsed = false
    private var running = false
    private var lastMsg: String? = null

    private val lp = WindowManager.LayoutParams(
        dp(168),
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
        PixelFormat.TRANSLUCENT
    )

    private fun dp(v: Int): Int = (v * d).toInt()

    private fun bg(color: Int, r: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(r).toFloat()
        return g
    }

    private fun btn(text: String, color: Int, click: () -> Unit): TextView {
        val t = TextView(svc)
        t.text = text
        t.setTextColor(Color.WHITE)
        t.textSize = 12f
        t.gravity = Gravity.CENTER
        t.setPadding(dp(4), dp(7), dp(4), dp(7))
        t.background = bg(color, 6)
        val l = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        l.setMargins(dp(2), dp(2), dp(2), dp(2))
        t.layoutParams = l
        t.setOnClickListener { click() }
        return t
    }

    private fun row(vararg v: View): LinearLayout {
        val r = LinearLayout(svc)
        r.orientation = LinearLayout.HORIZONTAL
        for (x in v) r.addView(x)
        return r
    }

    fun show() {
        main.post {
            if (root != null) return@post
            build()
            lp.gravity = Gravity.TOP or Gravity.START
            lp.x = dp(6)
            lp.y = dp(36)
            try {
                wm.addView(root, lp)
            } catch (e: Exception) {
                root = null
            }
            refresh()
        }
    }

    fun destroy() {
        main.post {
            try {
                if (root != null) wm.removeView(root)
            } catch (e: Exception) {
            }
            root = null
        }
    }

    private fun build() {
        val r = LinearLayout(svc)
        r.orientation = LinearLayout.VERTICAL
        r.background = bg(Color.argb(225, 16, 20, 32), 10)
        r.setPadding(dp(5), dp(5), dp(5), dp(5))

        // заголовок (за него можно двигать панель)
        val title = TextView(svc)
        title.text = "≡ IE-бот"
        title.setTextColor(Color.WHITE)
        title.textSize = 13f
        title.setPadding(dp(6), dp(4), dp(6), dp(4))
        title.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0f
            var sy = 0f
            var ox = 0
            var oy = 0
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        sx = e.rawX
                        sy = e.rawY
                        ox = lp.x
                        oy = lp.y
                    }
                    MotionEvent.ACTION_MOVE -> {
                        lp.x = ox + (e.rawX - sx).toInt()
                        lp.y = oy + (e.rawY - sy).toInt()
                        try {
                            wm.updateViewLayout(root, lp)
                        } catch (ex: Exception) {
                        }
                    }
                }
                return true
            }
        })
        val tl = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        title.layoutParams = tl

        val fold = TextView(svc)
        fold.text = "–"
        fold.setTextColor(Color.WHITE)
        fold.textSize = 16f
        fold.gravity = Gravity.CENTER
        fold.setPadding(dp(10), dp(2), dp(10), dp(2))
        fold.setOnClickListener {
            collapsed = !collapsed
            body?.visibility = if (collapsed) View.GONE else View.VISIBLE
            fold.text = if (collapsed) "+" else "–"
        }
        r.addView(row(title, fold))

        val b = LinearLayout(svc)
        b.orientation = LinearLayout.VERTICAL

        val st = TextView(svc)
        st.setTextColor(Color.rgb(200, 215, 255))
        st.textSize = 11f
        st.setPadding(dp(4), dp(2), dp(4), dp(4))
        b.addView(st)

        val pick = btn("Картинка", Color.rgb(60, 90, 170)) { svc.onPick() }
        val size = btn("32×32", Color.rgb(60, 90, 170)) { svc.onSize() }
        b.addView(row(pick, size))

        val cal = btn("Калибровка", Color.rgb(90, 90, 110)) { svc.onCalib(false) }
        cal.setOnLongClickListener {
            svc.onCalib(true)
            true
        }
        val chk = btn("Проверить", Color.rgb(90, 90, 110)) { svc.onCheck() }
        b.addView(row(cal, chk))

        val go = btn("▶ Старт", Color.rgb(40, 140, 80)) { svc.onStart() }
        val no = btn("■ Стоп", Color.rgb(170, 60, 60)) { svc.onStop() }
        b.addView(row(go, no))

        val pb = ProgressBar(svc, null, android.R.attr.progressBarStyleHorizontal)
        pb.max = 100
        pb.progress = 0
        val pl = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10))
        pl.setMargins(dp(3), dp(6), dp(3), dp(2))
        pb.layoutParams = pl
        b.addView(pb)

        val pt = TextView(svc)
        pt.setTextColor(Color.WHITE)
        pt.textSize = 12f
        pt.gravity = Gravity.CENTER
        pt.text = "0%"
        b.addView(pt)

        r.addView(b)

        root = r
        body = b
        statusTv = st
        barTv = pt
        bar = pb
        sizeBtn = size
        startBtn = go
        stopBtn = no
    }

    /** Периодически обновляет строку состояния, пока бот не рисует. */
    private fun refresh() {
        if (root == null) return
        if (!running) {
            val s = svc.store
            sizeBtn?.text = "${s.size}×${s.size}"
            if (lastMsg == null) {
                statusTv?.text = idleText()
            }
        }
        main.postDelayed({ refresh() }, 1500)
    }

    fun idleText(): String {
        val s = svc.store
        val img = if (s.hasImage()) "есть" else "нет"
        val cal = if (svc.hasCalib()) "есть" else "нет"
        return "Картинка: $img\nПоле: ${s.size}×${s.size}\nКалибровка: $cal"
    }

    fun status(msg: String) {
        main.post {
            lastMsg = msg
            statusTv?.text = msg
        }
    }

    fun clearStatus() {
        main.post {
            lastMsg = null
            statusTv?.text = idleText()
        }
    }

    fun progress(pct: Int, text: String) {
        main.post {
            bar?.progress = pct
            barTv?.text = text
        }
    }

    /** Отодвигает панель левее поля рисования, чтобы она не перехватывала нажатия. */
    fun keepLeftOf(limit: Float) {
        main.post {
            val v = root ?: return@post
            val loc = IntArray(2)
            v.getLocationOnScreen(loc)
            val over = loc[0] + v.width + dp(4) - limit.toInt()
            if (over > 0) {
                lp.x -= over
                try {
                    wm.updateViewLayout(v, lp)
                } catch (e: Exception) {
                }
            }
        }
    }

    fun setRunning(v: Boolean) {
        main.post {
            running = v
            startBtn?.alpha = if (v) 0.4f else 1f
        }
    }

    /** Прячет/показывает панель (нужно, чтобы она не попала на скриншот). */
    fun setHidden(h: Boolean) {
        main.post { root?.visibility = if (h) View.INVISIBLE else View.VISIBLE }
    }
}

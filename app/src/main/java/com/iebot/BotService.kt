package com.iebot

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.TargetApi
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

sealed class Op {
    class Tap(val x: Float, val y: Float) : Op()
    class Swipe(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val ms: Long) : Op()
}

class BotService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: BotService? = null
    }

    private val main = Handler(Looper.getMainLooper())
    lateinit var store: Store
    private lateinit var wm: WindowManager
    private var panel: Panel? = null

    @Volatile
    private var runner: Runner? = null

    @Volatile
    private var busy = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        store = Store(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val p = Panel(this)
        panel = p
        p.show()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        runner?.stopFlag = true
        panel?.destroy()
        panel = null
        instance = null
        return super.onUnbind(intent)
    }

    // ---------------------------------------------------------------- вспомогательное

    fun screenKey(): String {
        val dm = DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(dm)
        return "${dm.widthPixels}x${dm.heightPixels}"
    }

    fun hasCalib(): Boolean = store.calib(screenKey()) != null

    private fun fullLp(touchable: Boolean): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (!touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        )
        p.gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) {
            p.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        return p
    }

    // ---------------------------------------------------------------- кнопки панели

    fun onPick() {
        try {
            val i = Intent(this, PickActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(i)
        } catch (e: Exception) {
            panel?.status("Не открылось. Выбери картинку в приложении IE-бот")
        }
    }

    fun onSize() {
        store.size = if (store.size == 32) 16 else 32
        panel?.clearStatus()
    }

    fun onCheck() {
        val c = store.calib(screenKey())
        if (c == null) {
            panel?.status("Сначала нажми «Калибровка»")
            return
        }
        showMarkers(c, 5000)
    }

    fun onCalib(manual: Boolean) {
        if (busy) return
        busy = true
        panel?.setRunning(true)
        Thread {
            try {
                var c: Calib? = null
                if (!manual && Build.VERSION.SDK_INT >= 30) {
                    panel?.status("Ищу поле…")
                    val b = shotHidden()
                    if (b != null) {
                        c = Detect.canvas(b)
                        b.recycle()
                    }
                    if (c == null) panel?.status("Авто не нашло пустое поле. Калибруй вручную")
                }
                if (c == null) c = manualCalib()
                if (c != null) {
                    store.setCalib(screenKey(), c)
                    panel?.status("Калибровка сохранена. Проверь красную сетку")
                    showMarkers(c, 4500)
                } else {
                    panel?.status("Калибровка отменена")
                }
            } catch (e: Throwable) {
                panel?.status("Ошибка: ${e.message}")
            } finally {
                busy = false
                panel?.setRunning(false)
            }
        }.start()
    }

    fun onStart() {
        if (busy) return
        val p = panel ?: return
        busy = true
        val r = Runner(this, store, p)
        runner = r
        p.setRunning(true)
        p.progress(0, "0%")
        Thread {
            try {
                r.run()
            } finally {
                busy = false
                runner = null
            }
        }.start()
    }

    fun onStop() {
        val r = runner
        if (r != null) {
            r.stopFlag = true
            panel?.status("Останавливаю…")
        }
    }

    // ---------------------------------------------------------------- калибровка

    /** Блокирующий вызов: нужен рабочий поток. */
    fun findCalib(): Calib? {
        val key = screenKey()
        val stored = store.calib(key)
        var detected: Calib? = null
        if (Build.VERSION.SDK_INT >= 30) {
            val b = shotHidden()
            if (b != null) {
                detected = Detect.canvas(b)
                b.recycle()
            }
        }
        val use: Calib? = if (detected != null && stored != null) {
            if (abs(detected.size - stored.size) / stored.size > 0.06f) stored else detected
        } else {
            detected ?: stored
        }
        if (use != null) {
            store.setCalib(key, use)
            return use
        }
        val m = manualCalib()
        if (m != null) store.setCalib(key, m)
        return m
    }

    private fun manualCalib(): Calib? {
        val q = LinkedBlockingQueue<Any>()
        val holder = arrayOfNulls<CalibView>(1)
        main.post {
            val v = CalibView(this) { c ->
                q.offer(c ?: Unit)
                val h = holder[0]
                if (h != null) {
                    try {
                        wm.removeView(h)
                    } catch (e: Exception) {
                    }
                }
            }
            holder[0] = v
            try {
                wm.addView(v, fullLp(true))
            } catch (e: Exception) {
                q.offer(Unit)
            }
        }
        val r = q.poll(180, TimeUnit.SECONDS)
        if (r == null) {
            main.post {
                val h = holder[0]
                if (h != null) {
                    try {
                        wm.removeView(h)
                    } catch (e: Exception) {
                    }
                }
            }
        }
        return r as? Calib
    }

    fun showMarkers(c: Calib, ms: Long) {
        main.post {
            val v = MarkerView(this, c, store.size)
            try {
                wm.addView(v, fullLp(false))
            } catch (e: Exception) {
                return@post
            }
            main.postDelayed({
                try {
                    wm.removeView(v)
                } catch (e: Exception) {
                }
            }, ms)
        }
    }

    // ---------------------------------------------------------------- нажатия

    /**
     * Выполняет до 10 нажатий/свайпов одним жестом: штрихи идут друг за другом.
     * Возвращает true, если система подтвердила выполнение.
     */
    fun dispatchOps(ops: List<Op>, tapMs: Long, gapMs: Long): Boolean {
        if (ops.isEmpty()) return true
        var attempt = 0
        while (attempt < 3) {
            val b = GestureDescription.Builder()
            var t = 0L
            for (op in ops) {
                val p = Path()
                val dur: Long
                if (op is Op.Swipe) {
                    p.moveTo(op.x0, op.y0)
                    p.lineTo(op.x1, op.y1)
                    dur = op.ms
                } else if (op is Op.Tap) {
                    p.moveTo(op.x, op.y)
                    dur = tapMs
                } else {
                    dur = tapMs
                }
                b.addStroke(GestureDescription.StrokeDescription(p, t, dur))
                t += dur + gapMs
            }
            val latch = CountDownLatch(1)
            val ok = AtomicBoolean(false)
            val cb = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    ok.set(true)
                    latch.countDown()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    latch.countDown()
                }
            }
            val sent = dispatchGesture(b.build(), cb, null)
            if (sent) {
                latch.await(t + 4000, TimeUnit.MILLISECONDS)
                if (ok.get()) return true
            }
            attempt++
            try {
                Thread.sleep(200)
            } catch (e: InterruptedException) {
                return false
            }
        }
        return false
    }

    // ---------------------------------------------------------------- ввод HEX

    /** Сначала пишет прямо в поле ввода, если это настоящий EditText, иначе через клавиатуру IE-бот. */
    fun typeHex(hex: String): Boolean {
        val node = findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (node != null && node.isEditable) {
            val args = Bundle()
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, hex)
            if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                if (Build.VERSION.SDK_INT >= 30) {
                    node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                }
                return true
            }
        }
        val latch = CountDownLatch(1)
        val ok = AtomicBoolean(false)
        main.post {
            ok.set(HexKeyboard.instance?.type(hex) == true)
            latch.countDown()
        }
        latch.await(2, TimeUnit.SECONDS)
        return ok.get()
    }

    // ---------------------------------------------------------------- скриншот

    /** Снимок экрана без нашей панели. Только из рабочего потока. */
    fun shotHidden(): Bitmap? {
        panel?.setHidden(true)
        try {
            Thread.sleep(200)
        } catch (e: InterruptedException) {
        }
        try {
            return shot()
        } finally {
            panel?.setHidden(false)
        }
    }

    fun shot(): Bitmap? {
        if (Build.VERSION.SDK_INT < 30) return null
        return shot30()
    }

    @TargetApi(30)
    private fun shot30(): Bitmap? {
        val latch = CountDownLatch(1)
        val holder = arrayOfNulls<Bitmap>(1)
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                        try {
                            val hb = screenshot.hardwareBuffer
                            val hw = Bitmap.wrapHardwareBuffer(hb, screenshot.colorSpace)
                            if (hw != null) {
                                holder[0] = hw.copy(Bitmap.Config.ARGB_8888, false)
                                hw.recycle()
                            }
                            hb.close()
                        } catch (e: Throwable) {
                        }
                        latch.countDown()
                    }

                    override fun onFailure(errorCode: Int) {
                        latch.countDown()
                    }
                }
            )
        } catch (e: Throwable) {
            return null
        }
        latch.await(6, TimeUnit.SECONDS)
        return holder[0]
    }
}

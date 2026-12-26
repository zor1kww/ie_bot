package com.iebot

import android.graphics.Bitmap
import android.os.Build
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Само рисование: подбор цветов, порядок действий, проверка по скриншоту и дорисовка. */
class Runner(private val svc: BotService, private val st: Store, private val ui: Panel) {

    @Volatile
    var stopFlag = false

    private var mult = 1.0
    private var cal = Calib(0f, 0f, 1f)
    private var n = 32
    private var expected = IntArray(0)
    private var total = 1
    private var done = 0
    private var baseDone = 0
    private var t0 = 0L
    private var lastUi = 0L
    private var hexChecked = false
    private var failure: String? = null

    private fun tapMs() = (Speeds.tapMs[st.speed] * mult).toLong()
    private fun gapMs() = (Speeds.gapMs[st.speed] * mult).toLong()
    private fun pauseMs() = (Speeds.pauseMs[st.speed] * mult).toLong()
    private fun dialogMs() = (Speeds.dialogMs[st.speed] * mult).toLong()
    private fun cellMs() = (Speeds.cellMs[st.speed] * mult).toLong()

    private fun nap(ms: Long) {
        var left = ms
        while (left > 0 && !stopFlag) {
            val s = min(left, 40L)
            try {
                Thread.sleep(s)
            } catch (e: InterruptedException) {
                return
            }
            left -= s
        }
    }

    fun run() {
        try {
            work()
        } catch (e: Throwable) {
            ui.status("Ошибка: ${e.javaClass.simpleName} ${e.message}")
        } finally {
            ui.setRunning(false)
        }
    }

    private fun work() {
        val bmp = ImageIO.load(svc)
        if (bmp == null) {
            ui.status("Нет картинки. Нажми «Картинка»")
            return
        }
        n = st.size
        val plan = Quant.planFor(Quant.resample(bmp, n, st.fit), n, st)
        expected = plan.cells.copyOf()
        val sw = plan.swatches
        hexChecked = false
        failure = null

        val counts = HashMap<Int, Int>()
        for (v in plan.cells) if (v >= 0) counts[v] = (counts[v] ?: 0) + 1
        var opaque = 0
        for (v in counts.values) opaque += v
        if (opaque == 0) {
            ui.status("Картинка прозрачная — рисовать нечего")
            return
        }

        ui.status("Ищу поле рисования…")
        val c = svc.findCalib()
        if (c == null) {
            ui.status("Калибровка не удалась")
            return
        }
        cal = c

        // самый частый цвет заливаем ведром, если на картинке нет прозрачных клеток
        var bucketId = -1
        if (st.bucket && opaque == n * n && counts.size > 1) {
            var top = -1
            var tc = 0
            for ((k, v) in counts) {
                if (v > tc) {
                    tc = v
                    top = k
                }
            }
            if (tc >= n * n / 4) bucketId = top
        }

        total = opaque
        done = 0
        baseDone = 0
        t0 = System.currentTimeMillis()
        ui.status("Рисую (${Speeds.names[st.speed]})…")
        ui.progress(0, "0%")

        tapRef(Geo.brushX[0], Geo.BRUSH_Y)
        if (bucketId >= 0 && !stopFlag) {
            selectColor(sw[bucketId])
            tapRef(Geo.BUCKET_X, Geo.BUCKET_Y)
            val q = cal.cell(n, n / 2, n / 2)
            svc.dispatchOps(listOf<Op>(Op.Tap(q.x, q.y)), tapMs(), 0L)
            nap(dialogMs())
            tapRef(Geo.brushX[0], Geo.BRUSH_Y)
            done = counts[bucketId] ?: 0
            baseDone = done
            report(true)
        }

        val order = ArrayList<Int>()
        for (k in counts.keys) if (k != bucketId) order.add(k)
        order.sortWith(compareByDescending<Int> { counts[it] ?: 0 }.thenBy { it })

        for (id in order) {
            if (stopFlag) break
            selectColor(sw[id])
            val list = ArrayList<Int>()
            for (i in plan.cells.indices) if (plan.cells[i] == id) list.add(i)
            paint(list, st.lines, true)
            // после первого HEX-цвета убеждаемся, что код действительно ввёлся
            if (sw[id].kind == 3 && !hexChecked && !stopFlag && Build.VERSION.SDK_INT >= 30) {
                hexChecked = true
                if (!hexWorked(list[0], sw[id].rgb)) {
                    ui.status("HEX не ввёлся. Выбери клавиатуру IE-бот или выключи «Точные цвета»")
                    return
                }
            }
        }
        if (stopFlag) {
            ui.status(failure ?: "Остановлено")
            return
        }

        if (Build.VERSION.SDK_INT >= 30) {
            verify(sw)
        } else {
            ui.status("Готово (проверка по скриншоту нужна Android 11+)")
            finish(true)
        }
    }

    // ---------------------------------------------------------------- действия

    private fun tapRef(rx: Float, ry: Float) {
        val q = cal.pt(rx, ry)
        svc.dispatchOps(listOf<Op>(Op.Tap(q.x, q.y)), tapMs(), 0L)
        nap(gapMs())
    }

    private fun fail(msg: String) {
        failure = msg
        stopFlag = true
        ui.status(msg)
    }

    /** Открывает окно цвета и по скриншоту убеждается, что оно открылось (до 3 попыток). */
    private fun openColorDialog(): Boolean {
        for (attempt in 0..2) {
            tapRef(Geo.RAINBOW_X, Geo.RAINBOW_Y)
            nap(dialogMs() + attempt * 600L)
            if (stopFlag) return false
            if (Build.VERSION.SDK_INT < 30) return true
            val bmp = svc.shotHidden() ?: return true
            var hits = 0
            for (p in Geo.dialogProbes) {
                val q = cal.pt(p.x, p.y)
                if (l1(sample(bmp, q.x, q.y), Geo.DIALOG_BG) <= 45) hits++
            }
            bmp.recycle()
            if (hits >= 2) return true
        }
        return false
    }

    /** Нажимает стрелку в окне «Введите текст» и проверяет, что окно закрылось. */
    private fun submitInput(): Boolean {
        if (Build.VERSION.SDK_INT < 30) return true
        for (attempt in 0..3) {
            if (stopFlag) return false
            val bmp = svc.shotHidden() ?: return true
            val arrow = Detect.inputArrow(bmp)
            bmp.recycle()
            if (arrow == null) return true
            if (attempt == 3) break
            svc.dispatchOps(listOf<Op>(Op.Tap(arrow.x, arrow.y)), tapMs(), 0L)
            nap(dialogMs() * 2)
        }
        return false
    }

    private fun selectColor(s: Swatch) {
        if (stopFlag) return
        if (s.kind == 0) {
            tapRef(Geo.palX[s.j], Geo.palY[s.i])
            return
        }
        val name = "#%06X".format(s.rgb)
        ui.status("Цвет $name: открываю окно…")
        if (!openColorDialog()) {
            fail("Окно «Пользовательский цвет» не открылось")
            return
        }
        if (s.kind == 3) {
            ui.status("Цвет $name: нажимаю на поле кода…")
            tapRef(Geo.HEX_X, Geo.HEX_Y)
            nap(dialogMs() * 2)
            ui.status("Цвет $name: ввожу код…")
            val hex = "#%06X".format(s.rgb)
            var typed = svc.typeHex(hex)
            var attempt = 0
            while (!typed && attempt < 2 && !stopFlag) {
                attempt++
                tapRef(Geo.HEX_X, Geo.HEX_Y)
                nap(dialogMs() * 3)
                typed = svc.typeHex(hex)
            }
            if (!typed) {
                fail("Не смог ввести $hex. Выбери клавиатуру IE-бот")
                return
            }
            nap(dialogMs() * 2)
            ui.status("Цвет $name: отправляю…")
            if (!submitInput()) {
                fail("Код напечатан, но окно ввода не закрылось")
                return
            }
        } else if (s.kind == 1) {
            tapRef(Geo.gridCx(s.j), Geo.gridCy(s.i))
        } else {
            tapRef(Geo.grayX[s.j], Geo.GRAY_Y)
        }
        nap(gapMs())
        tapRef(Geo.DLG_DONE_X, Geo.DLG_DONE_Y)
        nap(dialogMs())
        ui.status("Рисую (${Speeds.names[st.speed]})…")
    }

    /** Рисует клетки одного цвета: подряд идущие в строке — одним свайпом, остальные — тапами. */
    private fun paint(cells: List<Int>, lines: Boolean, count: Boolean) {
        val sorted = cells.sorted()
        val ops = ArrayList<Op>()
        val cnt = ArrayList<Int>()
        var i = 0
        while (i < sorted.size) {
            val y = sorted[i] / n
            var j = i
            while (j + 1 < sorted.size && sorted[j + 1] == sorted[j] + 1 && sorted[j + 1] / n == y) j++
            val len = j - i + 1
            if (lines && len >= 3) {
                val a = cal.cell(n, sorted[i] % n, y)
                val b = cal.cell(n, sorted[j] % n, y)
                ops.add(Op.Swipe(a.x, a.y, b.x, b.y, len * cellMs() + 40L))
                cnt.add(len)
            } else {
                for (k in i..j) {
                    val q = cal.cell(n, sorted[k] % n, y)
                    ops.add(Op.Tap(q.x, q.y))
                    cnt.add(1)
                }
            }
            i = j + 1
        }
        var k = 0
        while (k < ops.size && !stopFlag) {
            val e = k + 1
            svc.dispatchOps(ops.subList(k, e), tapMs(), gapMs())
            if (count) {
                for (m in k until e) done += cnt[m]
                report(false)
            }
            nap(gapMs())
            k = e
        }
    }

    // ---------------------------------------------------------------- проверка

    private fun verify(sw: List<Swatch>) {
        for (pass in 0..3) {
            if (stopFlag) {
                ui.status("Остановлено")
                return
            }
            ui.status(if (pass == 0) "Проверяю результат…" else "Проверка $pass/3…")
            nap(500)
            val bmp = svc.shotHidden()
            if (bmp == null) {
                ui.status("Готово (скриншот недоступен, без проверки)")
                finish(true)
                return
            }
            val miss = findMisses(bmp, sw)
            bmp.recycle()
            if (miss.isEmpty()) {
                ui.status("Готово ✓ всё совпало")
                finish(true)
                return
            }
            val rate = miss.size.toDouble() / (n * n)
            // ни одна нарисованная клетка не совпала — скорее всего сбита калибровка
            val drawn = expected.count { it >= 0 }
            if (pass == 0 && miss.count { expected[it] >= 0 } >= drawn * 9 / 10) {
                ui.status("Рисунок не появился на поле. Проверь калибровку и размер (16/32)")
                return
            }
            var note = ""
            if (pass == 0 && rate > 0.15 && st.lines) {
                st.lines = false
                note = " Линии отключил."
            }
            if (pass == 3) {
                ui.status("Готово, но не совпало ${miss.size} клеток")
                finish(false)
                return
            }
            mult = max(mult * 1.3, 1.5)
            ui.status("Дорисовываю ${miss.size}…$note")
            repair(miss, sw)
        }
    }

    private fun repair(miss: List<Int>, sw: List<Swatch>) {
        tapRef(Geo.brushX[0], Geo.BRUSH_Y)
        val byColor = HashMap<Int, ArrayList<Int>>()
        val erase = ArrayList<Int>()
        for (idx in miss) {
            val e = expected[idx]
            if (e >= 0) {
                var l = byColor[e]
                if (l == null) {
                    l = ArrayList()
                    byColor[e] = l
                }
                l.add(idx)
            } else {
                erase.add(idx)
            }
        }
        for ((id, cells) in byColor) {
            if (stopFlag) return
            selectColor(sw[id])
            paint(cells, false, false)
        }
        if (erase.isNotEmpty() && !stopFlag) {
            tapRef(Geo.ERASER_X, Geo.ERASER_Y)
            paint(erase, false, false)
            tapRef(Geo.brushX[0], Geo.BRUSH_Y)
        }
    }

    private fun l1(a: Int, b: Int): Int =
        abs(((a shr 16) and 255) - ((b shr 16) and 255)) +
            abs(((a shr 8) and 255) - ((b shr 8) and 255)) +
            abs((a and 255) - (b and 255))

    private fun sample(bmp: Bitmap, fx: Float, fy: Float): Int {
        val cx = fx.toInt()
        val cy = fy.toInt()
        var r = 0
        var g = 0
        var b = 0
        var k = 0
        for (dy in -1..1) {
            for (dx in -1..1) {
                val x = (cx + dx).coerceIn(0, bmp.width - 1)
                val y = (cy + dy).coerceIn(0, bmp.height - 1)
                val p = bmp.getPixel(x, y)
                r += (p shr 16) and 255
                g += (p shr 8) and 255
                b += p and 255
                k++
            }
        }
        return ((r / k) shl 16) or ((g / k) shl 8) or (b / k)
    }

    private fun hexWorked(idx: Int, rgb: Int): Boolean {
        nap(400)
        val bmp = svc.shotHidden() ?: return true
        val q = cal.cell(n, idx % n, idx / n)
        val got = sample(bmp, q.x, q.y)
        bmp.recycle()
        return l1(got, rgb) <= 45
    }

    private fun findMisses(bmp: Bitmap, sw: List<Swatch>): List<Int> {
        val cand = ArrayList<Int>()
        val idOf = HashMap<Int, Int>()
        for (v in expected) {
            if (v >= 0 && !idOf.containsKey(v)) {
                idOf[v] = cand.size
                cand.add(sw[v].rgb)
            }
        }
        val ch1 = cand.size
        cand.add(Detect.CHECK1)
        val ch2 = cand.size
        cand.add(Detect.CHECK2)

        val bad = ArrayList<Int>()
        for (idx in expected.indices) {
            val q = cal.cell(n, idx % n, idx / n)
            val rgb = sample(bmp, q.x, q.y)
            var best = -1
            var bd = Int.MAX_VALUE
            for (k in cand.indices) {
                val d = l1(rgb, cand[k])
                if (d < bd) {
                    bd = d
                    best = k
                }
            }
            val e = expected[idx]
            val ok = if (e >= 0) {
                best == idOf[e] && bd <= 60
            } else {
                (best == ch1 || best == ch2) && bd <= 60
            }
            if (!ok) bad.add(idx)
        }
        return bad
    }

    // ---------------------------------------------------------------- прогресс

    private fun fmt(sec: Int): String = "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"

    private fun report(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastUi < 300) return
        lastUi = now
        val pct = (done * 100 / max(1, total)).coerceIn(0, 100)
        val painted = done - baseDone
        var txt = "$pct%"
        if (painted > 0 && done < total) {
            val el = (now - t0) / 1000.0
            val eta = ((total - done) * el / painted).toInt()
            txt += " · ещё ~" + fmt(eta)
        }
        ui.progress(pct, txt)
    }

    private fun finish(allOk: Boolean) {
        ui.progress(100, if (allOk) "100% ✓" else "100%")
        if (allOk && st.pressDone) tapRef(Geo.DONE_X, Geo.DONE_Y)
    }

    companion object {
        /** Грубая оценка времени рисования в секундах. */
        fun estimateSec(plan: Quant.Plan, st: Store): Int {
            val sw = plan.swatches
            val sp = st.speed
            val per = (Speeds.tapMs[sp] + Speeds.gapMs[sp]).toDouble()
            var cells = 0
            val colors = HashSet<Int>()
            for (v in plan.cells) {
                if (v >= 0) {
                    cells++
                    colors.add(v)
                }
            }
            var dialog = 0
            var typed = 0
            for (c in colors) {
                if (sw[c].kind != 0) dialog++
                if (sw[c].kind == 3) typed++
            }
            val ms = cells * per +
                colors.size * 2 * per +
                dialog * (3 * per + 2.0 * Speeds.dialogMs[sp]) +
                typed * 4.0 * Speeds.dialogMs[sp] +
                cells * Speeds.gapMs[sp].toDouble()
            return (ms / 1000).toInt() + 13
        }
    }
}

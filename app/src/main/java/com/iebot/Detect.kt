package com.iebot

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Автоматически находит пустое клетчатое поле рисования на скриншоте. */
object Detect {
    const val CHECK1 = 0xF7F3F7
    const val CHECK2 = 0xDEDFEF

    /**
     * Окно игры «Введите текст» (поле с ярко-синей рамкой). Возвращает центр стрелки отправки
     * или null, если окна на экране нет.
     */
    fun inputArrow(bmp: Bitmap): P? {
        val w = bmp.width
        val row = IntArray(w)
        // тонкие горизонтальные полосы цвета рамки; толстые (например, небо) не считаются
        val bands = ArrayList<IntArray>() // верх, низ, правый край
        var start = -1
        var right = -1
        for (y in 0..bmp.height) {
            var cnt = 0
            var last = -1
            if (y < bmp.height) {
                bmp.getPixels(row, 0, w, 0, y, w, 1)
                for (x in 0 until w) {
                    val p = row[x]
                    if (abs((p shr 16) and 255) + abs(((p shr 8) and 255) - 153) + abs((p and 255) - 255) <= 24) {
                        cnt++
                        last = x
                    }
                }
            }
            if (cnt > w * 0.4) {
                if (start < 0) start = y
                right = max(right, last)
            } else if (start >= 0) {
                if (y - start <= 12) bands.add(intArrayOf(start, y - 1, right))
                start = -1
                right = -1
            }
        }
        if (bands.size < 2) return null
        val top = bands.first()[0]
        val bottom = bands.last()[1]
        val h = bottom - top
        if (h < 30 || h > bmp.height / 2) return null
        return P(max(bands.first()[2], bands.last()[2]) - h * 0.55f, (top + bottom) / 2f)
    }

    fun canvas(bmp: Bitmap): Calib? {
        val w = bmp.width
        val h = bmp.height
        val row = IntArray(w)
        val colCnt = IntArray(w)
        val rowCnt = IntArray(h)
        var c1 = 0L
        var c2 = 0L
        for (y in 0 until h) {
            bmp.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                val p = row[x]
                val r = (p shr 16) and 255
                val g = (p shr 8) and 255
                val b = p and 255
                val d1 = abs(r - 247) + abs(g - 243) + abs(b - 247)
                if (d1 <= 8) {
                    colCnt[x]++
                    rowCnt[y]++
                    c1++
                    continue
                }
                val d2 = abs(r - 222) + abs(g - 223) + abs(b - 239)
                if (d2 <= 8) {
                    colCnt[x]++
                    rowCnt[y]++
                    c2++
                }
            }
        }
        if (c1 < 2000 || c2 < 2000) return null
        if (min(c1, c2).toDouble() / max(c1, c2).toDouble() < 0.5) return null

        val maxCol = colCnt.max()
        val maxRow = rowCnt.max()
        val thC = (maxCol * 0.3).toInt()
        val thR = (maxRow * 0.3).toInt()
        var x0 = -1
        var x1 = -1
        for (x in 0 until w) {
            if (colCnt[x] >= thC) {
                if (x0 < 0) x0 = x
                x1 = x
            }
        }
        var y0 = -1
        var y1 = -1
        for (y in 0 until h) {
            if (rowCnt[y] >= thR) {
                if (y0 < 0) y0 = y
                y1 = y
            }
        }
        if (x0 < 0 || y0 < 0) return null
        val cw = x1 - x0 + 1
        val ch = y1 - y0 + 1
        if (cw < min(w, h) / 6) return null
        if (abs(cw - ch) > 0.05 * max(cw, ch)) return null
        return Calib(x0.toFloat(), y0.toFloat(), (cw + ch) / 2f)
    }
}

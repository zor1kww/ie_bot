package com.iebot

import kotlin.math.pow

object Lab {
    private fun lin(c: Int): Double {
        val v = c / 255.0
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    private fun f(t: Double): Double =
        if (t > 0.008856) Math.cbrt(t) else 7.787 * t + 16.0 / 116.0

    fun from(rgb: Int): FloatArray {
        val r = lin((rgb shr 16) and 255)
        val g = lin((rgb shr 8) and 255)
        val b = lin(rgb and 255)
        val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / 0.95047
        val y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b
        val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / 1.08883
        val fx = f(x)
        val fy = f(y)
        val fz = f(z)
        return floatArrayOf(
            (116.0 * fy - 16.0).toFloat(),
            (500.0 * (fx - fy)).toFloat(),
            (200.0 * (fy - fz)).toFloat()
        )
    }

    fun dist2(a: FloatArray, b: FloatArray): Float {
        val dl = a[0] - b[0]
        val da = a[1] - b[1]
        val db = a[2] - b[2]
        return dl * dl + da * da + db * db
    }
}

/**
 * Один доступный в игре цвет.
 * kind 0 — клетка палитры (i = строка, j = колонка),
 * kind 1 — клетка сетки в «Пользовательском цвете» (i = строка, j = колонка),
 * kind 2 — серый квадрат в «Пользовательском цвете» (j = номер),
 * kind 3 — любой цвет, вводится HEX-кодом.
 */
class Swatch(val rgb: Int, val kind: Int, val i: Int, val j: Int) {
    val lab: FloatArray = Lab.from(rgb)
}

object Pal {
    // -1 = не цвет (кнопка «радуга», пипетка)
    private val PAL = arrayOf(
        intArrayOf(-1, 0x000000, 0xFFFFFF, 0xD60818, 0xFFA54A, 0xFFDE00, 0x21FF00),
        intArrayOf(0x00E77B, 0x639CE7, 0xBD63CE, 0xFF6BB5, 0x634229, 0xDE1821, 0xFF7B00),
        intArrayOf(0xF7D629, 0x31CE7B, 0x3184E7, 0x9442AD, 0x946B42, 0xF76352, 0xFFBD6B),
        intArrayOf(0xF7EF6B, 0x8CEFA5, 0x9CBDEF, 0xDE8CDE, 0xFFBDCE, 0xCEAD8C, -1)
    )
    private val GRAYS = intArrayOf(0x313131, 0x636363, 0x9C9C9C, 0xCECECE)

    val swatches: List<Swatch> by lazy {
        val out = ArrayList<Swatch>()
        val seen = HashSet<Int>()
        for (r in PAL.indices) {
            for (c in PAL[r].indices) {
                val v = PAL[r][c]
                if (v >= 0 && seen.add(v)) out.add(Swatch(v, 0, r, c))
            }
        }
        for (r in 0 until Geo.GRID_ROWS) {
            for (c in 0 until Geo.GRID_COLS) {
                val v = GridData.COLORS[r * Geo.GRID_COLS + c]
                if (seen.add(v)) out.add(Swatch(v, 1, r, c))
            }
        }
        for (k in GRAYS.indices) {
            if (seen.add(GRAYS[k])) out.add(Swatch(GRAYS[k], 2, 0, k))
        }
        out
    }
}

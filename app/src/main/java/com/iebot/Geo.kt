package com.iebot

class P(val x: Float, val y: Float)

/**
 * Геометрия окна «Создатель предметов».
 * Все числа сняты со скриншота 1650x720 и заданы относительно поля рисования,
 * поэтому подходят для любого экрана: достаточно знать, где на экране поле.
 */
object Geo {
    const val REF_X0 = 358f
    const val REF_Y0 = 153f
    const val REF_SIZE = 537f

    // палитра: 4 строки по 7 колонок
    val palX = floatArrayOf(944f, 1000f, 1056f, 1112f, 1168f, 1224f, 1280f)
    val palY = floatArrayOf(152f, 208f, 264f, 320f)

    // кнопка «радуга» (открывает «Пользовательский цвет»)
    const val RAINBOW_X = 944f
    const val RAINBOW_Y = 152f

    // инструменты
    val brushX = floatArrayOf(1112f, 1168f, 1224f)
    const val BRUSH_Y = 567f
    const val BUCKET_X = 1280f
    const val BUCKET_Y = 567f
    const val UNDO_X = 1000f
    const val UNDO_Y = 625f
    const val REDO_X = 1168f
    const val REDO_Y = 625f
    const val ERASER_X = 1280f
    const val ERASER_Y = 625f
    const val DONE_X = 1112f
    const val DONE_Y = 680f

    // окно «Пользовательский цвет»
    const val GRID_X0 = 664.8f
    const val GRID_Y0 = 225.9f
    const val GRID_CW = 17.4f
    const val GRID_CH = 17.3375f
    const val GRID_COLS = 32
    const val GRID_ROWS = 16
    val grayX = floatArrayOf(866f, 916f, 966f, 1016f)
    const val GRAY_Y = 556f
    const val DLG_DONE_X = 1034f
    const val DLG_DONE_Y = 625f

    // точки фона окна «Пользовательский цвет», по ним проверяется, что оно открыто
    const val DIALOG_BG = 0x4A5A84
    val dialogProbes = arrayOf(P(1000f, 195f), P(1190f, 195f), P(837f, 556f))

    const val HEX_X = 1160f
    const val HEX_Y = 556f

    fun gridCx(col: Int) = GRID_X0 + (col + 0.5f) * GRID_CW
    fun gridCy(row: Int) = GRID_Y0 + (row + 0.5f) * GRID_CH
}

/** Положение поля рисования на экране (левый верхний угол и сторона квадрата, в пикселях). */
class Calib(val x0: Float, val y0: Float, val size: Float) {
    private fun scale() = size / Geo.REF_SIZE

    /** Точка из системы координат скриншота -> точка на экране. */
    fun pt(rx: Float, ry: Float): P {
        val s = scale()
        return P(x0 + (rx - Geo.REF_X0) * s, y0 + (ry - Geo.REF_Y0) * s)
    }

    /** Центр клетки (cx, cy) на поле n x n. */
    fun cell(n: Int, cx: Int, cy: Int): P =
        P(x0 + (cx + 0.5f) * size / n, y0 + (cy + 0.5f) * size / n)

    fun enc(): String = "$x0,$y0,$size"

    companion object {
        fun dec(s: String?): Calib? {
            if (s == null) return null
            val p = s.split(",")
            if (p.size != 3) return null
            val a = p[0].toFloatOrNull() ?: return null
            val b = p[1].toFloatOrNull() ?: return null
            val c = p[2].toFloatOrNull() ?: return null
            return Calib(a, b, c)
        }
    }
}

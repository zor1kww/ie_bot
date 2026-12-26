package com.iebot

import android.content.Context
import java.io.File

object Speeds {
    // индекс: 0 = безопасно, 1 = обычно, 2 = быстро
    val tapMs = longArrayOf(70, 55, 45)
    val gapMs = longArrayOf(200, 80, 30)
    val pauseMs = longArrayOf(160, 90, 45)
    val dialogMs = longArrayOf(500, 320, 220)
    val cellMs = longArrayOf(55, 38, 26)
    val names = arrayOf("Безопасно", "Обычно", "Быстро")
}

class Store(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("iebot", Context.MODE_PRIVATE)
    private val dir: File = ctx.applicationContext.filesDir

    val imageFile: File get() = File(dir, "image.png")
    fun hasImage(): Boolean = imageFile.exists()

    var size: Int
        get() = sp.getInt("size", 32)
        set(v) { sp.edit().putInt("size", v).apply() }

    var maxColors: Int
        get() = sp.getInt("colors", 24)
        set(v) { sp.edit().putInt("colors", v).apply() }

    /** true = вписать целиком (прозрачные поля), false = обрезать по центру */
    var fit: Boolean
        get() = sp.getBoolean("fit", false)
        set(v) { sp.edit().putBoolean("fit", v).apply() }

    var speed: Int
        get() = sp.getInt("speed", 1).coerceIn(0, 2)
        set(v) { sp.edit().putInt("speed", v).apply() }

    var lines: Boolean
        get() = sp.getBoolean("lines", true)
        set(v) { sp.edit().putBoolean("lines", v).apply() }

    var bucket: Boolean
        get() = sp.getBoolean("bucket", true)
        set(v) { sp.edit().putBoolean("bucket", v).apply() }

    /** true = точные цвета картинки, вводятся HEX-кодом */
    var hex: Boolean
        get() = sp.getBoolean("hex", false)
        set(v) { sp.edit().putBoolean("hex", v).apply() }

    /** true = белый фон по краям картинки считается прозрачным */
    var noWhite: Boolean
        get() = sp.getBoolean("nowhite", true)
        set(v) { sp.edit().putBoolean("nowhite", v).apply() }

    var pressDone: Boolean
        get() = sp.getBoolean("done", false)
        set(v) { sp.edit().putBoolean("done", v).apply() }

    fun calib(key: String): Calib? = Calib.dec(sp.getString("calib_$key", null))

    fun setCalib(key: String, c: Calib) {
        sp.edit().putString("calib_$key", c.enc()).apply()
    }

    fun clearCalib(key: String) {
        sp.edit().remove("calib_$key").apply()
    }
}

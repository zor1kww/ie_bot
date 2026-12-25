package com.iebot

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.FileOutputStream

object ImageIO {
    const val REQ = 4711

    fun chooser(a: Activity) {
        val i = Intent(Intent.ACTION_GET_CONTENT)
        i.type = "image/*"
        i.addCategory(Intent.CATEGORY_OPENABLE)
        a.startActivityForResult(Intent.createChooser(i, "Выбери картинку"), REQ)
    }

    /** Копирует выбранную картинку в память приложения (не больше 1024 px по длинной стороне). */
    fun save(ctx: Context, uri: Uri): Boolean {
        return try {
            val cr = ctx.contentResolver
            val bounds = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            cr.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1024) sample *= 2
            val opts = BitmapFactory.Options()
            opts.inSampleSize = sample
            var bmp = cr.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return false

            var degrees = 0
            try {
                cr.openInputStream(uri).use { s ->
                    if (s != null) {
                        val ex = ExifInterface(s)
                        degrees = when (
                            ex.getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,
                                ExifInterface.ORIENTATION_NORMAL
                            )
                        ) {
                            ExifInterface.ORIENTATION_ROTATE_90 -> 90
                            ExifInterface.ORIENTATION_ROTATE_180 -> 180
                            ExifInterface.ORIENTATION_ROTATE_270 -> 270
                            else -> 0
                        }
                    }
                }
            } catch (e: Exception) {
                degrees = 0
            }
            if (degrees != 0) {
                val m = Matrix()
                m.postRotate(degrees.toFloat())
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            }
            FileOutputStream(Store(ctx).imageFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun load(ctx: Context): Bitmap? {
        val f = Store(ctx).imageFile
        if (!f.exists()) return null
        return BitmapFactory.decodeFile(f.absolutePath)
    }
}

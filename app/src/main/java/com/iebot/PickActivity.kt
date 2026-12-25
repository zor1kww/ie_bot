package com.iebot

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/** Невидимая активность: открывает выбор картинки (кнопка «Картинка» на панели) и сразу закрывается. */
class PickActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            ImageIO.chooser(this)
        } catch (e: Exception) {
            finish()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == ImageIO.REQ && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) {
                val ok = ImageIO.save(this, uri)
                Toast.makeText(this, if (ok) "Картинка загружена" else "Не удалось открыть картинку", Toast.LENGTH_SHORT).show()
            }
        }
        finish()
    }
}

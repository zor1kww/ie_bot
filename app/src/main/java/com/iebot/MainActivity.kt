package com.iebot

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var st: Store
    private lateinit var status: TextView
    private lateinit var preview: ImageView
    private lateinit var info: TextView
    private lateinit var colorsLabel: TextView
    private var src: Bitmap? = null

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        st = Store(this)
        build()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        src = ImageIO.load(this)
        refreshPreview()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == ImageIO.REQ && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) {
                if (!ImageIO.save(this, uri)) {
                    Toast.makeText(this, "Не удалось открыть картинку", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun label(text: String, size: Float = 15f, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = size
        t.setTextColor(Color.rgb(30, 34, 48))
        if (bold) t.setTypeface(t.typeface, android.graphics.Typeface.BOLD)
        t.setPadding(0, dp(10), 0, dp(4))
        return t
    }

    private fun button(text: String, click: () -> Unit): Button {
        val b = Button(this)
        b.text = text
        b.isAllCaps = false
        b.setOnClickListener { click() }
        return b
    }

    private fun radio(items: Array<String>, selected: Int, onSel: (Int) -> Unit): RadioGroup {
        val g = RadioGroup(this)
        g.orientation = RadioGroup.VERTICAL
        for (i in items.indices) {
            val rb = RadioButton(this)
            rb.id = View.generateViewId()
            rb.text = items[i]
            rb.tag = i
            g.addView(rb)
            if (i == selected) rb.isChecked = true
        }
        g.setOnCheckedChangeListener { grp, id ->
            val v = grp.findViewById<RadioButton>(id)
            if (v != null) onSel(v.tag as Int)
        }
        return g
    }

    private fun check(text: String, value: Boolean, onChange: (Boolean) -> Unit): CheckBox {
        val c = CheckBox(this)
        c.text = text
        c.isChecked = value
        c.setOnCheckedChangeListener { _, v -> onChange(v) }
        return c
    }

    private fun build() {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(12), dp(16), dp(24))

        col.addView(label("IE-бот для MultiCraft", 22f, true))
        status = label("", 14f)
        col.addView(status)
        col.addView(button("Включить службу (Спецвозможности)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        col.addView(button("Не включается? Открыть данные приложения") {
            val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            i.data = Uri.parse("package:$packageName")
            startActivity(i)
        })
        col.addView(label("Если выключатель серый: в «Данных приложения» нажми ⋮ вверху справа → «Разрешить ограниченные настройки», потом включи службу ещё раз.", 12f))

        col.addView(label("1. Картинка", 17f, true))
        col.addView(button("Выбрать картинку") { ImageIO.chooser(this) })

        preview = ImageView(this)
        preview.setBackgroundColor(Color.rgb(224, 224, 236))
        preview.adjustViewBounds = true
        col.addView(preview, LinearLayout.LayoutParams(dp(256), dp(256)))
        info = label("", 13f)
        col.addView(info)

        col.addView(label("2. Настройки", 17f, true))
        col.addView(label("Размер поля в игре", 14f))
        col.addView(radio(arrayOf("16 × 16", "32 × 32"), if (st.size == 16) 0 else 1) {
            st.size = if (it == 0) 16 else 32
            refreshPreview()
        })
        col.addView(label("Если картинка не квадратная", 14f))
        col.addView(radio(arrayOf("Обрезать по центру", "Вписать целиком (прозрачные поля)"), if (st.fit) 1 else 0) {
            st.fit = it == 1
            refreshPreview()
        })

        colorsLabel = label("", 14f)
        col.addView(colorsLabel)
        val sb = SeekBar(this)
        sb.max = 62
        sb.progress = st.maxColors - 2
        colorsLabel.text = "Максимум цветов: ${st.maxColors} (меньше цветов — быстрее)"
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                colorsLabel.text = "Максимум цветов: ${p + 2} (меньше цветов — быстрее)"
            }

            override fun onStartTrackingTouch(s: SeekBar?) {}

            override fun onStopTrackingTouch(s: SeekBar?) {
                st.maxColors = (s?.progress ?: 22) + 2
                refreshPreview()
            }
        })
        col.addView(sb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        col.addView(check("Точные цвета (HEX)", st.hex) {
            st.hex = it
            refreshPreview()
        })
        col.addView(label("Если бот напишет, что не смог ввести HEX: включи клавиатуру IE-бот и выбери её на время рисования.", 12f))
        col.addView(button("Включить клавиатуру IE-бот") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        col.addView(button("Выбрать клавиатуру") {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        })

        col.addView(check("Белый фон сделать прозрачным", st.noWhite) {
            st.noWhite = it
            refreshPreview()
        })

        col.addView(label("Скорость", 14f))
        col.addView(radio(Speeds.names, st.speed) {
            st.speed = it
            refreshPreview()
        })
        col.addView(check("Быстрые линии (свайпы). Если не рисуют, бот сам отключит", st.lines) { st.lines = it })
        col.addView(check("Заливать фон ведром", st.bucket) { st.bucket = it })
        col.addView(check("Нажать «Готово» в конце", st.pressDone) { st.pressDone = it })

        col.addView(label("3. Как пользоваться", 17f, true))
        col.addView(
            label(
                "• Включи службу «IE-бот» в спецвозможностях — поверх игры появится панель.\n" +
                    "• В игре: /ie → выбери предмет и размер поля → окно «Создатель предметов».\n" +
                    "• В панели: «Калибровка» (один раз, найдёт поле само; если не нашло — два касания по углам). Потом «Проверить» — красная сетка должна лежать ровно на поле.\n" +
                    "• Размер на панели (16/32) должен совпадать с игрой.\n" +
                    "• «▶ Старт»: бот сам рисует, потом по скриншоту проверяет и дорисовывает ошибки.\n" +
                    "• Панель можно двигать за заголовок и сворачивать кнопкой «–».\n" +
                    "• Не трогай экран, пока идёт рисование.",
                13f
            )
        )

        val sv = ScrollView(this)
        sv.addView(col)
        setContentView(sv)
    }

    private fun refreshStatus() {
        val on = BotService.instance != null
        status.text = if (on) "Служба включена ✓ — панель видна поверх игры" else "Служба выключена ✗"
        status.setTextColor(if (on) Color.rgb(20, 120, 50) else Color.rgb(170, 40, 40))
    }

    private fun refreshPreview() {
        val s = src
        if (s == null) {
            preview.setImageDrawable(null)
            info.text = "Картинка не выбрана"
            return
        }
        val n = st.size
        val plan = Quant.planFor(Quant.resample(s, n, st.fit), n, st)
        val sw = plan.swatches
        val px = IntArray(n * n)
        val used = HashSet<Int>()
        for (i in px.indices) {
            val v = plan.cells[i]
            if (v >= 0) {
                px[i] = (0xFF shl 24) or sw[v].rgb
                used.add(v)
            } else {
                px[i] = 0
            }
        }
        val out = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
        preview.setImageBitmap(Bitmap.createScaledBitmap(out, 512, 512, false))
        var dialog = 0
        for (v in used) if (sw[v].kind != 0) dialog++
        val sec = Runner.estimateSec(plan, st)
        info.text = "Так будет выглядеть в игре.\nЦветов: ${used.size} (через окно «Пользовательский цвет»: $dialog)\n" +
            "Примерное время: до ${sec / 60} мин ${sec % 60} с"
    }
}

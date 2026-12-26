package com.iebot

import android.graphics.Bitmap
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

object Quant {

    /** cells[i] = номер цвета в Pal.swatches или -1 (прозрачная клетка). */
    class Plan(val n: Int, val cells: IntArray, val swatches: List<Swatch>)

    /**
     * Уменьшает картинку до n x n усреднением по площади.
     * fit = false: обрезка по центру до квадрата; fit = true: картинка целиком, поля прозрачные.
     * Возвращает ARGB.
     */
    fun resample(src: Bitmap, n: Int, fit: Boolean): IntArray {
        var bm = src
        val longest = max(bm.width, bm.height)
        if (longest > 768) {
            val k = 768f / longest
            bm = Bitmap.createScaledBitmap(
                bm, max(1, (bm.width * k).toInt()), max(1, (bm.height * k).toInt()), true
            )
        }
        val w = bm.width
        val h = bm.height
        val data = IntArray(w * h)
        bm.getPixels(data, 0, w, 0, 0, w, h)

        val side = if (fit) max(w, h).toFloat() else min(w, h).toFloat()
        val ox = (w - side) / 2f
        val oy = (h - side) / 2f
        val step = side / n
        val out = IntArray(n * n)

        for (ty in 0 until n) {
            for (tx in 0 until n) {
                val sx0 = ox + tx * step
                val sx1 = sx0 + step
                val sy0 = oy + ty * step
                val sy1 = sy0 + step
                val ix0 = floor(sx0).toInt()
                val ix1 = ceil(sx1).toInt() - 1
                val iy0 = floor(sy0).toInt()
                val iy1 = ceil(sy1).toInt() - 1
                var a = 0.0
                var r = 0.0
                var g = 0.0
                var b = 0.0
                var wsum = 0.0
                for (yy in iy0..iy1) {
                    for (xx in ix0..ix1) {
                        val wx = min(sx1, (xx + 1).toFloat()) - max(sx0, xx.toFloat())
                        val wy = min(sy1, (yy + 1).toFloat()) - max(sy0, yy.toFloat())
                        if (wx <= 0f || wy <= 0f) continue
                        val wt = (wx * wy).toDouble()
                        wsum += wt
                        if (xx < 0 || yy < 0 || xx >= w || yy >= h) continue
                        val p = data[yy * w + xx]
                        val pa = (p ushr 24) / 255.0
                        a += pa * wt
                        r += ((p shr 16) and 255) * pa * wt
                        g += ((p shr 8) and 255) * pa * wt
                        b += (p and 255) * pa * wt
                    }
                }
                if (wsum <= 0.0 || a <= 0.0) {
                    out[ty * n + tx] = 0
                } else {
                    val alpha = a / wsum
                    val rr = (r / a).toInt().coerceIn(0, 255)
                    val gg = (g / a).toInt().coerceIn(0, 255)
                    val bb = (b / a).toInt().coerceIn(0, 255)
                    val aa = (alpha * 255).toInt().coerceIn(0, 255)
                    out[ty * n + tx] = (aa shl 24) or (rr shl 16) or (gg shl 8) or bb
                }
            }
        }
        return out
    }

    private fun nearest(lab: FloatArray, sw: List<Swatch>): Int {
        var best = 0
        var bd = Float.MAX_VALUE
        for (k in sw.indices) {
            val d = Lab.dist2(lab, sw[k].lab)
            if (d < bd) {
                bd = d
                best = k
            }
        }
        return best
    }

    /** Точные цвета: k-средних в Lab до maxColors; совпавшие с палитрой берутся из неё (это быстрее). */
    fun planHex(px: IntArray, n: Int, maxColors: Int): Plan {
        val total = n * n
        val cells = IntArray(total) { -1 }
        val idx = (0 until total).filter { (px[it] ushr 24) >= 128 }
        if (idx.isEmpty()) return Plan(n, cells, emptyList())
        val labs = idx.map { Lab.from(px[it] and 0xFFFFFF) }

        val centers = ArrayList<FloatArray>()
        centers.add(labs[0])
        val far = FloatArray(labs.size) { Lab.dist2(labs[it], labs[0]) }
        while (centers.size < max(1, maxColors)) {
            var best = 0
            for (i in far.indices) if (far[i] > far[best]) best = i
            if (far[best] < 1f) break
            centers.add(labs[best])
            for (i in far.indices) far[i] = min(far[i], Lab.dist2(labs[i], labs[best]))
        }

        val owner = IntArray(labs.size)
        for (iter in 0 until 12) {
            for (i in labs.indices) {
                var best = 0
                for (k in centers.indices) {
                    if (Lab.dist2(labs[i], centers[k]) < Lab.dist2(labs[i], centers[best])) best = k
                }
                owner[i] = best
            }
            for (k in centers.indices) {
                val sum = FloatArray(3)
                var c = 0
                for (i in labs.indices) {
                    if (owner[i] != k) continue
                    for (d in 0..2) sum[d] += labs[i][d]
                    c++
                }
                if (c > 0) centers[k] = FloatArray(3) { sum[it] / c }
            }
        }

        val presets = Pal.swatches.filter { it.kind == 0 }
        val out = ArrayList<Swatch>()
        val idOf = HashMap<Int, Int>()
        for (k in centers.indices) {
            var r = 0
            var g = 0
            var b = 0
            var c = 0
            for (i in labs.indices) {
                if (owner[i] != k) continue
                val p = px[idx[i]]
                r += (p shr 16) and 255
                g += (p shr 8) and 255
                b += p and 255
                c++
            }
            if (c == 0) continue
            val rgb = ((r / c) shl 16) or ((g / c) shl 8) or (b / c)
            val lab = Lab.from(rgb)
            val sw = presets.firstOrNull { Lab.dist2(it.lab, lab) < 4f } ?: Swatch(rgb, 3, 0, 0)
            val id = idOf.getOrPut(sw.rgb) {
                out.add(sw)
                out.size - 1
            }
            for (i in labs.indices) if (owner[i] == k) cells[idx[i]] = id
        }
        return Plan(n, cells, out)
    }

    /** Делает прозрачным белый фон, соприкасающийся с краем (белое внутри рисунка остаётся). */
    private fun dropWhite(px: IntArray, n: Int): IntArray {
        val out = px.copyOf()
        val seen = BooleanArray(n * n)
        val stack = ArrayList<Int>()
        for (i in 0 until n) {
            stack.add(i)
            stack.add((n - 1) * n + i)
            stack.add(i * n)
            stack.add(i * n + n - 1)
        }
        while (stack.isNotEmpty()) {
            val c = stack.removeAt(stack.size - 1)
            if (seen[c]) continue
            seen[c] = true
            val p = out[c]
            val clear = (p ushr 24) < 128
            val white = ((p shr 16) and 255) >= 242 && ((p shr 8) and 255) >= 242 && (p and 255) >= 242
            if (!clear && !white) continue
            out[c] = 0
            if (c % n > 0) stack.add(c - 1)
            if (c % n < n - 1) stack.add(c + 1)
            if (c >= n) stack.add(c - n)
            if (c < n * (n - 1)) stack.add(c + n)
        }
        return out
    }

    fun planFor(src: IntArray, n: Int, st: Store): Plan {
        val px = if (st.noWhite) dropWhite(src, n) else src
        return if (st.hex) planHex(px, n, st.maxColors) else plan(px, n, st.maxColors)
    }

    /** Подбирает ближайшие игровые цвета и оставляет не больше maxColors разных. */
    fun plan(px: IntArray, n: Int, maxColors: Int): Plan {
        val sw = Pal.swatches
        val total = n * n
        val cells = IntArray(total) { -1 }
        val labs = arrayOfNulls<FloatArray>(total)
        for (i in 0 until total) {
            val p = px[i]
            if ((p ushr 24) < 128) continue
            val lab = Lab.from(p and 0xFFFFFF)
            labs[i] = lab
            cells[i] = nearest(lab, sw)
        }
        val count = HashMap<Int, Int>()
        for (v in cells) if (v >= 0) count[v] = (count[v] ?: 0) + 1

        while (count.size > max(1, maxColors)) {
            var victim = -1
            var vc = Int.MAX_VALUE
            for ((k, c) in count) {
                if (c < vc || (c == vc && k < victim)) {
                    vc = c
                    victim = k
                }
            }
            count.remove(victim)
            val keys = count.keys.toList()
            for (i in 0 until total) {
                if (cells[i] != victim) continue
                val lab = labs[i] ?: continue
                var best = keys[0]
                var bd = Float.MAX_VALUE
                for (k in keys) {
                    val d = Lab.dist2(lab, sw[k].lab)
                    if (d < bd) {
                        bd = d
                        best = k
                    }
                }
                cells[i] = best
                count[best] = (count[best] ?: 0) + 1
            }
        }
        return Plan(n, cells, sw)
    }
}

package id.keyglass.overlay

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.min

enum class Ic { MAP, EDIT, CROSS, GFX, RAM, CLOSE, ADD, KEY, SMALL, BIG, TRASH, CHECK, LOGO }

class Sk(val root: View, val set: (Int) -> Unit)

object UI {
    val BG = 0xFF0B0E11.toInt()
    val CARD = 0xFF14191E.toInt()
    val CHIP = 0xFF1B2228.toInt()
    val LINE = 0xFF252D34.toInt()
    val TXT = 0xFFE8EDF1.toInt()
    val SUB = 0xFF8A96A0.toInt()
    val ACC = 0xFF2DD4BF.toInt()
    val ON_ACC = 0xFF04201C.toInt()
    val OFF = 0xFF3A444C.toInt()
    val FLOAT = 0xE6141A20.toInt()

    fun dp(c: Context, v: Float) = (v * c.resources.displayMetrics.density + 0.5f).toInt()
    fun dp(c: Context, v: Int) = dp(c, v.toFloat())

    fun bg(c: Context, color: Int, r: Int, stroke: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(c, r).toFloat()
        if (stroke > 0) setStroke(dp(c, stroke), LINE)
    }

    fun text(c: Context, t: String, sp: Float, color: Int = TXT, bold: Boolean = false) = TextView(c).apply {
        text = t; textSize = sp; setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    fun paint(v: TextView, on: Boolean) {
        v.background = bg(v.context, if (on) ACC else CHIP, 18, if (on) 0 else 1)
        v.setTextColor(if (on) ON_ACC else TXT)
    }

    fun chip(c: Context, t: String, on: Boolean, click: () -> Unit) = TextView(c).apply {
        text = t; textSize = 12f; gravity = Gravity.CENTER
        setPadding(dp(c, 4), dp(c, 9), dp(c, 4), dp(c, 9))
        paint(this, on); setOnClickListener { click() }
    }

    fun seek(c: Context, name: String, min: Int, max: Int, cur: Int, unit: String, onSet: (Int) -> Unit): Sk {
        val box = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val head = LinearLayout(c)
        val v = text(c, "$cur$unit", 13f, TXT, true)
        head.addView(text(c, name, 13f, SUB), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        head.addView(v)
        val sb = SeekBar(c).apply {
            this.max = max - min; progress = cur - min
            progressTintList = ColorStateList.valueOf(ACC); thumbTintList = ColorStateList.valueOf(ACC)
            progressBackgroundTintList = ColorStateList.valueOf(OFF)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) { v.text = "${p + min}$unit" }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) { onSet(s.progress + min) }
            })
        }
        box.addView(head); box.addView(sb)
        return Sk(box) { sb.progress = it - min }
    }

    private val PRESETS = listOf("Asli" to 100, "Ringan" to 80, "Sedang" to 65, "Blocky" to 50, "Kotak" to 35)

    /** Panel grafis (dipakai di aplikasi dan di dalam game). */
    fun gfxPanel(c: Context, onClose: (() -> Unit)?): View {
        val box = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        box.addView(text(c, "Grafis", 16f, TXT, true))
        box.addView(text(c, "Turunkan resolusi supaya tampilan kotak-kotak dan lebih ringan. Disarankan diatur sebelum game dibuka.", 12f, SUB),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(c, 4) })
        val chips = ArrayList<TextView>()
        lateinit var sk: Sk
        fun refresh() { chips.forEachIndexed { i, t -> paint(t, PRESETS[i].second == Store.gfxPct) } }
        val row = LinearLayout(c)
        PRESETS.forEachIndexed { i, pr ->
            val t = chip(c, pr.first, PRESETS[i].second == Store.gfxPct) { Gfx.apply(pr.second); sk.set(pr.second); refresh() }
            chips.add(t)
            row.addView(t, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { if (i < PRESETS.size - 1) marginEnd = dp(c, 6) })
        }
        box.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(c, 14) })
        sk = seek(c, "Resolusi", 30, 100, Store.gfxPct, "%") { Gfx.apply(it); refresh() }
        box.addView(sk.root, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(c, 14) })
        val acts = LinearLayout(c)
        val reset = chip(c, "Reset normal", false) { Gfx.reset(); sk.set(100); refresh() }
        acts.addView(reset, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        if (onClose != null) acts.addView(chip(c, "Tutup", true) { onClose() },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(c, 8) })
        box.addView(acts, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(c, 14) })
        return box
    }
}

/** Tombol bulat dengan ikon gambar sendiri (tanpa aset). */
class RoundBtn(c: Context, var icon: Ic, var on: Boolean = false) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(cv: Canvas) {
        val cx = width / 2f; val cy = height / 2f; val r = min(width, height) / 2f - 1.5f
        p.style = Paint.Style.FILL; p.color = if (on) UI.ACC else UI.FLOAT
        cv.drawCircle(cx, cy, r, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f * resources.displayMetrics.density
        p.color = if (on) 0x00000000 else 0x55FFFFFF
        cv.drawCircle(cx, cy, r, p)
        drawIcon(cv, icon, cx, cy, r * 0.42f, if (on) UI.ON_ACC else UI.TXT, p)
    }

    companion object {
        fun drawIcon(cv: Canvas, ic: Ic, cx: Float, cy: Float, s: Float, col: Int, p: Paint) {
            p.style = Paint.Style.STROKE; p.color = col; p.strokeWidth = s * 0.26f
            p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
            when (ic) {
                Ic.CLOSE -> {
                    cv.drawLine(cx - s * 0.7f, cy - s * 0.7f, cx + s * 0.7f, cy + s * 0.7f, p)
                    cv.drawLine(cx + s * 0.7f, cy - s * 0.7f, cx - s * 0.7f, cy + s * 0.7f, p)
                }
                Ic.ADD -> { cv.drawLine(cx - s, cy, cx + s, cy, p); cv.drawLine(cx, cy - s, cx, cy + s, p) }
                Ic.CHECK -> {
                    val pa = Path(); pa.moveTo(cx - s, cy); pa.lineTo(cx - s * 0.3f, cy + s * 0.7f); pa.lineTo(cx + s, cy - s * 0.7f)
                    cv.drawPath(pa, p)
                }
                Ic.CROSS -> {
                    cv.drawCircle(cx, cy, s * 0.55f, p)
                    cv.drawLine(cx - s, cy, cx - s * 0.3f, cy, p); cv.drawLine(cx + s * 0.3f, cy, cx + s, cy, p)
                    cv.drawLine(cx, cy - s, cx, cy - s * 0.3f, p); cv.drawLine(cx, cy + s * 0.3f, cx, cy + s, p)
                }
                Ic.EDIT -> {
                    cv.drawLine(cx - s, cy, cx + s, cy, p); cv.drawLine(cx, cy - s, cx, cy + s, p)
                    val a = s * 0.4f
                    for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                        val tx = cx + dx * s; val ty = cy + dy * s
                        val bx = tx - dx * a; val by = ty - dy * a
                        cv.drawLine(tx, ty, bx - dy * a, by + dx * a, p); cv.drawLine(tx, ty, bx + dy * a, by - dx * a, p)
                    }
                }
                Ic.GFX -> {
                    val q = s * 0.85f; val g = s * 0.2f
                    for (i in 0..1) for (j in 0..1) {
                        val l = cx - q - g / 2 + i * (q + g); val t = cy - q - g / 2 + j * (q + g)
                        p.style = if ((i + j) % 2 == 0) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
                        cv.drawRect(l, t, l + q, t + q, p)
                    }
                }
                Ic.RAM -> {
                    val pa = Path()
                    pa.moveTo(cx + s * 0.2f, cy - s); pa.lineTo(cx - s * 0.5f, cy + s * 0.1f); pa.lineTo(cx + s * 0.05f, cy + s * 0.1f)
                    pa.lineTo(cx - s * 0.2f, cy + s); pa.lineTo(cx + s * 0.5f, cy - s * 0.2f); pa.lineTo(cx - s * 0.05f, cy - s * 0.2f); pa.close()
                    cv.drawPath(pa, p)
                }
                Ic.MAP -> {
                    cv.drawRoundRect(RectF(cx - s * 1.1f, cy - s * 0.65f, cx + s * 1.1f, cy + s * 0.65f), s * 0.5f, s * 0.5f, p)
                    cv.drawLine(cx - s * 0.75f, cy, cx - s * 0.35f, cy, p); cv.drawLine(cx - s * 0.55f, cy - s * 0.2f, cx - s * 0.55f, cy + s * 0.2f, p)
                    p.style = Paint.Style.FILL; cv.drawCircle(cx + s * 0.5f, cy, s * 0.17f, p)
                }
                Ic.KEY -> {
                    cv.drawRoundRect(RectF(cx - s * 1.1f, cy - s * 0.7f, cx + s * 1.1f, cy + s * 0.7f), s * 0.3f, s * 0.3f, p)
                    p.style = Paint.Style.FILL
                    for (k in -1..1) cv.drawCircle(cx + k * s * 0.5f, cy - s * 0.25f, s * 0.1f, p)
                    p.style = Paint.Style.STROKE; cv.drawLine(cx - s * 0.5f, cy + s * 0.3f, cx + s * 0.5f, cy + s * 0.3f, p)
                }
                Ic.SMALL -> cv.drawCircle(cx, cy, s * 0.4f, p)
                Ic.BIG -> cv.drawCircle(cx, cy, s * 0.95f, p)
                Ic.TRASH -> {
                    cv.drawLine(cx - s * 0.9f, cy - s * 0.55f, cx + s * 0.9f, cy - s * 0.55f, p)
                    cv.drawLine(cx - s * 0.3f, cy - s * 0.9f, cx + s * 0.3f, cy - s * 0.9f, p)
                    val pa = Path(); pa.moveTo(cx - s * 0.65f, cy - s * 0.55f); pa.lineTo(cx - s * 0.5f, cy + s * 0.95f)
                    pa.lineTo(cx + s * 0.5f, cy + s * 0.95f); pa.lineTo(cx + s * 0.65f, cy - s * 0.55f); cv.drawPath(pa, p)
                }
                Ic.LOGO -> {
                    cv.drawCircle(cx, cy, s * 0.85f, p)
                    p.style = Paint.Style.FILL; cv.drawCircle(cx, cy, s * 0.3f, p)
                }
            }
        }
    }
}

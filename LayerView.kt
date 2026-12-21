package id.keyglass.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

/** Lapisan layar penuh: menggambar tombol bulat, joystick, area mouse, dan crosshair. Bisa diedit dengan drag. */
class LayerView(c: Context) : View(c) {
    var profile: Profile? = null
    var edit = false
    var sel = -1          // -1 tidak ada, -2 crosshair, >=0 indeks tombol
    var hint: String? = null
    var alphaF = 0.7f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = c.resources.displayMetrics.density
    private var gx = 0f; private var gy = 0f

    private fun label(k: String): String = when (k) {
        "" -> "?"
        "BTN_LEFT" -> "LMB"; "BTN_RIGHT" -> "RMB"; "BTN_MIDDLE" -> "MMB"
        "KEY_LEFTSHIFT", "KEY_RIGHTSHIFT" -> "Shift"
        "KEY_LEFTCTRL", "KEY_RIGHTCTRL" -> "Ctrl"
        "KEY_SPACE" -> "Space"; "KEY_TAB" -> "Tab"; "KEY_ENTER" -> "Enter"; "KEY_ESC" -> "Esc"
        else -> k.removePrefix("KEY_").removePrefix("BTN_")
    }

    private fun col(c: Int, a: Float) = (c and 0x00FFFFFF) or (((c ushr 24) * a).toInt().coerceIn(0, 255) shl 24)

    private fun txt(cv: Canvas, t: String, x: Float, y: Float, size: Float, c: Int) {
        p.style = Paint.Style.FILL; p.color = c; p.textSize = size; p.textAlign = Paint.Align.CENTER
        val fm = p.fontMetrics
        cv.drawText(t, x, y - (fm.ascent + fm.descent) / 2f, p)
    }

    override fun onDraw(cv: Canvas) {
        val pr = profile ?: return
        val w = width.toFloat(); val h = height.toFloat(); val m = minOf(w, h)
        if (edit) cv.drawColor(0x99000000.toInt())
        val a = if (edit) 1f else alphaF
        pr.btns.forEachIndexed { i, b ->
            val cx = b.x * w; val cy = b.y * h; val r = b.r * m
            val s = edit && i == sel
            p.strokeWidth = (if (s) 3f else 1.5f) * d
            val line = if (s) 0xFFFFFFFF.toInt() else UI.ACC
            when (b.type) {
                Btn.TAP -> {
                    val on = Mapper.pressed.contains(b.key)
                    p.style = Paint.Style.FILL; p.color = col(if (on) UI.ACC else 0x99000000.toInt(), if (on) a else a)
                    cv.drawCircle(cx, cy, r, p)
                    p.style = Paint.Style.STROKE; p.color = col(line, a); cv.drawCircle(cx, cy, r, p)
                    txt(cv, label(b.key), cx, cy, r * 0.5f, col(if (on) UI.ON_ACC else UI.TXT, a))
                }
                Btn.STICK -> {
                    p.style = Paint.Style.FILL; p.color = col(0x55000000, a); cv.drawCircle(cx, cy, r, p)
                    p.style = Paint.Style.STROKE; p.color = col(line, a); cv.drawCircle(cx, cy, r, p)
                    val dx = (if (Mapper.pressed.contains("KEY_D")) 1 else 0) - (if (Mapper.pressed.contains("KEY_A")) 1 else 0)
                    val dy = (if (Mapper.pressed.contains("KEY_S")) 1 else 0) - (if (Mapper.pressed.contains("KEY_W")) 1 else 0)
                    val n = if (dx != 0 && dy != 0) 0.7071f else 1f
                    p.style = Paint.Style.FILL; p.color = col(UI.ACC, a * 0.8f)
                    cv.drawCircle(cx + dx * n * r * 0.55f, cy + dy * n * r * 0.55f, r * 0.36f, p)
                    val t = r * 0.72f; val ts = r * 0.2f; val tc = col(UI.TXT, a * 0.8f)
                    txt(cv, "W", cx, cy - t, ts, tc); txt(cv, "S", cx, cy + t, ts, tc)
                    txt(cv, "A", cx - t, cy, ts, tc); txt(cv, "D", cx + t, cy, ts, tc)
                }
                else -> {
                    p.style = Paint.Style.STROKE; p.color = col(line, a * 0.8f); p.pathEffect = DashPathEffect(floatArrayOf(12 * d, 9 * d), 0f)
                    cv.drawCircle(cx, cy, r, p); p.pathEffect = null
                    txt(cv, "Kamera (mouse)", cx, cy, 12 * d, col(UI.TXT, a * 0.7f))
                }
            }
        }
        if (pr.cross) {
            val x = pr.cx * w; val y = pr.cy * h
            if (edit && sel == -2) { p.style = Paint.Style.STROKE; p.strokeWidth = 2 * d; p.color = 0xFFFFFFFF.toInt(); cv.drawCircle(x, y, 22 * d, p) }
            p.style = Paint.Style.STROKE; p.strokeWidth = 2 * d; p.color = col(UI.TXT, if (edit) 1f else 0.9f)
            cv.drawCircle(x, y, 7 * d, p)
            p.style = Paint.Style.FILL; p.color = col(UI.ACC, 1f); cv.drawCircle(x, y, 2 * d, p)
        }
        val ht = hint
        if (ht != null) {
            p.textSize = 13 * d; p.textAlign = Paint.Align.CENTER
            val tw = p.measureText(ht); val ph = 34 * d
            val rc = RectF(w / 2 - tw / 2 - 16 * d, 14 * d, w / 2 + tw / 2 + 16 * d, 14 * d + ph)
            p.style = Paint.Style.FILL; p.color = UI.FLOAT; cv.drawRoundRect(rc, ph / 2, ph / 2, p)
            txt(cv, ht, w / 2, rc.centerY(), 13 * d, UI.TXT)
        }
    }

    private fun hit(pr: Profile, x: Float, y: Float, w: Float, h: Float, m: Float): Int {
        if (pr.cross && hypot(x - pr.cx * w, y - pr.cy * h) < 28 * d) return -2
        for (pass in 0..1) for (i in pr.btns.indices.reversed()) {
            val b = pr.btns[i]
            if ((b.type == Btn.LOOK) != (pass == 1)) continue
            if (hypot(x - b.x * w, y - b.y * h) < b.r * m + (if (b.type == Btn.TAP) 8 * d else 0f)) return i
        }
        return -1
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!edit) return false
        val pr = profile ?: return false
        val w = width.toFloat(); val h = height.toFloat(); val m = minOf(w, h)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sel = hit(pr, e.x, e.y, w, h, m)
                if (sel >= 0) { gx = e.x - pr.btns[sel].x * w; gy = e.y - pr.btns[sel].y * h }
                else if (sel == -2) { gx = e.x - pr.cx * w; gy = e.y - pr.cy * h }
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (sel >= 0) {
                    val b = pr.btns[sel]; b.x = ((e.x - gx) / w).coerceIn(0.02f, 0.98f); b.y = ((e.y - gy) / h).coerceIn(0.02f, 0.98f)
                } else if (sel == -2) {
                    pr.cx = ((e.x - gx) / w).coerceIn(0.02f, 0.98f); pr.cy = ((e.y - gy) / h).coerceIn(0.02f, 0.98f)
                }
                invalidate()
            }
        }
        return true
    }
}

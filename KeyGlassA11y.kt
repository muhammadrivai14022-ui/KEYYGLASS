package id.keyglass.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import android.view.accessibility.AccessibilityEvent
import android.widget.LinearLayout
import android.widget.Toast
import rikka.shizuku.Shizuku
import kotlin.math.abs

/** Menampilkan semua UI mengambang (bubble bulat, lapisan tombol, panel) lewat TYPE_ACCESSIBILITY_OVERLAY supaya tembus game. */
class KeyGlassA11y : AccessibilityService() {
    companion object { @Volatile var instance: KeyGlassA11y? = null }

    private lateinit var wm: WindowManager
    private val ui = Handler(Looper.getMainLooper())
    private var pkg = ""
    private var layer: LayerView? = null
    private var layerLp: LP? = null
    private var bubble: LinearLayout? = null
    private var bubbleLp: LP? = null
    private var head: RoundBtn? = null
    private val items = ArrayList<RoundBtn>()
    private var bsz = 0
    private var expanded = false
    private var expLeft = false
    private var tools: LinearLayout? = null
    private var gfx: View? = null

    val running get() = layer != null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Store.init(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    private fun lp(w: Int, h: Int, flags: Int, g: Int) =
        LP(w, h, LP.TYPE_ACCESSIBILITY_OVERLAY, flags or LP.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply { gravity = g }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    private fun remove(v: View?) { if (v != null) try { wm.removeView(v) } catch (_: Throwable) {} }

    // ---------------- mulai / berhenti ----------------
    fun start(p: String) {
        if (layer != null) stop(false)
        pkg = p
        val prof = Store.profile(p)
        Mapper.profile = prof; Mapper.wm = wm; Mapper.on = true; Mapper.editing = false
        Mapper.changed = {
            layer?.let { if (!Mapper.editing) it.hint = if (Mapper.paused) "Pemetaan dijeda (Alt kiri untuk lanjut)" else null; it.invalidate() }
            refreshItems()
        }
        InputReader.add(Mapper)
        var ok = false
        try {
            ok = Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            if (ok) InputReader.start()
        } catch (_: Throwable) {}

        val lv = LayerView(this).apply { profile = prof; alphaF = Store.iconAlpha / 100f }
        val l = lp(LP.MATCH_PARENT, LP.MATCH_PARENT, LP.FLAG_NOT_TOUCHABLE or LP.FLAG_LAYOUT_NO_LIMITS or LP.FLAG_LAYOUT_IN_SCREEN, Gravity.TOP or Gravity.START)
        if (Build.VERSION.SDK_INT >= 28) l.layoutInDisplayCutoutMode = LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        wm.addView(lv, l); layer = lv; layerLp = l
        buildBubble()
        if (!ok) { lv.hint = "Shizuku belum jalan atau belum diizinkan"; ui.postDelayed({ if (!Mapper.paused) { lv.hint = null; lv.invalidate() } }, 5000) }
    }

    fun stop(restoreGfx: Boolean = true) {
        if (layer != null) Store.saveProfile(pkg, Mapper.profile)
        Mapper.stop(); Mapper.changed = null
        InputReader.remove(Mapper); InputReader.stop()
        remove(layer); remove(bubble); remove(tools); remove(gfx)
        layer = null; bubble = null; tools = null; gfx = null; expanded = false
        if (restoreGfx && Store.gfxPct < 100) Gfx.reset()
    }

    private fun save() { Store.saveProfile(pkg, Mapper.profile) }

    // ---------------- bubble bulat + menu ----------------
    private fun buildBubble() {
        bsz = UI.dp(this, 34f + Store.iconSize * 0.3f)
        val hd = RoundBtn(this, Ic.LOGO); head = hd
        items.clear()
        fun item(ic: Ic, click: () -> Unit) { val b = RoundBtn(this, ic); b.setOnClickListener { click() }; items.add(b) }
        item(Ic.MAP) { Mapper.setPaused(!Mapper.paused) }
        item(Ic.EDIT) { collapse(); setEdit(true) }
        item(Ic.CROSS) { val p = Mapper.profile; p.cross = !p.cross; save(); layer?.invalidate(); refreshItems() }
        item(Ic.GFX) { toggleGfx() }
        item(Ic.RAM) { Sh.bg("am kill-all") { toast("RAM dibersihkan") } }
        item(Ic.CLOSE) { stop() }
        val a = Store.iconAlpha / 100f
        hd.alpha = a; items.forEach { it.alpha = maxOf(a, 0.85f) }

        val box = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val q = lp(LP.WRAP_CONTENT, LP.WRAP_CONTENT, LP.FLAG_LAYOUT_NO_LIMITS, Gravity.TOP or Gravity.START)
        q.x = Store.bx; q.y = Store.by
        bubble = box; bubbleLp = q

        var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
        hd.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = q.x; oy = q.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - sx) + abs(e.rawY - sy) > UI.dp(this, 8)) moved = true
                    if (moved) { q.x = ox + (e.rawX - sx).toInt(); q.y = oy + (e.rawY - sy).toInt(); bubble?.let { wm.updateViewLayout(it, q) } }
                }
                MotionEvent.ACTION_UP -> { if (moved) { Store.bx = q.x; Store.by = q.y } else if (expanded) collapse() else expand() }
            }
            true
        }
        relayout()
        wm.addView(box, q)
    }

    private fun itemsW() = items.size * (bsz + 2 * UI.dp(this, 4))

    private fun expand() {
        val q = bubbleLp ?: return
        expLeft = q.x + bsz / 2 > realSize(wm)[0] / 2
        if (expLeft) q.x -= itemsW()
        expanded = true; relayout()
    }

    private fun collapse() {
        if (!expanded) return
        val q = bubbleLp ?: return
        if (expLeft) q.x += itemsW()
        expanded = false; Store.bx = q.x; Store.by = q.y; relayout()
    }

    private fun relayout() {
        val box = bubble ?: return; val q = bubbleLp ?: return; val hd = head ?: return
        box.removeAllViews()
        val gap = UI.dp(this, 4)
        fun add(v: View) { box.addView(v, LinearLayout.LayoutParams(bsz, bsz).apply { setMargins(gap, gap, gap, gap) }) }
        if (expanded && expLeft) { items.forEach { add(it) }; add(hd) } else { add(hd); if (expanded) items.forEach { add(it) } }
        refreshItems()
        if (box.isAttachedToWindow) wm.updateViewLayout(box, q)
    }

    private fun refreshItems() {
        if (items.size < 4) return
        items[0].on = !Mapper.paused; items[2].on = Mapper.profile.cross; items[3].on = gfx != null
        items.forEach { it.invalidate() }
    }

    // ---------------- panel grafis ----------------
    private fun toggleGfx() {
        if (gfx != null) { remove(gfx); gfx = null; refreshItems(); return }
        val v = UI.gfxPanel(this) { toggleGfx() }
        v.background = UI.bg(this, UI.CARD, 20, 1)
        v.setPadding(UI.dp(this, 18), UI.dp(this, 16), UI.dp(this, 18), UI.dp(this, 18))
        wm.addView(v, lp(UI.dp(this, 340), LP.WRAP_CONTENT, 0, Gravity.CENTER)); gfx = v; refreshItems()
    }

    // ---------------- mode edit ----------------
    private fun setEdit(on: Boolean) {
        val lv = layer ?: return; val q = layerLp ?: return
        Mapper.editing = on; Mapper.releaseAll(); Mapper.capture = null
        lv.edit = on; lv.sel = -1; lv.hint = null
        q.flags = if (on) q.flags and LP.FLAG_NOT_TOUCHABLE.inv() else q.flags or LP.FLAG_NOT_TOUCHABLE
        wm.updateViewLayout(lv, q); lv.invalidate()
        bubble?.visibility = if (on) View.GONE else View.VISIBLE
        if (on) showTools() else { remove(tools); tools = null; save() }
    }

    private fun showTools() {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = UI.bg(this@KeyGlassA11y, UI.FLOAT, 40, 1)
            setPadding(UI.dp(this@KeyGlassA11y, 6), UI.dp(this@KeyGlassA11y, 6), UI.dp(this@KeyGlassA11y, 6), UI.dp(this@KeyGlassA11y, 6))
        }
        val sz = UI.dp(this, 42); val gap = UI.dp(this, 4)
        fun add(ic: Ic, click: () -> Unit) {
            val b = RoundBtn(this, ic); b.setOnClickListener { click() }
            row.addView(b, LinearLayout.LayoutParams(sz, sz).apply { setMargins(gap, 0, gap, 0) })
        }
        add(Ic.ADD) {
            Mapper.profile.btns.add(Btn(Btn.TAP, "", 0.5f, 0.5f, 0.055f))
            layer?.sel = Mapper.profile.btns.size - 1; capture()
        }
        add(Ic.KEY) { capture() }
        add(Ic.SMALL) { resize(0.88f) }
        add(Ic.BIG) { resize(1.14f) }
        add(Ic.TRASH) { delete() }
        add(Ic.CHECK) { setEdit(false) }
        val l = lp(LP.WRAP_CONTENT, LP.WRAP_CONTENT, 0, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { y = UI.dp(this@KeyGlassA11y, 14) }
        wm.addView(row, l); tools = row
    }

    private fun selected(): Btn? = layer?.let { Mapper.profile.btns.getOrNull(it.sel) }

    private fun capture() {
        val lv = layer ?: return
        val b = selected() ?: run { toast("Pilih tombol dulu"); return }
        if (b.type != Btn.TAP) { toast("Joystick dan kamera tetap (WASD / mouse)"); return }
        lv.hint = "Tekan tombol keyboard atau mouse"; lv.invalidate()
        Mapper.capture = { k -> b.key = k; lv.hint = null; lv.invalidate() }
    }

    private fun resize(f: Float) { val b = selected() ?: return; b.r = (b.r * f).coerceIn(0.025f, 0.4f); layer?.invalidate() }

    private fun delete() {
        val lv = layer ?: return; val b = selected() ?: return
        Mapper.profile.btns.remove(b); lv.sel = -1; lv.invalidate()
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onUnbind(i: Intent?): Boolean { if (layer != null) stop(); instance = null; return super.onUnbind(i) }
}

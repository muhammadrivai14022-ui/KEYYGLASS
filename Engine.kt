package id.keyglass.overlay

import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import android.view.WindowManager
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.lang.reflect.Method
import java.util.TreeMap
import kotlin.math.hypot
import kotlin.math.min

@Suppress("DEPRECATION")
fun realSize(wm: WindowManager): IntArray {
    val p = android.graphics.Point()
    wm.defaultDisplay.getRealSize(p)
    return intArrayOf(p.x, p.y)
}

/** Menyuntik sentuhan multi-jari ke sistem lewat Shizuku (IInputManager.injectInputEvent). */
object Touch {
    private var im: Any? = null
    private var inj: Method? = null
    private val pts = TreeMap<Int, FloatArray>()
    private var downTime = 0L
    @Volatile var w = 1080; @Volatile var h = 1920
    var error: String? = null

    private fun ready(): Boolean {
        if (inj != null) return true
        return try {
            if (Build.VERSION.SDK_INT >= 28) org.lsposed.hiddenapibypass.HiddenApiBypass.addHiddenApiExemptions("L")
            val b = ShizukuBinderWrapper(SystemServiceHelper.getSystemService("input"))
            val stub = Class.forName("android.hardware.input.IInputManager\$Stub")
            im = stub.getMethod("asInterface", IBinder::class.java).invoke(null, b)
            inj = im!!.javaClass.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
            error = null; true
        } catch (e: Throwable) { error = e.cause?.message ?: e.message; false }
    }

    fun down(id: Int, x: Float, y: Float) {
        if (pts.containsKey(id)) return
        val first = pts.isEmpty()
        if (first) downTime = SystemClock.uptimeMillis()
        pts[id] = floatArrayOf(x, y)
        val idx = pts.headMap(id).size
        send(if (first) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_POINTER_DOWN or (idx shl MotionEvent.ACTION_POINTER_INDEX_SHIFT))
    }

    fun move(id: Int, x: Float, y: Float) {
        val p = pts[id] ?: return
        p[0] = x; p[1] = y
        send(MotionEvent.ACTION_MOVE)
    }

    fun up(id: Int) {
        if (!pts.containsKey(id)) return
        val idx = pts.headMap(id).size
        send(if (pts.size == 1) MotionEvent.ACTION_UP else MotionEvent.ACTION_POINTER_UP or (idx shl MotionEvent.ACTION_POINTER_INDEX_SHIFT))
        pts.remove(id)
    }

    fun upAll() { pts.keys.toList().forEach { up(it) } }

    private fun send(action: Int) {
        if (!ready()) return
        val n = pts.size
        val pp = Array(n) { MotionEvent.PointerProperties() }
        val pc = Array(n) { MotionEvent.PointerCoords() }
        var i = 0
        for ((id, p) in pts) {
            pp[i].id = id; pp[i].toolType = MotionEvent.TOOL_TYPE_FINGER
            pc[i].x = p[0].coerceIn(0f, w - 1f); pc[i].y = p[1].coerceIn(0f, h - 1f)
            pc[i].pressure = 1f; pc[i].size = 1f
            i++
        }
        try {
            val e = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, n, pp, pc, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
            inj!!.invoke(im, e, 0)
            e.recycle()
        } catch (t: Throwable) { error = t.cause?.message ?: t.message }
    }
}

/** Mengubah event keyboard/mouse fisik menjadi sentuhan sesuai profil game. */
object Mapper : InputReader.Listener {
    private val h = Handler(Looper.getMainLooper())
    var profile = Profile(ArrayList())
    var wm: WindowManager? = null
    var on = false
    var editing = false
    var paused = false; private set
    var capture: ((String) -> Unit)? = null
    var changed: (() -> Unit)? = null
    val pressed = HashSet<String>()

    private const val ID_STICK = 0
    private const val ID_LOOK = 1
    private var stickOn = false
    private var lookOn = false
    private var lx = 0f; private var ly = 0f
    private var ax = 0f; private var ay = 0f
    private var lastMove = 0L
    private var flushing = false
    private val flushR = Runnable { flush() }

    private fun sz(): IntArray? {
        val w = wm ?: return null
        val s = realSize(w); Touch.w = s[0]; Touch.h = s[1]
        return s
    }

    fun setPaused(v: Boolean) { paused = v; releaseAll(); changed?.invoke() }
    fun stop() { on = false; paused = false; capture = null; releaseAll() }
    fun releaseAll() { Touch.upAll(); stickOn = false; lookOn = false; ax = 0f; ay = 0f }

    override fun onKey(name: String, down: Boolean) {
        if (down) { val c = capture; if (c != null) { capture = null; c(name); return } }
        if (name == "KEY_LEFTALT" && down && on && !editing) { setPaused(!paused); return }
        if (down) pressed.add(name) else pressed.remove(name)
        changed?.invoke()
        if (!on || paused || editing) return
        val s = sz() ?: return
        profile.btns.forEachIndexed { i, b ->
            if (b.type == Btn.TAP && b.key == name) {
                if (down) Touch.down(2 + i, b.x * s[0], b.y * s[1]) else Touch.up(2 + i)
            }
        }
        if (name == "KEY_W" || name == "KEY_A" || name == "KEY_S" || name == "KEY_D") stick(s)
    }

    private fun stick(s: IntArray) {
        val b = profile.btns.firstOrNull { it.type == Btn.STICK } ?: return
        val dx = (if ("KEY_D" in pressed) 1 else 0) - (if ("KEY_A" in pressed) 1 else 0)
        val dy = (if ("KEY_S" in pressed) 1 else 0) - (if ("KEY_W" in pressed) 1 else 0)
        if (dx == 0 && dy == 0) { if (stickOn) { Touch.up(ID_STICK); stickOn = false }; return }
        val cx = b.x * s[0]; val cy = b.y * s[1]; val r = b.r * min(s[0], s[1])
        val n = if (dx != 0 && dy != 0) 0.7071f else 1f
        if (!stickOn) { Touch.down(ID_STICK, cx, cy); stickOn = true }
        Touch.move(ID_STICK, cx + dx * n * r, cy + dy * n * r)
    }

    override fun onRel(dx: Int, dy: Int, wheel: Int) {
        if (!on || paused || editing) return
        ax += dx; ay += dy
        if (!flushing) { flushing = true; h.post(flushR) }
    }

    private fun flush() {
        val b = profile.btns.firstOrNull { it.type == Btn.LOOK }
        val s = sz()
        if (b == null || s == null || !on || paused || editing) { ax = 0f; ay = 0f; flushing = false; return }
        val cx = b.x * s[0]; val cy = b.y * s[1]; val r = b.r * min(s[0], s[1])
        val now = SystemClock.uptimeMillis()
        if (ax != 0f || ay != 0f) {
            if (!lookOn) { lx = cx; ly = cy; Touch.down(ID_LOOK, lx, ly); lookOn = true }
            val k = Store.sens / 100f * 1.6f
            lx += ax * k; ly += ay * k; ax = 0f; ay = 0f; lastMove = now
            if (hypot(lx - cx, ly - cy) > r) { Touch.up(ID_LOOK); lx = cx; ly = cy; Touch.down(ID_LOOK, lx, ly) }
            else Touch.move(ID_LOOK, lx, ly)
        } else if (lookOn && now - lastMove > 100) { Touch.up(ID_LOOK); lookOn = false }
        if (lookOn) h.postDelayed(flushR, 8) else flushing = false
    }
}

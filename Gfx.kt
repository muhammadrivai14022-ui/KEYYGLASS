package id.keyglass.overlay

import android.os.Handler
import android.os.Looper
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors

/** Menjalankan perintah shell lewat Shizuku. */
object Sh {
    private val ex = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun run(cmd: String): String = try {
        val m = Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
        m.isAccessible = true
        val p = m.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor(); out
    } catch (_: Throwable) { "" }

    fun task(f: () -> String) { ex.execute { run(f()) } }

    fun bg(cmd: String, done: ((String) -> Unit)? = null) {
        ex.execute { val r = run(cmd); if (done != null) main.post { done(r) } }
    }
}

/** "Grafis kotak-kotak": menurunkan resolusi layar (wm size) dan density bersamaan supaya tampilan sama tapi piksel membesar. */
object Gfx {
    private var bw = 0; private var bh = 0; private var bd = 0

    fun apply(pct: Int) {
        Store.gfxPct = pct
        Sh.task { cmdFor(pct) }
    }

    fun reset() { Store.gfxPct = 100; Sh.bg("wm size reset; wm density reset") }

    private fun cmdFor(pct: Int): String {
        if (pct >= 100) return "wm size reset; wm density reset"
        if (bw == 0) {
            val ms = Regex("Physical size: (\\d+)x(\\d+)").find(Sh.run("wm size"))
            val md = Regex("Physical density: (\\d+)").find(Sh.run("wm density"))
            if (ms == null || md == null) return "true"
            val a = ms.groupValues[1].toInt(); val b = ms.groupValues[2].toInt()
            bw = minOf(a, b); bh = maxOf(a, b); bd = md.groupValues[1].toInt()
        }
        val w = (bw * pct / 100) / 2 * 2
        val h = (bh * pct / 100) / 2 * 2
        return "wm size ${w}x${h}; wm density ${bd * pct / 100}"
    }
}

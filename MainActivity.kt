package id.keyglass.overlay

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import rikka.shizuku.Shizuku

class MainActivity : Activity() {
    private val h = Handler(Looper.getMainLooper())
    private lateinit var root: LinearLayout
    private lateinit var grid: LinearLayout
    private lateinit var go: TextView
    private lateinit var shzDot: View; private lateinit var shzTx: TextView
    private lateinit var a11yDot: View; private lateinit var a11yTx: TextView

    private fun dp(v: Int) = UI.dp(this, v)
    private fun lpw(top: Int = 0) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(top) }

    private fun card(title: String): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = UI.bg(this@MainActivity, UI.CARD, 20, 1)
            setPadding(dp(18), dp(16), dp(18), dp(18))
        }
        c.addView(UI.text(this, title.uppercase(), 11f, UI.SUB, true).apply { letterSpacing = 0.14f })
        root.addView(c, lpw(14))
        return c
    }

    private fun dot(c: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c) }

    private fun statusRow(parent: LinearLayout, name: String, onClick: () -> Unit): Pair<View, TextView> {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setOnClickListener { onClick() } }
        val d = View(this)
        r.addView(d, LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(12) })
        r.addView(UI.text(this, name, 15f, UI.TXT), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val t = UI.text(this, "", 13f, UI.SUB); r.addView(t)
        r.setPadding(0, dp(12), 0, dp(4))
        parent.addView(r, lpw())
        return d to t
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Store.init(this)
        window.statusBarColor = UI.BG; window.navigationBarColor = UI.BG
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(44), dp(18), dp(110)) }
        val sv = ScrollView(this).apply { setBackgroundColor(UI.BG); isVerticalScrollBarEnabled = false; addView(root) }

        root.addView(UI.text(this, "KeyGlass", 28f, UI.TXT, true))
        root.addView(UI.text(this, "Pemetaan keyboard dan mouse untuk game", 13f, UI.SUB))

        val c1 = card("Status")
        val s = statusRow(c1, "Shizuku") { shzAction() }; shzDot = s.first; shzTx = s.second
        val a = statusRow(c1, "Aksesibilitas") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }; a11yDot = a.first; a11yTx = a.second

        val c2 = card("Game")
        grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        c2.addView(grid, lpw(12))

        val c3 = card("Grafis")
        (c3.getChildAt(0) as TextView).visibility = View.GONE
        c3.addView(UI.gfxPanel(this, null))

        val c4 = card("Kontrol")
        c4.addView(UI.seek(this, "Sensitivitas mouse", 10, 300, Store.sens, "%") { Store.sens = it }.root, lpw(12))
        c4.addView(UI.seek(this, "Transparansi tombol", 20, 100, Store.iconAlpha, "%") { Store.iconAlpha = it }.root, lpw(14))
        c4.addView(UI.seek(this, "Ukuran ikon mengambang", 0, 100, Store.iconSize, "%") { Store.iconSize = it }.root, lpw(14))
        c4.addView(UI.text(this, "Alt kiri menjeda pemetaan agar kursor bisa dipakai. Perubahan tombol dan ikon berlaku saat game dimulai.", 12f, UI.SUB), lpw(14))

        go = UI.text(this, "Mulai game", 16f, UI.ON_ACC, true).apply {
            gravity = Gravity.CENTER; background = UI.bg(this@MainActivity, UI.ACC, 28)
            setOnClickListener { start() }
        }
        val bar = FrameLayout(this).apply { setPadding(dp(18), dp(12), dp(18), dp(18)); setBackgroundColor(UI.BG) }
        bar.addView(go, FrameLayout.LayoutParams(MATCH_PARENT, dp(54)))
        val frame = FrameLayout(this)
        frame.addView(sv, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        frame.addView(bar, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        setContentView(frame)
    }

    // ---------------- daftar game ----------------
    private fun label(p: String) = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(p, 0)).toString() } catch (_: Throwable) { null }

    private fun tile(name: String, icon: android.graphics.drawable.Drawable?, sel: Boolean, click: () -> Unit, long: (() -> Unit)?): View {
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(4), dp(8), dp(4), dp(4)) }
        val box = FrameLayout(this).apply {
            background = UI.bg(this@MainActivity, UI.CHIP, 18, if (sel) 0 else 1)
            if (sel) background = GradientDrawable().apply { setColor(UI.CHIP); cornerRadius = dp(18).toFloat(); setStroke(dp(2), UI.ACC) }
        }
        if (icon != null) box.addView(ImageView(this).apply { setImageDrawable(icon) }, FrameLayout.LayoutParams(dp(52), dp(52), Gravity.CENTER))
        else box.addView(UI.text(this, "+", 26f, UI.SUB).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        t.addView(box, LinearLayout.LayoutParams(dp(72), dp(72)))
        t.addView(UI.text(this, name, 11f, if (sel) UI.TXT else UI.SUB).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(dp(76), WRAP_CONTENT).apply { topMargin = dp(6) })
        t.setOnClickListener { click() }
        if (long != null) t.setOnLongClickListener { long(); true }
        return t
    }

    private fun refreshGames() {
        grid.removeAllViews()
        val tiles = ArrayList<View>()
        Store.games.forEach { p ->
            val n = label(p)
            if (n == null) { Store.removeGame(p); return@forEach }
            tiles.add(tile(n, packageManager.getApplicationIcon(p), Store.current == p, { Store.current = p; refreshGames() }, {
                AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Hapus $n?")
                    .setPositiveButton("Hapus") { _, _ -> Store.removeGame(p); refreshGames() }.setNegativeButton("Batal", null).show()
            }))
        }
        tiles.add(tile("Tambah", null, false, { pickGame() }, null))
        tiles.chunked(3).forEach { row ->
            val r = LinearLayout(this)
            row.forEach { r.addView(it, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)) }
            repeat(3 - row.size) { r.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)) }
            grid.addView(r)
        }
        go.alpha = if (Store.current.isEmpty()) 0.4f else 1f
    }

    private fun pickGame() {
        val pm = packageManager
        val have = Store.games.toSet()
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != packageName && it.first !in have }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
        val d = Dialog(this)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = UI.bg(this@MainActivity, UI.CARD, 22, 1); setPadding(dp(8), dp(16), dp(8), dp(8)) }
        box.addView(UI.text(this, "Pilih game", 16f, UI.TXT, true).apply { setPadding(dp(12), 0, dp(12), dp(8)) })
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        apps.forEach { (pk, nm) ->
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
            r.addView(ImageView(this).apply { setImageDrawable(pm.getApplicationIcon(pk)) }, LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(14) })
            r.addView(UI.text(this, nm, 14f, UI.TXT).apply { maxLines = 1 })
            r.setOnClickListener { Store.addGame(pk); if (Store.current.isEmpty()) Store.current = pk; d.dismiss(); refreshGames() }
            list.addView(r)
        }
        box.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(MATCH_PARENT, (resources.displayMetrics.heightPixels * 0.6f).toInt()))
        d.setContentView(box)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout((resources.displayMetrics.widthPixels * 0.9f).toInt(), WRAP_CONTENT)
        d.show()
    }

    // ---------------- Shizuku + mulai ----------------
    private fun shizukuReady() = try { Shizuku.pingBinder() } catch (_: Throwable) { false }
    private fun shizukuGranted() = try { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED } catch (_: Throwable) { false }

    private fun shzAction() {
        if (!shizukuReady()) packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")?.let { startActivity(it) }
        else if (!shizukuGranted()) try { Shizuku.requestPermission(1) } catch (_: Throwable) {}
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun start() {
        val pkg = Store.current
        if (pkg.isEmpty()) { toast("Pilih atau tambah game dulu"); return }
        val a = KeyGlassA11y.instance
        if (a == null) { toast("Aktifkan KeyGlass di Aksesibilitas"); startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); return }
        if (!shizukuReady() || !shizukuGranted()) { toast("Jalankan Shizuku dan beri izin dulu"); shzAction(); return }
        val li = packageManager.getLaunchIntentForPackage(pkg) ?: run { toast("Game tidak bisa dibuka"); return }
        a.start(pkg)
        startActivity(li)
    }

    private val tick = object : Runnable {
        override fun run() {
            val sr = shizukuReady(); val sg = shizukuGranted()
            shzDot.background = dot(if (sr && sg) UI.ACC else if (sr) 0xFFF5B83D.toInt() else UI.OFF)
            shzTx.text = if (!sr) "Belum jalan" else if (!sg) "Perlu izin" else "Terhubung"
            val on = KeyGlassA11y.instance != null
            a11yDot.background = dot(if (on) UI.ACC else UI.OFF)
            a11yTx.text = if (on) "Aktif" else "Belum aktif"
            h.postDelayed(this, 1000)
        }
    }

    override fun onResume() { super.onResume(); refreshGames(); h.post(tick) }
    override fun onPause() { super.onPause(); h.removeCallbacks(tick) }
}

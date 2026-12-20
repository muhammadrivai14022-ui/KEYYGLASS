package id.keyglass.overlay

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import rikka.shizuku.Shizuku

class MainActivity : Activity(), InputReader.Listener {
    private val BG = 0xFF0E1116.toInt()
    private val CARD = 0xFF181C24.toInt()
    private val CHIP = 0xFF242A36.toInt()
    private val ACC = 0xFFFFB020.toInt()
    private val SUB = 0xFF8A93A3.toInt()

    private val h = Handler(Looper.getMainLooper())
    private lateinit var root: LinearLayout
    private lateinit var preview: KeyboardView
    private lateinit var tvStatus: TextView
    private lateinit var tvDetail: TextView
    private lateinit var tvOverlay: TextView
    private lateinit var bOn: TextView
    private lateinit var bOff: TextView
    private lateinit var bModeA: TextView
    private lateinit var bModeN: TextView
    private lateinit var bShow: TextView
    private lateinit var bHide: TextView
    private lateinit var bLock: TextView
    private lateinit var bUnlock: TextView
    private val themeBtns = ArrayList<TextView>()
    private var wantRead = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun rounded(c: Int, r: Int) = GradientDrawable().apply { setColor(c); cornerRadius = dp(r).toFloat() }

    private fun label(t: String, sp: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = sp; setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun card(title: String): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(16))
            background = rounded(CARD, 18)
        }
        root.addView(c, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        c.addView(label(title.uppercase(), 11f, ACC, true))
        return c
    }

    private fun btn(text: String, onClick: () -> Unit) = TextView(this).apply {
        this.text = text; textSize = 14f; gravity = Gravity.CENTER
        setPadding(dp(8), dp(12), dp(8), dp(12))
        setOnClickListener { onClick() }
        style(this, false)
    }

    private fun style(b: TextView, active: Boolean) {
        b.background = rounded(if (active) ACC else CHIP, 12)
        b.setTextColor(if (active) 0xFF1A1200.toInt() else Color.WHITE)
        b.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun rowOf(parent: LinearLayout, vararg v: View): LinearLayout {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (x in v) r.addView(x, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(6); marginStart = dp(0) })
        parent.addView(r, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        return r
    }

    private fun slider(parent: LinearLayout, name: String, min: Int, max: Int, cur: Int, onSet: (Int) -> Unit) {
        val tv = label("$name: $cur", 13f, SUB)
        val sb = SeekBar(this).apply {
            this.max = max - min; progress = cur - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) { tv.text = "$name: ${p + min}" }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) { onSet(s.progress + min) }
            })
        }
        parent.addView(tv, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        parent.addView(sb)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Prefs.init(this)
        window.statusBarColor = BG; window.navigationBarColor = BG
        val sv = ScrollView(this).apply { setBackgroundColor(BG) }
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(44), dp(16), dp(28)) }
        sv.addView(root)
        setContentView(sv)

        root.addView(label("KeyGlass", 30f, Color.WHITE, true))
        root.addView(label("Tampilan keyboard & mouse fisik di atas layar", 13f, SUB))

        // --- Input
        val c1 = card("Sumber input")
        tvStatus = label("-", 17f, Color.WHITE, true).also { c1.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) }) }
        tvDetail = label("-", 13f, SUB).also { c1.addView(it) }
        rowOf(c1,
            btn("Mulai baca") { startRead() }.also { style(it, true) },
            btn("Berhenti") { wantRead = false; InputReader.stop() })

        // --- Preview
        val c2 = card("Pratinjau")
        preview = KeyboardView(this).apply { skin = Prefs.loadSkin(this@MainActivity); theme = Prefs.theme }
        c2.addView(preview, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        val chips = ArrayList<View>()
        KeyboardView.THEME_NAMES.forEachIndexed { i, n ->
            val t = btn(n) { Prefs.theme = i; preview.theme = i; refreshChips(); applyOverlay() }
            themeBtns.add(t); chips.add(t)
        }
        rowOf(c2, *chips.toTypedArray())
        rowOf(c2, btn("Pilih gambar skin") { pickSkin() })
        c2.addView(label("Tekan tombol atau gerakkan mouse untuk mencoba.", 12f, SUB),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) })

        // --- Overlay
        val c3 = card("Overlay layar")
        tvOverlay = label("-", 13f, SUB).also { c3.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(6) }) }
        bModeA = btn("Mode tembus game") { setMode(1) }
        bModeN = btn("Mode biasa") { setMode(0) }
        rowOf(c3, bModeA, bModeN)
        bOn = btn("Nyalakan") { overlayOn() }
        bOff = btn("Matikan") { Prefs.on = false; stopOverlays(); refresh() }
        rowOf(c3, bOn, bOff)
        bShow = btn("Tampil") { Prefs.shown = true; applyOverlay(); refresh() }
        bHide = btn("Sembunyi") { Prefs.shown = false; applyOverlay(); refresh() }
        rowOf(c3, bShow, bHide)
        bLock = btn("Kunci") { Prefs.locked = true; applyOverlay(); refresh() }
        bUnlock = btn("Geser") { Prefs.locked = false; applyOverlay(); refresh() }
        rowOf(c3, bLock, bUnlock)
        rowOf(c3, btn("Izin overlay") { askOverlayPerm() })
        slider(c3, "Ukuran", 0, 100, Prefs.size) { Prefs.size = it; applyOverlay() }
        slider(c3, "Transparansi", 20, 100, Prefs.opacity) { Prefs.opacity = it; applyOverlay() }
        c3.addView(label("Mode \"Geser\": seret overlay untuk memindah. Mode \"Kunci\": sentuhan menembus overlay.", 12f, SUB),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })

        refreshChips()
    }

    private fun pickSkin() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
        startActivityForResult(i, 42)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        val uri = data?.data ?: return
        if (req != 42 || res != RESULT_OK) return
        try {
            val o = android.graphics.BitmapFactory.Options().apply { inSampleSize = 1 }
            val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            val b0 = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o) ?: throw Exception("bukan gambar")
            val sc = minOf(1f, 800f / maxOf(b0.width, b0.height))
            val b = android.graphics.Bitmap.createScaledBitmap(b0, (b0.width * sc).toInt(), (b0.height * sc).toInt(), true)
            java.io.File(filesDir, "skin.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }
            Prefs.theme = 3; preview.skin = b; preview.theme = 3; refreshChips(); applyOverlay()
        } catch (e: Throwable) {
            Toast.makeText(this, "Gagal: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun refreshChips() { themeBtns.forEachIndexed { i, t -> style(t, i == Prefs.theme) } }

    private fun shizukuReady() = try { Shizuku.pingBinder() } catch (_: Throwable) { false }
    private fun shizukuGranted() = try {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) { false }

    private fun startRead() {
        wantRead = true
        if (!shizukuReady()) {
            Toast.makeText(this, "Jalankan Shizuku dulu (aktifkan via Wireless debugging)", Toast.LENGTH_LONG).show()
            packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")?.let { startActivity(it) }
            return
        }
        if (!shizukuGranted()) { try { Shizuku.requestPermission(1) } catch (_: Throwable) {}; return }
        InputReader.start()
    }

    private fun askOverlayPerm() {
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    private fun stopOverlays() {
        stopService(Intent(this, OverlayService::class.java))
        KeyGlassA11y.instance?.hide()
    }

    private fun setMode(m: Int) { stopOverlays(); Prefs.mode = m; Prefs.on = false; refresh() }

    private fun overlayOn() {
        if (Prefs.mode == 1) {
            val a = KeyGlassA11y.instance
            if (a == null) {
                Toast.makeText(this, "Aktifkan KeyGlass di Aksesibilitas (Layanan terinstal)", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); return
            }
            Prefs.on = true; a.show(); refresh(); return
        }
        if (!Settings.canDrawOverlays(this)) { askOverlayPerm(); return }
        Prefs.on = true
        val i = Intent(this, OverlayService::class.java).setAction(OverlayService.APPLY)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        refresh()
    }

    private fun applyOverlay() {
        if (!Prefs.on) return
        if (Prefs.mode == 1) { KeyGlassA11y.instance?.show(); return }
        val i = Intent(this, OverlayService::class.java).setAction(OverlayService.APPLY)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    private val tick = object : Runnable {
        override fun run() { refresh(); h.postDelayed(this, 800) }
    }

    private fun refresh() {
        if (wantRead && shizukuReady() && shizukuGranted() && !InputReader.running) InputReader.start()
        val (s, d) = when {
            InputReader.running -> "Membaca input" to "${InputReader.events} event diterima"
            InputReader.error != null -> "Gagal" to InputReader.error!!
            !shizukuReady() -> "Shizuku belum jalan" to "Buka aplikasi Shizuku dan start via Wireless debugging."
            !shizukuGranted() -> "Izin Shizuku belum diberikan" to "Tekan \"Mulai baca\" lalu izinkan."
            else -> "Siap" to "Tekan \"Mulai baca\"."
        }
        tvStatus.text = s; tvDetail.text = d
        tvOverlay.text = if (Prefs.mode == 1)
            (if (KeyGlassA11y.instance != null) "Aksesibilitas aktif." else "Aksesibilitas belum aktif: Pengaturan > Aksesibilitas > KeyGlass.")
        else (if (Settings.canDrawOverlays(this)) "Izin overlay aktif." else "Izin overlay belum diberikan.")
        style(bModeA, Prefs.mode == 1); style(bModeN, Prefs.mode == 0)
        style(bOn, Prefs.on); style(bOff, !Prefs.on)
        style(bShow, Prefs.shown); style(bHide, !Prefs.shown)
        style(bLock, Prefs.locked); style(bUnlock, !Prefs.locked)
    }

    override fun onKey(name: String, down: Boolean) { preview.onKey(name, down) }
    override fun onRel(dx: Int, dy: Int, wheel: Int) { preview.onRel(dx, dy, wheel) }

    override fun onStart() { super.onStart(); InputReader.add(this); h.post(tick) }
    override fun onStop() { super.onStop(); InputReader.remove(this); h.removeCallbacks(tick) }
}

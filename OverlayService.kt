package id.keyglass.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager

class OverlayService : Service(), InputReader.Listener {
    companion object {
        const val APPLY = "id.keyglass.APPLY"
        const val STOP = "id.keyglass.STOP"
    }

    private lateinit var wm: WindowManager
    private var view: KeyboardView? = null
    private var lp: WindowManager.LayoutParams? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        InputReader.add(this)
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        startFg()
        if (i?.action == STOP || !Settings.canDrawOverlays(this)) { Prefs.on = false; stopSelf(); return START_NOT_STICKY }
        apply()
        return START_STICKY
    }

    private fun startFg() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("kg", "KeyGlass", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, OverlayService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "kg")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("KeyGlass aktif")
            .setContentText("Overlay input berjalan")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Matikan", stop).build())
            .setOngoing(true)
            .build()
        startForeground(7, n)
    }

    private fun apply() {
        val d = resources.displayMetrics
        val w = (300 * d.density * Prefs.scale()).toInt()
        val h = (w * KeyboardView.aspect(Prefs.theme)).toInt()
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (Prefs.locked) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE

        var v = view
        if (v == null) {
            v = KeyboardView(this)
            val params = WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT)
            params.gravity = Gravity.TOP or Gravity.START
            params.x = Prefs.x; params.y = Prefs.y
            v.setOnTouchListener(object : View.OnTouchListener {
                var sx = 0f; var sy = 0f; var ox = 0; var oy = 0
                override fun onTouch(view: View, e: MotionEvent): Boolean {
                    val q = lp ?: return false
                    when (e.action) {
                        MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = q.x; oy = q.y }
                        MotionEvent.ACTION_MOVE -> {
                            q.x = ox + (e.rawX - sx).toInt(); q.y = oy + (e.rawY - sy).toInt()
                            wm.updateViewLayout(view, q)
                        }
                        MotionEvent.ACTION_UP -> { Prefs.x = q.x; Prefs.y = q.y }
                    }
                    return true
                }
            })
            lp = params; view = v
            wm.addView(v, params)
        } else {
            lp?.let { it.width = w; it.height = h; it.flags = flags; wm.updateViewLayout(v, it) }
        }
        v.skin = Prefs.loadSkin(this)
        v.theme = Prefs.theme
        v.alpha = Prefs.opacity / 100f
        v.visibility = if (Prefs.shown) View.VISIBLE else View.GONE
    }

    override fun onKey(name: String, down: Boolean) { view?.onKey(name, down) }
    override fun onRel(dx: Int, dy: Int, wheel: Int) { view?.onRel(dx, dy, wheel) }

    override fun onDestroy() {
        InputReader.remove(this)
        view?.let { try { wm.removeView(it) } catch (_: Throwable) {} }
        view = null
        super.onDestroy()
    }
}

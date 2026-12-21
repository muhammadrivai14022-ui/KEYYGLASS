package id.keyglass.overlay

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** type: TAP = tombol -> satu titik sentuh, STICK = WASD -> joystick, LOOK = gerak mouse -> geser kamera. r = pecahan sisi layar terpendek. */
class Btn(var type: Int, var key: String, var x: Float, var y: Float, var r: Float) {
    companion object { const val TAP = 0; const val STICK = 1; const val LOOK = 2 }
}

class Profile(val btns: MutableList<Btn>, var cx: Float = 0.5f, var cy: Float = 0.5f, var cross: Boolean = false)

object Store {
    private lateinit var sp: SharedPreferences
    fun init(c: Context) { if (!::sp.isInitialized) sp = c.applicationContext.getSharedPreferences("kg2", Context.MODE_PRIVATE) }

    var current: String get() = sp.getString("cur", "") ?: ""; set(v) = sp.edit().putString("cur", v).apply()
    var sens: Int get() = sp.getInt("sens", 100); set(v) = sp.edit().putInt("sens", v).apply()          // 10..300 %
    var iconAlpha: Int get() = sp.getInt("ia", 70); set(v) = sp.edit().putInt("ia", v).apply()          // 20..100 %
    var iconSize: Int get() = sp.getInt("is", 40); set(v) = sp.edit().putInt("is", v).apply()           // 0..100 %
    var bx: Int get() = sp.getInt("bx", 60); set(v) = sp.edit().putInt("bx", v).apply()
    var by: Int get() = sp.getInt("by", 120); set(v) = sp.edit().putInt("by", v).apply()
    var gfxPct: Int get() = sp.getInt("gfx", 100); set(v) = sp.edit().putInt("gfx", v).apply()          // 30..100 %

    val games: List<String> get() { val a = JSONArray(sp.getString("games", "[]")); return List(a.length()) { a.getString(it) } }
    fun addGame(p: String) { val g = games.toMutableList(); if (p !in g) { g.add(p); putGames(g) } }
    fun removeGame(p: String) { putGames(games - p); sp.edit().remove("p_$p").apply(); if (current == p) current = "" }
    private fun putGames(g: List<String>) { sp.edit().putString("games", JSONArray(g).toString()).apply() }

    fun profile(p: String): Profile {
        val s = sp.getString("p_$p", null) ?: return default()
        return try {
            val o = JSONObject(s); val a = o.getJSONArray("b")
            Profile(
                MutableList(a.length()) {
                    val j = a.getJSONObject(it)
                    Btn(j.getInt("t"), j.getString("k"), j.getDouble("x").toFloat(), j.getDouble("y").toFloat(), j.getDouble("r").toFloat())
                },
                o.optDouble("cx", 0.5).toFloat(), o.optDouble("cy", 0.5).toFloat(), o.optBoolean("c", false)
            )
        } catch (_: Throwable) { default() }
    }

    fun saveProfile(p: String, f: Profile) {
        val a = JSONArray()
        f.btns.forEach { a.put(JSONObject().put("t", it.type).put("k", it.key).put("x", it.x.toDouble()).put("y", it.y.toDouble()).put("r", it.r.toDouble())) }
        val o = JSONObject().put("b", a).put("cx", f.cx.toDouble()).put("cy", f.cy.toDouble()).put("c", f.cross)
        sp.edit().putString("p_$p", o.toString()).apply()
    }

    private fun default() = Profile(mutableListOf(
        Btn(Btn.STICK, "", 0.15f, 0.68f, 0.10f),
        Btn(Btn.LOOK, "", 0.68f, 0.42f, 0.22f),
        Btn(Btn.TAP, "BTN_LEFT", 0.87f, 0.68f, 0.07f),
        Btn(Btn.TAP, "BTN_RIGHT", 0.77f, 0.52f, 0.05f),
        Btn(Btn.TAP, "KEY_SPACE", 0.93f, 0.50f, 0.05f),
        Btn(Btn.TAP, "KEY_C", 0.94f, 0.34f, 0.045f),
        Btn(Btn.TAP, "KEY_R", 0.79f, 0.85f, 0.045f)
    ))
}

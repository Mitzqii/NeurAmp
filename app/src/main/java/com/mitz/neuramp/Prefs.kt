package com.mitz.neuramp

import android.content.Context
import android.content.SharedPreferences

/** 5 canais de cor. O significado muda conforme o tema (ver Themes.SLOTS_*). */
class Palette(var bg: Int, var panel: Int, var accent: Int, var accent2: Int, var text: Int) {
    fun copy() = Palette(bg, panel, accent, accent2, text)

    operator fun get(i: Int): Int = when (i) {
        0 -> bg; 1 -> panel; 2 -> accent; 3 -> accent2; else -> text
    }

    operator fun set(i: Int, v: Int) {
        when (i) {
            0 -> bg = v; 1 -> panel = v; 2 -> accent = v; 3 -> accent2 = v; else -> text = v
        }
    }

    fun encode() = listOf(bg, panel, accent, accent2, text).joinToString(",")

    companion object {
        fun decode(s: String?, def: Palette): Palette {
            if (s == null) return def.copy()
            val p = s.split(",").mapNotNull { it.toIntOrNull() }
            return if (p.size == 5) Palette(p[0], p[1], p[2], p[3], p[4]) else def.copy()
        }

        fun of(bg: Long, panel: Long, accent: Long, accent2: Long, text: Long) =
            Palette(bg.toInt(), panel.toInt(), accent.toInt(), accent2.toInt(), text.toInt())
    }
}

object Themes {
    val SLOTS_CYBER = arrayOf("FUNDO", "PAINEL", "NEON PRIMÁRIO", "NEON SECUNDÁRIO", "TEXTO")
    val SLOTS_98 = arrayOf("Área de trabalho", "Face 3D", "Barra de título", "Barra de título (degradê)", "Texto")

    val CYBER = listOf(
        "2077" to Palette.of(0xFF0A0A12, 0xFF14141F, 0xFFFCEE0A, 0xFF00F0FF, 0xFFE8E8F0),
        "NETRUNNER" to Palette.of(0xFF05070D, 0xFF0C1220, 0xFF00F0FF, 0xFFFF2A6D, 0xFFD6F7FF),
        "ARASAKA" to Palette.of(0xFF0B0606, 0xFF1A0C0C, 0xFFFF003C, 0xFFC9C9C9, 0xFFF0E6E6),
        "MILITECH" to Palette.of(0xFF0A0C08, 0xFF151A10, 0xFFB8FF2A, 0xFFFFB000, 0xFFE6F0DA),
        "SYNTHWAVE" to Palette.of(0xFF120A1F, 0xFF1E1033, 0xFFFF4FD8, 0xFF7A5CFF, 0xFFF3E8FF),
    )

    val W98 = listOf(
        "Windows Padrão" to Palette.of(0xFF008080, 0xFFC0C0C0, 0xFF000080, 0xFF1084D0, 0xFF000000),
        "Deserto" to Palette.of(0xFFA28D68, 0xFFD5CCBB, 0xFF008080, 0xFF5FB4B4, 0xFF000000),
        "Berinjela" to Palette.of(0xFF400040, 0xFFB8A8C8, 0xFF582C78, 0xFF9C6CC0, 0xFF000000),
        "Abóbora" to Palette.of(0xFF402000, 0xFFE8C878, 0xFF6C3800, 0xFFC07020, 0xFF000000),
        "Ardósia" to Palette.of(0xFF3A6EA5, 0xFFA8B8C8, 0xFF3A5068, 0xFF7898B8, 0xFF000000),
        "Pinheiro" to Palette.of(0xFF204838, 0xFFA8C8B0, 0xFF285838, 0xFF68A078, 0xFF000000),
        "Rosa" to Palette.of(0xFF803050, 0xFFD8B0BC, 0xFF802048, 0xFFC06888, 0xFF000000),
    )
}

object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(c: Context) {
        if (!::sp.isInitialized) sp = c.applicationContext.getSharedPreferences("neuramp", Context.MODE_PRIVATE)
    }

    var win98: Boolean
        get() = sp.getBoolean("win98", false)
        set(v) { sp.edit().putBoolean("win98", v).apply() }

    var visualizer: Boolean
        get() = sp.getBoolean("viz", true)
        set(v) { sp.edit().putBoolean("viz", v).apply() }

    var shuffle: Boolean
        get() = sp.getBoolean("shuffle", false)
        set(v) { sp.edit().putBoolean("shuffle", v).apply() }

    var repeat: Int
        get() = sp.getInt("repeat", 0)
        set(v) { sp.edit().putInt("repeat", v).apply() }

    var eqOn: Boolean
        get() = sp.getBoolean("eqOn", true)
        set(v) { sp.edit().putBoolean("eqOn", v).apply() }

    var eqLevels: String
        get() = sp.getString("eq", "") ?: ""
        set(v) { sp.edit().putString("eq", v).apply() }

    var bass: Int
        get() = sp.getInt("bass", 0)
        set(v) { sp.edit().putInt("bass", v).apply() }

    var lastId: Long
        get() = sp.getLong("lastId", Long.MIN_VALUE)
        set(v) { sp.edit().putLong("lastId", v).apply() }

    var lastPos: Int
        get() = sp.getInt("lastPos", 0)
        set(v) { sp.edit().putInt("lastPos", v).apply() }

    fun palette(w98: Boolean): Palette =
        Palette.decode(sp.getString(if (w98) "pal98" else "palcy", null), (if (w98) Themes.W98 else Themes.CYBER)[0].second)

    fun savePalette(w98: Boolean, p: Palette) {
        sp.edit().putString(if (w98) "pal98" else "palcy", p.encode()).apply()
    }
}

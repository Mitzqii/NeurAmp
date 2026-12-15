package com.mitz.neuramp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.widget.EditText
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

fun mix(a: Int, b: Int, t: Float): Int {
    val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * t).roundToInt()
    val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * t).roundToInt()
    val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).roundToInt()
    return Color.rgb(r, g, bl)
}

fun withAlpha(c: Int, a: Int): Int = (c and 0x00FFFFFF) or (a shl 24)

fun isLight(c: Int): Boolean = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000 > 150

/** Toda a aparência sai daqui: o mesmo app veste "cyber" ou "98" trocando só a Skin. */
class Skin(val ctx: Context, val w98: Boolean, val p: Palette) {
    val d = ctx.resources.displayMetrics.density
    fun dp(v: Int): Int = (v * d + 0.5f).toInt()
    fun dpf(v: Float): Float = v * d

    /** "Pixel" do Windows 98, escalado pra tela. */
    val u = max(1, (d * 0.9f).roundToInt())

    // Cores do bisel 3D derivadas da face (no padrão: FFF / DFDFDF / 808080 / 0A0A0A)
    val hi = mix(p.panel, Color.WHITE, 0.95f)
    val light = mix(p.panel, Color.WHITE, 0.45f)
    val shadow = mix(p.panel, Color.BLACK, 0.33f)
    val dark = mix(p.panel, Color.BLACK, 0.92f)

    val dim = if (w98) shadow else withAlpha(p.text, 0x88)
    val titleText = if (isLight(p.accent)) Color.BLACK else Color.WHITE
    val face: Typeface = if (w98) Typeface.SANS_SERIF else Typeface.MONOSPACE
    val bold: Typeface = Typeface.create(face, Typeface.BOLD)

    fun text(tv: TextView, sp: Float = 14f, color: Int = p.text, b: Boolean = false) {
        tv.typeface = if (b) bold else face
        tv.textSize = if (w98) sp * 0.95f else sp
        tv.setTextColor(color)
    }

    fun buttonBg(active: Boolean = false): Drawable {
        val sl = StateListDrawable()
        val pressed = intArrayOf(android.R.attr.state_pressed)
        if (w98) {
            sl.addState(pressed, Bevel(this, Bevel.PRESSED, p.panel))
            sl.addState(intArrayOf(), if (active) Bevel(this, Bevel.PRESSED, light) else Bevel(this, Bevel.RAISED, p.panel))
        } else {
            sl.addState(pressed, Chamfer(this, withAlpha(p.accent, 0x66), p.accent, dp(8)))
            sl.addState(
                intArrayOf(),
                if (active) Chamfer(this, p.accent, p.accent, dp(8))
                else Chamfer(this, withAlpha(p.accent, 0x14), withAlpha(p.accent, 0xB0), dp(8))
            )
        }
        return sl
    }

    fun buttonText(active: Boolean): Int = if (w98) p.text else if (active) p.bg else p.accent

    fun style(b: TextView, active: Boolean) {
        b.background = buttonBg(active)
        b.setTextColor(buttonText(active))
    }

    fun button(label: String, active: Boolean = false, onClick: () -> Unit): TextView {
        val b = TextView(ctx)
        b.text = label
        b.gravity = Gravity.CENTER
        text(b, if (w98) 13f else 12f, buttonText(active), !w98)
        b.setSingleLine(true)
        b.setPadding(dp(12), dp(8), dp(12), dp(8))
        b.minHeight = dp(40)
        b.background = buttonBg(active)
        b.isClickable = true
        b.setOnClickListener { onClick() }
        if (!w98) b.letterSpacing = 0.08f
        return b
    }

    fun panelBg(): Drawable =
        if (w98) Bevel(this, Bevel.RAISED, p.panel)
        else Chamfer(this, p.panel, withAlpha(p.accent2, 0x70), dp(14))

    fun fieldBg(): Drawable =
        if (w98) Bevel(this, Bevel.SUNKEN, Color.WHITE)
        else Chamfer(this, mix(p.bg, p.accent2, 0.05f), withAlpha(p.accent2, 0x90), dp(8))

    fun field(et: EditText) {
        et.background = fieldBg()
        text(et, 14f)
        et.setHintTextColor(dim)
        et.setSingleLine(true)
        et.setPadding(dp(10), dp(8), dp(10), dp(8))
        et.textCursorDrawable = GradientDrawable().apply {
            setColor(if (w98) p.text else p.accent)
            setSize(dp(2), dp(18))
        }
        et.highlightColor = withAlpha(if (w98) p.accent else p.accent2, 0x66)
    }
}

/** Bisel 3D clássico do Windows 98 (duas camadas de 1 "pixel"). */
class Bevel(private val s: Skin, private val kind: Int, private val fill: Int) : Drawable() {
    companion object {
        const val RAISED = 0
        const val SUNKEN = 1
        const val PRESSED = 2
        const val THIN = 3
    }

    private val paint = Paint()

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (Color.alpha(fill) > 0) {
            paint.color = fill
            canvas.drawRect(b, paint)
        }
        val u = s.u.toFloat()
        when (kind) {
            RAISED -> { edge(canvas, b, 0f, u, s.hi, s.dark); edge(canvas, b, u, u, s.light, s.shadow) }
            SUNKEN -> { edge(canvas, b, 0f, u, s.shadow, s.hi); edge(canvas, b, u, u, s.dark, s.light) }
            PRESSED -> { edge(canvas, b, 0f, u, s.dark, s.hi); edge(canvas, b, u, u, s.shadow, s.light) }
            else -> edge(canvas, b, 0f, u, s.shadow, s.hi)
        }
    }

    private fun edge(c: Canvas, b: Rect, inset: Float, w: Float, tl: Int, br: Int) {
        val l = b.left + inset
        val t = b.top + inset
        val r = b.right - inset
        val bt = b.bottom - inset
        paint.color = tl
        c.drawRect(l, t, r - w, t + w, paint)
        c.drawRect(l, t, l + w, bt - w, paint)
        paint.color = br
        c.drawRect(l, bt - w, r, bt, paint)
        c.drawRect(r - w, t, r, bt, paint)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Painel chanfrado estilo HUD (cantos cortados em diagonal). */
class Chamfer(private val s: Skin, private val fill: Int, private val stroke: Int, private val cut: Int) : Drawable() {
    private val fp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val path = Path()

    override fun onBoundsChange(bounds: Rect) {
        val h = s.dpf(0.75f)
        val l = bounds.left + h
        val t = bounds.top + h
        val r = bounds.right - h
        val bt = bounds.bottom - h
        val c = min(cut.toFloat(), min(r - l, bt - t) / 3f)
        path.reset()
        path.moveTo(l + c, t)
        path.lineTo(r, t)
        path.lineTo(r, bt - c)
        path.lineTo(r - c, bt)
        path.lineTo(l, bt)
        path.lineTo(l, t + c)
        path.close()
    }

    override fun draw(canvas: Canvas) {
        fp.color = fill
        canvas.drawPath(path, fp)
        if (Color.alpha(stroke) > 0) {
            sp.color = stroke
            sp.strokeWidth = s.dpf(1.5f)
            canvas.drawPath(path, sp)
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

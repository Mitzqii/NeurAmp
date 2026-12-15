package com.mitz.neuramp

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/** Slider desenhado à mão: losango neon no cyber, "pegador" 3D no 98. */
class Slider(
    ctx: Context,
    private val s: Skin,
    private val vertical: Boolean = false,
    private val centered: Boolean = false
) : View(ctx) {
    var max = 1000
    var value = 0
        set(v) { field = v.coerceIn(0, max); invalidate() }
    var onChange: ((Int) -> Unit)? = null
    var onRelease: ((Int) -> Unit)? = null
    var dragging = false
        private set

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val groove = Bevel(s, Bevel.SUNKEN, s.p.panel)
    private val thumb = Bevel(s, Bevel.RAISED, s.p.panel)
    private val pad: Float get() = s.dpf(14f)

    override fun onMeasure(ws: Int, hs: Int) {
        if (vertical) setMeasuredDimension(resolveSize(s.dp(40), ws), resolveSize(s.dp(170), hs))
        else setMeasuredDimension(resolveSize(s.dp(200), ws), resolveSize(s.dp(32), hs))
    }

    override fun onDraw(c: Canvas) {
        val f = if (max <= 0) 0f else value.toFloat() / max
        val a0 = pad
        val a1 = (if (vertical) height else width) - pad
        val mid = (if (vertical) width else height) / 2f
        val pos = if (vertical) a1 - (a1 - a0) * f else a0 + (a1 - a0) * f
        if (s.w98) {
            val g = s.u * 2f
            if (vertical) groove.setBounds((mid - g).toInt(), a0.toInt(), (mid + g).toInt(), a1.toInt())
            else groove.setBounds(a0.toInt(), (mid - g).toInt(), a1.toInt(), (mid + g).toInt())
            groove.draw(c)
            val sa = s.dp(6)
            val sb = s.dp(11)
            if (vertical) thumb.setBounds((mid - sb).toInt(), (pos - sa).toInt(), (mid + sb).toInt(), (pos + sa).toInt())
            else thumb.setBounds((pos - sa).toInt(), (mid - sb).toInt(), (pos + sa).toInt(), (mid + sb).toInt())
            thumb.draw(c)
            return
        }
        val t = s.dpf(1f)
        p.style = Paint.Style.FILL
        p.color = withAlpha(s.p.text, 0x30)
        bar(c, a0, a1, mid, t)
        p.color = withAlpha(s.p.accent2, 0x60)
        for (i in 0..10) {
            val x = a0 + (a1 - a0) * i / 10f
            bar(c, x - t * 0.5f, x + t * 0.5f, mid, s.dpf(4f))
        }
        p.color = s.p.accent
        val from = if (centered) (a0 + a1) / 2f else if (vertical) a1 else a0
        bar(c, min(from, pos), max(from, pos), mid, s.dpf(1.6f))
        val r = s.dpf(7f)
        val cx = if (vertical) mid else pos
        val cy = if (vertical) pos else mid
        path.reset()
        path.moveTo(cx, cy - r); path.lineTo(cx + r, cy); path.lineTo(cx, cy + r); path.lineTo(cx - r, cy); path.close()
        p.color = s.p.bg
        c.drawPath(path, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = s.dpf(2f)
        p.color = s.p.accent
        c.drawPath(path, p)
        p.style = Paint.Style.FILL
        if (dragging) {
            p.color = s.p.accent2
            c.drawCircle(cx, cy, r * 0.35f, p)
        }
    }

    /** Barra ao longo do eixo principal, de [a] até [b], espessura 2*[h]. */
    private fun bar(c: Canvas, a: Float, b: Float, mid: Float, h: Float) {
        if (vertical) c.drawRect(mid - h, a, mid + h, b, p) else c.drawRect(a, mid - h, b, mid + h, p)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!isEnabled) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                dragging = true
                update(e)
            }
            MotionEvent.ACTION_MOVE -> update(e)
            MotionEvent.ACTION_UP -> {
                update(e); dragging = false; invalidate(); onRelease?.invoke(value)
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = false; invalidate(); onRelease?.invoke(value)
            }
        }
        return true
    }

    private fun update(e: MotionEvent) {
        val span = (if (vertical) height else width) - 2 * pad
        if (span <= 0f) return
        val f = if (vertical) 1f - (e.y - pad) / span else (e.x - pad) / span
        val v = (f.coerceIn(0f, 1f) * max).roundToInt()
        if (v != value) {
            value = v
            onChange?.invoke(v)
        }
    }
}

/** Botão com ícone vetorial desenhado no canvas (nada de emoji traiçoeiro). */
class IconBtn(
    ctx: Context,
    private val s: Skin,
    icon: Int,
    private val sizeDp: Int = 48,
    private val filled: Boolean = false
) : View(ctx) {
    companion object {
        const val PLAY = 0
        const val PAUSE = 1
        const val NEXT = 2
        const val PREV = 3
        const val SHUFFLE = 4
        const val REPEAT = 5
        const val REPEAT_ONE = 6
    }

    var icon = icon
        set(v) { field = v; invalidate() }
    var on = true
        set(v) { field = v; invalidate() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    init {
        background = s.buttonBg(filled)
        isClickable = true
    }

    override fun onMeasure(ws: Int, hs: Int) {
        val d = s.dp(sizeDp)
        setMeasuredDimension(resolveSize(d, ws), resolveSize(d, hs))
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val col = when {
            s.w98 -> if (on) s.p.text else s.shadow
            filled -> s.p.bg
            on -> s.p.accent
            else -> withAlpha(s.p.text, 0x50)
        }
        val sz = min(width, height) * 0.5f
        val off = if (s.w98 && isPressed) s.u.toFloat() else 0f
        c.save()
        c.translate((width - sz) / 2f + off, (height - sz) / 2f + off)
        c.scale(sz / 24f, sz / 24f)
        p.color = col
        p.style = Paint.Style.FILL
        path.reset()
        when (icon) {
            PLAY -> {
                path.moveTo(7f, 4f); path.lineTo(20f, 12f); path.lineTo(7f, 20f); path.close()
                c.drawPath(path, p)
            }
            PAUSE -> {
                c.drawRect(6f, 4f, 10f, 20f, p); c.drawRect(14f, 4f, 18f, 20f, p)
            }
            NEXT -> {
                path.moveTo(4f, 4f); path.lineTo(15f, 12f); path.lineTo(4f, 20f); path.close()
                c.drawPath(path, p); c.drawRect(16f, 4f, 19.5f, 20f, p)
            }
            PREV -> {
                path.moveTo(20f, 4f); path.lineTo(9f, 12f); path.lineTo(20f, 20f); path.close()
                c.drawPath(path, p); c.drawRect(4.5f, 4f, 8f, 20f, p)
            }
            SHUFFLE -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 2.2f; p.strokeCap = Paint.Cap.SQUARE
                path.moveTo(3f, 17f); path.lineTo(7f, 17f); path.cubicTo(11f, 17f, 13f, 7f, 17f, 7f); path.lineTo(21f, 7f)
                path.moveTo(3f, 7f); path.lineTo(7f, 7f); path.cubicTo(11f, 7f, 13f, 17f, 17f, 17f); path.lineTo(21f, 17f)
                path.moveTo(18f, 4f); path.lineTo(21f, 7f); path.lineTo(18f, 10f)
                path.moveTo(18f, 14f); path.lineTo(21f, 17f); path.lineTo(18f, 20f)
                c.drawPath(path, p)
            }
            else -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 2.2f; p.strokeCap = Paint.Cap.SQUARE
                path.moveTo(4f, 12f); path.lineTo(4f, 9f); path.quadTo(4f, 7f, 6f, 7f); path.lineTo(19f, 7f)
                path.moveTo(16f, 4f); path.lineTo(19f, 7f); path.lineTo(16f, 10f)
                path.moveTo(20f, 12f); path.lineTo(20f, 15f); path.quadTo(20f, 17f, 18f, 17f); path.lineTo(5f, 17f)
                path.moveTo(8f, 14f); path.lineTo(5f, 17f); path.lineTo(8f, 20f)
                c.drawPath(path, p)
                if (icon == REPEAT_ONE) {
                    p.style = Paint.Style.FILL
                    p.textSize = 8f
                    p.textAlign = Paint.Align.CENTER
                    p.typeface = s.bold
                    c.drawText("1", 12f, 14.8f, p)
                }
            }
        }
        c.restore()
    }
}

/** Barrinha de progresso fina (no 98: blocos azuis igual cópia de arquivo). */
class Progress(ctx: Context, private val s: Skin) : View(ctx) {
    var frac = 0f
        set(v) { if (abs(v - field) > 0.001f) { field = v; invalidate() } }

    private val p = Paint()
    private val bevel = Bevel(s, Bevel.THIN, s.p.panel)

    override fun onMeasure(ws: Int, hs: Int) {
        setMeasuredDimension(resolveSize(s.dp(100), ws), resolveSize(s.dp(if (s.w98) 10 else 3), hs))
    }

    override fun onDraw(c: Canvas) {
        if (s.w98) {
            bevel.setBounds(0, 0, width, height)
            bevel.draw(c)
            val inset = s.u * 2f
            val bw = s.dpf(6f)
            val gap = s.dpf(2f)
            val end = inset + (width - 2 * inset) * frac
            p.color = s.p.accent
            var x = inset
            while (x + bw <= end) {
                c.drawRect(x, inset, x + bw, height - inset, p)
                x += bw + gap
            }
        } else {
            p.color = withAlpha(s.p.text, 0x22)
            c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
            p.color = s.p.accent
            c.drawRect(0f, 0f, width * frac, height.toFloat(), p)
        }
    }
}

/**
 * Visualizador decorativo: barras de LED animadas enquanto toca.
 * Não lê o áudio de verdade (isso exigiria permissão de microfone).
 */
class Spectrum(ctx: Context, private val s: Skin) : View(ctx) {
    private val n = 24
    private val h = FloatArray(n)
    private val tgt = FloatArray(n)
    private val peak = FloatArray(n)
    private val p = Paint()
    private val frame = Bevel(s, Bevel.SUNKEN, Color.BLACK)
    private var last = 0L

    var running = false
        set(v) { field = v; postInvalidateOnAnimation() }

    override fun onMeasure(ws: Int, hs: Int) {
        setMeasuredDimension(resolveSize(s.dp(240), ws), resolveSize(s.dp(60), hs))
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) postInvalidateOnAnimation()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) postInvalidateOnAnimation()
    }

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        if (now - last > 110) {
            last = now
            for (i in 0 until n) {
                tgt[i] = if (running) {
                    val base = 0.25f + 0.6f * (1f - i.toFloat() / n)
                    val kick = if (i < 4 && Random.nextFloat() < 0.25f) 0.3f else 0f
                    (base * (0.35f + 0.65f * Random.nextFloat()) + kick).coerceAtMost(1f)
                } else 0f
            }
        }
        var active = running
        for (i in 0 until n) {
            h[i] += (tgt[i] - h[i]) * 0.22f
            peak[i] = max(peak[i] - 0.012f, h[i])
            if (h[i] > 0.005f || peak[i] > 0.005f) active = true
        }
        val inset = if (s.w98) s.u * 3f else 0f
        if (s.w98) {
            frame.setBounds(0, 0, width, height)
            frame.draw(c)
        }
        val w = width - 2 * inset
        val hh = height - 2 * inset
        val gap = s.dpf(2f)
        val bw = (w - gap * (n - 1)) / n
        val seg = s.dpf(3f)
        val sgap = s.dpf(1.2f)
        val segs = max(1, (hh / (seg + sgap)).toInt())
        for (i in 0 until n) {
            val x = inset + i * (bw + gap)
            val lit = (h[i] * segs).roundToInt()
            for (k in 0 until lit) {
                p.color = color(k.toFloat() / segs)
                val yb = height - inset - k * (seg + sgap)
                c.drawRect(x, yb - seg, x + bw, yb, p)
            }
            val pk = (peak[i] * segs).roundToInt()
            if (pk > 0) {
                p.color = if (s.w98) Color.WHITE else s.p.text
                val yb = height - inset - pk * (seg + sgap)
                c.drawRect(x, yb - s.dpf(1.5f), x + bw, yb, p)
            }
        }
        if (!s.w98) {
            p.color = withAlpha(s.p.accent2, 0x55)
            c.drawRect(0f, height - s.dpf(1f), width.toFloat(), height.toFloat(), p)
        }
        if (active) postInvalidateOnAnimation()
    }

    private fun color(f: Float): Int =
        if (s.w98) {
            when {
                f < 0.6f -> 0xFF00D000.toInt()
                f < 0.85f -> 0xFFE0E000.toInt()
                else -> 0xFFFF2020.toInt()
            }
        } else mix(s.p.accent2, s.p.accent, f)
}

/** Capa do álbum: moldura HUD com scanlines, ou poço afundado do 98. */
class ArtView(ctx: Context, private val s: Skin) : View(ctx) {
    var bitmap: Bitmap? = null
        set(v) { field = v; invalidate() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val frame = Bevel(s, Bevel.SUNKEN, Color.BLACK)
    private val src = Rect()
    private val dst = RectF()

    override fun onMeasure(ws: Int, hs: Int) {
        var sz = s.dp(250)
        if (MeasureSpec.getMode(ws) != MeasureSpec.UNSPECIFIED) sz = min(sz, MeasureSpec.getSize(ws))
        if (MeasureSpec.getMode(hs) != MeasureSpec.UNSPECIFIED) sz = min(sz, MeasureSpec.getSize(hs))
        setMeasuredDimension(sz, sz)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val b = bitmap
        if (s.w98) {
            frame.setBounds(0, 0, width, height)
            frame.draw(c)
            val i = s.u * 2f
            dst.set(i, i, w - i, h - i)
            c.save()
            c.clipRect(dst)
            if (b != null) drawCrop(c, b) else cd(c)
            c.restore()
            return
        }
        val cut = s.dpf(22f)
        path.reset()
        path.moveTo(cut, 0f); path.lineTo(w, 0f); path.lineTo(w, h - cut); path.lineTo(w - cut, h); path.lineTo(0f, h); path.lineTo(0f, cut); path.close()
        c.save()
        c.clipPath(path)
        p.style = Paint.Style.FILL
        p.color = s.p.panel
        c.drawRect(0f, 0f, w, h, p)
        dst.set(0f, 0f, w, h)
        if (b != null) drawCrop(c, b) else noSignal(c)
        p.color = 0x28000000
        val st = s.dpf(3f)
        var y = 0f
        while (y < h) {
            c.drawRect(0f, y, w, y + s.dpf(1f), p)
            y += st
        }
        c.restore()
        p.style = Paint.Style.STROKE
        p.strokeWidth = s.dpf(2f)
        p.color = s.p.accent
        c.drawPath(path, p)
        p.style = Paint.Style.FILL
        c.drawRect(w - s.dpf(46f), s.dpf(7f), w - s.dpf(8f), s.dpf(10f), p)
        p.color = s.p.accent2
        c.drawRect(s.dpf(8f), h - s.dpf(10f), s.dpf(40f), h - s.dpf(7f), p)
    }

    private fun drawCrop(c: Canvas, b: Bitmap) {
        val side = min(b.width, b.height)
        val x = (b.width - side) / 2
        val y = (b.height - side) / 2
        src.set(x, y, x + side, y + side)
        c.drawBitmap(b, src, dst, p)
    }

    private fun noSignal(c: Canvas) {
        val r = Random(7)
        for (k in 0 until 14) {
            p.color = withAlpha(if (k % 3 == 0) s.p.accent else s.p.accent2, 0x30 + r.nextInt(0x40))
            val y = r.nextFloat() * height
            c.drawRect(r.nextFloat() * width * 0.5f, y, width * (0.5f + r.nextFloat() * 0.5f), y + s.dpf(2f + r.nextFloat() * 6f), p)
        }
        p.color = s.p.accent
        p.textAlign = Paint.Align.CENTER
        p.typeface = s.bold
        p.textSize = s.dpf(18f)
        c.drawText("NO_SIGNAL", width / 2f, height / 2f, p)
        p.textSize = s.dpf(10f)
        p.color = s.p.accent2
        c.drawText("// sem capa embutida", width / 2f, height / 2f + s.dpf(18f), p)
        p.textAlign = Paint.Align.LEFT
    }

    private fun cd(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) * 0.36f
        p.style = Paint.Style.FILL
        p.color = 0xFFB8B8C4.toInt(); c.drawCircle(cx, cy, r, p)
        p.color = 0xFFE4E4EE.toInt(); c.drawCircle(cx, cy, r * 0.92f, p)
        p.color = 0x5580C0FF; c.drawArc(cx - r * 0.92f, cy - r * 0.92f, cx + r * 0.92f, cy + r * 0.92f, 200f, 50f, true, p)
        p.color = 0x55FFC080; c.drawArc(cx - r * 0.92f, cy - r * 0.92f, cx + r * 0.92f, cy + r * 0.92f, 20f, 50f, true, p)
        p.color = 0xFF9090A0.toInt(); c.drawCircle(cx, cy, r * 0.3f, p)
        p.color = Color.BLACK; c.drawCircle(cx, cy, r * 0.12f, p)
    }
}

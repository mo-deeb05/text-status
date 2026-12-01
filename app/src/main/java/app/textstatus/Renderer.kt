package app.textstatus

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint

/**
 * Single drawing routine used by BOTH the on-screen preview and the PNG export, so they match.
 * Works in a fixed logical 1080x1920 space; callers scale the canvas for the preview.
 * Text is laid out by the platform text engine (HarfBuzz shaping, bidi, tashkeel, emoji fallback).
 */
object Renderer {
    const val W = 1080
    const val H = 1920
    private const val PAD_X = 96f
    private const val PAD_Y = 170f

    private val cache = HashMap<String, Typeface>()

    @Synchronized
    fun typeface(ctx: Context, f: FontDef, weight: Int): Typeface {
        val w = (weight / 50) * 50
        return cache.getOrPut("${f.id}/${if (f.axis != null) w else if (f.bold != null && weight >= 600) 1 else 0}") {
            try {
                if (f.axis != null) {
                    val ww = w.coerceIn(f.axis.first, f.axis.last)
                    Typeface.Builder(ctx.assets, f.regular).setWeight(ww).setFontVariationSettings("'wght' $ww").build() ?: Typeface.DEFAULT
                } else {
                    val p = if (f.bold != null && weight >= 600) f.bold else f.regular
                    Typeface.createFromAsset(ctx.assets, p)
                }
            } catch (e: Throwable) { Typeface.DEFAULT }
        }
    }

    fun draw(c: Canvas, ctx: Context, d: Design) {
        val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        if (d.gradient) {
            val w = W.toFloat(); val h = H.toFloat()
            val (x0, y0, x1, y1) = when (d.gradDir) {
                0 -> listOf(0f, 0f, 0f, h)
                1 -> listOf(0f, 0f, w, h)
                2 -> listOf(0f, h, w, 0f)
                else -> listOf(0f, 0f, w, 0f)
            }
            bg.shader = LinearGradient(x0, y0, x1, y1, d.bg, d.bg2, Shader.TileMode.CLAMP)
        } else bg.color = d.bg
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), bg)

        val text = d.text.replace("\r\n", "\n").trim('\n', ' ', '\t')
        if (text.isEmpty()) return
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = d.textColor
            typeface = typeface(ctx, Fonts.byId(d.fontId), d.weight)
            isElegantTextHeight = true   // keeps tall Arabic marks (tashkeel) from being clipped
        }
        val boxW = (W - 2 * PAD_X).toInt()
        val boxH = H - 2 * PAD_Y
        val paragraphs = text.split('\n')

        fun build(size: Float): List<StaticLayout> {
            paint.textSize = size
            return paragraphs.map { para ->
                fun mk(a: Layout.Alignment) = StaticLayout.Builder.obtain(para, 0, para.length, paint, boxW)
                    .setAlignment(a).setIncludePad(true).setLineSpacing(0f, d.spacing)
                    .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
                    .setBreakStrategy(if (d.align == 1) Layout.BREAK_STRATEGY_BALANCED else Layout.BREAK_STRATEGY_HIGH_QUALITY)
                    .build()
                when (d.align) {
                    1 -> mk(Layout.Alignment.ALIGN_CENTER)
                    else -> {
                        val first = mk(Layout.Alignment.ALIGN_NORMAL)
                        val rtl = first.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT
                        // "left"/"right" are absolute: flip for RTL paragraphs
                        val wantNormal = (d.align == 0) != rtl
                        if (wantNormal) first else mk(Layout.Alignment.ALIGN_OPPOSITE)
                    }
                }
            }
        }
        fun height(ls: List<StaticLayout>) = ls.sumOf { it.height }

        var layouts = build(d.size)
        if (height(layouts) > boxH) {
            var lo = 10f; var hi = d.size
            repeat(10) {
                val mid = (lo + hi) / 2
                if (height(build(mid)) <= boxH) lo = mid else hi = mid
            }
            layouts = build(lo)
        }
        var y = (H - height(layouts)) / 2f
        for (l in layouts) {
            c.save(); c.translate(PAD_X, y); l.draw(c); c.restore()
            y += l.height
        }
    }
}

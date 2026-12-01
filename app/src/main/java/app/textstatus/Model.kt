package app.textstatus

import android.graphics.Color
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Everything that defines one image. Immutable so undo/redo is just a list of snapshots. */
data class Design(
    val text: String = "",
    val bg: Int = 0xFF128C7E.toInt(),
    val bg2: Int = 0xFF6A3DE8.toInt(),
    val gradient: Boolean = false,
    val gradDir: Int = 0,          // 0 top-bottom, 1 diagonal, 2 diagonal up, 3 left-right
    val textColor: Int = Color.WHITE,
    val fontId: String = "cairo",
    val weight: Int = 700,
    val size: Float = 96f,         // max font size in px on the 1080x1920 canvas (auto-shrinks to fit)
    val spacing: Float = 1.3f,
    val align: Int = 1,            // 0 left, 1 center, 2 right
) {
    fun toJson(): String = JSONObject().apply {
        put("text", text); put("bg", bg); put("bg2", bg2); put("gradient", gradient)
        put("gradDir", gradDir); put("textColor", textColor); put("fontId", fontId)
        put("weight", weight); put("size", size.toDouble()); put("spacing", spacing.toDouble()); put("align", align)
    }.toString()

    companion object {
        fun fromJson(s: String): Design? = try {
            val o = JSONObject(s); val d = Design()
            Design(
                o.optString("text", d.text), o.optInt("bg", d.bg), o.optInt("bg2", d.bg2),
                o.optBoolean("gradient", d.gradient), o.optInt("gradDir", d.gradDir),
                o.optInt("textColor", d.textColor), o.optString("fontId", d.fontId),
                o.optInt("weight", d.weight), o.optDouble("size", d.size.toDouble()).toFloat(),
                o.optDouble("spacing", d.spacing.toDouble()).toFloat(), o.optInt("align", d.align),
            )
        } catch (e: Exception) { null }
    }
}

/** cats: 0 classic, 1 modern, 2 literary, 3 bold. [axis] = range of the wght axis for variable fonts. */
class FontDef(
    val id: String, val name: String, val cats: Set<Int>,
    val regular: String, val bold: String? = null, val axis: IntRange? = null,
)

object Fonts {
    val all = listOf(
        FontDef("cairo", "Cairo", setOf(1, 3), "fonts/cairo.ttf", axis = 200..1000),
        FontDef("tajawal", "Tajawal", setOf(1, 3), "fonts/tajawal_r.ttf", "fonts/tajawal_b.ttf"),
        FontDef("amiri", "Amiri", setOf(0, 2), "fonts/amiri_r.ttf", "fonts/amiri_b.ttf"),
        FontDef("naskh", "Noto Naskh Arabic", setOf(0, 2), "fonts/naskh.ttf", axis = 400..700),
        FontDef("sansarabic", "Noto Sans Arabic", setOf(1), "fonts/sansarabic.ttf", axis = 100..900),
        FontDef("poppins", "Poppins", setOf(1, 3), "fonts/poppins_r.ttf", "fonts/poppins_b.ttf"),
        FontDef("lora", "Lora", setOf(0, 2), "fonts/lora.ttf", axis = 400..700),
        FontDef("bebas", "Bebas Neue", setOf(3), "fonts/bebas.ttf"),
    )
    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all[0]
}

object Palette {
    val backgrounds = listOf(
        0xFF128C7E, 0xFF075E54, 0xFF1F7AE0, 0xFF3F51B5, 0xFF6A3DE8, 0xFF9C27B0,
        0xFFD81B60, 0xFFE53935, 0xFFF4511E, 0xFFFB8C00, 0xFFF9A825, 0xFF43A047,
        0xFF00897B, 0xFF00ACC1, 0xFF455A64, 0xFF263238, 0xFF000000, 0xFFFFFFFF,
        0xFFFFF3E0, 0xFFE8F5E9,
    ).map { it.toInt() }
    val texts = listOf(
        0xFFFFFFFF, 0xFF000000, 0xFF263238, 0xFFFFF59D, 0xFFFFCCBC, 0xFFB2DFDB, 0xFFE1BEE7, 0xFFBBDEFB,
    ).map { it.toInt() }
}

object ColorMath {
    private fun lin(c: Int): Double { val v = c / 255.0; return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4) }
    fun luminance(c: Int) = 0.2126 * lin(Color.red(c)) + 0.7152 * lin(Color.green(c)) + 0.0722 * lin(Color.blue(c))
    fun contrast(a: Int, b: Int): Double {
        val l1 = luminance(a); val l2 = luminance(b)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }
    fun hsv(c: Int): FloatArray = FloatArray(3).also { Color.colorToHSV(c, it) }
    fun fromHsv(h: Float, s: Float, v: Float) = Color.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)))

    /** Text colors that stay readable (contrast >= 4.5) on every background color in the design. */
    fun suggestions(d: Design): List<Int> {
        val bgs = if (d.gradient) listOf(d.bg, d.bg2) else listOf(d.bg)
        val h = hsv(d.bg)
        val cands = listOf(
            Color.WHITE, 0xFF111111.toInt(),
            fromHsv(h[0], 0.12f, 1f), fromHsv(h[0], 0.25f, 0.12f),
            fromHsv(h[0] + 180f, 0.25f, 1f), fromHsv(h[0] + 180f, 0.6f, 0.25f),
            0xFFFFF59D.toInt(), 0xFFFFE082.toInt(),
        )
        val ok = cands.filter { c -> bgs.all { contrast(c, it) >= 4.5 } }
        return (if (ok.isEmpty()) listOf(Color.WHITE, Color.BLACK).sortedByDescending { c -> bgs.minOf { contrast(c, it) } } else ok).distinct()
    }

    fun randomDesign(d: Design): Design {
        val h = Random.nextFloat() * 360f
        val bg = fromHsv(h, 0.45f + Random.nextFloat() * 0.4f, 0.35f + Random.nextFloat() * 0.45f)
        val bg2 = fromHsv(h + 25f + Random.nextFloat() * 45f, 0.45f + Random.nextFloat() * 0.4f, 0.4f + Random.nextFloat() * 0.5f)
        val grad = Random.nextBoolean()
        val tmp = d.copy(bg = bg, bg2 = bg2, gradient = grad)
        return tmp.copy(textColor = suggestions(tmp).first())
    }
}

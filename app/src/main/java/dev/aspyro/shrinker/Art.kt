package dev.aspyro.shrinker

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import kotlin.random.Random

internal val Ink = Color(0xFF0C1113)
internal val Surface = Color(0xFF171E21)
internal val Tile = Color(0xFF242E31)
internal val Border = Color(0xFF303A3D)
internal val TextColor = Color(0xFFF3F8F7)
internal val Subtle = Color(0xFFA8B7B9)
internal val Mint = Color(0xFF87F7C6)
internal val Blue = Color(0xFFA8BFFF)
internal val Peach = Color(0xFFFFBE98)

internal enum class Glyph(val path: String) {
    BRAND("M2,11 V4 H10 M22,13 V20 H14 M9,8 L16,12 L9,16 Z"),
    SLIDERS("M3,7 H7 M11,7 H21 M3,17 H13 M17,17 H21 M7,5 V9 H11 V5 Z M13,15 V19 H17 V15 Z"),
    ARROW("M9,5 L16,12 L9,19"),
    BACK("M20,12 H4 M11,5 L4,12 L11,19"),
    PLUS("M5,12 H19 M12,5 V19"),
    CLOSE("M5,5 L19,19 M19,5 L5,19"),
    PENCIL("M4,16 L16,4 Q17,3 18,4 L20,6 Q21,7 20,8 L8,20 L3,21 Z M14,6 L18,10"),
    CHART("M4,20 V13 M12,20 V4 M20,20 V9"),
    PLAY("M7,4 L20,12 L7,20 Z"),
    LOCK("M5,10 H19 V21 H5 Z M8,10 V7 C8,1 16,1 16,7 V10 M12,15 V17"),
    CHECK("M4,12 L10,18 L21,6"),
    CUT("M3,5 V18 H21 M21,19 V6 H3 M7,3 V21 M17,3 V21"),
    DOWNLOAD("M12,3 V15 M7,10 L12,15 L17,10 M4,15 V20 H20 V15"),
    SHARE("M5,12 L19,5 M5,12 L19,19 M8,12 a3,3 0,1 1,-6,0 a3,3 0,1 1,6,0 M22,5 a3,3 0,1 1,-6,0 a3,3 0,1 1,6,0 M22,19 a3,3 0,1 1,-6,0 a3,3 0,1 1,6,0"),
    SWAP("M3,8 H20 L15,3 M21,16 H4 L9,21"),
    OUT("M6,18 L19,5 M8,5 H19 V16")
}

@Composable
internal fun Icon(glyph: Glyph, color: Color = TextColor, sizeDp: Int = 20) {
    val path = androidx.compose.runtime.remember(glyph) { PathParser().parsePathString(glyph.path).toPath() }
    Canvas(Modifier.size(sizeDp.dp)) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            drawPath(path, color, style = Stroke(if (glyph == Glyph.BRAND) 2.8f else 2f,
                cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (glyph == Glyph.PLAY || glyph == Glyph.SHARE || glyph == Glyph.BRAND) {
                if (glyph == Glyph.BRAND) {
                    drawPath(Path().apply { moveTo(9f,8f); lineTo(16f,12f); lineTo(9f,16f); close() }, color)
                } else drawPath(path, color)
            }
        }
    }
}

/** A miniature twilight landscape, drawn in device-independent layers for the empty editor. */
@Composable
internal fun Panorama(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val random = Random(82)
        drawRect(Brush.verticalGradient(0f to Color(0xFF102C40), .44f to Color(0xFF408B90),
            .71f to Color(0xFFFAC9A6), 1f to Color(0xFF1D4D4D)))
        repeat(72) {
            val x = random.nextFloat() * w
            val y = random.nextFloat() * h * .49f
            drawCircle(Color.White.copy(alpha = random.nextFloat() * .6f + .2f),
                (.25f + random.nextFloat() * .65f).dp.toPx(), Offset(x, y))
        }
        val sun = Offset(.67f * w, .39f * h)
        val r = h * .17f
        drawCircle(Brush.radialGradient(listOf(Peach.copy(.48f), Color.Transparent), sun, 2.5f * r), 2.5f * r, sun)
        drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFE6B7), Color(0xFFFFAE87)), sun.y-r, sun.y+r), r, sun)
        fun ridge(color: Long, vararg points: Float) {
            val p = Path().apply {
                moveTo(0f, h)
                for (i in points.indices step 2) lineTo(points[i] * w, points[i+1] * h)
                lineTo(w, h)
                close()
            }
            drawPath(p, Color(color))
        }
        ridge(0xFF42777D, 0f,.45f,.13f,.29f,.22f,.47f,.31f,.37f,.47f,.54f,.56f,.44f,
            .6f,.49f,.65f,.43f,.74f,.51f,.88f,.28f,1f,.5f)
        ridge(0xFF205862, 0f,.31f,.08f,.4f,.19f,.24f,.27f,.41f,.31f,.44f,
            .45f,.61f,.51f,.58f,.57f,.65f,.71f,.55f,.81f,.42f,.84f,.44f,.98f,.25f,1f,.32f)
        ridge(0xFF36747A, .12f,.34f,.19f,.24f,.171f,.34f,.16f,.335f,.155f,.38f,.135f,.37f,.12f,.4f,.12f,.34f)
        drawRect(Brush.verticalGradient(listOf(Color(0xFF61A3A1), Color(0xFF16353C)), .64f*h, h),
            Offset(0f,h*.64f), Size(w,h*.36f))
        repeat(84) {
            val x = w * random.nextFloat()
            val y = h * (.64f + random.nextFloat() * .36f)
            drawLine(if (x in w*.58f..w*.7f) Peach.copy(.6f) else Mint.copy(.35f),
                Offset(x,y), Offset(x+random.nextFloat()*w*.1f,y), .8.dp.toPx())
        }
        ridge(0xFF123A44,0f,.34f,.18f,.54f,.24f,.52f,.45f,.68f,.12f,.71f,0f,.93f,
            1f,.96f,.72f,.7f,.87f,.52f,1f,.43f)
        // Framing trees vary in size toward the waterline.
        for (i in 0..80) {
            val f = random.nextFloat() * .33f
            val x = (if (i % 2 == 0) f else 1 - f) * w
            val base = (.72f + f * .29f) * h
            val length = (random.nextFloat() * .33f + .08f) * (1f - 2.8f * f) * h
            val pine = Path()
            for (tier in 0..2) {
                val y = base - length + tier * .22f * length
                val width = length * (.1f + tier * .036f)
                pine.moveTo(x, y)
                pine.lineTo(x-width, y+length*.56f)
                pine.lineTo(x+width, y+length*.56f)
                pine.close()
            }
            drawPath(pine, Color(0xFF0C282E))
        }
        drawRect(Brush.verticalGradient(0f to Color.Transparent, .53f to Color.Transparent,
            .93f to Color(0xFF112327), 1f to Color(0xFF112327)))
    }
}

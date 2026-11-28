package com.aurora.player.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.aurora.player.data.AlbumArtKey
import com.aurora.player.playback.BANDS
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** نام طرح‌های حلقه‌ای (طرح‌های ۶ تا ۱۱ صفحهٔ پخش) */
val RingStyleNames = listOf("نوارهای رنگی", "نقطه‌های گرد", "موج صدا", "دو حلقهٔ ترکیبی", "مدارهای چرخشی", "اکولایزر شعاعی")

/** سه رنگ نئونی از رنگ اصلی تم: فیروزه‌ای ← رنگ اصلی ← سرخابی */
@Composable
fun neonColors(): List<Color> {
    val p = MaterialTheme.colorScheme.primary
    return remember(p) {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(p.toArgb(), hsl)
        fun c(dh: Float) = Color(
            ColorUtils.HSLToColor(floatArrayOf(((hsl[0] + dh) % 360f + 360f) % 360f, 0.95f, 0.62f))
        )
        listOf(c(-50f), c(0f), c(70f))
    }
}

private fun gradientAt(colors: List<Color>, f: Float): Color {
    val x = (f % 1f + 1f) % 1f * 2f // رفت و برگشت دور دایره
    val t = if (x > 1f) 2f - x else x
    return if (t < 0.5f) lerp(colors[0], colors[1], t * 2f) else lerp(colors[1], colors[2], (t - 0.5f) * 2f)
}

/**
 * حلقهٔ ویژوالایزر دور کاور. اگر طیف واقعی صدا در دسترس نباشد،
 * یک انیمیشن ریتمیک شبیه‌سازی‌شده نمایش داده می‌شود.
 */
@Composable
fun VisualizerRing(
    style: Int,
    artKey: AlbumArtKey,
    playing: Boolean,
    spectrumFlow: StateFlow<FloatArray>,
    realSpectrum: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = neonColors()
    val spectrum = spectrumFlow.collectAsState()
    val time = remember { mutableFloatStateOf(0f) }
    val energy = remember { Animatable01() }
    val playingState by rememberUpdatedState(playing)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameMillis { now ->
                val dt = if (last == 0L) 0f else (now - last) / 1000f
                last = now
                time.floatValue += dt
                energy.step(if (playingState) 1f else 0.12f, dt)
            }
        }
    }

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
      val side = if (maxWidth < maxHeight) maxWidth else maxHeight
      Box(Modifier.size(side), contentAlignment = Alignment.Center) {
        val artFraction = when (style) { 4 -> 0.56f; 2 -> 0.6f; else -> 0.62f }
        Canvas(Modifier.fillMaxSize()) {
            val t = time.floatValue
            val e = energy.value
            val levels = if (realSpectrum) spectrum.value else synthetic(t, e)
            val artR = size.minDimension / 2f * artFraction
            val maxLen = size.minDimension / 2f - artR - 6.dp.toPx()
            when (style) {
                0 -> drawBars(levels, colors, artR, maxLen, e)
                1 -> drawDots(levels, colors, artR, maxLen, t)
                2 -> drawWaves(levels, colors, artR, maxLen, t)
                3 -> drawDoubleRing(levels, colors, artR, maxLen, t, playingState)
                4 -> drawOrbits(levels, colors, artR, maxLen, t, e)
                else -> drawRadialEq(levels, colors, artR, maxLen)
            }
        }
        val ring = Brush.sweepGradient(colors + colors.first())
        AlbumArt(
            artKey,
            Modifier
                .fillMaxSize(artFraction)
                .border(3.dp, ring, CircleShape),
            CircleShape,
        )
      }
    }
}

/** یک مقدار نرم بین ۰ و ۱ برای محو شدن انیمیشن هنگام توقف. */
private class Animatable01 {
    var value by mutableFloatStateOf(0f)
    fun step(target: Float, dt: Float) {
        value += (target - value) * (dt * 4f).coerceAtMost(1f)
    }
}

/** طیف شبیه‌سازی‌شده وقتی مجوز ویژوالایزر داده نشده است. */
private fun synthetic(t: Float, e: Float): FloatArray {
    val beat = (sin(t * 2f * PI.toFloat() * 1.9f) * 0.5f + 0.5f).let { it * it }
    return FloatArray(BANDS) { i ->
        val f = i.toFloat() / BANDS
        val bass = (1f - f).let { it * it } * (0.45f + 0.55f * beat)
        val wobble = 0.5f + 0.5f * sin(t * 3.1f + i * 0.55f) * sin(t * 1.7f + i * 0.23f)
        ((bass * 0.7f + wobble * 0.45f * (1f - f * 0.5f)) * e).coerceIn(0f, 1f)
    }
}

/** مقدار باند برای زاویهٔ نرمال‌شده (۰..۱)، به‌صورت آینه‌ای و متقارن. */
private fun levelAt(levels: FloatArray, f: Float): Float {
    val m = abs(((f % 1f + 1f) % 1f) * 2f - 1f) // 0 بالا ... 1 پایین
    val idx = ((1f - m) * (levels.size - 1)).coerceIn(0f, (levels.size - 1).toFloat())
    val i0 = idx.toInt()
    val i1 = (i0 + 1).coerceAtMost(levels.size - 1)
    val frac = idx - i0
    return levels[i0] * (1 - frac) + levels[i1] * frac
}

private fun DrawScope.polar(r: Float, f: Float): Offset {
    val a = f * 2f * PI.toFloat() - PI.toFloat() / 2f
    return Offset(center.x + r * cos(a), center.y + r * sin(a))
}

private fun DrawScope.glowLine(color: Color, a: Offset, b: Offset, w: Float) {
    drawLine(color.copy(alpha = 0.22f), a, b, w * 2.6f, StrokeCap.Round)
    drawLine(color, a, b, w, StrokeCap.Round)
}

// طرح ۱: نوارهای رنگی
private fun DrawScope.drawBars(levels: FloatArray, colors: List<Color>, artR: Float, maxLen: Float, e: Float) {
    val n = 84
    val r0 = artR + 8.dp.toPx()
    for (i in 0 until n) {
        val f = i.toFloat() / n
        val lv = levelAt(levels, f)
        val len = 5.dp.toPx() + lv * (maxLen - 10.dp.toPx())
        glowLine(gradientAt(colors, f), polar(r0, f), polar(r0 + len, f), 3.2.dp.toPx())
    }
    drawCircle(colors[1].copy(alpha = 0.18f + 0.1f * e), r0 - 3.dp.toPx(), style = Stroke(1.dp.toPx()))
}

// طرح ۲: نقطه‌های گرد
private fun DrawScope.drawDots(levels: FloatArray, colors: List<Color>, artR: Float, maxLen: Float, t: Float) {
    val n = 64
    val r0 = artR + 14.dp.toPx()
    for (i in 0 until n) {
        val f = i.toFloat() / n
        val lv = levelAt(levels, f)
        val c = gradientAt(colors, f + t * 0.03f)
        val p = polar(r0 + lv * maxLen * 0.55f, f)
        val rad = 2.4.dp.toPx() + lv * 4.dp.toPx()
        drawCircle(c.copy(alpha = 0.25f), rad * 2.2f, p)
        drawCircle(c, rad, p)
    }
    drawCircle(colors[0].copy(alpha = 0.35f), artR + 5.dp.toPx(), style = Stroke(1.5.dp.toPx()))
}

// طرح ۳: موج صدا
private fun DrawScope.drawWaves(levels: FloatArray, colors: List<Color>, artR: Float, maxLen: Float, t: Float) {
    val layers = 7
    val pts = 140
    for (k in 0 until layers) {
        val path = Path()
        val base = artR + 6.dp.toPx() + k * 2.5.dp.toPx()
        for (j in 0..pts) {
            val f = j.toFloat() / pts
            val lv = levelAt(levels, f)
            val ripple = sin(f * 2f * PI.toFloat() * 6f + t * 2.2f + k * 0.7f) * 0.5f + 0.5f
            val r = base + maxLen * 0.75f * lv * (0.55f + 0.45f * ripple) * (1f - k * 0.08f)
            val p = polar(r, f)
            if (j == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        path.close()
        val c = lerp(colors[2], colors[0], k / (layers - 1f))
        drawPath(path, c.copy(alpha = 0.18f), style = Stroke(4.dp.toPx()))
        drawPath(path, c.copy(alpha = 0.85f - k * 0.08f), style = Stroke(1.3.dp.toPx()))
    }
}

// طرح ۴: دو حلقهٔ ترکیبی
private fun DrawScope.drawDoubleRing(levels: FloatArray, colors: List<Color>, artR: Float, maxLen: Float, t: Float, playing: Boolean) {
    val inner = artR + 9.dp.toPx()
    val sweep = Brush.sweepGradient(colors + colors.first())
    drawCircle(colors[1].copy(alpha = 0.15f), inner, style = Stroke(10.dp.toPx()))
    val spin = if (playing) t * 40f else t * 4f
    rotate(spin) {
        drawArc(sweep, -60f, 200f, false, Offset(center.x - inner, center.y - inner),
            androidx.compose.ui.geometry.Size(inner * 2, inner * 2), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
    }
    rotate(-spin * 0.7f) {
        val r2 = inner + 9.dp.toPx()
        drawArc(colors[0], 30f, 110f, false, Offset(center.x - r2, center.y - r2),
            androidx.compose.ui.geometry.Size(r2 * 2, r2 * 2), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
    }
    val n = 96
    val r0 = inner + 18.dp.toPx()
    for (i in 0 until n) {
        val f = i.toFloat() / n
        val lv = levelAt(levels, f)
        val len = 3.dp.toPx() + lv * (maxLen - 22.dp.toPx()).coerceAtLeast(6f)
        glowLine(gradientAt(colors, f), polar(r0, f), polar(r0 + len, f), 2.2.dp.toPx())
    }
}

// طرح ۵: مدارهای چرخشی
private fun DrawScope.drawOrbits(levels: FloatArray, colors: List<Color>, artR: Float, maxLen: Float, t: Float, e: Float) {
    val bass = (0 until 6).map { levels[it] }.average().toFloat()
    val radii = listOf(artR + 10.dp.toPx(), artR + maxLen * 0.45f, artR + maxLen * 0.85f)
    val speeds = listOf(0.11f, -0.07f, 0.045f)
    radii.forEachIndexed { k, r ->
        val c = colors[k % colors.size]
        drawCircle(c.copy(alpha = 0.35f + bass * 0.3f), r + bass * 4.dp.toPx(), style = Stroke(1.2.dp.toPx()))
        repeat(2) { b ->
            val f = t * speeds[k] * (0.4f + e) + b * 0.5f + k * 0.17f
            val p = polar(r + bass * 4.dp.toPx(), f)
            val rad = 5.dp.toPx() + bass * 5.dp.toPx() + (if (b == 0) 2.dp.toPx() else 0f)
            drawCircle(c.copy(alpha = 0.25f), rad * 2.4f, p)
            drawCircle(Color.White.copy(alpha = 0.9f), rad * 0.55f, p)
            drawCircle(c, rad, p, style = Stroke(2.dp.toPx()))
        }
    }
}

// طرح ۶: اکولایزر شعاعی (بلوک‌های LED)
private fun DrawScope.drawRadialEq(levels: FloatArray, colors: List<Color>, artR: Float, maxLen: Float) {
    val n = 56
    val r0 = artR + 9.dp.toPx()
    val seg = 6.dp.toPx()
    val gap = 2.5.dp.toPx()
    val maxSeg = (maxLen / (seg + gap)).toInt().coerceAtLeast(2)
    for (i in 0 until n) {
        val f = i.toFloat() / n
        val count = 1 + (levelAt(levels, f) * (maxSeg - 1)).toInt()
        for (s in 0 until count) {
            val a = r0 + s * (seg + gap)
            val c = lerp(colors[0], colors[2], s / maxSeg.toFloat())
            glowLine(c, polar(a, f), polar(a + seg, f), 5.dp.toPx())
        }
    }
}

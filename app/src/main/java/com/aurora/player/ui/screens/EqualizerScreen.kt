@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.aurora.player.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aurora.player.AppContainer
import com.aurora.player.playback.EqPresets
import com.aurora.player.playback.EqState
import com.aurora.player.ui.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

val EqStyleNames = listOf("اسلایدر", "منحنی", "دستگیره‌ای")

private fun freqLabel(f: Int) = if (f >= 1000) "${if (f % 1000 == 0) "${f / 1000}" else "%.1f".format(f / 1000f)}k" else "$f"
private fun dbLabel(mb: Int) = (if (mb > 0) "+" else "") + "%.1f".format(mb / 100f)

@Composable
fun EqualizerScreen(c: AppContainer, nav: Nav) {
    val s by c.effects.state.collectAsStateWithLifecycle()
    val custom by c.effects.custom.collectAsStateWithLifecycle()
    val settings by c.settings.state.collectAsStateWithLifecycle()
    var saveDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        SimpleTopBar("اکولایزر و افکت‌ها", onBack = { nav.pop() }) {
            Switch(checked = s.enabled, onCheckedChange = { c.effects.setEnabled(it) }, modifier = Modifier.padding(end = 12.dp))
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (!s.available) {
                Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text("برای فعال شدن اکولایزر یک آهنگ پخش کنید. (اگر بعد از پخش هم این پیام ماند، گوشی شما اکولایزر سیستمی را پشتیبانی نمی‌کند.)",
                        Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }

            // انتخاب سبک اکولایزر
            Text("سبک نمایش", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EqStyleNames.forEachIndexed { i, n ->
                    FilterChip(selected = settings.eqStyle == i, onClick = { c.settings.update { it.copy(eqStyle = i) } }, label = { Text(n) })
                }
            }

            Card(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(Modifier.padding(16.dp).graphicsLayer { alpha = if (s.enabled) 1f else 0.45f }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("پیش‌تنظیم: ${s.presetName}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("${s.levels.size} باند", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (s.levels.isNotEmpty()) Ltr {
                        when (settings.eqStyle) {
                            1 -> CurveEq(s) { i, l -> c.effects.setBand(i, l) }
                            2 -> KnobEq(s) { i, l -> c.effects.setBand(i, l) }
                            else -> SliderEq(s) { i, l -> c.effects.setBand(i, l) }
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.GraphicEq, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // پیش‌تنظیم‌ها
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("پیش‌تنظیم‌ها", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                TextButton(onClick = { saveDialog = true }, enabled = s.available) {
                    Icon(Icons.Rounded.Save, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("ذخیرهٔ تنظیم فعلی")
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EqPresets.builtIn.forEach { p ->
                    FilterChip(selected = s.presetName == p.name, onClick = { c.effects.applyPreset(p) }, label = { Text(p.name) })
                }
                custom.forEach { p ->
                    InputChip(
                        selected = s.presetName == p.name,
                        onClick = { c.effects.applyPreset(p) },
                        label = { Text(p.name) },
                        trailingIcon = {
                            Icon(Icons.Rounded.Close, "حذف", Modifier.size(18.dp).pointerInput(p.name) {
                                detectTapGestures { c.effects.deleteCustom(p.name) }
                            })
                        },
                    )
                }
            }

            // افکت‌ها
            Text("افکت‌ها", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
            EffectSlider("تقویت بیس", Icons.Rounded.Speaker, s.bass, 1000, s.bassSupported || !s.available) { c.effects.setBass(it) }
            EffectSlider("فضای سه‌بعدی (Virtualizer)", Icons.Rounded.SurroundSound, s.virt, 1000, s.virtSupported || !s.available) { c.effects.setVirt(it) }
            EffectSlider("تقویت بلندی صدا", Icons.Rounded.GraphicEq, s.loud, 2000, s.loudSupported || !s.available) { c.effects.setLoud(it) }
            Text("نکته: افکت‌ها روی بلندگو و هدفون اعمال می‌شوند. افزایش زیاد بلندی ممکن است صدا را خش‌دار کند.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp))
            Spacer(Modifier.height(24.dp))
        }
    }
    if (saveDialog) TextInputDialog("نام پیش‌تنظیم", confirm = "ذخیره", onDismiss = { saveDialog = false }) { c.effects.saveCustom(it) }
}

@Composable
private fun EffectSlider(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, value: Int, max: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Text(title, Modifier.weight(1f))
            Text(if (enabled) "${value * 100 / max}٪" else "پشتیبانی نمی‌شود", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Ltr {
            Slider(value = value.toFloat(), onValueChange = { onChange(it.roundToInt()) }, valueRange = 0f..max.toFloat(), enabled = enabled)
        }
    }
}

/** اسلایدر عمودی */
private fun Modifier.verticalSlider() = this
    .graphicsLayer {
        rotationZ = 270f
        transformOrigin = TransformOrigin(0f, 0f)
    }
    .layout { measurable, constraints ->
        val placeable = measurable.measure(
            Constraints(
                minWidth = constraints.minHeight, maxWidth = constraints.maxHeight,
                minHeight = constraints.minWidth, maxHeight = constraints.maxWidth,
            )
        )
        layout(placeable.height, placeable.width) { placeable.place(-placeable.width, 0) }
    }

@Composable
private fun SliderEq(s: EqState, onBand: (Int, Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        s.levels.forEachIndexed { i, level ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(dbLabel(level), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Slider(
                    value = level.toFloat(),
                    onValueChange = { onBand(i, it.roundToInt()) },
                    valueRange = s.minLevel.toFloat()..s.maxLevel.toFloat(),
                    modifier = Modifier.verticalSlider().width(220.dp).height(44.dp),
                )
                Text(freqLabel(s.freqs.getOrElse(i) { 0 }), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun CurveEq(s: EqState, onBand: (Int, Int) -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val latest by rememberUpdatedState(s)
    val n = s.levels.size
    var selected by remember { mutableIntStateOf(-1) }
    fun xOf(i: Int, w: Float) = if (n <= 1) w / 2 else w * (0.06f + 0.88f * i / (n - 1))
    fun yOf(level: Int, h: Float, st: EqState) = h * (1f - (level - st.minLevel).toFloat() / (st.maxLevel - st.minLevel).coerceAtLeast(1))

    Column {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(240.dp)
                .pointerInput(n) {
                    fun handle(pos: Offset, pick: Boolean) {
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val st = latest
                        if (pick || selected < 0) selected = (0 until n).minByOrNull { abs(xOf(it, w) - pos.x) } ?: -1
                        if (selected >= 0) {
                            val frac = 1f - (pos.y / h).coerceIn(0f, 1f)
                            onBand(selected, (st.minLevel + frac * (st.maxLevel - st.minLevel)).roundToInt())
                        }
                    }
                    detectDragGestures(
                        onDragStart = { handle(it, true) },
                        onDragEnd = { selected = -1 },
                        onDragCancel = { selected = -1 },
                    ) { change, _ ->
                        change.consume()
                        handle(change.position, false)
                    }
                }
                .pointerInput(n) {
                    detectTapGestures { pos ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val st = latest
                        val idx = (0 until n).minByOrNull { abs(xOf(it, w) - pos.x) } ?: return@detectTapGestures
                        val frac = 1f - (pos.y / h).coerceIn(0f, 1f)
                        onBand(idx, (st.minLevel + frac * (st.maxLevel - st.minLevel)).roundToInt())
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            for (k in 0..4) {
                val y = h * k / 4f
                drawLine(if (k == 2) grid.copy(alpha = 0.25f) else grid, Offset(0f, y), Offset(w, y), 1.dp.toPx())
            }
            val st = latest
            val pts = st.levels.mapIndexed { i, l -> Offset(xOf(i, w), yOf(l, h, st)) }
            if (pts.isEmpty()) return@Canvas
            val path = Path().apply {
                moveTo(0f, pts.first().y)
                lineTo(pts.first().x, pts.first().y)
                for (i in 1 until pts.size) {
                    val p0 = pts[i - 1]
                    val p1 = pts[i]
                    val mx = (p0.x + p1.x) / 2
                    cubicTo(mx, p0.y, mx, p1.y, p1.x, p1.y)
                }
                lineTo(w, pts.last().y)
            }
            val fill = Path().apply {
                addPath(path)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(fill, Brush.verticalGradient(listOf(primary.copy(alpha = 0.4f), Color.Transparent)))
            drawPath(path, primary, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            pts.forEachIndexed { i, p ->
                drawCircle(if (i == selected) primary else surface, 9.dp.toPx(), p)
                drawCircle(primary, 9.dp.toPx(), p, style = Stroke(3.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val w = maxWidth
                s.freqs.forEachIndexed { i, f ->
                    val x = if (n <= 1) w / 2 else w * (0.06f + 0.88f * i / (n - 1))
                    Text(freqLabel(f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.offset(x = x - 14.dp).width(28.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
        if (selected >= 0 && selected < s.levels.size) {
            Text("${freqLabel(s.freqs[selected])}Hz : ${dbLabel(s.levels[selected])} dB", Modifier.fillMaxWidth().padding(top = 6.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun KnobEq(s: EqState, onBand: (Int, Int) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        s.levels.forEachIndexed { i, level ->
            Knob(level, s.minLevel, s.maxLevel, freqLabel(s.freqs.getOrElse(i) { 0 }), onChange = { onBand(i, it) })
        }
    }
    Text("برای چرخاندن هر دستگیره، انگشت را بالا یا پایین بکشید.", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun Knob(value: Int, min: Int, max: Int, label: String, onChange: (Int) -> Unit, knobSize: Dp = 76.dp) {
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val face = MaterialTheme.colorScheme.surfaceContainerHighest
    val range = (max - min).coerceAtLeast(1)
    val frac = (value - min).toFloat() / range
    var dragValue by remember { mutableFloatStateOf(value.toFloat()) }
    val latest by rememberUpdatedState(value)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(4.dp)) {
        Canvas(
            Modifier.size(knobSize).pointerInput(min, max) {
                detectVerticalDragGestures(onDragStart = { dragValue = latest.toFloat() }) { change, dy ->
                    change.consume()
                    dragValue = (dragValue - dy / 250f * range).coerceIn(min.toFloat(), max.toFloat())
                    onChange(dragValue.roundToInt())
                }
            }
        ) {
            val stroke = 6.dp.toPx()
            val arcSize = Size(size.width - stroke * 2, size.height - stroke * 2)
            val tl = Offset(stroke, stroke)
            drawArc(track, 135f, 270f, false, tl, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(primary, 135f, 270f * frac, false, tl, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            drawCircle(face, size.minDimension / 2 - stroke * 2.4f)
            val ang = Math.toRadians((135f + 270f * frac).toDouble())
            val r = size.minDimension / 2 - stroke * 3.6f
            val ctr = center
            drawLine(primary, ctr + Offset((r * 0.35f * cos(ang)).toFloat(), (r * 0.35f * sin(ang)).toFloat()),
                ctr + Offset((r * cos(ang)).toFloat(), (r * sin(ang)).toFloat()), 4.dp.toPx(), StrokeCap.Round)
        }
        Text(dbLabel(value), style = MaterialTheme.typography.labelSmall, color = primary)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}


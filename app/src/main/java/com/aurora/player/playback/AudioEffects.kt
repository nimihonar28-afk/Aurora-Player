package com.aurora.player.playback

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.media.audiofx.Visualizer
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** پیش‌تنظیم: بهره (dB) روی ۱۰ فرکانس مرجع. روی هر تعداد باند دستگاه نگاشت می‌شود. */
data class EqPreset(val name: String, val gains: List<Float>, val custom: Boolean = false)

data class EqState(
    val available: Boolean = false,
    val enabled: Boolean = true,
    val minLevel: Int = -1500,
    val maxLevel: Int = 1500,
    val freqs: List<Int> = emptyList(),   // Hz
    val levels: List<Int> = emptyList(),  // millibel
    val bass: Int = 0,                    // 0..1000
    val virt: Int = 0,                    // 0..1000
    val loud: Int = 0,                    // 0..2000 mB
    val bassSupported: Boolean = false,
    val virtSupported: Boolean = false,
    val loudSupported: Boolean = false,
    val presetName: String = "صاف",
)

object EqPresets {
    val REF = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

    private fun p(name: String, vararg g: Int) = EqPreset(name, g.map { it.toFloat() })

    val builtIn = listOf(
        p("صاف", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        p("پاپ", -1, 1, 3, 4, 3, 0, -1, -1, 1, 2),
        p("راک", 5, 4, 3, 1, -1, -1, 1, 3, 4, 5),
        p("جاز", 3, 2, 1, 2, -1, -1, 0, 1, 2, 3),
        p("کلاسیک", 4, 3, 2, 1, -1, -1, 0, 2, 3, 4),
        p("هیپ‌هاپ", 5, 5, 3, 1, -1, -1, 1, 0, 2, 3),
        p("الکترونیک", 4, 4, 1, 0, -2, 2, 1, 1, 4, 5),
        p("سنتی ایرانی", 2, 3, 2, 0, 1, 3, 4, 3, 2, 1),
        p("وکال", -2, -2, -1, 1, 4, 4, 3, 1, 0, -1),
        p("بیس قوی", 7, 6, 5, 3, 1, 0, 0, 0, 0, 0),
        p("زیر قوی", 0, 0, 0, 0, 0, 1, 3, 5, 6, 7),
        p("آکوستیک", 4, 4, 3, 1, 2, 2, 3, 3, 3, 2),
        p("بلندی", 6, 4, 0, 0, -2, 0, -1, -4, 4, 1),
        p("شب", -3, -2, 0, 1, 2, 2, 1, -1, -3, -4),
    )

    /** درون‌یابی لگاریتمی بین فرکانس‌ها. */
    fun interp(freqs: List<Int>, values: List<Float>, f: Int): Float {
        if (freqs.isEmpty() || values.isEmpty()) return 0f
        val xs = freqs.map { ln(it.coerceAtLeast(1).toDouble()) }
        val x = ln(f.coerceAtLeast(1).toDouble())
        if (x <= xs.first()) return values.first()
        if (x >= xs.last()) return values.last()
        for (i in 0 until xs.size - 1) {
            if (x >= xs[i] && x <= xs[i + 1]) {
                val t = ((x - xs[i]) / (xs[i + 1] - xs[i])).toFloat()
                return values[i] + (values[i + 1] - values[i]) * t
            }
        }
        return values.last()
    }
}

/** اکولایزر سیستمی + بیس + فضای سه‌بعدی + تقویت بلندی، متصل به جلسهٔ صوتی پلیر. */
class AudioEffects(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences("audio_effects", Context.MODE_PRIVATE)
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var virt: Virtualizer? = null
    private var loud: LoudnessEnhancer? = null
    private var session = 0

    // ---------- ویژوالایزر (طیف صدا برای حلقه‌های نئونی) ----------
    private var visualizer: Visualizer? = null
    private var vizWanted = false
    private val smooth = FloatArray(BANDS)
    private val _spectrum = MutableStateFlow(FloatArray(BANDS))
    /** ۶۴ باند بین ۰ و ۱ */
    val spectrum: StateFlow<FloatArray> = _spectrum.asStateFlow()
    private val _vizActive = MutableStateFlow(false)
    val vizActive: StateFlow<Boolean> = _vizActive.asStateFlow()

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** وقتی صفحهٔ پخش با طرح حلقه‌ای باز است true می‌شود. */
    fun setVisualizerWanted(on: Boolean) {
        vizWanted = on
        updateVisualizer()
    }

    fun refreshVisualizer() = updateVisualizer()

    private fun updateVisualizer() {
        if (vizWanted && session > 0 && hasMicPermission()) {
            if (visualizer == null) visualizer = createVisualizer(session)
            runCatching { visualizer?.setEnabled(true) }
        } else {
            runCatching { visualizer?.setEnabled(false) }
            runCatching { visualizer?.release() }
            visualizer = null
            smooth.fill(0f)
            _spectrum.value = FloatArray(BANDS)
        }
        _vizActive.value = visualizer != null
    }

    private fun createVisualizer(sessionId: Int): Visualizer? = runCatching {
        val v = Visualizer(sessionId)
        val range = Visualizer.getCaptureSizeRange()
        v.setCaptureSize(1024.coerceIn(range[0], range[1]))
        v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
            override fun onWaveFormDataCapture(vis: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}
            override fun onFftDataCapture(vis: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                if (fft != null) processFft(fft)
            }
        }, Visualizer.getMaxCaptureRate(), false, true)
        v
    }.getOrNull()

    private fun processFft(fft: ByteArray) {
        val bins = fft.size / 2
        if (bins < 4) return
        val out = FloatArray(BANDS)
        val maxBin = (bins * 0.7f).toInt().coerceAtLeast(BANDS + 1)
        for (b in 0 until BANDS) {
            // تقسیم لگاریتمی: باندهای بم جزئی‌تر
            val lo = (1 + (maxBin - 1) * (b.toFloat() / BANDS).pow(2f)).toInt().coerceIn(1, bins - 1)
            val hi = (1 + (maxBin - 1) * ((b + 1f) / BANDS).pow(2f)).toInt().coerceIn(lo + 1, bins)
            var peak = 0f
            for (k in lo until hi) {
                val re = fft[2 * k].toFloat()
                val im = fft[2 * k + 1].toFloat()
                val m = hypot(re, im)
                if (m > peak) peak = m
            }
            val v = (log10(1f + peak) / 2.1f).coerceIn(0f, 1f)
            smooth[b] = if (v > smooth[b]) smooth[b] * 0.4f + v * 0.6f else smooth[b] * 0.82f + v * 0.18f
            out[b] = smooth[b]
        }
        _spectrum.value = out
    }

    private val _state = MutableStateFlow(
        EqState(
            enabled = prefs.getBoolean("enabled", true),
            bass = prefs.getInt("bass", 0),
            virt = prefs.getInt("virt", 0),
            loud = prefs.getInt("loud", 0),
            presetName = prefs.getString("preset", "صاف") ?: "صاف",
        )
    )
    val state: StateFlow<EqState> = _state.asStateFlow()

    private val _custom = MutableStateFlow(loadCustom())
    val custom: StateFlow<List<EqPreset>> = _custom.asStateFlow()

    fun attach(sessionId: Int) {
        if (sessionId <= 0) return
        if (sessionId == session && eq != null) return
        releaseEffects()
        session = sessionId
        eq = runCatching { Equalizer(0, sessionId) }.getOrNull()
        bass = runCatching { BassBoost(0, sessionId) }.getOrNull()
        virt = runCatching { Virtualizer(0, sessionId) }.getOrNull()
        loud = runCatching { LoudnessEnhancer(sessionId) }.getOrNull()

        updateVisualizer()
        val e = eq
        val s = _state.value
        if (e == null) {
            _state.value = s.copy(available = false)
            return
        }
        val n = e.numberOfBands.toInt()
        val range = e.bandLevelRange
        val minL = range[0].toInt()
        val maxL = range[1].toInt()
        val freqs = (0 until n).map { e.getCenterFreq(it.toShort()) / 1000 }
        val saved = prefs.getString("levels", null)?.split(',')?.mapNotNull { it.trim().toIntOrNull() }
        val levels = if (saved != null && saved.size == n) saved else {
            val preset = (EqPresets.builtIn + _custom.value).firstOrNull { it.name == s.presetName }
            freqs.map { f ->
                preset?.let { (EqPresets.interp(EqPresets.REF, it.gains, f) * 100).roundToInt().coerceIn(minL, maxL) } ?: 0
            }
        }
        _state.value = s.copy(
            available = true, minLevel = minL, maxLevel = maxL, freqs = freqs, levels = levels,
            bassSupported = runCatching { bass?.strengthSupported == true }.getOrDefault(false),
            virtSupported = runCatching { virt?.strengthSupported == true }.getOrDefault(false),
            loudSupported = loud != null,
        )
        applyAll()
    }

    fun setEnabled(on: Boolean) = update { it.copy(enabled = on) }

    fun setBand(index: Int, level: Int) = update { s ->
        val l = s.levels.toMutableList()
        if (index in l.indices) l[index] = level.coerceIn(s.minLevel, s.maxLevel)
        s.copy(levels = l, presetName = "دستی")
    }

    fun setBass(v: Int) = update { it.copy(bass = v.coerceIn(0, 1000)) }
    fun setVirt(v: Int) = update { it.copy(virt = v.coerceIn(0, 1000)) }
    fun setLoud(v: Int) = update { it.copy(loud = v.coerceIn(0, 2000)) }

    /** روشن/خاموش سریع از دکمه‌های صفحهٔ پخش */
    fun quickToggle(which: Int) = update { s ->
        when (which) {
            0 -> s.copy(enabled = true, bass = if (s.bass > 0) 0 else 650)
            1 -> s.copy(enabled = true, virt = if (s.virt > 0) 0 else 650)
            else -> s.copy(enabled = true, loud = if (s.loud > 0) 0 else 700)
        }
    }

    fun applyPreset(p: EqPreset) = update { s ->
        s.copy(
            levels = s.freqs.map { f ->
                (EqPresets.interp(EqPresets.REF, p.gains, f) * 100).roundToInt().coerceIn(s.minLevel, s.maxLevel)
            },
            presetName = p.name,
        )
    }

    fun saveCustom(name: String) {
        val s = _state.value
        if (s.freqs.isEmpty() || name.isBlank()) return
        val gains = EqPresets.REF.map { f -> EqPresets.interp(s.freqs, s.levels.map { it / 100f }, f) }
        _custom.value = _custom.value.filter { it.name != name } + EqPreset(name.trim(), gains, custom = true)
        persistCustom()
        update { it.copy(presetName = name.trim()) }
    }

    fun deleteCustom(name: String) {
        _custom.value = _custom.value.filter { it.name != name }
        persistCustom()
    }

    private fun update(block: (EqState) -> EqState) {
        _state.value = block(_state.value)
        persist()
        applyAll()
    }

    private fun applyAll() {
        val s = _state.value
        runCatching {
            eq?.let { e ->
                s.levels.forEachIndexed { i, l -> e.setBandLevel(i.toShort(), l.coerceIn(s.minLevel, s.maxLevel).toShort()) }
                e.setEnabled(s.enabled)
            }
        }
        runCatching {
            bass?.let { b ->
                if (b.strengthSupported) b.setStrength(s.bass.toShort())
                b.setEnabled(s.enabled && s.bass > 0)
            }
        }
        runCatching {
            virt?.let { v ->
                if (v.strengthSupported) v.setStrength(s.virt.toShort())
                v.setEnabled(s.enabled && s.virt > 0)
            }
        }
        runCatching {
            loud?.let { l ->
                l.setTargetGain(s.loud)
                l.setEnabled(s.enabled && s.loud > 0)
            }
        }
    }

    private fun persist() {
        val s = _state.value
        val ed = prefs.edit()
        ed.putBoolean("enabled", s.enabled)
        ed.putInt("bass", s.bass)
        ed.putInt("virt", s.virt)
        ed.putInt("loud", s.loud)
        ed.putString("preset", s.presetName)
        if (s.levels.isNotEmpty()) ed.putString("levels", s.levels.joinToString(","))
        ed.apply()
    }

    private fun loadCustom(): List<EqPreset> = runCatching {
        val arr = JSONArray(prefs.getString("custom", "[]"))
        parseCustom(arr)
    }.getOrDefault(emptyList())

    private fun parseCustom(arr: JSONArray): List<EqPreset> = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val g = o.getJSONArray("gains")
        EqPreset(o.getString("name"), (0 until g.length()).map { g.getDouble(it).toFloat() }, custom = true)
    }

    fun exportCustom(): JSONArray = JSONArray().apply {
        _custom.value.forEach { p ->
            put(JSONObject().put("name", p.name).put("gains", JSONArray(p.gains.map { it.toDouble() })))
        }
    }

    fun importCustom(arr: JSONArray) {
        val imported = runCatching { parseCustom(arr) }.getOrDefault(emptyList())
        _custom.value = (_custom.value.filter { c -> imported.none { it.name == c.name } } + imported)
        persistCustom()
    }

    private fun persistCustom() {
        prefs.edit().putString("custom", exportCustom().toString()).apply()
    }

    private fun releaseEffects() {
        runCatching { eq?.release() }
        runCatching { bass?.release() }
        runCatching { virt?.release() }
        runCatching { loud?.release() }
        runCatching { visualizer?.release() }
        eq = null; bass = null; virt = null; loud = null; visualizer = null
    }

    fun release() {
        releaseEffects()
        _vizActive.value = false
        session = 0
        _state.value = _state.value.copy(available = false)
    }
}

const val BANDS = 64

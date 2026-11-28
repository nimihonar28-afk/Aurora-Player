package com.aurora.player.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Settings(
    val themeMode: Int = 2,        // 0 سیستم، 1 روشن، 2 تیره، 3 مشکی AMOLED
    val palette: Int = 0,          // ایندکس تم رنگی
    val dynamicColor: Boolean = false,
    val artColor: Boolean = false,  // رنگ از کاور آهنگ
    val playerDesign: Int = 6,     // طرح صفحهٔ پخش (۶ تا ۱۱ = حلقه‌های نئونی)
    val seekStyle: Int = 1,        // سبک نوار پیشرفت
    val eqStyle: Int = 0,          // سبک اکولایزر
    val lyricsSize: Int = 22,
    val minDurationSec: Int = 30,
    val sortMode: Int = 0,
    val skipSilence: Boolean = false,
    val lyricsCard: Boolean = true, // کارت متن آهنگ زیر کنترل‌ها
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<Settings> = _state.asStateFlow()

    private fun load(): Settings {
        val d = Settings()
        return Settings(
            themeMode = prefs.getInt("themeMode", d.themeMode),
            palette = prefs.getInt("palette", d.palette),
            dynamicColor = prefs.getBoolean("dynamicColor", d.dynamicColor),
            artColor = prefs.getBoolean("artColor", d.artColor),
            playerDesign = prefs.getInt("playerDesign", d.playerDesign),
            seekStyle = prefs.getInt("seekStyle", d.seekStyle),
            eqStyle = prefs.getInt("eqStyle", d.eqStyle),
            lyricsSize = prefs.getInt("lyricsSize", d.lyricsSize),
            minDurationSec = prefs.getInt("minDurationSec", d.minDurationSec),
            sortMode = prefs.getInt("sortMode", d.sortMode),
            skipSilence = prefs.getBoolean("skipSilence", d.skipSilence),
            lyricsCard = prefs.getBoolean("lyricsCard", d.lyricsCard),
        )
    }

    fun update(block: (Settings) -> Settings) {
        val s = block(_state.value)
        _state.value = s
        prefs.edit()
            .putInt("themeMode", s.themeMode)
            .putInt("palette", s.palette)
            .putBoolean("dynamicColor", s.dynamicColor)
            .putBoolean("artColor", s.artColor)
            .putInt("playerDesign", s.playerDesign)
            .putInt("seekStyle", s.seekStyle)
            .putInt("eqStyle", s.eqStyle)
            .putInt("lyricsSize", s.lyricsSize)
            .putInt("minDurationSec", s.minDurationSec)
            .putInt("sortMode", s.sortMode)
            .putBoolean("skipSilence", s.skipSilence)
            .putBoolean("lyricsCard", s.lyricsCard)
            .apply()
    }
}

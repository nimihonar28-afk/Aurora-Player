@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.aurora.player.ui.screens

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aurora.player.AppContainer
import com.aurora.player.ui.*
import com.aurora.player.ui.theme.Palettes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.roundToInt

private val ThemeModes = listOf("سیستم", "روشن", "تیره", "مشکی AMOLED")
private val SeekStyles = listOf("ساده", "موجی", "نقطه‌ای", "ضخیم")
private val DesignIcons: List<ImageVector> = listOf(
    Icons.Rounded.Image, Icons.Rounded.BlurOn, Icons.Rounded.Album,
    Icons.Rounded.CropFree, Icons.Rounded.Layers, Icons.Rounded.TextFields,
    Icons.Rounded.GraphicEq, Icons.Rounded.Grain, Icons.Rounded.Waves,
    Icons.Rounded.DonutLarge, Icons.Rounded.TrackChanges, Icons.Rounded.Equalizer,
)

object Backup {
    fun export(c: AppContainer): String = JSONObject()
        .put("app", "AuroraPlayer").put("version", 1)
        .put("library", c.library.exportJson())
        .put("eqPresets", c.effects.exportCustom())
        .put("lyrics", c.lyrics.exportAll())
        .toString(2)

    fun import(c: AppContainer, text: String): Boolean = runCatching {
        val o = JSONObject(text)
        o.optJSONObject("library")?.let { c.library.importJson(it) }
        o.optJSONArray("eqPresets")?.let { c.effects.importCustom(it) }
        o.optJSONObject("lyrics")?.let { c.lyrics.importAll(it) }
        true
    }.getOrDefault(false)
}

@Composable
fun SettingsScreen(c: AppContainer, nav: Nav) {
    val s by c.settings.state.collectAsStateWithLifecycle()
    val scanning by c.repo.scanning.collectAsStateWithLifecycle()
    val songs by c.repo.songs.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(Backup.export(c).toByteArray()) } != null }.getOrDefault(false)
            }
            Toast.makeText(ctx, if (ok) "پشتیبان ذخیره شد" else "ذخیره ناموفق بود", Toast.LENGTH_SHORT).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val t = runCatching { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
                t != null && Backup.import(c, t)
            }
            Toast.makeText(ctx, if (ok) "بازیابی انجام شد" else "فایل پشتیبان معتبر نیست", Toast.LENGTH_SHORT).show()
        }
    }

    Column(Modifier.fillMaxSize()) {
        SimpleTopBar("تنظیمات", onBack = { nav.pop() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {

            SectionLabel("ظاهر")
            SettingCard {
                Text("حالت نمایش", fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeModes.forEachIndexed { i, n ->
                        FilterChip(selected = s.themeMode == i, onClick = { c.settings.update { it.copy(themeMode = i) } }, label = { Text(n) })
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("تم رنگی", fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(Palettes) { i, p ->
                        val sel = s.palette == i && !s.dynamicColor
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable { c.settings.update { it.copy(palette = i, dynamicColor = false) } }) {
                            Box(
                                Modifier.size(48.dp).clip(CircleShape).background(p.seed)
                                    .border(if (sel) 3.dp else 0.dp, MaterialTheme.colorScheme.onBackground, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { if (sel) Icon(Icons.Rounded.Check, null, tint = Color.White) }
                            Text(p.name, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                SwitchRow("رنگ از کاور آهنگ در حال پخش", "رنگ‌های برنامه با هر آهنگ عوض می‌شود", s.artColor) { v ->
                    c.settings.update { it.copy(artColor = v) }
                }
                if (Build.VERSION.SDK_INT >= 31) {
                    SwitchRow("رنگ پویای سیستم (Material You)", "هماهنگ با والپیپر گوشی", s.dynamicColor) { v ->
                        c.settings.update { it.copy(dynamicColor = v) }
                    }
                }
            }

            SectionLabel("طرح صفحهٔ پخش")
            SettingCard {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PlayerDesignNames.forEachIndexed { i, n ->
                        val sel = s.playerDesign == i
                        OutlinedCard(
                            onClick = { c.settings.update { it.copy(playerDesign = i) } },
                            border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            colors = CardDefaults.outlinedCardColors(containerColor = if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface),
                            modifier = Modifier.width(100.dp),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(DesignIcons.getOrElse(i) { Icons.Rounded.Image }, null, Modifier.size(32.dp))
                                Spacer(Modifier.height(6.dp))
                                Text(n, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("سبک نوار پیشرفت", fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SeekStyles.forEachIndexed { i, n ->
                        FilterChip(selected = s.seekStyle == i, onClick = { c.settings.update { it.copy(seekStyle = i) } }, label = { Text(n) })
                    }
                }
                AuroraSeekBar(42_000, 100_000, s.seekStyle, true, onSeek = {}, modifier = Modifier.padding(top = 8.dp))
            }

            SectionLabel("متن آهنگ")
            SettingCard {
                Text("اندازهٔ متن: ${s.lyricsSize}", fontWeight = FontWeight.Medium)
                Ltr {
                    Slider(value = s.lyricsSize.toFloat(), onValueChange = { v -> c.settings.update { it.copy(lyricsSize = v.roundToInt()) } },
                        valueRange = 14f..36f)
                }
                SwitchRow("کارت متن زیر کنترل‌ها", "در طرح‌های حلقه‌ای، خط فعلی آهنگ زیر دکمه‌ها نمایش داده می‌شود", s.lyricsCard) { v ->
                    c.settings.update { it.copy(lyricsCard = v) }
                }
                Text("نمونهٔ متن آهنگ", fontSize = s.lyricsSize.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }

            SectionLabel("پخش و کتابخانه")
            SettingCard {
                SwitchRow("رد کردن سکوت", "بخش‌های بی‌صدای آهنگ پخش نمی‌شود", s.skipSilence) { v ->
                    c.settings.update { it.copy(skipSilence = v) }
                }
                Text("نادیده گرفتن فایل‌های کوتاه‌تر از ${s.minDurationSec} ثانیه", fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 8.dp))
                Ltr {
                    Slider(value = s.minDurationSec.toFloat(), onValueChange = { v -> c.settings.update { it.copy(minDurationSec = v.roundToInt()) } },
                        valueRange = 0f..120f, steps = 23)
                }
                Button(
                    onClick = { scope.launch { c.repo.scan(s.minDurationSec * 1000L) } },
                    enabled = !scanning, modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Refresh, null); Spacer(Modifier.width(8.dp))
                    Text(if (scanning) "در حال اسکن…" else "اسکن دوباره (${songs.size} آهنگ)")
                }
            }

            SectionLabel("داده‌ها")
            SettingCard {
                ActionRow(Icons.Rounded.BarChart, "آمار شنیدن", "پرپخش‌ترین آهنگ‌ها و هنرمندان") { nav.push(Screen.Stats) }
                ActionRow(Icons.Rounded.Backup, "تهیهٔ پشتیبان", "لیست‌ها، علاقه‌مندی‌ها، آمار، متن‌ها و پیش‌تنظیم‌ها در یک فایل") {
                    exportLauncher.launch("aurora-backup.json")
                }
                ActionRow(Icons.Rounded.Restore, "بازیابی از پشتیبان", "انتخاب فایل JSON") {
                    importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
            }

            SectionLabel("درباره")
            SettingCard {
                Text("Aurora Player — نسخهٔ ۱٫۰", fontWeight = FontWeight.Bold)
                Text("کاملاً آفلاین: بدون اینترنت، بدون تبلیغ، بدون ارسال اطلاعات. همهٔ داده‌ها فقط روی همین گوشی ذخیره می‌شوند.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SettingCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) { Column(Modifier.padding(16.dp), content = content) }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun StatsScreen(c: AppContainer, nav: Nav) {
    val lib by c.library.state.collectAsStateWithLifecycle()
    val byId by c.repo.byId.collectAsStateWithLifecycle()
    val ui by c.player.ui.collectAsStateWithLifecycle()
    val top = remember(lib, byId) {
        lib.playCounts.entries.sortedByDescending { it.value }.mapNotNull { e -> byId[e.key]?.let { it to e.value } }.take(25)
    }
    val totalPlays = lib.playCounts.values.sum()
    val totalMs = lib.playCounts.entries.sumOf { (id, n) -> (byId[id]?.duration ?: 0L) * n }
    val topArtists = remember(lib, byId) {
        lib.playCounts.entries.mapNotNull { e -> byId[e.key]?.let { it.artist to e.value } }
            .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
            .entries.sortedByDescending { it.value }.take(5)
    }
    Column(Modifier.fillMaxSize()) {
        SimpleTopBar("آمار شنیدن", onBack = { nav.pop() })
        if (totalPlays == 0) {
            EmptyState(Icons.Rounded.BarChart, "هنوز آماری نیست", "بعد از گوش دادن به چند آهنگ اینجا را ببینید.")
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile("تعداد پخش", "$totalPlays", Modifier.weight(1f))
                    StatTile("زمان شنیدن (تقریبی)", "${totalMs / 3_600_000} ساعت و ${(totalMs % 3_600_000) / 60_000} دقیقه", Modifier.weight(1f))
                }
            }
            item { SectionLabel("هنرمندان برتر") }
            itemsIndexed(topArtists) { i, e ->
                ListItem(
                    headlineContent = { Text(e.key) },
                    leadingContent = { Text("${i + 1}", fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary) },
                    trailingContent = { Text("${e.value} پخش") },
                )
            }
            item { SectionLabel("آهنگ‌های برتر") }
            val maxCount = top.firstOrNull()?.second ?: 1
            itemsIndexed(top) { i, (song, n) ->
                Column(Modifier.fillMaxWidth()) {
                    SongRow(c, nav, song, song.id == ui.songId, onClick = { c.player.play(top.map { it.first }, i) })
                    LinearProgressIndicator(
                        progress = { n.toFloat() / maxCount },
                        modifier = Modifier.fillMaxWidth().padding(start = 82.dp, end = 20.dp).height(4.dp),
                        drawStopIndicator = {},
                    )
                    Text("$n بار", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 82.dp, top = 2.dp, bottom = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun StatTile(title: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

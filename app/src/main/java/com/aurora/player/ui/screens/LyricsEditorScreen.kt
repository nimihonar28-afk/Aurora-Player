@file:OptIn(ExperimentalMaterial3Api::class)

package com.aurora.player.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aurora.player.AppContainer
import com.aurora.player.data.LrcParser
import com.aurora.player.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class EditLine(time: Long?, text: String) {
    var time by mutableStateOf(time)
    var text by mutableStateOf(text)
}

/**
 * ویرایشگر متن آهنگ با ابزار همگام‌سازی:
 * متن را وارد کنید، آهنگ را پخش کنید و در شروع هر خط دکمهٔ «ثبت زمان» را بزنید.
 */
@Composable
fun LyricsEditorScreen(c: AppContainer, nav: Nav, songId: Long) {
    val byId by c.repo.byId.collectAsStateWithLifecycle()
    val ui by c.player.ui.collectAsStateWithLifecycle()
    val pos by c.player.position.collectAsStateWithLifecycle()
    val song = byId[songId]
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val lines = remember { mutableStateListOf<EditLine>() }
    var loaded by remember { mutableStateOf(false) }
    var mode by remember { mutableIntStateOf(0) } // 0 متن، 1 همگام‌سازی
    var text by remember { mutableStateOf("") }
    var cursor by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    fun setFromRaw(raw: String) {
        val ly = LrcParser.parse(raw)
        lines.clear()
        ly.lines.forEach { lines.add(EditLine(if (ly.synced) it.time else null, it.text)) }
        text = ly.lines.joinToString("\n") { it.text }
        cursor = lines.indexOfFirst { it.time == null }.coerceAtLeast(0)
    }

    LaunchedEffect(song?.id) {
        if (song == null || loaded) return@LaunchedEffect
        val raw = withContext(Dispatchers.IO) { c.lyrics.loadRaw(song) }
        if (raw != null) setFromRaw(raw)
        loaded = true
    }

    fun linesFromText() {
        val newTexts = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val old = lines.toList()
        lines.clear()
        newTexts.forEachIndexed { i, t -> lines.add(EditLine(old.getOrNull(i)?.time, t)) }
        cursor = lines.indexOfFirst { it.time == null }.let { if (it < 0) 0 else it }
    }

    fun save() {
        if (song == null) return
        if (mode == 0) linesFromText()
        if (lines.isEmpty()) {
            c.lyrics.delete(song.id)
        } else {
            val out = if (lines.any { it.time != null }) {
                var last = 0L
                lines.joinToString("\n") { l ->
                    val t = l.time ?: last
                    last = t
                    LrcParser.formatTime(t) + l.text
                }
            } else lines.joinToString("\n") { it.text }
            c.lyrics.save(song.id, out)
        }
        Toast.makeText(ctx, "متن آهنگ ذخیره شد", Toast.LENGTH_SHORT).show()
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val t = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            }
            if (t.isNullOrBlank()) Toast.makeText(ctx, "خواندن فایل ممکن نشد", Toast.LENGTH_SHORT).show()
            else { setFromRaw(t); Toast.makeText(ctx, "فایل وارد شد؛ برای ماندگاری ذخیره کنید", Toast.LENGTH_SHORT).show() }
        }
    }

    LaunchedEffect(cursor, mode) {
        if (mode == 1 && lines.isNotEmpty()) listState.animateScrollToItem((cursor - 2).coerceAtLeast(0))
    }

    Column(Modifier.fillMaxSize()) {
        SimpleTopBar("متن آهنگ", onBack = { nav.pop() }) {
            IconButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) { Icon(Icons.Rounded.FolderOpen, "وارد کردن فایل LRC") }
            IconButton(onClick = {
                song?.let { c.lyrics.delete(it.id) }
                lines.clear(); text = ""; cursor = 0
                Toast.makeText(ctx, "متن حذف شد", Toast.LENGTH_SHORT).show()
            }) { Icon(Icons.Rounded.Delete, "حذف متن") }
            IconButton(onClick = { save() }) { Icon(Icons.Rounded.Check, "ذخیره") }
        }
        if (song == null) {
            EmptyState(Icons.Rounded.MusicOff, "آهنگ پیدا نشد")
            return@Column
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(song.artKey, Modifier.size(48.dp), RoundedCornerShape(12.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TabRow(selectedTabIndex = mode, containerColor = Color.Transparent, modifier = Modifier.padding(top = 8.dp)) {
            Tab(selected = mode == 0, onClick = {
                if (mode == 1) text = lines.joinToString("\n") { it.text }
                mode = 0
            }, text = { Text("۱. متن") })
            Tab(selected = mode == 1, onClick = {
                if (mode == 0) linesFromText()
                mode = 1
            }, text = { Text("۲. همگام‌سازی با خواننده") })
        }

        if (mode == 0) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    placeholder = { Text("متن آهنگ را اینجا بنویسید یا بچسبانید. هر سطر = یک خط از آواز.") },
                    shape = RoundedCornerShape(16.dp),
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { linesFromText(); mode = 1 }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Timer, null); Spacer(Modifier.width(8.dp)); Text("شروع همگام‌سازی")
                }
            }
        } else {
            val isThisSong = ui.songId == song.id
            Column(Modifier.fillMaxSize()) {
                if (!isThisSong) {
                    Card(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("برای همگام‌سازی، همین آهنگ باید در حال پخش باشد.", Modifier.weight(1f))
                            Button(onClick = { c.player.play(listOf(song), 0) }) { Text("پخش") }
                        }
                    }
                } else {
                    Ltr {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { c.player.seekTo(pos - 3000) }) { Icon(Icons.Rounded.Replay, "۳ ثانیه عقب") }
                            FilledIconButton(onClick = { c.player.toggle() }) {
                                Icon(if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "پخش")
                            }
                            Text(formatTime(pos) + "." + ((pos % 1000) / 100), fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 8.dp))
                            Box(Modifier.weight(1f)) {
                                AuroraSeekBar(pos, if (ui.duration > 0) ui.duration else song.duration, 0, ui.isPlaying, onSeek = { c.player.seekTo(it) })
                            }
                        }
                    }
                }
                LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()) {
                    itemsIndexed(lines) { i, l ->
                        val sel = i == cursor
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (sel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .clickable { cursor = i }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                l.time?.let { LrcParser.formatTime(it).trim('[', ']') } ?: "--:--.--",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (l.time != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable(enabled = l.time != null && isThisSong) { l.time?.let { c.player.seekTo(it) } }
                                    .padding(4.dp),
                            )
                            Text(l.text, Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                            IconButton(onClick = { l.time = ((l.time ?: 0L) - 100).coerceAtLeast(0) }, enabled = l.time != null,
                                modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Remove, "۰٫۱ ثانیه زودتر", Modifier.size(18.dp)) }
                            IconButton(onClick = { l.time = (l.time ?: 0L) + 100 }, enabled = l.time != null,
                                modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Add, "۰٫۱ ثانیه دیرتر", Modifier.size(18.dp)) }
                        }
                    }
                }
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Button(
                            onClick = {
                                if (cursor in lines.indices) {
                                    lines[cursor].time = pos
                                    if (cursor < lines.lastIndex) cursor++
                                }
                            },
                            enabled = isThisSong && lines.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().height(64.dp),
                            shape = RoundedCornerShape(20.dp),
                        ) {
                            Icon(Icons.Rounded.TouchApp, null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (lines.isEmpty()) "ابتدا متن را وارد کنید" else "ثبت زمان برای خط ${cursor + 1} از ${lines.size}",
                                style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistChip(onClick = { lines.forEach { l -> l.time = l.time?.let { (it - 500).coerceAtLeast(0) } } },
                                label = { Text("همه ۰٫۵ث زودتر") })
                            AssistChip(onClick = { lines.forEach { l -> l.time = l.time?.let { it + 500 } } },
                                label = { Text("همه ۰٫۵ث دیرتر") })
                            AssistChip(onClick = { lines.forEach { it.time = null }; cursor = 0 }, label = { Text("پاک کردن زمان‌ها") })
                        }
                    }
                }
            }
        }
    }
}

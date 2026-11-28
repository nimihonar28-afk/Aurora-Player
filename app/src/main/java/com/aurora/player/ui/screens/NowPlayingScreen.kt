@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)

package com.aurora.player.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.aurora.player.AppContainer
import com.aurora.player.data.AlbumArtKey
import com.aurora.player.data.LrcParser
import com.aurora.player.data.Lyrics
import com.aurora.player.playback.EqState
import com.aurora.player.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

val PlayerDesignNames = listOf("کلاسیک", "پس‌زمینهٔ محو", "گرامافون", "مینیمال", "شیشه‌ای", "اول متن آهنگ") + RingStyleNames

@Composable
fun NowPlayingScreen(c: AppContainer, nav: Nav, onClose: () -> Unit) {
    val ui by c.player.ui.collectAsStateWithLifecycle()
    val settings by c.settings.state.collectAsStateWithLifecycle()
    val byId by c.repo.byId.collectAsStateWithLifecycle()
    val lib by c.library.state.collectAsStateWithLifecycle()
    val pos by c.player.position.collectAsStateWithLifecycle()
    val sleepAt by c.player.sleepAt.collectAsStateWithLifecycle()
    val lyricsVersion by c.lyrics.version.collectAsStateWithLifecycle()
    val song = ui.songId?.let { byId[it] } ?: return

    val lyrics by produceState<Lyrics?>(null, song.id, lyricsVersion) {
        value = withContext(Dispatchers.IO) { c.lyrics.loadRaw(song)?.let { LrcParser.parse(it) } }
    }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showAddPl by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var dragY by remember { mutableFloatStateOf(0f) }

    val design = settings.playerDesign
    val duration = if (ui.duration > 0) ui.duration else song.duration
    val fav = song.id in lib.favorites
    val lyricsMode = design == 5 || showLyrics
    val ring = design >= 6
    val eqState by c.effects.state.collectAsStateWithLifecycle()
    val vizActive by c.effects.vizActive.collectAsStateWithLifecycle()
    var vizHintClosed by rememberSaveable { mutableStateOf(false) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        c.effects.refreshVisualizer()
    }
    DisposableEffect(ring) {
        c.effects.setVisualizerWanted(ring)
        onDispose { c.effects.setVisualizerWanted(false) }
    }
    val openEditor = { onClose(); nav.push(Screen.LyricsEditor(song.id)) }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { if (dragY > 260f) onClose(); dragY = 0f },
                    onDragCancel = { dragY = 0f },
                ) { _, d -> dragY = (dragY + d).coerceAtLeast(0f) }
            }
            .graphicsLayer { translationY = dragY }
            .background(MaterialTheme.colorScheme.background)
    ) {
        PlayerBackground(design, song.artKey)

        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 22.dp)) {
            // سربرگ
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "بستن", Modifier.size(32.dp)) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("در حال پخش", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(song.album, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (ring) {
                    IconButton(onClick = { c.library.toggleFavorite(song.id) }) {
                        Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "علاقه‌مندی",
                            tint = if (fav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = { showLyrics = !showLyrics }) {
                        Icon(Icons.Rounded.TextFields, "متن آهنگ",
                            tint = if (showLyrics) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "گزینه‌ها") }
                    DropdownMenu(menu, { menu = false }) {
                        if (ring) {
                            DropdownMenuItem(text = { Text("صف پخش") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                                onClick = { showQueue = true; menu = false })
                            DropdownMenuItem(text = { Text(if (sleepAt != null) "تایمر خواب (فعال)" else "تایمر خواب") },
                                leadingIcon = { Icon(Icons.Rounded.Bedtime, null) }, onClick = { showSleep = true; menu = false })
                            DropdownMenuItem(text = { Text("سرعت پخش (×${ui.speed})") }, leadingIcon = { Icon(Icons.Rounded.Speed, null) },
                                onClick = { showSpeed = true; menu = false })
                            if (!vizActive) {
                                DropdownMenuItem(text = { Text("ویژوالایزر واقعی (واکنش به صدا)") },
                                    leadingIcon = { Icon(Icons.Rounded.GraphicEq, null) },
                                    onClick = { menu = false; micLauncher.launch(android.Manifest.permission.RECORD_AUDIO) })
                            }
                        }
                        DropdownMenuItem(text = { Text("افزودن به لیست پخش") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                            onClick = { showAddPl = true; menu = false })
                        DropdownMenuItem(text = { Text("ویرایش و همگام‌سازی متن") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            onClick = { menu = false; openEditor() })
                        DropdownMenuItem(text = { Text("اکولایزر") }, leadingIcon = { Icon(Icons.Rounded.Equalizer, null) },
                            onClick = { menu = false; onClose(); nav.push(Screen.Equalizer) })
                        DropdownMenuItem(text = { Text("تغییر طرح صفحهٔ پخش") }, leadingIcon = { Icon(Icons.Rounded.Palette, null) },
                            onClick = { c.settings.update { it.copy(playerDesign = (it.playerDesign + 1) % PlayerDesignNames.size) }; menu = false })
                    }
                }
            }

            // بخش اصلی بر اساس طرح
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (lyricsMode) {
                    LyricsView(lyrics, c.player.position, settings.lyricsSize, onSeek = { c.player.seekTo(it) }, onEdit = openEditor)
                } else if (ring) {
                    VisualizerRing(
                        style = design - 6,
                        artKey = song.artKey,
                        playing = ui.isPlaying,
                        spectrumFlow = c.effects.spectrum,
                        realSpectrum = vizActive,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (!vizActive && !vizHintClosed) {
                        InputChip(
                            selected = false,
                            onClick = { micLauncher.launch(android.Manifest.permission.RECORD_AUDIO) },
                            label = { Text("واکنش حلقه به صدای آهنگ", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = { Icon(Icons.Rounded.GraphicEq, null, Modifier.size(16.dp)) },
                            trailingIcon = {
                                Icon(Icons.Rounded.Close, "بستن", Modifier.size(16.dp).clickable { vizHintClosed = true })
                            },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                } else {
                    Artwork(design, song.artKey, ui.isPlaying)
                }
            }

            // عنوان و علاقه‌مندی
            if (ring) {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(song.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1,
                        modifier = Modifier.basicMarquee())
                    Text(song.artist, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                    Text(song.album, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            } else Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (design == 5) {
                    AlbumArt(song.artKey, Modifier.size(52.dp), RoundedCornerShape(14.dp))
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        song.title,
                        style = if (design == 3) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                        fontWeight = if (design == 3) FontWeight.Black else FontWeight.Bold,
                        maxLines = 1, modifier = Modifier.basicMarquee(),
                    )
                    Text(song.artist, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { c.library.toggleFavorite(song.id) }) {
                    Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "علاقه‌مندی",
                        tint = if (fav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(8.dp))
            AuroraSeekBar(pos, duration, settings.seekStyle, ui.isPlaying, onSeek = { c.player.seekTo(it) })
            Ltr {
                Row(Modifier.fillMaxWidth()) {
                    Text(formatTime(pos), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Text(formatTime(duration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // کنترل‌ها
            Ltr {
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    val on = MaterialTheme.colorScheme.primary
                    val off = MaterialTheme.colorScheme.onSurfaceVariant
                    IconButton(onClick = { c.player.toggleShuffle() }) {
                        Icon(Icons.Rounded.Shuffle, "تصادفی", tint = if (ui.shuffle) on else off)
                    }
                    IconButton(onClick = { c.player.previous() }, Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, "قبلی", Modifier.size(40.dp))
                    }
                    val corner by animateDpAsState(if (ui.isPlaying) 26.dp else 40.dp, label = "corner")
                    if (ring) {
                        val neon = neonColors()
                        Box(
                            Modifier
                                .size(78.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                                .border(3.dp, Brush.sweepGradient(neon + neon.first()), CircleShape)
                                .clickable { c.player.toggle() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "پخش",
                                Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onBackground)
                        }
                    } else FilledIconButton(onClick = { c.player.toggle() }, Modifier.size(80.dp), shape = RoundedCornerShape(corner)) {
                        Icon(if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "پخش", Modifier.size(42.dp))
                    }
                    IconButton(onClick = { c.player.next() }, Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.SkipNext, "بعدی", Modifier.size(40.dp))
                    }
                    IconButton(onClick = { c.player.cycleRepeat() }) {
                        Icon(if (ui.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "تکرار",
                            tint = if (ui.repeat == Player.REPEAT_MODE_OFF) off else on)
                    }
                }
            }

            // اقدامات پایین
            if (ring) {
                EffectsBar(eqState, onEq = { onClose(); nav.push(Screen.Equalizer) }, onToggle = { c.effects.quickToggle(it) })
                val ly = lyrics
                if (settings.lyricsCard && ly != null && ly.lines.isNotEmpty() && !showLyrics) {
                    Spacer(Modifier.height(10.dp))
                    MiniLyricsCard(ly, c.player.position, onFull = { showLyrics = true })
                }
                Spacer(Modifier.height(8.dp))
            } else Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                ActionChip(Icons.Rounded.TextFields, "متن", design == 5 || showLyrics) { if (design != 5) showLyrics = !showLyrics }
                ActionChip(Icons.AutoMirrored.Rounded.QueueMusic, "صف", false) { showQueue = true }
                ActionChip(Icons.Rounded.Bedtime, sleepAt?.let { "${((it - System.currentTimeMillis()) / 60000 + 1)} دقیقه" } ?: "خواب",
                    sleepAt != null) { showSleep = true }
                ActionChip(Icons.Rounded.Speed, if (ui.speed == 1f) "سرعت" else "×${"%.2f".format(ui.speed).trimEnd('0').trimEnd('.')}",
                    ui.speed != 1f) { showSpeed = true }
            }
        }
    }

    if (showQueue) QueueSheet(c, onDismiss = { showQueue = false })
    if (showAddPl) AddToPlaylistDialog(c, song.id) { showAddPl = false }
    if (showSleep) SleepDialog(c, sleepAt != null) { showSleep = false }
    if (showSpeed) SpeedDialog(ui.speed, onSpeed = { c.player.setSpeed(it) }) { showSpeed = false }
}

@Composable
private fun ActionChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
    }
}

@Composable
private fun PlayerBackground(design: Int, key: AlbumArtKey) {
    val cs = MaterialTheme.colorScheme
    when (design) {
        1 -> Box(Modifier.fillMaxSize()) {
            AsyncImage(
                model = key, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(
                    if (Build.VERSION.SDK_INT >= 31) Modifier.blur(70.dp) else Modifier.graphicsLayer { alpha = 0.45f }
                ),
            )
            Box(Modifier.fillMaxSize().background(cs.background.copy(alpha = 0.55f)))
        }
        4 -> Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(listOf(cs.primaryContainer, cs.background, cs.tertiaryContainer.copy(alpha = 0.7f)))
            )
        ) {
            Box(Modifier.size(260.dp).offset((-60).dp, 80.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.25f)).blurIfPossible())
            Box(Modifier.size(220.dp).align(Alignment.BottomEnd).offset(40.dp, (-160).dp).clip(CircleShape)
                .background(cs.tertiary.copy(alpha = 0.25f)).blurIfPossible())
        }
        3 -> Unit
        in 6..11 -> Box(
            Modifier.fillMaxSize().background(
                Brush.radialGradient(listOf(cs.primary.copy(alpha = 0.28f), cs.background.copy(alpha = 0f)))
            )
        )
        else -> Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(cs.primary.copy(alpha = 0.22f), cs.background, cs.background))))
    }
}

private fun Modifier.blurIfPossible(): Modifier = if (Build.VERSION.SDK_INT >= 31) this.blur(60.dp) else this

@Composable
private fun Artwork(design: Int, key: AlbumArtKey, playing: Boolean) {
    val scale by animateFloatAsState(if (playing) 1f else 0.9f, spring(dampingRatio = 0.6f), label = "scale")
    when (design) {
        2 -> Vinyl(key, playing)
        3 -> AlbumArt(key, Modifier.fillMaxWidth(0.5f).aspectRatio(1f).graphicsLayer { scaleX = scale; scaleY = scale }, RoundedCornerShape(18.dp))
        4 -> Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.35f),
            shape = RoundedCornerShape(36.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth(0.88f).graphicsLayer { scaleX = scale; scaleY = scale },
        ) {
            AlbumArt(key, Modifier.padding(16.dp).fillMaxWidth().aspectRatio(1f), RoundedCornerShape(26.dp))
        }
        else -> AlbumArt(
            key,
            Modifier
                .fillMaxWidth(if (design == 1) 0.8f else 0.92f)
                .aspectRatio(1f)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .shadow(24.dp, RoundedCornerShape(28.dp)),
            RoundedCornerShape(28.dp),
        )
    }
}

@Composable
private fun Vinyl(key: AlbumArtKey, playing: Boolean) {
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(playing) {
        while (playing) {
            rotation.animateTo(rotation.targetValue + 360f, tween(9000, easing = LinearEasing))
        }
    }
    val armAngle by animateFloatAsState(if (playing) 24f else 0f, tween(700), label = "arm")
    val groove = Color.White.copy(alpha = 0.07f)
    Box(Modifier.fillMaxWidth(0.9f).aspectRatio(1f), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().rotate(rotation.value), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().shadow(20.dp, CircleShape)) {
                drawCircle(Color(0xFF111111))
                var r = size.minDimension / 2 * 0.95f
                while (r > size.minDimension * 0.22f) {
                    drawCircle(groove, r, style = Stroke(1.dp.toPx()))
                    r -= 4.dp.toPx()
                }
            }
            AlbumArt(key, Modifier.fillMaxSize(0.42f), CircleShape)
            Box(Modifier.size(14.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background))
        }
        // بازوی گرامافون
        val armColor = MaterialTheme.colorScheme.onSurfaceVariant
        Canvas(Modifier.fillMaxSize().graphicsLayer {
            rotationZ = armAngle
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.92f, 0.06f)
        }) {
            val pivot = Offset(size.width * 0.92f, size.height * 0.06f)
            val tip = Offset(size.width * 0.80f, size.height * 0.52f)
            drawLine(armColor, pivot, tip, 6.dp.toPx(), StrokeCap.Round)
            drawCircle(armColor, 12.dp.toPx(), pivot)
            drawRoundRectCompat(armColor, tip)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRoundRectCompat(color: Color, tip: Offset) {
    val w = 14.dp.toPx(); val h = 24.dp.toPx()
    drawRoundRect(color, Offset(tip.x - w / 2, tip.y - 4.dp.toPx()), androidx.compose.ui.geometry.Size(w, h),
        androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
}

/** نمایش متن همگام با خواننده (کارائوکه). */
@Composable
fun LyricsView(
    lyrics: Lyrics?,
    position: kotlinx.coroutines.flow.StateFlow<Long>,
    fontSize: Int,
    onSeek: (Long) -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (lyrics == null || lyrics.lines.isEmpty()) {
        Column(modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(Icons.Rounded.TextFields, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            Text("متنی برای این آهنگ پیدا نشد", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text("یک فایل .lrc هم‌نام کنار آهنگ بگذارید، یا متن را خودتان اضافه و با خواننده همگام کنید.",
                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onEdit) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("افزودن متن آهنگ") }
        }
        return
    }
    val pos by position.collectAsStateWithLifecycle()
    val current = lyrics.indexAt(pos)
    val listState = rememberLazyListState()
    var userScrolling by remember { mutableStateOf(false) }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) userScrolling = true else { delay(2500); userScrolling = false }
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val pad = maxHeight * 0.38f
        LaunchedEffect(current) {
            if (current >= 0 && !userScrolling) listState.animateScrollToItem(current)
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = pad, bottom = pad),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContentFade(),
        ) {
            itemsIndexed(lyrics.lines) { i, line ->
                val active = i == current
                val past = current >= 0 && i < current
                val scale by animateFloatAsState(if (active || !lyrics.synced) 1f else 0.88f, label = "ls")
                val alpha by animateFloatAsState(
                    when { !lyrics.synced -> 0.9f; active -> 1f; past -> 0.35f; else -> 0.55f }, label = "la")
                val base = MaterialTheme.colorScheme.onBackground
                val primary = MaterialTheme.colorScheme.primary
                val text = if (active && line.words.isNotEmpty()) {
                    androidx.compose.ui.text.buildAnnotatedString {
                        line.words.forEach { w ->
                            pushStyle(androidx.compose.ui.text.SpanStyle(color = if (w.time <= pos) primary else base.copy(alpha = 0.45f)))
                            append(w.text)
                            pop()
                        }
                    }
                } else androidx.compose.ui.text.AnnotatedString(line.text.ifBlank { "♪" })
                Text(
                    text,
                    color = if (active && line.words.isEmpty()) primary else base,
                    fontSize = fontSize.sp,
                    lineHeight = (fontSize * 1.45f).sp,
                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = lyrics.synced) { onSeek(line.time) }
                        .graphicsLayer { scaleX = scale; scaleY = scale; this.alpha = alpha }
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                )
            }
        }
    }
}

private fun Modifier.drawWithContentFade(): Modifier = this.then(
    Modifier.drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent, 0.14f to Color.Black, 0.86f to Color.Black, 1f to Color.Transparent,
            ),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
        )
    }
)

@Composable
private fun QueueSheet(c: AppContainer, onDismiss: () -> Unit) {
    val ui by c.player.ui.collectAsStateWithLifecycle()
    val byId by c.repo.byId.collectAsStateWithLifecycle()
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (ui.index - 2).coerceAtLeast(0))
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text("صف پخش • ${ui.queue.size} آهنگ", Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            style = MaterialTheme.typography.titleMedium)
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
            itemsIndexed(ui.queue) { i, id ->
                val s = byId[id] ?: return@itemsIndexed
                val cur = i == ui.index
                Row(
                    Modifier.fillMaxWidth().clickable { c.player.skipTo(i) }
                        .background(if (cur) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else Color.Transparent)
                        .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AlbumArt(s.artKey, Modifier.size(42.dp), RoundedCornerShape(10.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (cur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal)
                        Text(s.artist, maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { c.player.move(i, i - 1) }, enabled = i > 0) { Icon(Icons.Rounded.ArrowUpward, "بالا") }
                    IconButton(onClick = { c.player.move(i, i + 1) }, enabled = i < ui.queue.lastIndex) { Icon(Icons.Rounded.ArrowDownward, "پایین") }
                    IconButton(onClick = { c.player.removeAt(i) }, enabled = !cur) { Icon(Icons.Rounded.Close, "حذف") }
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(12.dp))
    }
}

@Composable
private fun SleepDialog(c: AppContainer, active: Boolean, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Bedtime, null) },
        title = { Text("تایمر خواب") },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 15, 30, 45, 60, 90, 120).forEach { m ->
                    AssistChip(onClick = { c.player.setSleepTimer(m); onDismiss() }, label = { Text("$m دقیقه") })
                }
                AssistChip(onClick = { c.player.sleepAtEndOfSong(); onDismiss() }, label = { Text("پایان همین آهنگ") })
            }
        },
        confirmButton = {
            if (active) TextButton(onClick = { c.player.setSleepTimer(0); onDismiss() }) { Text("لغو تایمر") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
    )
}

@Composable
private fun SpeedDialog(speed: Float, onSpeed: (Float) -> Unit, onDismiss: () -> Unit) {
    var v by remember { mutableFloatStateOf(speed) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Speed, null) },
        title = { Text("سرعت پخش: ×${"%.2f".format(v)}") },
        text = {
            Column {
                Ltr {
                    Slider(value = v, onValueChange = { v = (it * 20).toInt() / 20f }, valueRange = 0.5f..2f,
                        onValueChangeFinished = { onSpeed(v) })
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                        FilterChip(selected = v == s, onClick = { v = s; onSpeed(s) }, label = { Text("×$s") })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("تأیید") } },
    )
}

@Composable
private fun EffectsBar(eq: EqState, onEq: () -> Unit, onToggle: (Int) -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 8.dp)) {
            EffectButton(Icons.Rounded.Tune, "اکولایزر", eq.enabled && eq.presetName != "صاف", onEq, onEq)
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            EffectButton(Icons.Rounded.Speaker, "تقویت بیس", eq.enabled && eq.bass > 0, { onToggle(0) }, onEq)
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            EffectButton(Icons.Rounded.SurroundSound, "سه‌بعدی", eq.enabled && eq.virt > 0, { onToggle(1) }, onEq)
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            EffectButton(Icons.AutoMirrored.Rounded.VolumeUp, "بلندی", eq.enabled && eq.loud > 0, { onToggle(2) }, onEq)
        }
    }
}

@Composable
private fun RowScope.EffectButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier
            .weight(1f)
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(38.dp).clip(CircleShape)
                .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent)
                .border(1.dp, tint.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = tint, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, color = tint)
    }
}

/** کارت کوچک متن آهنگ زیر کنترل‌ها: خط قبلی، خط فعلی (رنگی)، خط بعدی */
@Composable
private fun MiniLyricsCard(lyrics: Lyrics, position: kotlinx.coroutines.flow.StateFlow<Long>, onFull: () -> Unit) {
    val pos by position.collectAsStateWithLifecycle()
    val idx = if (lyrics.synced) lyrics.indexAt(pos) else 0
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onFull),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("متن آهنگ", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                AssistChip(
                    onClick = onFull,
                    label = { Text("تمام صفحه", style = MaterialTheme.typography.labelSmall) },
                    trailingIcon = { Icon(Icons.Rounded.Fullscreen, null, Modifier.size(16.dp)) },
                    modifier = Modifier.height(30.dp),
                )
            }
            AnimatedContent(
                targetState = idx,
                transitionSpec = { (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut()) },
                label = "miniLyrics",
            ) { i ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    for (k in (i - 1)..(i + 1)) {
                        val line = lyrics.lines.getOrNull(k)
                        val cur = k == i && lyrics.synced && i >= 0
                        Text(
                            line?.text?.ifBlank { "♪" } ?: "",
                            style = if (cur) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                            fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal,
                            color = if (cur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

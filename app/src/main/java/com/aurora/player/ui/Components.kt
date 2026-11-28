@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.aurora.player.ui

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.aurora.player.AppContainer
import com.aurora.player.data.AlbumArtKey
import com.aurora.player.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

fun formatTime(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    val h = t / 3600
    val m = (t % 3600) / 60
    val s = t % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
fun Ltr(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)

@Composable
fun AlbumArt(key: AlbumArtKey?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(12.dp)) {
    Box(
        modifier.clip(shape).background(
            androidx.compose.ui.graphics.Brush.linearGradient(
                listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.tertiaryContainer)
            )
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.MusicNote, null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxSize(0.45f),
        )
        if (key != null) {
            AsyncImage(model = key, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/** رنگ غالب کاور آهنگ برای تم پویا. */
@Composable
fun rememberArtColor(key: AlbumArtKey?): Color? {
    val ctx = LocalContext.current
    val color by produceState<Color?>(initialValue = null, key) {
        value = if (key == null) null else withContext(Dispatchers.IO) {
            runCatching {
                val req = ImageRequest.Builder(ctx).data(key).allowHardware(false).size(160).build()
                val d = ctx.imageLoader.execute(req).drawable as? BitmapDrawable
                d?.let {
                    val p = Palette.from(it.bitmap).generate()
                    (p.vibrantSwatch ?: p.dominantSwatch ?: p.mutedSwatch)?.rgb?.let { rgb -> Color(rgb) }
                }
            }.getOrNull()
        }
    }
    return color
}

@Composable
fun SongRow(
    c: AppContainer,
    nav: Nav,
    song: Song,
    isCurrent: Boolean,
    onClick: () -> Unit,
    playlistId: Long? = null,
) {
    var menu by remember { mutableStateOf(false) }
    var addPl by remember { mutableStateOf(false) }
    val lib by c.library.state.collectAsStateWithLifecycle()
    val fav = song.id in lib.favorites
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else Color.Transparent)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArt(song.artKey, Modifier.size(52.dp), RoundedCornerShape(14.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
            )
            Text(
                "${song.artist} • ${song.album}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (fav) Icon(Icons.Rounded.Favorite, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            formatTime(song.duration), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp),
        )
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "گزینه‌ها") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("پخش بعدی") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null) },
                    onClick = { c.player.playNext(song); menu = false })
                DropdownMenuItem(text = { Text("افزودن به صف") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                    onClick = { c.player.addToQueue(song); menu = false })
                DropdownMenuItem(text = { Text("افزودن به لیست پخش") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                    onClick = { addPl = true; menu = false })
                DropdownMenuItem(
                    text = { Text(if (fav) "حذف از علاقه‌مندی‌ها" else "افزودن به علاقه‌مندی‌ها") },
                    leadingIcon = { Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null) },
                    onClick = { c.library.toggleFavorite(song.id); menu = false })
                DropdownMenuItem(text = { Text("متن آهنگ / همگام‌سازی") }, leadingIcon = { Icon(Icons.Rounded.TextFields, null) },
                    onClick = { nav.push(Screen.LyricsEditor(song.id)); menu = false })
                if (playlistId != null) {
                    DropdownMenuItem(text = { Text("حذف از این لیست") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                        onClick = { c.library.removeFromPlaylist(playlistId, song.id); menu = false })
                }
            }
        }
    }
    if (addPl) AddToPlaylistDialog(c, song.id) { addPl = false }
}

@Composable
fun AddToPlaylistDialog(c: AppContainer, songId: Long, onDismiss: () -> Unit) {
    val lib by c.library.state.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("افزودن به لیست پخش") },
        text = {
            Column {
                LazyColumn(Modifier.heightIn(max = 260.dp)) {
                    items(lib.playlists, key = { it.id }) { p ->
                        ListItem(
                            headlineContent = { Text(p.name) },
                            supportingContent = { Text("${p.songIds.size} آهنگ") },
                            leadingContent = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                            modifier = Modifier.clickable { c.library.addToPlaylist(p.id, songId); onDismiss() },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text("لیست جدید") }, modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { c.library.createPlaylist(name, songId); onDismiss() }) {
                Text("ساخت و افزودن")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
    )
}

@Composable
fun TextInputDialog(title: String, initial: String = "", confirm: String = "تأیید", onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onConfirm(text.trim()); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
    )
}

@Composable
fun SimpleTopBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        windowInsets = WindowInsets(0, 0, 0, 0),
    )
}

@Composable
fun EmptyState(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String = "", modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (subtitle.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

/** نوار پیشرفت با چهار سبک: ساده، موجی، نقطه‌ای، ضخیم. */
@Composable
fun AuroraSeekBar(
    position: Long,
    duration: Long,
    style: Int,
    playing: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) = Ltr {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val frac = dragFraction ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    if (style == 0) {
        Slider(
            value = frac,
            onValueChange = { dragFraction = it },
            onValueChangeFinished = {
                dragFraction?.let { onSeek((it * duration).toLong()) }
                dragFraction = null
            },
            modifier = modifier.fillMaxWidth(),
        )
        return@Ltr
    }
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    val transition = rememberInfiniteTransition(label = "wave")
    val phaseAnim by transition.animateFloat(
        0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "phase",
    )
    val phase = if (playing) phaseAnim else 0f
    val durState by rememberUpdatedState(duration)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(36.dp)
            .pointerInput(Unit) {
                detectTapGestures { o -> onSeek(((o.x / size.width).coerceIn(0f, 1f) * durState).toLong()) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> dragFraction = (o.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = {
                        dragFraction?.let { onSeek((it * durState).toLong()) }
                        dragFraction = null
                    },
                    onDragCancel = { dragFraction = null },
                ) { change, _ ->
                    change.consume()
                    dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                }
            }
    ) {
        val w = size.width
        val cy = size.height / 2
        val px = w * frac
        when (style) {
            1 -> {
                val amp = 5.dp.toPx()
                val wl = 14.dp.toPx()
                val path = Path()
                path.moveTo(0f, cy + amp * sin(phase))
                var x = 0f
                while (x <= px) {
                    path.lineTo(x, cy + amp * sin(x / wl + phase))
                    x += 2f
                }
                drawLine(track, Offset(px, cy), Offset(w, cy), 4.dp.toPx(), StrokeCap.Round)
                drawPath(path, primary, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(primary, 8.dp.toPx(), Offset(px, cy))
            }
            2 -> {
                val n = (w / 9.dp.toPx()).toInt().coerceAtLeast(2)
                for (i in 0 until n) {
                    val x = (i + 0.5f) * w / n
                    drawCircle(if (x <= px) primary else track, 2.6.dp.toPx(), Offset(x, cy))
                }
                drawCircle(primary, 7.dp.toPx(), Offset(px, cy))
            }
            else -> {
                val th = 12.dp.toPx()
                drawRoundRect(track, Offset(0f, cy - th / 2), Size(w, th), CornerRadius(th / 2))
                drawRoundRect(primary, Offset(0f, cy - th / 2), Size(px.coerceAtLeast(th), th), CornerRadius(th / 2))
            }
        }
    }
}

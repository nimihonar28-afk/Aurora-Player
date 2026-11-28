@file:OptIn(ExperimentalMaterial3Api::class)

package com.aurora.player.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aurora.player.AppContainer
import com.aurora.player.data.Song
import com.aurora.player.playback.PlayerUi
import com.aurora.player.ui.screens.*
import com.aurora.player.ui.theme.AuroraTheme

enum class ListKind { ALBUM, ARTIST, FOLDER, PLAYLIST, FAVORITES, MOST_PLAYED, RECENT_ADDED, RECENT_PLAYED }

sealed interface Screen {
    data object Home : Screen
    data class SongList(val title: String, val kind: ListKind, val key: String = "") : Screen
    data object Search : Screen
    data object Equalizer : Screen
    data object Settings : Screen
    data object Stats : Screen
    data class LyricsEditor(val songId: Long) : Screen
}

class Nav(private val stack: SnapshotStateList<Screen>) {
    var openPlayer: () -> Unit = {}
    var closePlayer: () -> Unit = {}
    fun push(s: Screen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
}

@Composable
fun AuroraRoot(c: AppContainer) {
    val settings by c.settings.state.collectAsStateWithLifecycle()
    val ui by c.player.ui.collectAsStateWithLifecycle()
    val byId by c.repo.byId.collectAsStateWithLifecycle()
    val current = ui.songId?.let { byId[it] }
    val artColor = rememberArtColor(if (settings.artColor) current?.artKey else null)

    AuroraTheme(settings, artColor) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                PermissionGate(c) { MainContent(c, ui, current) }
            }
        }
    }
}

@Composable
private fun MainContent(c: AppContainer, ui: PlayerUi, current: Song?) {
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    val nav = remember { Nav(stack) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    nav.openPlayer = { playerOpen = true }
    nav.closePlayer = { playerOpen = false }

    BackHandler(enabled = playerOpen || stack.size > 1) {
        if (playerOpen) playerOpen = false else nav.pop()
    }
    val holder = rememberSaveableStateHolder()

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding()) {
                Crossfade(targetState = stack.last(), label = "nav") { screen ->
                    holder.SaveableStateProvider(screen.toString()) {
                        when (screen) {
                            Screen.Home -> HomeScreen(c, nav)
                            is Screen.SongList -> SongListScreen(c, nav, screen)
                            Screen.Search -> SearchScreen(c, nav)
                            Screen.Equalizer -> EqualizerScreen(c, nav)
                            Screen.Settings -> SettingsScreen(c, nav)
                            Screen.Stats -> StatsScreen(c, nav)
                            is Screen.LyricsEditor -> LyricsEditorScreen(c, nav, screen.songId)
                        }
                    }
                }
            }
            if (current != null) MiniPlayer(c, ui, current) { playerOpen = true }
            else Spacer(Modifier.navigationBarsPadding())
        }
        AnimatedVisibility(
            visible = playerOpen && current != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            NowPlayingScreen(c, nav, onClose = { playerOpen = false })
        }
    }
}

@Composable
private fun PermissionGate(c: AppContainer, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val audioPerm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    val perms = if (Build.VERSION.SDK_INT >= 33) arrayOf(audioPerm, Manifest.permission.POST_NOTIFICATIONS) else arrayOf(audioPerm)
    fun check() = ContextCompat.checkSelfPermission(ctx, audioPerm) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(check()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        granted = res[audioPerm] == true || check()
    }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(perms) }
    LaunchedEffect(granted) {
        if (granted && c.repo.songs.value.isEmpty()) c.repo.scan(c.settings.state.value.minDurationSec * 1000L)
    }
    if (granted) content() else {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            EmptyState(
                Icons.Rounded.LibraryMusic, "به Aurora Player خوش آمدید",
                "برای نمایش آهنگ‌های گوشی، اجازهٔ دسترسی به فایل‌های صوتی لازم است. برنامه کاملاً آفلاین است و هیچ داده‌ای از گوشی خارج نمی‌شود.",
                Modifier.weight(1f, fill = false).heightIn(max = 420.dp),
            )
            Button(onClick = { launcher.launch(perms) }, shape = RoundedCornerShape(16.dp)) { Text("اجازه دادن") }
        }
    }
}

@Composable
private fun MiniPlayer(c: AppContainer, ui: PlayerUi, song: Song, onOpen: () -> Unit) {
    val pos by c.player.position.collectAsStateWithLifecycle()
    val dur = if (ui.duration > 0) ui.duration else song.duration
    var dragX by remember { mutableFloatStateOf(0f) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.navigationBarsPadding()) {
            LinearProgressIndicator(
                progress = { if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                drawStopIndicator = {},
                gapSize = 0.dp,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpen)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (dragX > 120f) c.player.previous() else if (dragX < -120f) c.player.next()
                                dragX = 0f
                            },
                        ) { _, d -> dragX += d }
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AlbumArt(song.artKey, Modifier.size(46.dp), RoundedCornerShape(12.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyLarge)
                    Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { c.player.toggle() }) {
                    Icon(if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "پخش/توقف", Modifier.size(32.dp))
                }
                IconButton(onClick = { c.player.next() }) { Icon(Icons.Rounded.SkipNext, "بعدی") }
            }
        }
    }
}

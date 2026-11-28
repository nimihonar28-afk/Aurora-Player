@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.aurora.player.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aurora.player.AppContainer
import com.aurora.player.data.LibraryData
import com.aurora.player.data.Song
import com.aurora.player.ui.*
import kotlinx.coroutines.launch

private data class AlbumGroup(val id: Long, val name: String, val artist: String, val songs: List<Song>)

val SortNames = listOf("نام آهنگ", "هنرمند", "آلبوم", "تاریخ افزودن", "مدت زمان")

fun sortSongs(list: List<Song>, mode: Int): List<Song> = when (mode) {
    1 -> list.sortedBy { it.artist.lowercase() }
    2 -> list.sortedBy { it.album.lowercase() }
    3 -> list.sortedByDescending { it.dateAdded }
    4 -> list.sortedByDescending { it.duration }
    else -> list
}

@Composable
fun HomeScreen(c: AppContainer, nav: Nav) {
    val songs by c.repo.songs.collectAsStateWithLifecycle()
    val scanning by c.repo.scanning.collectAsStateWithLifecycle()
    val settings by c.settings.state.collectAsStateWithLifecycle()
    val ui by c.player.ui.collectAsStateWithLifecycle()
    val tabs = listOf("آهنگ‌ها", "آلبوم‌ها", "هنرمندان", "پوشه‌ها", "لیست‌ها")
    val pager = rememberPagerState { tabs.size }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Aurora", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary)
                Text(if (scanning) "در حال اسکن…" else "${songs.size} آهنگ روی گوشی",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { nav.push(Screen.Search) }) { Icon(Icons.Rounded.Search, "جستجو") }
            IconButton(onClick = { nav.push(Screen.Equalizer) }) { Icon(Icons.Rounded.Equalizer, "اکولایزر") }
            IconButton(onClick = { nav.push(Screen.Settings) }) { Icon(Icons.Rounded.Settings, "تنظیمات") }
        }
        if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp))
        ScrollableTabRow(
            selectedTabIndex = pager.currentPage,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.background,
            divider = {},
        ) {
            tabs.forEachIndexed { i, t ->
                Tab(selected = pager.currentPage == i, onClick = { scope.launch { pager.animateScrollToPage(i) } },
                    text = { Text(t, fontWeight = if (pager.currentPage == i) FontWeight.Bold else FontWeight.Normal) })
            }
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 1) { page ->
            when (page) {
                0 -> SongsTab(c, nav, songs, settings.sortMode, ui.songId, scanning)
                1 -> AlbumsTab(nav, songs)
                2 -> ArtistsTab(nav, songs)
                3 -> FoldersTab(nav, songs)
                else -> PlaylistsTab(c, nav)
            }
        }
    }
}

@Composable
private fun SongsTab(c: AppContainer, nav: Nav, songs: List<Song>, sortMode: Int, currentId: Long?, scanning: Boolean) {
    val sorted = remember(songs, sortMode) { sortSongs(songs, sortMode) }
    if (songs.isEmpty()) {
        if (!scanning) EmptyState(Icons.Rounded.MusicOff, "آهنگی پیدا نشد", "فایل‌های صوتی را در حافظهٔ گوشی کپی کنید و از تنظیمات «اسکن دوباره» را بزنید.")
        return
    }
    var sortMenu by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = { c.player.play(sorted, 0, shuffle = true) }) {
                    Icon(Icons.Rounded.Shuffle, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("پخش تصادفی")
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { c.player.play(sorted, 0) }) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("پخش همه")
                }
                Spacer(Modifier.weight(1f))
                Box {
                    IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "مرتب‌سازی") }
                    DropdownMenu(sortMenu, { sortMenu = false }) {
                        SortNames.forEachIndexed { i, n ->
                            DropdownMenuItem(
                                text = { Text(n) },
                                trailingIcon = { if (i == sortMode) Icon(Icons.Rounded.Check, null) },
                                onClick = { c.settings.update { it.copy(sortMode = i) }; sortMenu = false },
                            )
                        }
                    }
                }
            }
        }
        itemsIndexed(sorted, key = { _, s -> s.id }) { i, s ->
            SongRow(c, nav, s, s.id == currentId, onClick = { c.player.play(sorted, i) })
        }
    }
}

@Composable
private fun AlbumsTab(nav: Nav, songs: List<Song>) {
    val albums = remember(songs) {
        songs.groupBy { it.albumId }
            .map { (id, l) -> AlbumGroup(id, l.first().album, l.first().artist, l) }
            .sortedBy { it.name.lowercase() }
    }
    if (albums.isEmpty()) { EmptyState(Icons.Rounded.Album, "آلبومی نیست"); return }
    LazyVerticalGrid(
        GridCells.Adaptive(150.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(albums, key = { it.id }) { a ->
            Column(Modifier.clip(RoundedCornerShape(20.dp)).clickable {
                nav.push(Screen.SongList(a.name, ListKind.ALBUM, a.id.toString()))
            }.padding(4.dp)) {
                AlbumArt(a.songs.first().artKey, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(20.dp))
                Spacer(Modifier.height(8.dp))
                Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text("${a.artist} • ${a.songs.size}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun GroupRow(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(50.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ArtistsTab(nav: Nav, songs: List<Song>) {
    val artists = remember(songs) { songs.groupBy { it.artist }.toList().sortedBy { it.first.lowercase() } }
    if (artists.isEmpty()) { EmptyState(Icons.Rounded.Person, "هنرمندی نیست"); return }
    LazyColumn(Modifier.fillMaxSize()) {
        items(artists, key = { it.first }) { (name, list) ->
            val albums = list.map { it.albumId }.distinct().size
            GroupRow(name, "$albums آلبوم • ${list.size} آهنگ", Icons.Rounded.Person) {
                nav.push(Screen.SongList(name, ListKind.ARTIST, name))
            }
        }
    }
}

@Composable
private fun FoldersTab(nav: Nav, songs: List<Song>) {
    val folders = remember(songs) { songs.groupBy { it.folderPath }.toList().sortedBy { it.first.lowercase() } }
    if (folders.isEmpty()) { EmptyState(Icons.Rounded.Folder, "پوشه‌ای نیست"); return }
    LazyColumn(Modifier.fillMaxSize()) {
        items(folders, key = { it.first }) { (path, list) ->
            GroupRow(list.first().folderName, "${list.size} آهنگ • $path", Icons.Rounded.Folder) {
                nav.push(Screen.SongList(list.first().folderName, ListKind.FOLDER, path))
            }
        }
    }
}

@Composable
private fun PlaylistsTab(c: AppContainer, nav: Nav) {
    val lib by c.library.state.collectAsStateWithLifecycle()
    var create by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<Long?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { SectionLabel("لیست‌های هوشمند") }
        item {
            GroupRow("علاقه‌مندی‌ها", "${lib.favorites.size} آهنگ", Icons.Rounded.Favorite) {
                nav.push(Screen.SongList("علاقه‌مندی‌ها", ListKind.FAVORITES))
            }
        }
        item { GroupRow("پرپخش‌ترین‌ها", "۱۰۰ آهنگی که بیشتر گوش داده‌اید", Icons.Rounded.Whatshot) { nav.push(Screen.SongList("پرپخش‌ترین‌ها", ListKind.MOST_PLAYED)) } }
        item { GroupRow("اخیراً پخش‌شده", "آخرین آهنگ‌هایی که گوش دادید", Icons.Rounded.History) { nav.push(Screen.SongList("اخیراً پخش‌شده", ListKind.RECENT_PLAYED)) } }
        item { GroupRow("تازه اضافه‌شده", "جدیدترین آهنگ‌های گوشی", Icons.Rounded.NewReleases) { nav.push(Screen.SongList("تازه اضافه‌شده", ListKind.RECENT_ADDED)) } }
        item {
            Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SectionLabel("لیست‌های من") }
                TextButton(onClick = { create = true }) {
                    Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(4.dp)); Text("لیست جدید")
                }
            }
        }
        if (lib.playlists.isEmpty()) {
            item {
                Text("هنوز لیستی نساخته‌اید.", Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(lib.playlists, key = { it.id }) { p ->
            var menu by remember { mutableStateOf(false) }
            Box {
                GroupRow(p.name, "${p.songIds.size} آهنگ", Icons.AutoMirrored.Rounded.QueueMusic) {
                    nav.push(Screen.SongList(p.name, ListKind.PLAYLIST, p.id.toString()))
                }
                Box(Modifier.align(Alignment.CenterEnd)) {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, null) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("تغییر نام") }, onClick = { rename = p.id; menu = false })
                        DropdownMenuItem(text = { Text("حذف لیست") }, onClick = { c.library.deletePlaylist(p.id); menu = false })
                    }
                }
            }
        }
    }
    if (create) TextInputDialog("لیست پخش جدید", confirm = "ساخت", onDismiss = { create = false }) { c.library.createPlaylist(it) }
    rename?.let { pid ->
        val old = lib.playlists.firstOrNull { it.id == pid }?.name.orEmpty()
        TextInputDialog("تغییر نام لیست", old, onDismiss = { rename = null }) { c.library.renamePlaylist(pid, it) }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(text, Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
}

private fun resolveList(kind: ListKind, key: String, songs: List<Song>, byId: Map<Long, Song>, lib: LibraryData): List<Song> = when (kind) {
    ListKind.ALBUM -> songs.filter { it.albumId.toString() == key }.sortedWith(compareBy({ it.track }, { it.title }))
    ListKind.ARTIST -> songs.filter { it.artist == key }.sortedWith(compareBy({ it.album }, { it.track }))
    ListKind.FOLDER -> songs.filter { it.folderPath == key }
    ListKind.PLAYLIST -> lib.playlists.firstOrNull { it.id.toString() == key }?.songIds?.mapNotNull { byId[it] } ?: emptyList()
    ListKind.FAVORITES -> songs.filter { it.id in lib.favorites }
    ListKind.MOST_PLAYED -> lib.playCounts.entries.sortedByDescending { it.value }.take(100).mapNotNull { byId[it.key] }
    ListKind.RECENT_PLAYED -> lib.lastPlayed.entries.sortedByDescending { it.value }.take(100).mapNotNull { byId[it.key] }
    ListKind.RECENT_ADDED -> songs.sortedByDescending { it.dateAdded }.take(100)
}

@Composable
fun SongListScreen(c: AppContainer, nav: Nav, screen: Screen.SongList) {
    val songs by c.repo.songs.collectAsStateWithLifecycle()
    val byId by c.repo.byId.collectAsStateWithLifecycle()
    val lib by c.library.state.collectAsStateWithLifecycle()
    val ui by c.player.ui.collectAsStateWithLifecycle()
    val list = remember(screen, songs, lib) { resolveList(screen.kind, screen.key, songs, byId, lib) }
    val playlistId = if (screen.kind == ListKind.PLAYLIST) screen.key.toLongOrNull() else null

    Column(Modifier.fillMaxSize()) {
        SimpleTopBar(screen.title, onBack = { nav.pop() })
        if (list.isEmpty()) {
            EmptyState(Icons.AutoMirrored.Rounded.QueueMusic, "این لیست خالی است")
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    AlbumArt(list.first().artKey, Modifier.size(120.dp), RoundedCornerShape(24.dp))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(screen.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val total = list.sumOf { it.duration }
                        Text("${list.size} آهنگ • ${formatTime(total)}", color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(10.dp))
                        Row {
                            Button(onClick = { c.player.play(list, 0) }) { Icon(Icons.Rounded.PlayArrow, null); Text("پخش") }
                            Spacer(Modifier.width(8.dp))
                            FilledTonalIconButton(onClick = { c.player.play(list, 0, shuffle = true) }) { Icon(Icons.Rounded.Shuffle, "تصادفی") }
                        }
                    }
                }
            }
            itemsIndexed(list, key = { i, s -> "${s.id}_$i" }) { i, s ->
                SongRow(c, nav, s, s.id == ui.songId, onClick = { c.player.play(list, i) }, playlistId = playlistId)
            }
        }
    }
}

@Composable
fun SearchScreen(c: AppContainer, nav: Nav) {
    val songs by c.repo.songs.collectAsStateWithLifecycle()
    val ui by c.player.ui.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val results = remember(q, songs) {
        val t = q.trim()
        if (t.isEmpty()) emptyList() else songs.filter {
            it.title.contains(t, true) || it.artist.contains(t, true) || it.album.contains(t, true)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.pop() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
            OutlinedTextField(
                value = q, onValueChange = { q = it }, singleLine = true,
                placeholder = { Text("نام آهنگ، هنرمند یا آلبوم…") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Rounded.Close, "پاک کردن") } },
                shape = RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
        }
        when {
            q.isBlank() -> EmptyState(Icons.Rounded.Search, "جستجو در کتابخانه", "همه‌چیز روی خود گوشی جستجو می‌شود.")
            results.isEmpty() -> EmptyState(Icons.Rounded.SearchOff, "نتیجه‌ای پیدا نشد")
            else -> LazyColumn(Modifier.fillMaxSize()) {
                item { SectionLabel("${results.size} نتیجه") }
                itemsIndexed(results, key = { _, s -> s.id }) { i, s ->
                    SongRow(c, nav, s, s.id == ui.songId, onClick = { c.player.play(results, i) })
                }
            }
        }
    }
}

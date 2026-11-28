package com.aurora.player.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** اسکن آهنگ‌های روی گوشی از طریق MediaStore — بدون اینترنت. */
class MusicRepository(private val context: Context) {
    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    private val _byId = MutableStateFlow<Map<Long, Song>>(emptyMap())
    val byId: StateFlow<Map<Long, Song>> = _byId.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private fun collection(): Uri =
        if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

    fun uriFor(id: Long): Uri = ContentUris.withAppendedId(collection(), id)

    suspend fun scan(minDurationMs: Long) {
        _scanning.value = true
        try {
            val list = withContext(Dispatchers.IO) { query(minDurationMs) }
            _songs.value = list
            _byId.value = list.associateBy { it.id }
        } finally {
            _scanning.value = false
        }
    }

    @Suppress("DEPRECATION")
    private fun query(minDurationMs: Long): List<Song> {
        val result = ArrayList<Song>()
        val coll = collection()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        try {
            context.contentResolver.query(
                coll, projection, selection, null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            )?.use { cur ->
                val iId = cur.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val iTitle = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val iArtist = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val iAlbum = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val iAlbumId = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val iDur = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val iTrack = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val iData = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val iDate = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                while (cur.moveToNext()) {
                    val dur = cur.getLong(iDur)
                    if (dur < minDurationMs) continue
                    val id = cur.getLong(iId)
                    val path = cur.getString(iData) ?: ""
                    val title = cur.getString(iTitle)?.takeIf { it.isNotBlank() }
                        ?: path.substringAfterLast('/').substringBeforeLast('.')
                    result.add(
                        Song(
                            id = id,
                            title = title,
                            artist = cur.getString(iArtist).clean() ?: "هنرمند ناشناس",
                            album = cur.getString(iAlbum).clean() ?: "آلبوم ناشناس",
                            albumId = cur.getLong(iAlbumId),
                            duration = dur,
                            track = cur.getInt(iTrack),
                            path = path,
                            dateAdded = cur.getLong(iDate),
                            uri = ContentUris.withAppendedId(coll, id),
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
        }
        return result
    }

    private fun String?.clean(): String? =
        this?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING }
}

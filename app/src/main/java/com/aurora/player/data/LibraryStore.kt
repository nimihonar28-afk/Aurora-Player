package com.aurora.player.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class LibraryData(
    val favorites: Set<Long> = emptySet(),
    val playlists: List<Playlist> = emptyList(),
    val playCounts: Map<Long, Int> = emptyMap(),
    val lastPlayed: Map<Long, Long> = emptyMap(),
)

/** علاقه‌مندی‌ها، لیست‌های پخش و آمار — در یک فایل JSON محلی. */
class LibraryStore(context: Context) {
    private val file = File(context.filesDir, "library.json")
    private val _state = MutableStateFlow(
        runCatching { if (file.exists()) fromJson(JSONObject(file.readText())) else LibraryData() }
            .getOrDefault(LibraryData())
    )
    val state: StateFlow<LibraryData> = _state.asStateFlow()

    @Synchronized
    private fun update(block: (LibraryData) -> LibraryData) {
        val n = block(_state.value)
        _state.value = n
        runCatching { file.writeText(toJson(n).toString()) }
    }

    fun toggleFavorite(id: Long) = update { d ->
        d.copy(favorites = if (id in d.favorites) d.favorites - id else d.favorites + id)
    }

    fun createPlaylist(name: String, firstSong: Long? = null): Long {
        val pid = System.currentTimeMillis()
        update { it.copy(playlists = it.playlists + Playlist(pid, name.trim(), listOfNotNull(firstSong))) }
        return pid
    }

    fun addToPlaylist(pid: Long, songId: Long) = update { d ->
        d.copy(playlists = d.playlists.map {
            if (it.id == pid && songId !in it.songIds) it.copy(songIds = it.songIds + songId) else it
        })
    }

    fun removeFromPlaylist(pid: Long, songId: Long) = update { d ->
        d.copy(playlists = d.playlists.map { if (it.id == pid) it.copy(songIds = it.songIds - songId) else it })
    }

    fun renamePlaylist(pid: Long, name: String) = update { d ->
        d.copy(playlists = d.playlists.map { if (it.id == pid) it.copy(name = name.trim()) else it })
    }

    fun deletePlaylist(pid: Long) = update { d -> d.copy(playlists = d.playlists.filter { it.id != pid }) }

    fun recordPlay(id: Long) = update { d ->
        d.copy(
            playCounts = d.playCounts + (id to ((d.playCounts[id] ?: 0) + 1)),
            lastPlayed = d.lastPlayed + (id to System.currentTimeMillis()),
        )
    }

    fun exportJson(): JSONObject = toJson(_state.value)
    fun importJson(o: JSONObject) = update { fromJson(o) }

    private fun toJson(d: LibraryData): JSONObject = JSONObject().apply {
        put("favorites", JSONArray(d.favorites.toList()))
        put("playlists", JSONArray().apply {
            d.playlists.forEach { p ->
                put(JSONObject().put("id", p.id).put("name", p.name).put("songs", JSONArray(p.songIds)))
            }
        })
        put("playCounts", JSONObject().apply { d.playCounts.forEach { (k, v) -> put(k.toString(), v) } })
        put("lastPlayed", JSONObject().apply { d.lastPlayed.forEach { (k, v) -> put(k.toString(), v) } })
    }

    private fun fromJson(o: JSONObject): LibraryData {
        val favs = o.optJSONArray("favorites")?.let { a -> (0 until a.length()).map { a.getLong(it) }.toSet() } ?: emptySet()
        val pls = o.optJSONArray("playlists")?.let { a ->
            (0 until a.length()).map { i ->
                val p = a.getJSONObject(i)
                val s = p.optJSONArray("songs")
                Playlist(p.getLong("id"), p.getString("name"),
                    s?.let { arr -> (0 until arr.length()).map { arr.getLong(it) } } ?: emptyList())
            }
        } ?: emptyList()
        fun longMap(key: String): Map<Long, Long> {
            val m = o.optJSONObject(key) ?: return emptyMap()
            return m.keys().asSequence().mapNotNull { k -> k.toLongOrNull()?.let { it to m.getLong(k) } }.toMap()
        }
        return LibraryData(favs, pls, longMap("playCounts").mapValues { it.value.toInt() }, longMap("lastPlayed"))
    }
}

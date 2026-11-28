package com.aurora.player.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.aurora.player.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUi(
    val songId: Long? = null,
    val title: String = "",
    val artist: String = "",
    val isPlaying: Boolean = false,
    val duration: Long = 0L,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val speed: Float = 1f,
    val queue: List<Long> = emptyList(),
    val index: Int = 0,
)

/** اتصال رابط کاربری به سرویس پخش از طریق MediaController. */
class PlayerConnection(context: Context, private val scope: CoroutineScope) {
    private var controller: MediaController? = null
    private val pending = ArrayList<(MediaController) -> Unit>()
    private var cachedIds: List<Long> = emptyList()

    private val _ui = MutableStateFlow(PlayerUi())
    val ui: StateFlow<PlayerUi> = _ui.asStateFlow()

    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position.asStateFlow()

    private val _sleepAt = MutableStateFlow<Long?>(null)
    val sleepAt: StateFlow<Long?> = _sleepAt.asStateFlow()
    private var sleepJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refresh(events.contains(Player.EVENT_TIMELINE_CHANGED))
        }
    }

    init {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(listener)
            refresh(true)
            pending.forEach { it(c) }
            pending.clear()
        }, ContextCompat.getMainExecutor(context))

        scope.launch {
            while (isActive) {
                controller?.let { _position.value = it.currentPosition }
                delay(if (_ui.value.isPlaying) 100L else 400L)
            }
        }
    }

    private fun refresh(timelineChanged: Boolean) {
        val c = controller ?: return
        if (timelineChanged || cachedIds.size != c.mediaItemCount) {
            cachedIds = (0 until c.mediaItemCount).mapNotNull { c.getMediaItemAt(it).mediaId.toLongOrNull() }
        }
        val item = c.currentMediaItem
        val md = item?.mediaMetadata
        val d = c.duration
        _ui.value = PlayerUi(
            songId = item?.mediaId?.toLongOrNull(),
            title = md?.title?.toString().orEmpty(),
            artist = md?.artist?.toString().orEmpty(),
            isPlaying = c.isPlaying,
            duration = if (d == C.TIME_UNSET || d < 0) 0L else d,
            shuffle = c.shuffleModeEnabled,
            repeat = c.repeatMode,
            speed = c.playbackParameters.speed,
            queue = cachedIds,
            index = c.currentMediaItemIndex,
        )
        _position.value = c.currentPosition
    }

    private fun withC(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null) block(c) else pending.add(block)
    }

    fun play(songs: List<Song>, startIndex: Int, shuffle: Boolean = false) {
        if (songs.isEmpty()) return
        val start = if (shuffle) songs.indices.random() else startIndex.coerceIn(0, songs.lastIndex)
        withC { c ->
            c.setMediaItems(songs.map { it.toMediaItem() }, start, 0L)
            c.shuffleModeEnabled = shuffle
            c.prepare()
            c.play()
        }
    }

    fun toggle() = withC { c ->
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition()
            c.play()
        }
    }

    fun next() = withC { it.seekToNext() }
    fun previous() = withC { it.seekToPrevious() }
    fun seekTo(ms: Long) = withC { it.seekTo(ms.coerceAtLeast(0)) }
    fun skipTo(index: Int) = withC { it.seekTo(index, 0L); it.play() }
    fun toggleShuffle() = withC { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    fun cycleRepeat() = withC {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setSpeed(speed: Float) = withC { it.setPlaybackSpeed(speed.coerceIn(0.25f, 3f)) }
    fun move(from: Int, to: Int) = withC { if (from in 0 until it.mediaItemCount && to in 0 until it.mediaItemCount) it.moveMediaItem(from, to) }
    fun removeAt(index: Int) = withC { if (index in 0 until it.mediaItemCount) it.removeMediaItem(index) }

    fun playNext(song: Song) = withC { c ->
        if (c.mediaItemCount == 0) {
            c.setMediaItem(song.toMediaItem()); c.prepare(); c.play()
        } else c.addMediaItem(c.currentMediaItemIndex + 1, song.toMediaItem())
    }

    fun addToQueue(song: Song) = withC { c ->
        if (c.mediaItemCount == 0) {
            c.setMediaItem(song.toMediaItem()); c.prepare(); c.play()
        } else c.addMediaItem(song.toMediaItem())
    }

    /** تایمر خواب بر حسب دقیقه؛ صفر یعنی لغو. */
    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        if (minutes <= 0) { _sleepAt.value = null; return }
        val ms = minutes * 60_000L
        _sleepAt.value = System.currentTimeMillis() + ms
        sleepJob = scope.launch {
            delay(ms)
            controller?.pause()
            _sleepAt.value = null
        }
    }

    fun sleepAtEndOfSong() {
        val c = controller ?: return
        if (c.duration == C.TIME_UNSET) return
        val remain = ((c.duration - c.currentPosition) / c.playbackParameters.speed).toLong().coerceAtLeast(0)
        sleepJob?.cancel()
        _sleepAt.value = System.currentTimeMillis() + remain
        sleepJob = scope.launch {
            delay((remain - 250).coerceAtLeast(0))
            controller?.pause()
            _sleepAt.value = null
        }
    }
}

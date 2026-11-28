package com.aurora.player

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.aurora.player.data.AlbumArtFetcher
import com.aurora.player.data.AlbumArtKeyer
import com.aurora.player.data.LibraryStore
import com.aurora.player.data.LyricsStore
import com.aurora.player.data.MusicRepository
import com.aurora.player.data.SettingsStore
import com.aurora.player.playback.AudioEffects
import com.aurora.player.playback.PlayerConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AuroraApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components {
            add(AlbumArtKeyer())
            add(AlbumArtFetcher.Factory())
        }
        .crossfade(true)
        .build()
}

/** وابستگی‌های کل برنامه (تزریق دستی وابستگی، بدون کتابخانهٔ اضافه). */
class AppContainer(app: Application) {
    val context: Context = app.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settings = SettingsStore(context)
    val repo = MusicRepository(context)
    val library = LibraryStore(context)
    val lyrics = LyricsStore(context)
    val effects = AudioEffects(context)
    val player: PlayerConnection by lazy { PlayerConnection(context, scope) }
}

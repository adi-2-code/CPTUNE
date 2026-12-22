package com.cptune.app

import android.app.Application
import android.content.ComponentName
import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore.Audio.Media
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.*
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.*

data class Song(val id: Long, val title: String, val artist: String, val album: String, val albumId: Long, val added: Long) {
    val uri: Uri get() = ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, id)
    val art: Uri get() = Uri.parse("content://media/external/audio/albumart/$albumId")
    fun item() = MediaItem.Builder().setMediaId("$id")
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album).setArtworkUri(art).build())
        .build()
}

class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("cptune", 0)
    var songs by mutableStateOf(listOf<Song>()); private set
    var loading by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null); private set
    var favourites by mutableStateOf(prefs.getStringSet("fav", emptySet())!!.toSet()); private set
    var current by mutableStateOf<Song?>(null); private set
    var playing by mutableStateOf(false); private set
    var position by mutableLongStateOf(0L); private set
    var duration by mutableLongStateOf(0L); private set
    var shuffle by mutableStateOf(false); private set
    var repeat by mutableIntStateOf(0); private set
    private var player: MediaController? = null
    private val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()

    init {
        future.addListener({
            try {
                player = future.get().also {
                    it.addListener(object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) {
                            message = "That file couldn’t be played."
                        }
                    })
                }
                restore()
            } catch (e: Exception) { message = "The player couldn’t start. Reopen CPTUNE." }
        }, ContextCompat.getMainExecutor(app))
    }

    fun scan() = viewModelScope.launch {
        loading = true
        try {
            songs = withContext(Dispatchers.IO) { query() }
            restore()
        } catch (e: Exception) { message = "Couldn’t read your music. Check the permission and rescan." }
        loading = false
    }

    private fun query(): List<Song> {
        val cols = arrayOf(Media._ID, Media.TITLE, Media.ARTIST, Media.ALBUM, Media.ALBUM_ID, Media.DATE_ADDED)
        val out = mutableListOf<Song>()
        getApplication<Application>().contentResolver.query(Media.EXTERNAL_CONTENT_URI, cols, "${Media.IS_MUSIC} != 0", null, "${Media.TITLE} COLLATE NOCASE")?.use { c ->
            fun text(i: Int, other: String) = c.getString(i)?.takeUnless { it.isBlank() || it == "<unknown>" } ?: other
            while (c.moveToNext()) out += Song(c.getLong(0), text(1, "Untitled"), text(2, "Unknown artist"), text(3, "Unknown album"), c.getLong(4), c.getLong(5))
        }
        return out
    }

    private fun restore() {
        val p = player ?: return
        if (p.mediaItemCount > 0 || songs.isEmpty()) return
        val i = songs.indexOfFirst { "${it.id}" == prefs.getString("last", null) }
        if (i >= 0) { p.setMediaItems(songs.map { it.item() }, i, prefs.getLong("position", 0)); p.prepare() }
    }

    fun refresh() {
        val p = player ?: return
        current = songs.find { "${it.id}" == p.currentMediaItem?.mediaId }
        playing = p.isPlaying
        position = p.currentPosition.coerceAtLeast(0)
        duration = p.duration.coerceAtLeast(0)
        shuffle = p.shuffleModeEnabled
        repeat = p.repeatMode
    }

    fun play(list: List<Song>, index: Int) = player?.run {
        message = null; setMediaItems(list.map { it.item() }, index, 0); prepare(); play()
    }
    fun toggle() = player?.run { if (isPlaying) pause() else { prepare(); if (playbackState == Player.STATE_ENDED) seekTo(0); play() } }
    fun next() = player?.seekToNext()
    fun previous() = player?.seekToPrevious()
    fun seek(to: Long) = player?.seekTo(to)
    fun toggleShuffle() = player?.run { shuffleModeEnabled = !shuffleModeEnabled }
    fun cycleRepeat() = player?.run { repeatMode = (repeatMode + 1) % 3 }
    fun favourite(s: Song) {
        val id = "${s.id}"
        favourites = if (id in favourites) favourites - id else favourites + id
        prefs.edit().putStringSet("fav", favourites).apply()
    }
    override fun onCleared() = MediaController.releaseFuture(future)
}

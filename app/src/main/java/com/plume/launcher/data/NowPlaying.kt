package com.plume.launcher.data

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Ce qui joue en ce moment sur le téléphone, quelle que soit l'app. */
class NowPlaying(val title: String, val artist: String, val cover: ImageBitmap?, val playing: Boolean, private val controller: MediaController) {
    val packageName: String get() = controller.packageName

    fun toggle() = controller.transportControls.run { if (playing) pause() else play() }
    fun next() = controller.transportControls.skipToNext()
    fun previous() = controller.transportControls.skipToPrevious()
}

/**
 * Suit la lecture en cours. Android ne la montre qu'aux apps qui ont l'accès aux
 * notifications (le même que pour les pastilles) ; sans lui, le flux vaut null.
 */
fun nowPlaying(context: Context): Flow<NowPlaying?> = callbackFlow {
    val manager = context.getSystemService(MediaSessionManager::class.java)
    val listener = ComponentName(context, PlumeNotificationListener::class.java)
    var current: MediaController? = null

    fun publish() { trySend(current?.let(::read)) }

    val changes = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() { current = null; publish() }
    }

    fun follow(sessions: List<MediaController>?) {
        // La session qui joue, sinon la plus récente.
        val next = sessions?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: sessions?.firstOrNull()
        if (next?.sessionToken != current?.sessionToken) {
            current?.unregisterCallback(changes)
            current = next?.also { it.registerCallback(changes) }
        }
        publish()
    }

    val sessions = MediaSessionManager.OnActiveSessionsChangedListener { follow(it) }
    // Sans l'accès aux notifications, Android refuse : le widget garde ses boutons simples.
    val allowed = runCatching {
        manager.addOnActiveSessionsChangedListener(sessions, listener)
        follow(manager.getActiveSessions(listener))
    }.isSuccess
    if (!allowed) trySend(null)
    awaitClose {
        current?.unregisterCallback(changes)
        manager.removeOnActiveSessionsChangedListener(sessions)
    }
}

private const val COVER_PX = 192

private fun read(c: MediaController): NowPlaying? {
    val m = c.metadata ?: return null
    fun text(key: String) = m.getText(key)?.toString()?.takeIf { it.isNotBlank() }
    val title = text(MediaMetadata.METADATA_KEY_TITLE) ?: text(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: return null
    val artist = text(MediaMetadata.METADATA_KEY_ARTIST) ?: text(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: text(MediaMetadata.METADATA_KEY_ALBUM)
    val cover = m.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
    return NowPlaying(title, artist.orEmpty(), cover?.let(::small), c.playbackState?.state == PlaybackState.STATE_PLAYING, c)
}

/** Certaines apps envoient des pochettes énormes : on n'en garde que la taille affichée. */
private fun small(b: Bitmap): ImageBitmap? = runCatching {
    val soft = if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b
    val k = COVER_PX.toFloat() / maxOf(soft.width, soft.height)
    (if (k < 1f) soft.scale((soft.width * k).toInt().coerceAtLeast(1), (soft.height * k).toInt().coerceAtLeast(1)) else soft).asImageBitmap()
}.getOrNull()

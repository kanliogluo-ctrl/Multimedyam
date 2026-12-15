package com.arabam.multimedya

import android.content.Context
import android.location.Location
import android.view.View
import android.widget.TextView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

object VideoKit {
    fun player(c: Context, music: Boolean = false): ExoPlayer {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 6.0) ArabamMultimedya")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000).setReadTimeoutMs(20000)
        val msf = DefaultMediaSourceFactory(DefaultDataSource.Factory(c, http))
        val rf = DefaultRenderersFactory(c).setEnableDecoderFallback(true)
        val p = ExoPlayer.Builder(c, rf).setMediaSourceFactory(msf).build()
        p.setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(if (music) C.AUDIO_CONTENT_TYPE_MUSIC else C.AUDIO_CONTENT_TYPE_MOVIE).build(), true
        )
        p.setHandleAudioBecomingNoisy(true)
        p.setWakeMode(C.WAKE_MODE_NETWORK)
        if (!music) {
            // Çözünürlüğü ekranla sınırla: eski işlemcilerde donmayı azaltır.
            val m = c.resources.displayMetrics
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                .setMaxVideoSize(maxOf(m.widthPixels, m.heightPixels), minOf(m.widthPixels, m.heightPixels)).build()
        }
        return p
    }
}

/** Hız eşiği aşılınca ve ayar kapalıysa videoyu durdurup üstüne uyarı koyar. */
class MoveGuard(private val player: () -> ExoPlayer?, private val overlay: TextView) {
    private val l: (Location?, Float) -> Unit = { _, kmh ->
        val locked = !Prefs.videoWhileMoving && kmh > 8f
        if (locked) player()?.pause()
        overlay.visibility = if (locked) View.VISIBLE else View.GONE
    }
    fun start() { SpeedHub.add(l); l(null, SpeedHub.kmh) }
    fun stop() { SpeedHub.remove(l) }
    fun recheck() { l(null, SpeedHub.kmh) }
}

object RadioHub {
    var player: ExoPlayer? = null
    var current: Item? = null
    fun get(c: Context): ExoPlayer = player ?: VideoKit.player(c.applicationContext, true).also { player = it }
}

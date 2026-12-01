package com.alzadash.car

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.SurfaceView
import android.widget.FrameLayout
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/**
 * Plays one TV channel on the car screen (4.18) with ExoPlayer, which handles HLS (.m3u8)
 * and plain streams. The car screen's safety gate covers the picture while driving; the
 * sound carries on, as with the browser.
 */
class TvView(context: Context, url: String, val name: String) : FrameLayout(context) {
    private val surface = SurfaceView(context)
    private val status = TextView(context).apply {
        setTextColor(Color.WHITE)
        textSize = 22f
        gravity = Gravity.CENTER
        setShadowLayer(6f, 0f, 0f, Color.BLACK)
        text = "Loading $name…"
    }
    private val player: ExoPlayer = ExoPlayer.Builder(context).build()

    init {
        setBackgroundColor(Color.BLACK)
        addView(surface, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
        addView(status, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        player.setVideoSurfaceView(surface)
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                status.text = when (state) {
                    Player.STATE_BUFFERING -> "Loading $name…"
                    Player.STATE_READY -> ""
                    Player.STATE_ENDED -> "$name has ended"
                    else -> status.text
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                status.text = "$name isn't available right now.\nTry another channel."
            }
        })
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.playWhenReady = true
    }

    fun release() = player.release()
}

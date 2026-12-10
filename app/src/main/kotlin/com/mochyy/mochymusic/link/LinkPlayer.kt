// LinkPlayer.kt

package com.mochyy.mochymusic.link

import android.os.Handler
import android.os.Looper
import com.mochyy.mochymusic.playback.PlayerConnection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

// the open app's player, for a paired device that plays, skips or changes something here; null while no screen is up
object LinkPlayer {
    // a screen coming up takes over from the music service's stand-in, so the two don't both follow the player
    @Volatile var connection: PlayerConnection? = null
        set(value) {
            field = value
            if (value != null) dropStandIn()
        }

    // a quiet stand-in from android auto, for a phone in the car whose own mochy screen was never opened
    @Volatile var background: PlayerConnection? = null

    // the music service makes this while it runs, for a computer steering the music after mochy's screen is gone; set and invoked on the main thread
    @Volatile private var music: (() -> PlayerConnection)? = null
    private var standIn: PlayerConnection? = null

    // mochy's music service is up, whether or not any screen is
    val musicRunning: Boolean get() = music != null

    // toggled when a controlling device taps "see video", so this phone or tv shows the video too
    private val _remoteVideo = MutableStateFlow<Boolean?>(null)
    val remoteVideo: StateFlow<Boolean?> = _remoteVideo.asStateFlow()

    fun setRemoteVideo(on: Boolean) {
        _remoteVideo.value = on
    }

    // the screen's player when there is one, then the car's, then the music service's own, made on the first ask so nobody else pays for it
    fun current(): PlayerConnection? = connection ?: background ?: onMain { standIn ?: music?.invoke()?.also { standIn = it } }

    // only the screen that set it may clear it, so a recreated activity doesn't wipe the new one's player
    fun release(connection: PlayerConnection?) {
        if (connection != null && this.connection === connection) this.connection = null
    }

    fun releaseBackground(connection: PlayerConnection?) {
        if (connection != null && background === connection) background = null
    }

    // the music service as it starts and stops, on the main thread
    fun musicStarted(make: () -> PlayerConnection) {
        music = make
    }

    fun musicStopped() {
        music = null
        dropStandIn()
    }

    private fun dropStandIn() {
        val old = standIn ?: return
        standIn = null
        old.dispose()
    }

    // the player lives on the main thread, so a link request waits there for it, briefly
    private fun <T> onMain(block: () -> T?): T? {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        val result = AtomicReference<T?>()
        val done = CountDownLatch(1)
        Handler(Looper.getMainLooper()).post {
            try {
                result.set(block())
            } finally {
                done.countDown()
            }
        }
        done.await(2, TimeUnit.SECONDS)
        return result.get()
    }
}

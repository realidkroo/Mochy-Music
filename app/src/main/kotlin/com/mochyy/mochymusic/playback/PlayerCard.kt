package com.mochyy.mochymusic.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.IntentCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.collect.ImmutableList
import com.mochyy.mochymusic.MainActivity
import com.mochyy.mochymusic.R
import timber.log.Timber

/** the player's notification: it comes up when something plays, never just because the service woke up */
@OptIn(UnstableApi::class)
internal class PlayerCard(
    private val service: MediaSessionService,
    private val session: () -> MediaSession,
) {
    private val manager = service.getSystemService(NotificationManager::class.java)
    private val main = Handler(Looper.getMainLooper())

    // a queue read back from disk doesn't count, only a song somebody started since the card was last put away
    private var hasPlayed = false

    // media3 is keeping mochy in the foreground with the real card
    private var inForeground = false

    // a play button was tapped and its song isn't here yet
    private var isWaiting = false

    private val giveUpWaiting = Runnable {
        isWaiting = false
        val player = session().player
        player.pause()
        if (player.mediaItemCount == 0) putAway() else service.onUpdateNotification(session(), false)
    }

    // a card left over from before the phone killed mochy has no player behind it any more
    private val dropLeftover = Runnable { if (!hasPlayed && !isWaiting) putAway() }

    fun start() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    MusicService.CHANNEL_ID,
                    service.getString(R.string.music_player),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
        main.postDelayed(dropLeftover, LeftoverCheckMs)
    }

    fun stop() {
        main.removeCallbacks(dropLeftover)
        putAway()
    }

    fun played() {
        hasPlayed = true
    }

    /** whether media3 may draw or move the card right now */
    fun mayUpdate(needsForeground: Boolean): Boolean {
        // letting go of the foreground while the tapped song loads could keep android from giving it back
        if (isWaiting && !needsForeground) return false
        if (needsForeground) stopWaiting()
        inForeground = hasPlayed && needsForeground
        return hasPlayed
    }

    // android ends the app when a tap on a widget or a paused card isn't answered with a notification within seconds
    fun answerStart(waitForSong: Boolean) {
        val onScreen = runCatching {
            manager.activeNotifications.firstOrNull { it.id == MusicService.NOTIFICATION_ID }?.notification
        }.getOrNull()
        runCatching { service.startForeground(MusicService.NOTIFICATION_ID, onScreen ?: placeholder()) }
            .onFailure { Timber.tag(Tag).w(it, "Android didn't let the player come to the foreground") }
        // a song that plays or was paused a moment ago already has mochy in the foreground
        if (inForeground) return
        if (waitForSong) {
            isWaiting = true
            main.removeCallbacks(giveUpWaiting)
            main.postDelayed(giveUpWaiting, SongWaitMs)
            return
        }
        if (isWaiting || session().player.playWhenReady) return
        val keep = hasPlayed && onScreen != null
        ServiceCompat.stopForeground(
            service,
            if (keep) ServiceCompat.STOP_FOREGROUND_DETACH else ServiceCompat.STOP_FOREGROUND_REMOVE,
        )
    }

    /** takes the card off the screen, and it stays off until something plays again */
    fun putAway() {
        hasPlayed = false
        inForeground = false
        stopWaiting()
        ServiceCompat.stopForeground(service, ServiceCompat.STOP_FOREGROUND_REMOVE)
        manager.cancel(MusicService.NOTIFICATION_ID)
    }

    fun provider(): MediaNotification.Provider {
        val cards = object : DefaultMediaNotificationProvider(
            service, { MusicService.NOTIFICATION_ID }, MusicService.CHANNEL_ID, R.string.music_player,
        ) {
            override fun addNotificationActions(
                mediaSession: MediaSession,
                mediaButtons: ImmutableList<CommandButton>,
                builder: NotificationCompat.Builder,
                actionFactory: MediaNotification.ActionFactory,
            ): IntArray {
                // a paused card outlives the app when the phone kills it and used to sit there for days, so it brings its own end
                val player = mediaSession.player
                val isOver = player.playbackState == Player.STATE_ENDED || player.playbackState == Player.STATE_IDLE
                if (!player.playWhenReady || isOver) builder.setTimeoutAfter(PausedCardLifeMs)
                return super.addNotificationActions(mediaSession, mediaButtons, builder, actionFactory)
            }
        }.apply { setSmallIcon(R.drawable.mochy_notification) }
        return object : MediaNotification.Provider {
            override fun createNotification(
                mediaSession: MediaSession,
                mediaButtonPreferences: ImmutableList<CommandButton>,
                actionFactory: MediaNotification.ActionFactory,
                onNotificationChangedCallback: MediaNotification.Provider.Callback,
            ): MediaNotification =
                cards.createNotification(mediaSession, mediaButtonPreferences, actionFactory) { withCover ->
                    // a cover that finishes loading after the card was put away would bring it straight back
                    if (hasPlayed) onNotificationChangedCallback.onNotificationChanged(withCover)
                }

            override fun handleCustomCommand(session: MediaSession, action: String, extras: Bundle): Boolean =
                cards.handleCustomCommand(session, action, extras)
        }
    }

    private fun stopWaiting() {
        isWaiting = false
        main.removeCallbacks(giveUpWaiting)
    }

    private fun placeholder(): Notification =
        NotificationCompat.Builder(service, MusicService.CHANNEL_ID)
            .setContentTitle(service.getString(R.string.music_player))
            .setSmallIcon(R.drawable.mochy_notification)
            .setContentIntent(
                PendingIntent.getActivity(service, 0, Intent(service, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
            .build()

    companion object {
        private const val Tag = "PlayerCard"
        private const val LeftoverCheckMs = 1_000L
        private const val SongWaitMs = 10_000L
        private const val PausedCardLifeMs = 3 * 60 * 60 * 1_000L

        /** a play button from the card, a headset or a car, the one kind of button that may start mochy from nothing */
        fun isPlayButton(intent: Intent): Boolean {
            if (intent.action != Intent.ACTION_MEDIA_BUTTON) return false
            val key = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java) ?: return false
            return key.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY ||
                key.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
                key.keyCode == KeyEvent.KEYCODE_HEADSETHOOK
        }

        fun isSwipedAway(intent: Intent): Boolean =
            intent.getBooleanExtra(MediaNotification.NOTIFICATION_DISMISSED_EVENT_KEY, false)
    }
}

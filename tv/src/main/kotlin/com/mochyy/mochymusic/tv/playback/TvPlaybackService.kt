package com.mochyy.mochymusic.tv.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.mochyy.mochymusic.tv.MochyTvApp
import com.mochyy.mochymusic.tv.R

@OptIn(UnstableApi::class)
class TvPlaybackService : MediaSessionService() {
    override fun onCreate() {
        super.onCreate()
        val notifications = DefaultMediaNotificationProvider(this)
        notifications.setSmallIcon(R.drawable.ic_mochy_mark)
        setMediaNotificationProvider(notifications)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        if (!controllerInfo.isTrusted && controllerInfo.packageName != packageName) return null
        return (application as MochyTvApp).playback.systemSession()
    }
}

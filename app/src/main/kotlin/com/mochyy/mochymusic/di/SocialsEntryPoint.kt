package com.mochyy.mochymusic.di

import com.mochyy.mochymusic.social.SharedPlaylists
import com.mochyy.mochymusic.social.Socials
import com.mochyy.mochymusic.together.Together
import com.mochyy.mochymusic.together.TogetherServers
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

// for menus and sheets that aren't tied to a view model, like show in profile or listen together sheets
@EntryPoint
@InstallIn(SingletonComponent::class)
interface SocialsEntryPoint {
    fun socials(): Socials

    fun sharedPlaylists(): SharedPlaylists

    fun together(): Together

    fun togetherServers(): TogetherServers
}

package com.mochyy.mochymusic.di

import com.mochyy.mochymusic.social.Socials
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** for menus and other composables that aren't tied to a view model, like "show on profile" in an album's menu */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface SocialsEntryPoint {
    fun socials(): Socials

    fun together(): com.mochyy.mochymusic.together.Together
}

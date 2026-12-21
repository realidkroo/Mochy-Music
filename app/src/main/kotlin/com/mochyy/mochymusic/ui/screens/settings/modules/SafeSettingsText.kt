// localized wording for SafeAppSettings specs; specs keep their stable ids, keys and English fallbacks

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.annotation.StringRes
import com.mochyy.mochymusic.R

/** title for a safe app setting id, or null to keep the spec's English fallback */
@StringRes
internal fun safeSettingTitleRes(id: String): Int? = when (id) {
    "blur" -> R.string.appearance_blur
    "progressiveblur" -> R.string.appearance_progressive_blur
    "blurquality" -> R.string.appearance_blur_quality
    "blurstrength" -> R.string.appearance_blur_strength
    "elementblur" -> R.string.customise_element_blur
    "bottombar" -> R.string.final_safe_title_bottombar
    "pureblack" -> R.string.pure_black
    "dynamictheme" -> R.string.final_safe_title_dynamictheme
    "playerstyle" -> R.string.final_safe_title_playerstyle
    "homestyle" -> R.string.final_safe_title_homestyle
    "playliststyle" -> R.string.final_safe_title_playliststyle
    "coverrounding" -> R.string.final_safe_title_coverrounding
    "playerbackground" -> R.string.final_safe_title_playerbackground
    "flagshipbackground" -> R.string.final_safe_title_flagshipbackground
    "animations" -> R.string.final_safe_title_animations
    "animationspeed" -> R.string.customise_animation_speed
    "slimnavbar" -> R.string.final_safe_title_slimnavbar
    "playerstatusbar" -> R.string.customise_top_bar
    "playernavbar" -> R.string.final_safe_title_playernavbar
    "swipedownanywhere" -> R.string.customise_swipe_down_anywhere
    "swipeupfollows" -> R.string.customise_swipe_up_follows
    "highrefreshrate" -> R.string.final_safe_title_highrefreshrate
    "lyricsmotion" -> R.string.appearance_lyrics_animation
    "lyricsbloom" -> R.string.appearance_bloom
    "lyricssoftlight" -> R.string.appearance_lyrics_soft_light
    "lyricsglow" -> R.string.final_safe_title_lyricsglow
    "lyricstextsize" -> R.string.lyrics_text_size
    "lyricslinespacing" -> R.string.lyrics_line_spacing
    "floatinglyrics" -> R.string.final_safe_title_floatinglyrics
    "carlyrics" -> R.string.final_safe_title_carlyrics
    "romanizeasmain" -> R.string.settings_romanize_as_main
    "translatelyrics" -> R.string.ps_action_translate_lyrics
    "youtubecaptiontranslation" -> R.string.settings_youtube_translations
    "synclyricstovideo" -> R.string.settings_sync_lyrics_video
    "formatbadge" -> R.string.appearance_format_badge
    "formatsamplerate" -> R.string.appearance_sample_rate
    "animatedcanvas" -> R.string.ps_cover_animated_canvas
    "canvaswifionly" -> R.string.appearance_canvas_wifi
    "canvasbestquality" -> R.string.canvas_best_quality
    "youtubebackground" -> R.string.final_safe_title_youtubebackground
    "disablevideoautoplay" -> R.string.settings_disable_video_autoplay
    "studioforvideos" -> R.string.final_safe_title_studioforvideos
    "videoquality" -> R.string.video_quality
    "skipsilence" -> R.string.playback_skip_silence
    "audionormalization" -> R.string.audio_normalization
    "persistentqueue" -> R.string.playback_save_state
    "persistentshuffle" -> R.string.settings_persistent_shuffle
    "autoloadmore" -> R.string.final_safe_title_autoloadmore
    "mixwithotherapps" -> R.string.playback_mix_other_apps
    "resumeonbluetooth" -> R.string.playback_resume_bluetooth
    "pauseonmute" -> R.string.link_setting_pause_on_mute
    "keepplayingwhenclosed" -> R.string.playback_keep_playing
    "dontskiponfailure" -> R.string.settings_dont_skip_failure
    "keepscreenon" -> R.string.menu_keep_screen_on
    "crossmixmode" -> R.string.final_safe_title_crossmixmode
    "skipblend" -> R.string.settings_blend_skips
    "offlinemode" -> R.string.settings_offline_mode
    "datasaver" -> R.string.settings_data_saver
    "datasavermobileonly" -> R.string.settings_data_saver_mobile
    "hideexplicit" -> R.string.hide_explicit
    "hidevideosongs" -> R.string.hide_video_songs
    "albumsfromlikedsongs" -> R.string.settings_albums_from_likes
    "localautometadata" -> R.string.settings_local_auto_metadata
    "hideupdatenotice" -> R.string.final_safe_title_hideupdatenotice
    "pausesearchhistory" -> R.string.pause_search_history
    "pauselistenhistory" -> R.string.pause_listen_history
    "lyricsorderoverride" -> R.string.final_safe_title_lyricsorderoverride
    "showartistdescription" -> R.string.final_safe_title_showartistdescription
    "showartistsubscribers" -> R.string.final_safe_title_showartistsubscribers
    "showmonthlylisteners" -> R.string.page_artist_monthly_listeners
    "showartistvideo" -> R.string.final_safe_title_showartistvideo
    "audioquality" -> R.string.audio_quality
    "downloadquality" -> R.string.aq_sheet_download_sub
    "preferusbdac" -> R.string.playback_usb_prefer
    "hiresoutput" -> R.string.final_safe_title_hiresoutput
    "hifiresampler" -> R.string.playback_hifi
    "spatialaudio" -> R.string.link_setting_spatial
    "musichaptics" -> R.string.experimental_music_haptics_title
    else -> null
}

/** description for a safe app setting id, or null to keep the spec's English fallback */
@StringRes
internal fun safeSettingDescriptionRes(id: String): Int? = when (id) {
    "blur" -> R.string.final_safe_desc_blur
    "progressiveblur" -> R.string.final_safe_desc_progressiveblur
    "blurquality" -> R.string.final_safe_desc_blurquality
    "blurstrength" -> R.string.final_safe_desc_blurstrength
    "elementblur" -> R.string.final_safe_desc_elementblur
    "bottombar" -> R.string.final_safe_desc_bottombar
    "pureblack" -> R.string.final_safe_desc_pureblack
    "dynamictheme" -> R.string.final_safe_desc_dynamictheme
    "playerstyle" -> R.string.final_safe_desc_playerstyle
    "homestyle" -> R.string.final_safe_desc_homestyle
    "playliststyle" -> R.string.final_safe_desc_playliststyle
    "coverrounding" -> R.string.final_safe_desc_coverrounding
    "playerbackground" -> R.string.final_safe_desc_playerbackground
    "flagshipbackground" -> R.string.final_safe_desc_flagshipbackground
    "animations" -> R.string.final_safe_desc_animations
    "animationspeed" -> R.string.final_safe_desc_animationspeed
    "slimnavbar" -> R.string.final_safe_desc_slimnavbar
    "playerstatusbar" -> R.string.final_safe_desc_playerstatusbar
    "playernavbar" -> R.string.final_safe_desc_playernavbar
    "swipedownanywhere" -> R.string.final_safe_desc_swipedownanywhere
    "swipeupfollows" -> R.string.final_safe_desc_swipeupfollows
    "highrefreshrate" -> R.string.final_safe_desc_highrefreshrate
    "lyricsmotion" -> R.string.final_safe_desc_lyricsmotion
    "lyricsbloom" -> R.string.final_safe_desc_lyricsbloom
    "lyricssoftlight" -> R.string.final_safe_desc_lyricssoftlight
    "lyricsglow" -> R.string.final_safe_desc_lyricsglow
    "lyricstextsize" -> R.string.final_safe_desc_lyricstextsize
    "lyricslinespacing" -> R.string.final_safe_desc_lyricslinespacing
    "floatinglyrics" -> R.string.final_safe_desc_floatinglyrics
    "carlyrics" -> R.string.final_safe_desc_carlyrics
    "romanizeasmain" -> R.string.final_safe_desc_romanizeasmain
    "translatelyrics" -> R.string.final_safe_desc_translatelyrics
    "youtubecaptiontranslation" -> R.string.final_safe_desc_youtubecaptiontranslation
    "synclyricstovideo" -> R.string.final_safe_desc_synclyricstovideo
    "formatbadge" -> R.string.final_safe_desc_formatbadge
    "formatsamplerate" -> R.string.final_safe_desc_formatsamplerate
    "animatedcanvas" -> R.string.final_safe_desc_animatedcanvas
    "canvaswifionly" -> R.string.final_safe_desc_canvaswifionly
    "canvasbestquality" -> R.string.final_safe_desc_canvasbestquality
    "youtubebackground" -> R.string.final_safe_desc_youtubebackground
    "disablevideoautoplay" -> R.string.final_safe_desc_disablevideoautoplay
    "studioforvideos" -> R.string.final_safe_desc_studioforvideos
    "videoquality" -> R.string.final_safe_desc_videoquality
    "skipsilence" -> R.string.final_safe_desc_skipsilence
    "audionormalization" -> R.string.final_safe_desc_audionormalization
    "persistentqueue" -> R.string.final_safe_desc_persistentqueue
    "persistentshuffle" -> R.string.final_safe_desc_persistentshuffle
    "autoloadmore" -> R.string.final_safe_desc_autoloadmore
    "mixwithotherapps" -> R.string.final_safe_desc_mixwithotherapps
    "resumeonbluetooth" -> R.string.final_safe_desc_resumeonbluetooth
    "pauseonmute" -> R.string.final_safe_desc_pauseonmute
    "keepplayingwhenclosed" -> R.string.final_safe_desc_keepplayingwhenclosed
    "dontskiponfailure" -> R.string.final_safe_desc_dontskiponfailure
    "keepscreenon" -> R.string.final_safe_desc_keepscreenon
    "crossmixmode" -> R.string.final_safe_desc_crossmixmode
    "skipblend" -> R.string.final_safe_desc_skipblend
    "offlinemode" -> R.string.final_safe_desc_offlinemode
    "datasaver" -> R.string.final_safe_desc_datasaver
    "datasavermobileonly" -> R.string.final_safe_desc_datasavermobileonly
    "hideexplicit" -> R.string.final_safe_desc_hideexplicit
    "hidevideosongs" -> R.string.final_safe_desc_hidevideosongs
    "albumsfromlikedsongs" -> R.string.final_safe_desc_albumsfromlikedsongs
    "localautometadata" -> R.string.final_safe_desc_localautometadata
    "hideupdatenotice" -> R.string.final_safe_desc_hideupdatenotice
    "pausesearchhistory" -> R.string.final_safe_desc_pausesearchhistory
    "pauselistenhistory" -> R.string.final_safe_desc_pauselistenhistory
    "lyricsorderoverride" -> R.string.final_safe_desc_lyricsorderoverride
    "showartistdescription" -> R.string.final_safe_desc_showartistdescription
    "showartistsubscribers" -> R.string.final_safe_desc_showartistsubscribers
    "showmonthlylisteners" -> R.string.final_safe_desc_showmonthlylisteners
    "showartistvideo" -> R.string.final_safe_desc_showartistvideo
    "audioquality" -> R.string.final_safe_desc_audioquality
    "downloadquality" -> R.string.final_safe_desc_downloadquality
    "preferusbdac" -> R.string.final_safe_desc_preferusbdac
    "hiresoutput" -> R.string.final_safe_desc_hiresoutput
    "hifiresampler" -> R.string.final_safe_desc_hifiresampler
    "spatialaudio" -> R.string.final_safe_desc_spatialaudio
    "musichaptics" -> R.string.final_safe_desc_musichaptics
    else -> null
}

/** localized label for a stored choice value in a safe app setting, or null to keep the spec's fallback */
@StringRes
internal fun safeSettingOptionRes(settingId: String, value: String): Int? = when (settingId) {
    "blurquality" -> when (value) {
        "LOW" -> R.string.appearance_low
        "HIGH" -> R.string.appearance_high
        else -> null
    }
    "bottombar" -> when (value) {
        "FROSTED" -> R.string.final_safe_opt_frosted
        "MODULE" -> R.string.final_player_style_module
        else -> null
    }
    "playerstyle" -> when (value) {
        "FLAGSHIP" -> R.string.final_player_style_flagship
        "TURNTABLE" -> R.string.ps_cover_turntable
        "POSTER" -> R.string.final_player_style_poster
        "TIMELINE" -> R.string.final_player_style_timeline
        "LYRICS" -> R.string.final_player_style_lyrics_stage
        "IPOD" -> R.string.final_player_style_ipod
        "BEDSIDE_TILES" -> R.string.final_player_style_bedside
        "MODULE" -> R.string.final_player_style_module
        else -> null
    }
    "homestyle" -> when (value) {
        "MOCHYY" -> R.string.final_home_style_mochyy
        "LISTEN_NOW" -> R.string.final_home_style_listen_now
        "HOP_IN" -> R.string.home_hop_in
        else -> null
    }
    "playliststyle" -> when (value) {
        "FLOW" -> R.string.final_playlist_style_flow
        "CLASSIC" -> R.string.ps_ipod_classic
        "MINIMAL" -> R.string.final_playlist_style_minimal
        else -> null
    }
    "playerbackground", "flagshipbackground" -> when (value) {
        "AMBIENT" -> R.string.ps_studio_bg_ambient
        "APPLE_MUSIC" -> R.string.song_share_card_bg_blurred
        "COVER_GRADIENT" -> R.string.ps_studio_bg_cover_gradient
        "DARK_GRADIENT" -> R.string.ps_studio_bg_dark_gradient
        "SOLID" -> R.string.ps_studio_bg_solid
        else -> null
    }
    "lyricsmotion" -> when (value) {
        "MOTION" -> R.string.appearance_style_1
        "LEGACY" -> R.string.appearance_style_2
        "BORING" -> R.string.customise_style_boring
        "PLAIN" -> R.string.customise_style_plain
        else -> null
    }
    "videoquality" -> when (value) {
        "AUTO" -> R.string.video_quality_auto
        "Q2160" -> R.string.final_safe_opt_2160p
        "Q1440" -> R.string.final_safe_opt_1440p
        "Q1080" -> R.string.final_safe_opt_1080p
        "Q720" -> R.string.final_safe_opt_720p
        "Q480" -> R.string.final_safe_opt_480p
        "Q360" -> R.string.final_safe_opt_360p
        else -> null
    }
    "crossmixmode" -> when (value) {
        "CROSSMIX" -> R.string.xmix_crossmix
        "AUTO_CROSSFADE" -> R.string.link_transition_auto
        "MANUAL_CROSSFADE" -> R.string.xmix_manual
        "OFF" -> R.string.link_transition_off
        else -> null
    }
    "audioquality" -> when (value) {
        "AUTO" -> R.string.audio_quality_auto
        "LOW" -> R.string.audio_quality_low
        "MEDIUM" -> R.string.audio_quality_medium
        "HIGH" -> R.string.audio_quality_high
        "LOSSLESS" -> R.string.web_quality_lossless
        "HI_RES_LOSSLESS" -> R.string.web_quality_hires
        "DOLBY_ATMOS" -> R.string.final_safe_opt_dolby_atmos
        else -> null
    }
    "downloadquality" -> when (value) {
        "HIGH" -> R.string.aq_quality_high
        "MEDIUM" -> R.string.aq_quality_medium
        "LOW" -> R.string.aq_quality_low
        else -> null
    }
    else -> null
}

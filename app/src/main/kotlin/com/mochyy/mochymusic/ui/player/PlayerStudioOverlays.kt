package com.mochyy.mochymusic.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.mochyy.mochymusic.LocalArtworkColor
import com.mochyy.mochymusic.constants.ButtonStyleKey
import com.mochyy.mochymusic.constants.FlagshipTransportLayout
import com.mochyy.mochymusic.constants.LockScreenStyle
import com.mochyy.mochymusic.constants.PlayerBackgroundStyle
import com.mochyy.mochymusic.constants.PlayerBottomBarStyle
import com.mochyy.mochymusic.constants.PlayerCoverStyle
import com.mochyy.mochymusic.constants.PlayerEndTimestamp
import com.mochyy.mochymusic.constants.PlayerEndTimestampKey
import com.mochyy.mochymusic.constants.PlayerStyle
import com.mochyy.mochymusic.constants.SeekBarStyleKey
import com.mochyy.mochymusic.constants.ShowBigDiscStylesKey
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.modules.skin.ModuleStyle
import com.mochyy.mochymusic.ui.component.ButtonStyle
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.SeekBarStyle
import com.mochyy.mochymusic.ui.component.TransportColors
import com.mochyy.mochymusic.ui.player.lockscreen.LockScreenEditSheet
import com.mochyy.mochymusic.ui.player.menu.SkinCustomiseSheet
import com.mochyy.mochymusic.ui.player.studio.ModuleEditOverlay
import com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction
import com.mochyy.mochymusic.ui.player.studio.PlayerMenuLayout
import com.mochyy.mochymusic.ui.player.studio.PlayerSelectorOverlay
import com.mochyy.mochymusic.ui.player.studio.PlayerStudioState
import com.mochyy.mochymusic.ui.player.studio.StudioCapture
import com.mochyy.mochymusic.ui.player.studio.StudioEditOverlay
import com.mochyy.mochymusic.ui.player.studio.StudioParts
import com.mochyy.mochymusic.ui.player.studio.StudioSheet
import com.mochyy.mochymusic.ui.player.studio.StudioSheets
import com.mochyy.mochymusic.ui.player.studio.StudioStage
import com.mochyy.mochymusic.ui.player.studio.StyleSheets
import com.mochyy.mochymusic.ui.player.styles.ModuleEditorState
import com.mochyy.mochymusic.ui.player.styles.StyleActions
import com.mochyy.mochymusic.ui.screens.settings.modules.modulePageRoute
import com.mochyy.mochymusic.ui.theme.ArtworkPalette
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference

// isolates studio selector, edit overlays, and artwork palette reads so normal playback skips them completely
@Composable
internal fun PlayerStudioOverlays(
    studio: PlayerStudioState,
    studioParts: StudioParts,
    studioCapture: StudioCapture,
    morphingGlassState: GlassState,
    playerStyle: PlayerStyle,
    playerStyles: List<PlayerStyle>,
    moduleStyles: List<ModuleStyle>,
    firstModuleStyle: Int,
    styleIndex: (PlayerStyle) -> Int,
    onPlayerStyleChange: (PlayerStyle) -> Unit,
    styleActions: StyleActions,
    moduleEditor: ModuleEditorState,
    isFlagship: Boolean,
    coverStyle: PlayerCoverStyle,
    shownCoverStyle: PlayerCoverStyle,
    onCoverStyle: (PlayerCoverStyle) -> Unit,
    backgroundStyle: PlayerBackgroundStyle,
    onBackgroundStyle: (PlayerBackgroundStyle) -> Unit,
    menuLayout: PlayerMenuLayout,
    barStyle: PlayerBottomBarStyle,
    onBarStyle: (PlayerBottomBarStyle) -> Unit,
    transportLayout: FlagshipTransportLayout,
    onTransportLayout: (FlagshipTransportLayout) -> Unit,
    isMenuActionActive: (PlayerMenuAction) -> Boolean,
    moduleCustomiseOpen: Boolean,
    onModuleCustomiseOpenChange: (Boolean) -> Unit,
    lockEditTarget: Pair<LockScreenStyle, ModuleStyle?>?,
    onLockEditTargetChange: (Pair<LockScreenStyle, ModuleStyle?>?) -> Unit,
    lockModuleCustomise: ModuleStyle?,
    onLockModuleCustomiseChange: (ModuleStyle?) -> Unit,
) {
    val studioActive by remember(studio) {
        derivedStateOf { studio.engaged || studio.sheet != null }
    }
    if (!studioActive && !moduleCustomiseOpen && lockEditTarget == null && lockModuleCustomise == null) {
        return
    }

    PlayerSelectorOverlay(
        studio = studio,
        styles = playerStyles,
        onSet = { index, velocity ->
            val style = playerStyles[index]
            val moduleStyle = moduleStyles.getOrNull(index - firstModuleStyle)
            val repicked = moduleStyle != null && moduleStyle != ActiveSkin.style
            moduleStyle?.let { ActiveSkin.pick(it.key) }
            val restyled = style != playerStyle || repicked
            if (style != playerStyle) onPlayerStyleChange(style)
            studio.settleOn(index, restyled, velocity = velocity)
        },
        onEdit = { focused ->
            val moduleStyle = moduleStyles.getOrNull(focused - firstModuleStyle)
            if (moduleStyle != null) {
                val repicked = moduleStyle != ActiveSkin.style
                ActiveSkin.pick(moduleStyle.key)
                if (playerStyle != PlayerStyle.MODULE) onPlayerStyleChange(PlayerStyle.MODULE)
                val editor = moduleStyle.player.editor
                if (moduleStyle.player.edit.isNotEmpty()) {
                    studio.livePage = focused
                    studio.go(StudioStage.EDIT)
                } else if (editor != null) {
                    styleActions.onOpenRoute(modulePageRoute(moduleStyle.skin.moduleId, editor))
                } else {
                    studio.settleOn(focused, repicked || playerStyle != PlayerStyle.MODULE) {
                        onModuleCustomiseOpenChange(true)
                    }
                }
            } else if (playerStyles.getOrNull(focused) == PlayerStyle.POSTER) {
                val restyled = playerStyle != PlayerStyle.POSTER
                if (restyled) onPlayerStyleChange(PlayerStyle.POSTER)
                studio.settleOn(focused, restyled) { studio.openSheet(StudioSheet.POSTER) }
            } else if (playerStyles.getOrNull(focused) == PlayerStyle.IPOD) {
                val restyled = playerStyle != PlayerStyle.IPOD
                if (restyled) onPlayerStyleChange(PlayerStyle.IPOD)
                studio.settleOn(focused, restyled) { studio.openSheet(StudioSheet.IPOD) }
            } else if (playerStyles.getOrNull(focused)?.isBedside == true) {
                val bedside = playerStyles[focused]
                val restyled = playerStyle != bedside
                if (restyled) onPlayerStyleChange(bedside)
                studio.settleOn(focused, restyled) { studio.openSheet(StudioSheet.BEDSIDE) }
            } else if (playerStyles.getOrNull(focused) == PlayerStyle.TURNTABLE) {
                val restyled = playerStyle != PlayerStyle.TURNTABLE
                if (restyled) onPlayerStyleChange(PlayerStyle.TURNTABLE)
                studio.settleOn(focused, restyled) { studio.openSheet(StudioSheet.DISC_LABEL) }
            } else {
                val style = playerStyles.getOrNull(focused)?.takeIf { it.hasFullEditor } ?: PlayerStyle.FLAGSHIP
                if (playerStyle != style) onPlayerStyleChange(style)
                studio.livePage = styleIndex(style)
                studio.go(StudioStage.EDIT)
            }
        },
        onEditLock = { lockStyle, moduleStyle ->
            onLockEditTargetChange(lockStyle to moduleStyle)
        },
    )

    if (playerStyle == PlayerStyle.POSTER || playerStyle == PlayerStyle.IPOD || playerStyle.isBedside) {
        StyleSheets(studio)
    }

    if (moduleCustomiseOpen) {
        SkinCustomiseSheet(onDismiss = { onModuleCustomiseOpenChange(false) })
    }

    lockEditTarget?.let { (lockStyle, moduleStyle) ->
        LockScreenEditSheet(
            onDismiss = { onLockEditTargetChange(null) },
            lockStyle = lockStyle,
            moduleStyle = moduleStyle,
            onOpenModuleOptions = { target ->
                val editor = target.player.editor
                if (editor != null) {
                    styleActions.onOpenRoute(modulePageRoute(target.skin.moduleId, editor))
                } else {
                    onLockModuleCustomiseChange(target)
                }
            },
        )
    }

    lockModuleCustomise?.let { target ->
        SkinCustomiseSheet(
            onDismiss = { onLockModuleCustomiseChange(null) },
            targetStyle = target,
        )
    }

    if (playerStyle.flagshipFamily) {
        val (showBigDiscStyles) = rememberPreference(ShowBigDiscStylesKey, defaultValue = false)
        val coverStyles = remember(showBigDiscStyles, coverStyle) {
            PlayerCoverStyle.entries
                .filter { it != PlayerCoverStyle.TURNTABLE }
                .filter { style ->
                    showBigDiscStyles ||
                        !(style == PlayerCoverStyle.DISC_BIG_FULL || style == PlayerCoverStyle.DISC_BIG_LABEL) ||
                        style == coverStyle
                }
        }
        val backgroundStyles = remember { PlayerBackgroundStyle.entries.toList() }
        var seekBarStyle by rememberEnumPreference(SeekBarStyleKey, SeekBarStyle.DEFAULT)
        var buttonStyle by rememberEnumPreference(ButtonStyleKey, ButtonStyle.DEFAULT)
        val endTimestamp by rememberEnumPreference(PlayerEndTimestampKey, PlayerEndTimestamp.END_TIME)
        val artworkColor = LocalArtworkColor.current
        val artworkPalette = remember(artworkColor) { ArtworkPalette.from(artworkColor) }

        if (playerStyle == PlayerStyle.MODULE) {
            ModuleEditOverlay(studio, moduleEditor, morphingGlassState)
        }
        if (playerStyle.hasFullEditor) {
            StudioEditOverlay(
                parts = studioParts,
                glassState = morphingGlassState,
                capture = studioCapture,
                coverStyles = coverStyles,
                coverStyle = coverStyle,
                onCoverStyle = onCoverStyle,
                backgroundStyles = backgroundStyles,
                backgroundStyle = backgroundStyle,
                onBackgroundStyle = onBackgroundStyle,
                menuLayout = menuLayout,
                seekBarStyle = seekBarStyle,
                endTimestamp = endTimestamp,
                barStyles = PlayerBottomBarStyle.entries,
                barStyle = barStyle,
                onBarStyle = onBarStyle,
                isMenuActionActive = isMenuActionActive,
            )
        }
        StudioSheets(
            studio = studio,
            coverStyle = shownCoverStyle,
            buttonStyle = buttonStyle,
            onButtonStyle = { buttonStyle = it },
            seekBarStyle = seekBarStyle,
            onSeekBarStyle = { seekBarStyle = it },
            menuLayout = menuLayout,
            transportLayout = if (isFlagship) transportLayout else null,
            onTransportLayout = onTransportLayout,
            transportColors = TransportColors(
                accent = artworkPalette.accent,
                onAccent = artworkPalette.onAccent,
                container = artworkPalette.container,
                onContainer = artworkPalette.onContainer,
            ),
        )
    }
}

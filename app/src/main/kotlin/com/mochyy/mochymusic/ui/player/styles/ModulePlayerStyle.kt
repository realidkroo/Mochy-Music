// a look module's own player, drawn from its layout with the parts every style shares: the frame, the menu, the riding songs, sized to the screen it was made for (docs/wiki, player pages)

package com.mochyy.mochymusic.ui.player.styles

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalAppContentObscured
import com.mochyy.mochymusic.LocalArtworkColor
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.ui.component.lightened
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.modules.skin.CoverShape
import com.mochyy.mochymusic.modules.skin.MenuSide
import com.mochyy.mochymusic.modules.skin.ModuleSkin
import com.mochyy.mochymusic.modules.skin.ModuleStyle
import com.mochyy.mochymusic.modules.skin.ProgressStyle
import com.mochyy.mochymusic.modules.skin.SkinAlign
import com.mochyy.mochymusic.modules.skin.SkinBackground
import com.mochyy.mochymusic.modules.skin.SkinBlock
import com.mochyy.mochymusic.modules.skin.SkinMenuButton
import com.mochyy.mochymusic.modules.skin.SkinColor
import com.mochyy.mochymusic.modules.skin.SkinCondition
import com.mochyy.mochymusic.modules.skin.SkinFlag
import com.mochyy.mochymusic.modules.skin.SkinPictureSource
import com.mochyy.mochymusic.modules.skin.SkinPlayer
import com.mochyy.mochymusic.modules.skin.SkinText
import com.mochyy.mochymusic.modules.skin.StackAlign
import com.mochyy.mochymusic.modules.skin.skinColor
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.damageBoundary
import com.mochyy.mochymusic.ui.component.shaderEffect
import com.mochyy.mochymusic.ui.player.CarouselPictures
import com.mochyy.mochymusic.ui.player.SongCarousel
import com.mochyy.mochymusic.ui.player.menu.SkinCustomiseSheet
import com.mochyy.mochymusic.utils.makeTimeString
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** the module style a selector card or an editor page draws, instead of the one picked for the player */
val LocalModuleStyle = staticCompositionLocalOf<ModuleStyle?> { null }

/** what every block reads: the song, the clocks, the colours, the module's settings and the player's own controls */
@Stable
internal class SkinContext(
    val style: ModuleStyle,
    val skin: ModuleSkin,
    val layout: SkinPlayer,
    val tones: StyleTones,
    val track: StyleTrack,
    val position: LivePosition,
    val lyricsPosition: LivePosition,
    val duration: Long,
    val carousel: SongCarousel?,
    val lyrics: StyleLyrics,
    val preview: Boolean,
    val cover: Color,
    val accent: Color,
    val values: Map<String, String>,
    val pulse: SkinPulse,
    val actions: StyleActions,
    val openMenu: () -> Unit,
    val openCustomise: () -> Unit,
    /** the player's own state for the built-in @ conditions */
    val live: SkinLive,
    /** where event animations hear about songs, play, pause, likes and beats; null when nothing listens */
    val events: SkinEvents?,
    val landscape: Boolean,
    /** the captured backdrop a frosted box blurs, null when no box asks for one */
    val glass: GlassState?,
    /** the stream's words for {codec}, {kbps} and friends, null when no text names them */
    val audio: SkinAudio? = null,
    /** the live queue snapshot, null when nothing in the layout reads upcoming songs */
    val queue: SkinQueue? = null,
    /** where the lyrics are this frame, for the lyrics placeholders, clocks, events and shaders */
    val lyricClock: LyricClock,
    /** how much bigger than mochy's own dp the blocks are drawn */
    val scale: Float = 1f,
    /** the player editor, while it can come up over this player */
    val editor: ModuleEditorState? = null,
    /** the song's facts for {about}, {genres} and friends, null when no text names them */
    val songInfo: SkinSongInfo? = null,
    /** true when rendered on the lock screen: blocks navigation, links, menus and settings changes while locked */
    val lockScreen: Boolean = false,
    /** which of the player's pages these blocks are on, null on the player itself */
    val page: SkinPageState? = null,
    /** where the cover hands its picture to the background to be flipped under it, null when no cover asks */
    val mirror: CoverMirror? = null,
) {
    /** a size that stays mochy's own however the blocks are scaled, for what lines up with the chevron */
    fun fixed(size: Dp): Dp = size / scale

    fun color(color: SkinColor): Color = when (color) {
        is SkinColor.Fixed -> color.color
        SkinColor.Ink -> tones.ink
        SkinColor.InkSoft -> tones.inkSoft
        SkinColor.Played -> tones.played
        SkinColor.Remaining -> tones.remaining
        SkinColor.Chip -> tones.chip
        SkinColor.Cover -> cover
        SkinColor.Accent -> accent
        is SkinColor.Light -> cover.lightened(color.alpha)
        // a setting can't point at another setting, so this never loops
        is SkinColor.Setting -> skinColor(values[color.key])?.takeIf { it !is SkinColor.Setting }?.let(::color) ?: color(color.fallback)
    }

    /** whether a block's "when" holds for the module's settings and the player as they are now */
    fun holds(condition: SkinCondition?): Boolean {
        condition ?: return true
        val flag = if (condition.key.startsWith("@")) SkinFlag.of(condition.key) else null
        val value = if (flag != null) flagOn(flag).toString() else values[condition.key]?.trim()
        val matches = if (condition.value == null) {
            !value.isNullOrEmpty() && !value.equals("false", ignoreCase = true) && value != "0"
        } else {
            value.equals(condition.value, ignoreCase = true)
        }
        return matches != condition.negate
    }

    // reading these only where a condition names them keeps play and pause from recomposing blocks that don't care
    private fun flagOn(flag: SkinFlag): Boolean = when (flag) {
        SkinFlag.Playing -> live.playing
        SkinFlag.Paused -> !live.playing
        SkinFlag.Liked -> live.liked
        SkinFlag.Shuffle -> live.shuffle
        SkinFlag.Repeat -> live.repeat
        SkinFlag.RepeatOne -> live.repeatOne
        SkinFlag.Lyrics -> lyrics.lines.isNotEmpty()
        SkinFlag.Landscape -> landscape
        SkinFlag.Singing -> live.singing
        SkinFlag.HasNext -> queue?.hasNext == true
        SkinFlag.HasPrev -> queue?.hasPrev == true
        SkinFlag.Lossless -> audio?.isLossless == true
        SkinFlag.About -> songInfo?.hasAbout == true
        SkinFlag.LyricsPage -> page?.name == LyricsPageName
        SkinFlag.QueuePage -> page?.name == QueuePageName
        SkinFlag.ControlsHidden -> page?.controls?.hidden == true
        SkinFlag.Autoplay -> live.autoplay
        SkinFlag.Mix -> live.mix
        SkinFlag.Torch -> PhoneTorch.isOn
    }
}

@Composable
internal fun ModulePlayerStyle(
    actions: StyleActions,
    modifier: Modifier,
    preview: Boolean,
    lockScreen: Boolean = false,
) {
    // the look can go off a frame before the player falls back to the flagship; nothing is drawn for that frame
    val style = (LocalModuleStyle.current ?: (if (lockScreen) ActiveSkin.lockStyle else ActiveSkin.style) ?: return).facingWindow()
    val skin = style.skin
    val layout = style.player
    var customiseOpen by remember { mutableStateOf(false) }
    val openMenu = remember { mutableStateOf({}) }
    // what someone is dragging in the editor shows at once, before it's kept
    val editor = if (lockScreen) null else LocalModuleEditor.current?.takeIf { !preview }
    val values = editor?.let { style.values + it.overrides } ?: style.values
    val context = rememberSkinContext(
        style, actions, preview, rememberStyleCarousel(preview), values,
        openMenu = if (lockScreen) ({}) else ({ openMenu.value() }),
        openCustomise = if (lockScreen) ({}) else ({ customiseOpen = true }),
        editor = editor,
        lockScreen = lockScreen,
    )
    val tones = context.tones
    val scale = context.scale
    val morph = LocalPlayerMorph.current.takeIf { !preview && !lockScreen }
    val background: (@Composable BoxScope.() -> Unit)? = when {
        layout.background == SkinBackground.Tones -> null
        morph == null -> { { SkinBackdrop(context) } }
        // comes in over the mini player's glass the way the flagship's does, solid by the time the sheet has left the pill
        else -> { { Box(Modifier.fillMaxSize().graphicsLayer { alpha = morph.ground() }) { SkinBackdrop(context) } } }
    }
    // which of the layout's surfaces is fullscreen, kept over the swap between the layout and the fullscreen copy
    val surfaceStage = remember(layout) { SurfaceStage() }
    StyleFrame(preview, modifier, tones, background) { landscape, menuOpen, setMenuOpen ->
        openMenu.value = { if (!lockScreen) setMenuOpen(true) }
        // the corner every editor tile is measured from
        Box(Modifier.fillMaxSize().editRoot(editor))
        val insets = styleInsets(landscape)
        // over the playhead split there's no backdrop slot, so the layers go in here, still behind the blocks
        if (layout.background == SkinBackground.Tones && layout.layers.isNotEmpty()) SkinLayers(context)
        CompositionLocalProvider(LocalSurfaceStage provides surfaceStage) {
            PlayerFont(skin.moduleId) {
                ScaledContent(scale) {
                    // a surface gone fullscreen covers the layout and its header, the chevron still over it; disabled on lock screen so a surface can never hijack the keyguard
                    val full = if (lockScreen) null else surfaceStage.full?.takeIf { !preview }
                    if (full != null) {
                        SurfaceFullscreenHost(full, context, insets)
                    } else {
                        SkinBeside(context, insets) { SkinBody(context, it) }
                        SkinHeader(context, insets)
                    }
                }
            }
        }
        if (!lockScreen) {
            val button = layout.menuButton
            val buttonTones = remember(tones, button, context.cover, context.accent) {
                tones.copy(
                    chip = button.fill?.let(context::color) ?: tones.chip,
                    ink = button.color?.let(context::color) ?: tones.ink,
                )
            }
            val chevron = rememberChevronArt(button, context)
            val side = if (button.side == MenuSide.Start) insets.start else insets.end
            val customMenuStyle = layout.menuStyle ?: ActiveSkin.menuStyle?.style
            val menuExtras = rememberSkinMenuExtras(context) + listOfNotNull(rememberSurfaceMenuItem(surfaceStage, context))
            Box(Modifier.fillMaxSize().comesIn(morph)) {
            if (customMenuStyle != null) {
                SkinBubbleMenu(
                    open = menuOpen,
                    onOpenChange = setMenuOpen,
                    context = context,
                    style = customMenuStyle,
                    end = 22.dp + side,
                    edge = if (customMenuStyle.atBottom) insets.bottom + 20.dp else insets.top + 20.dp,
                    buttonSize = MenuButton,
                    showButton = button.side != MenuSide.Hidden,
                    extras = menuExtras,
                    atStart = button.side == MenuSide.Start,
                    buttonTones = buttonTones,
                    chevron = chevron,
                )
            } else {
                StyleMenu(
                    open = menuOpen, onOpenChange = setMenuOpen, tones = tones, actions = actions,
                    atBottom = false,
                    end = 22.dp + side, edge = insets.top + 20.dp, buttonSize = MenuButton,
                    showButton = button.side != MenuSide.Hidden,
                    extras = menuExtras,
                    atStart = button.side == MenuSide.Start,
                    buttonTones = buttonTones,
                    chevron = chevron,
                )
            }
            }
            if (customiseOpen) SkinCustomiseSheet(onDismiss = { customiseOpen = false })
            // over everything, the chevron too, so while the editor is up only the tiles answer a finger
            ModuleEditTiles(context, editor)
        }
    }
}

// the menuButton's own art, size, corner and ring, or null for mochy's plain arrow
@Composable
private fun rememberChevronArt(button: SkinMenuButton, context: SkinContext): ChevronArt? {
    val ink = button.color?.let(context::color)
    val ring = button.strokeColor?.let(context::color)
    return remember(button, context.skin, ink, ring) {
        val plain = button.image == null && button.imageOpen == null && button.size == null && button.corner == null &&
            button.stroke == null && button.turns
        if (plain) return@remember null
        ChevronArt(
            picture = button.image?.let(context.skin::resolve),
            pictureOpen = button.imageOpen?.let(context.skin::resolve),
            size = button.size,
            shape = button.corner?.let { RoundedCornerShape(it) } ?: CircleShape,
            // a picture keeps its own colours unless the module names one for the chevron
            tint = ink,
            scale = button.imageScale,
            turns = button.turns,
            ring = button.stroke?.takeIf { it > 0.dp }?.let { BorderStroke(it, ring ?: Color.White.copy(alpha = 0.2f)) },
        )
    }
}

/** everything inside drawn [factor] times mochy's own size: every dp and sp, so a layout made for one screen fits another */
@Composable
internal fun ScaledContent(factor: Float, content: @Composable () -> Unit) {
    if (factor == 1f) {
        content()
        return
    }
    val density = LocalDensity.current
    val scaled = remember(density, factor) { Density(density.density * factor, density.fontScale) }
    CompositionLocalProvider(LocalDensity provides scaled, content = content)
}

/** everything a module layout's blocks read, for the player and the mini player alike: the song, its clocks, the music, the lyrics, the colours and the settings */
@Composable
internal fun rememberSkinContext(
    style: ModuleStyle,
    actions: StyleActions,
    preview: Boolean,
    carousel: SongCarousel?,
    values: Map<String, String>,
    openMenu: () -> Unit,
    openCustomise: () -> Unit,
    editor: ModuleEditorState? = null,
    lockScreen: Boolean = false,
    page: SkinPageState? = null,
): SkinContext {
    val skin = style.skin
    val layout = style.player
    val tones = rememberStyleTones()
    val track = rememberStyleTrack()
    val position = rememberLivePosition(preview = preview)
    val lyricsPosition = position.withLyricsOffset()
    val duration = rememberDurationMs()
    // a layout without lyrics never fetches or parses any, unless one of its shaders reads the sung line
    val shaderLyrics = skin.playerShaders.any { file -> ActiveSkin.shader(skin.moduleId, file)?.declared?.any { it in LyricUniformNames } == true }
    val lyrics = if (layout.lyrics || shaderLyrics) rememberStyleLyrics(readings = !preview) else NoLyrics
    val lyricClock = rememberLyricClock(lyrics.lines, lyricsPosition)
    // a still layout never starts the clock at all
    val pulse = rememberSkinPulse(needed = remember(layout) { layout.moves }, preview = preview, always = layout.alwaysMoves)
    val live = rememberSkinLive(layout.flags, preview, lyricClock)
    val events = rememberSkinEvents(layout.events, pulse, preview, lyricClock)
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    // a frosted box blurs the player's own backdrop, captured only when one asks and never in the small preview
    val glass = if (layout.frosted && !preview) remember { GlassState() } else null
    // a tones background is drawn by the shared frame, with no place to put a mirror in
    val mirror = if (layout.mirrors && layout.background != SkinBackground.Tones) remember { CoverMirror() } else null
    val audio = rememberSkinAudio(needed = layout.audio, preview = preview)
    val queue = rememberSkinQueue(needed = layout.queue, preview = preview)
    val songInfo = rememberSkinSongInfo(needed = layout.songInfo, preview = preview)
    // fitted to the phone's short side, so turning it sideways keeps the blocks their size instead of blowing them up to the long one
    val configuration = LocalConfiguration.current
    val scale = layout.size.factor(minOf(configuration.screenWidthDp, configuration.screenHeightDp).toFloat(), values)
    return SkinContext(
        style, skin, layout, tones, track, position, lyricsPosition, duration, carousel, lyrics, preview,
        cover = LocalArtworkColor.current, accent = MaterialTheme.colorScheme.primary,
        values = values, pulse = pulse, actions = actions,
        openMenu = openMenu, openCustomise = openCustomise,
        live = live, events = events, landscape = landscape, glass = glass, audio = audio, queue = queue,
        lyricClock = lyricClock, scale = scale, editor = editor, songInfo = songInfo,
        lockScreen = lockScreen, page = page, mirror = mirror,
    )
}

// the look's font on everything the module draws, when its font stays on the player instead of the whole app
@Composable
internal fun PlayerFont(moduleId: String, content: @Composable () -> Unit) {
    val family = ActiveSkin.playerFont(moduleId)
    if (family == null) {
        content()
        return
    }
    androidx.compose.material3.ProvideTextStyle(LocalTextStyle.current.copy(fontFamily = family), content)
}

/** this style laid out for the way the window is turned, the same one when the module has a single layout */
@Composable
internal fun ModuleStyle.facingWindow(): ModuleStyle {
    val sideways = com.mochyy.mochymusic.ui.utils.isLandscapeWindow()
    val big = com.mochyy.mochymusic.ui.utils.isWideLayout()
    return remember(this, sideways, big) {
        val player = player.facing(sideways, big)
        if (player === this.player) this else ModuleStyle(key, skin, player, name, sub, values)
    }
}

/** what stands at the player's side, and [content] in the room it leaves, told which edges of the screen it still touches */
@Composable
internal fun SkinBeside(context: SkinContext, insets: StyleInsets, content: @Composable (StyleInsets) -> Unit) {
    val side = context.layout.side
    if (side == null) {
        content(insets)
        return
    }
    val rest = remember(insets.top, insets.end, insets.bottom) { StyleInsets(start = 0.dp, top = insets.top, end = insets.end, bottom = insets.bottom) }
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier.weight(side.share).fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ColumnBlocks(side.blocks, context)
        }
        // a tablet has more height than the words and buttons need, so they keep to the middle of it
        Box(Modifier.weight(1f - side.share).then(side.tallest?.let { Modifier.heightIn(max = it) } ?: Modifier).fillMaxHeight()) { content(rest) }
    }
}

// the blocks top to bottom, scrolling when the module asks and they don't fit
@Composable
private fun SkinBody(context: SkinContext, insets: StyleInsets) {
    val layout = context.layout
    val strip = layout.controls
    if (strip == null) {
        SkinColumn(context, insets, Modifier.fillMaxSize(), foot = context.fixed(insets.bottom + 24.dp))
        return
    }
    // the shared controls keep their own height at the foot and the rest gets what's left over them
    Column(Modifier.fillMaxSize()) {
        SkinColumn(context, insets, Modifier.weight(1f).fillMaxWidth(), foot = 0.dp)
        SkinStrip(strip, context, insets)
    }
}

@Composable
private fun SkinColumn(context: SkinContext, insets: StyleInsets, modifier: Modifier, foot: Dp) {
    val layout = context.layout
    val scroll = if (layout.scroll && !context.preview) rememberScrollState() else null
    Column(
        modifier = modifier
            .then(if (scroll != null) Modifier.verticalScroll(scroll) else Modifier)
            // the screen's edges and the room for the chevron stay where they are however big the blocks are
            .padding(
                start = layout.padding + context.fixed(insets.start),
                end = layout.padding + context.fixed(insets.end),
                top = context.fixed(insets.top + TopRoom),
                bottom = foot,
            ),
        horizontalAlignment = layout.align.horizontal,
    ) {
        // a scrolling column has no bottom to grow into, so its grow spaces stay closed
        ColumnBlocks(layout.blocks, context, grow = !layout.scroll)
    }
}

// the header row sits level with the chevron and keeps clear of it, so words like [liked] can share the top line
@Composable
internal fun SkinHeader(context: SkinContext, insets: StyleInsets) {
    val layout = context.layout
    if (layout.header.isEmpty()) return
    val side = layout.menuButton.side
    val buttonSize = layout.menuButton.size ?: MenuButton
    val clear = context.fixed(buttonSize + 22.dp + 10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = context.fixed(insets.start) + if (side == MenuSide.Start) clear else layout.padding,
                end = context.fixed(insets.end) + if (side == MenuSide.End) clear else layout.padding,
                top = context.fixed(insets.top + 20.dp),
            )
            .height(context.fixed(buttonSize)),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowBlocks(layout.header, context)
    }
}

// ---- layout ----------------------------------------------------------------------------------

@Composable
internal fun ColumnScope.ColumnBlocks(blocks: List<SkinBlock>, context: SkinContext, grow: Boolean = true) {
    // a live surface filling the space is the column's one grower: it takes what's left after the blocks under it, and the grow spaces close
    fun fills(block: SkinBlock) = (block.plain as? SkinBlock.Surface)?.with(context.values)?.aspect?.fill == true
    val surfaceFills = grow && blocks.any { context.holds((it as? SkinBlock.Styled)?.condition) && fills(it) }
    blocks.forEach { block ->
        // a block whose setting says no takes no room at all, its spaces included
        if (!context.holds((block as? SkinBlock.Styled)?.condition)) return@forEach
        val plain = block.plain
        when {
            plain is SkinBlock.Space && plain.grow && (!grow || surfaceFills) -> Spacer(Modifier.height(plain.size))
            plain is SkinBlock.Space && plain.grow -> Spacer(Modifier.weight(1f))
            plain is SkinBlock.Space -> Spacer(Modifier.height(plain.size))
            surfaceFills && fills(block) -> Block(block, context, Modifier.weight(1f), inRow = false)
            // a scroll box, mochy's lyrics or mochy's queue with no height takes the room left, or a height of its own where nothing grows
            plain.fillsColumn && grow -> Block(block, context, Modifier.weight(1f), inRow = false)
            plain.fillsColumn -> Block(block, context, Modifier.height(FillHeightWhenScrolling), inRow = false)
            else -> Block(block, context, Modifier, inRow = false)
        }
    }
}

@Composable
internal fun RowScope.RowBlocks(blocks: List<SkinBlock>, context: SkinContext) {
    blocks.forEach { block ->
        if (!context.holds((block as? SkinBlock.Styled)?.condition)) return@forEach
        val plain = block.plain
        when {
            plain is SkinBlock.Space && plain.grow -> Spacer(Modifier.weight(1f))
            plain is SkinBlock.Space -> Spacer(Modifier.width(plain.size))
            // words, bars and groups share what's left of the row; covers, pictures and buttons keep their own size
            plain.stretches -> Block(block, context, Modifier.weight(1f), inRow = true)
            else -> Block(block, context, Modifier, inRow = true)
        }
    }
}

// a stack's blocks lie on top of each other, each placed by the stack's alignment and nudged by its own x and y
@Composable
private fun StackBlocks(block: SkinBlock.Stack, context: SkinContext, modifier: Modifier) {
    val align = when (block.align) {
        StackAlign.Center -> Alignment.Center
        StackAlign.Top -> Alignment.TopCenter
        StackAlign.Bottom -> Alignment.BottomCenter
        StackAlign.Start -> Alignment.CenterStart
        StackAlign.End -> Alignment.CenterEnd
    }
    Box(modifier.fillMaxWidth().then(block.height?.let { Modifier.height(it) } ?: Modifier), contentAlignment = align) {
        block.blocks.forEach { child ->
            if (!context.holds((child as? SkinBlock.Styled)?.condition) || child.plain is SkinBlock.Space) return@forEach
            Block(child, context, Modifier, inRow = false)
        }
    }
}

@Composable
internal fun Block(block: SkinBlock, context: SkinContext, modifier: Modifier, inRow: Boolean) {
    val morph = LocalPlayerMorph.current
    if (morph == null || context.preview || context.page != null) {
        DrawnBlock(block, context, modifier, inRow)
        return
    }
    MorphBlock(block, context, morph, modifier) { outer, inner, flight -> DrawnBlock(block, context, outer, inRow, inner, flight) }
}

// [inner] goes under the block's own styling, right round what it draws
@Composable
private fun DrawnBlock(block: SkinBlock, context: SkinContext, modifier: Modifier, inRow: Boolean, inner: Modifier = Modifier, flight: Flight? = null) {
    if (block !is SkinBlock.Styled) {
        PlainBlock(block, context, modifier.then(inner), inRow, flight)
        return
    }
    val motion = rememberBlockMotion(block, context)
    // measured before its own motion, so the editor's tile stays put while the block moves
    DrawnBlock(block.inner, context, modifier.editPart(block.part, context.editor).skinStyled(block, context, motion), inRow, inner, flight)
}

@Composable
private fun PlainBlock(block: SkinBlock, context: SkinContext, modifier: Modifier, inRow: Boolean, flight: Flight?) {
    when (block) {
        // taken apart before it gets here
        is SkinBlock.Styled -> Unit
        is SkinBlock.Box -> SkinBox(block, context, modifier, inRow)
        is SkinBlock.Vector -> SkinVector(block, context, modifier)
        is SkinBlock.Stack -> StackBlocks(block, context, modifier)
        is SkinBlock.Visualizer -> SkinVisualizer(block, context, modifier)
        is SkinBlock.Button -> SkinButton(block, context, modifier)
        is SkinBlock.Shape -> SkinShape(block, context, modifier)
        is SkinBlock.Time -> SkinTime(block, context, modifier)
        is SkinBlock.Shader -> SkinShaderBlock(block, context, modifier)
        is SkinBlock.Surface -> SkinSurface(block, context, modifier)
        is SkinBlock.Cover -> SkinCover(block, context, modifier)
        is SkinBlock.Title -> SongText(block.text, context, modifier, inRow, flight) { it.title }
        is SkinBlock.Artist -> SongText(block.text, context, modifier, inRow, flight) { it.artist }
        is SkinBlock.Album -> SongText(block.text, context, modifier, inRow, flight) { it.album }
        is SkinBlock.Label -> SkinLabel(block, context, modifier, inRow)
        is SkinBlock.Picture -> SkinPicture(block, context, modifier)
        is SkinBlock.Progress -> SkinProgress(block, context, modifier)
        is SkinBlock.Volume -> SkinVolume(block, context, modifier)
        is SkinBlock.Controls -> SkinControls(block, context, modifier)
        is SkinBlock.Lyrics -> SkinLyrics(block, context, modifier)
        is SkinBlock.Blur -> SkinBlurBlock(block, context, modifier)
        is SkinBlock.BottomBar -> SkinBottomBar(block, context, modifier)
        is SkinBlock.QueueList -> SkinQueueList(block, context, modifier)
        is SkinBlock.Scroll -> SkinScroll(block, context, modifier)
        is SkinBlock.MochyLyrics -> SkinMochyLyrics(block, context, modifier)
        is SkinBlock.MochyQueue -> SkinMochyQueue(block, context, modifier)
        is SkinBlock.Row -> Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(block.gap),
            verticalAlignment = Alignment.CenterVertically,
        ) { RowBlocks(block.blocks, context) }
        is SkinBlock.Column -> Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(block.gap),
            horizontalAlignment = context.layout.align.horizontal,
        ) { ColumnBlocks(block.blocks, context) }
        // spaces are the column's and the row's to lay out
        is SkinBlock.Space -> Unit
    }
}

// ---- blocks ----------------------------------------------------------------------------------

/** the cover in its shape and size, riding the row of songs, turning like a record while it plays when the layout asks, its video or animated cover over it */
@Composable
private fun SkinCover(block: SkinBlock.Cover, context: SkinContext, modifier: Modifier) {
    val shape = when (block.shape) {
        CoverShape.Circle -> CircleShape
        CoverShape.Square -> RectangleShape
        CoverShape.Rounded -> RoundedCornerShape(block.corner)
    }
    val turn = if (block.spin) rememberRecordTurn(context.preview, block.spinSpeed) else null
    // the module's shader runs over the picture, its video and its frame together, in the theme's colours while one is on
    val effect = block.effect?.let { source -> ActiveSkin.shader(context.skin.moduleId, source.file)?.let { it to source.uniforms } }
    val theme = ActiveSkin.theme
    // the open player's cover is where the mini player's flies to; previews, the mini row and the lock screen sit out
    val slotCorner = when (block.shape) {
        CoverShape.Circle -> 1000.dp
        CoverShape.Square -> 0.dp
        CoverShape.Rounded -> block.corner
    }
    val outOfSlot = context.preview || context.lockScreen || context.landscape || context.layout.id == "mini"
    val cacheStaticBleed = block.bleed && turn == null && block.media.isEmpty() && effect == null
    // a bleeding cover is recorded once, its foot is drawn again through a growing blur, and only its last stretch fades into the player's background
    val bleedLayer = if (block.bleed) androidx.compose.ui.graphics.rememberGraphicsLayer() else null
    val morph = LocalPlayerMorph.current.takeIf { !context.preview }
    // on its side or in the mini player there's nothing under the cover to flip it into
    val mirrorLook = block.mirror?.takeIf { bleedLayer != null && !context.landscape && context.layout.id != "mini" && context.holds(it.shows) }
    val mirror = context.mirror.takeIf { mirrorLook != null }
    val foot = if (mirrorLook == null) CoverFootFade else rememberLiveMirror(context.preview).let { live -> remember(mirrorLook.from, live) { mirrorFoot(mirrorLook.from, live) } }
    if (mirror != null && mirrorLook != null && bleedLayer != null) {
        DisposableEffect(mirror, bleedLayer, mirrorLook) {
            mirror.shows(bleedLayer, mirrorLook)
            onDispose { mirror.leaves(bleedLayer) }
        }
    }
    // on the player it leaves for the pages, on a page it's where that one lands
    val pages = LocalPlayerPages.current.takeIf { !context.preview && !context.lockScreen && context.page == null && context.layout.id != "mini" }
    val flyLayer = bleedLayer ?: if (pages != null || block.top != null) androidx.compose.ui.graphics.rememberGraphicsLayer() else null
    val liveMirror = mirrorLook != null && rememberLiveMirror(context.preview)
    val melts = remember(mirrorLook, liveMirror, block.bleed) { if (!block.bleed) null else mirrorLook?.let { it.from..(it.from + if (liveMirror) 0.06f else 0.32f).coerceAtMost(1f) } ?: (0.62f..0.93f) }
    val cornerPx = with(LocalDensity.current) { slotCorner.toPx() }
    val travels = if (context.page != null) Modifier.pageCoverEnd(context.page.motion, cornerPx) else Modifier.playerCoverEnd(pages, flyLayer, cornerPx, melts)
    Box(modifier.coverSize(block).moduleCoverSlot(slotCorner, outOfSlot).then(travels)) {
    Box(
        modifier = Modifier
            .matchParentSize()
            // isolate turning or bleeding covers and cache static bleed into one texture so backdrop ticks never re-blur it
            .then(
                when {
                    cacheStaticBleed -> Modifier
                        .damageBoundary()
                        .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                    turn != null || block.bleed -> Modifier.damageBoundary()
                    else -> Modifier
                },
            )
            .then(
                if (effect != null) {
                    Modifier.shaderEffect(
                        program = effect.first,
                        uniforms = effect.second,
                        ink = theme?.color { ink } ?: context.color(SkinColor.Ink),
                        paper = theme?.color { background } ?: Color.Black,
                    )
                } else Modifier,
            )
    ) {
        Box(
            modifier = if (bleedLayer == null) {
                Modifier.matchParentSize().then(
                    if (flyLayer == null) Modifier else Modifier.drawWithContent {
                        flyLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(flyLayer)
                    },
                )
            } else {
                Modifier
                    .matchParentSize()
                    // while it's still flying up nothing shows of the mirror, so nobody has to know where the cover is
                    .then(if (mirror != null) Modifier.onGloballyPositioned { if (morph == null || morph.progress() > 0.55f) mirror.coverAt(it) } else Modifier)
                    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                    .drawWithContent {
                        bleedLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(bleedLayer)
                        drawRect(brush = foot, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                    }
            },
        ) {
        CarouselPictures(
            carousel = context.carousel,
            fallbackUrl = context.track.artwork,
            modifier = Modifier
                .fillMaxSize()
                .then(if (block.shadow) Modifier.shadow(18.dp, shape) else Modifier)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.08f)),
        ) { url, pictureModifier ->
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = if (block.fit) ContentScale.Fit else ContentScale.Crop,
                modifier = pictureModifier.then(if (turn != null) Modifier.graphicsLayer { rotationZ = turn() } else Modifier),
            )
        }
        // a video plays every frame, so only its own box repaints with it
        if (block.media.isNotEmpty()) {
            SkinCoverMedia(
                media = block.media,
                context = context,
                fit = block.fit,
                rides = true,
                turn = turn,
                modifier = Modifier.matchParentSize().damageBoundary().clip(shape),
            )
        }
        // the frame holds still over the turning cover, like a record player's rim
        block.frame?.let { frame ->
            AsyncImage(
                model = context.skin.resolve(frame),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        }
        if (bleedLayer != null && mirror == null) CoverFootBlur(bleedLayer)
    }
    // on its way up from the mini player it's a whole picture, its foot only starts melting away near the end
    if (bleedLayer != null && morph != null) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = 1f - smooth((morph.progress() - 0.6f) / 0.4f) }
                .drawBehind { drawLayer(bleedLayer) },
        )
    }
    when {
        block.top != null && flyLayer != null -> CoverTopBlur(block.top, flyLayer, context)
        mirror != null -> CoverTopShade(mirror, Modifier.matchParentSize())
    }
    }
}

// the sharp cover holds until near its foot, then gives way to the blur drawn over it
private val CoverFootFade = androidx.compose.ui.graphics.Brush.verticalGradient(0.62f to Color.Black, 0.8f to Color.Black.copy(alpha = 0.45f), 0.93f to Color.Transparent)

// the lower half of a bleeding cover again, blurred more the lower it goes and easing out at the very bottom, so the art frosts into the player instead of just fading
@Composable
private fun androidx.compose.foundation.layout.BoxScope.CoverFootBlur(layer: androidx.compose.ui.graphics.layer.GraphicsLayer) {
    // medium and high on android 13+ grow the blur in one pass; elsewhere it's the cheaper fixed blur under the same mask
    val smooth = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
        com.mochyy.mochymusic.ui.component.LocalBlurQuality.current.growsBlur
    com.mochyy.mochymusic.ui.component.DownscaledBlur(
        radius = { com.mochyy.mochymusic.ui.component.BlurEffectCache.effectiveRadius(34f) },
        tileMode = android.graphics.Shader.TileMode.CLAMP,
        mask = CoverFootMask,
        growDown = if (smooth) true else null,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .fillMaxHeight(0.5f),
    ) { fullSize ->
        translate(top = fullSize.height - layer.size.height.toFloat()) { drawLayer(layer) }
    }
}

private val CoverFootMask = androidx.compose.ui.graphics.Brush.verticalGradient(
    0f to Color.Transparent,
    0.4f to Color.Black.copy(alpha = 0.92f),
    0.6f to Color.Black.copy(alpha = 0.86f),
    0.76f to Color.Black.copy(alpha = 0.58f),
    0.9f to Color.Black.copy(alpha = 0.18f),
    1f to Color.Transparent,
)

// fixed in dp when the layout gives a width or height, else its share of the width, always at its own ratio
private fun Modifier.coverSize(block: SkinBlock.Cover): Modifier {
    val fixedWidth = block.width
    val fixedHeight = block.height
    return when {
        fixedWidth != null && fixedHeight != null -> size(fixedWidth, fixedHeight)
        fixedWidth != null -> width(fixedWidth).aspectRatio(block.aspect)
        fixedHeight != null -> height(fixedHeight).aspectRatio(block.aspect, matchHeightConstraintsFirst = true)
        else -> fillMaxWidth(block.size).aspectRatio(block.aspect)
    }
}

/** the song's title, artist or album, riding the row of songs the way the other styles' words do */
@Composable
private fun SongText(text: SkinText, context: SkinContext, modifier: Modifier, inRow: Boolean, flight: Flight?, pick: (StyleTrack) -> String) {
    Box(modifier.then(if (inRow || text.wrap) Modifier else Modifier.fillMaxWidth())) {
        StyleSongs(context.carousel, context.track, NoLyrics) { song, slotModifier ->
            val words = pick(song.track)
            val playing = flight != null && words == pick(context.track)
            TextLine(words, text, context, slotModifier.textWidth(text), onWidth = if (playing) ({ flight.words = it }) else null)
        }
    }
}

@Composable
internal fun TextLine(value: String, text: SkinText, context: SkinContext, modifier: Modifier, onWidth: ((Float) -> Unit)? = null) {
    Text(
        text = if (text.upper) value.uppercase() else value,
        color = context.color(text.color),
        fontSize = text.size,
        fontWeight = text.weight,
        maxLines = text.lines,
        overflow = TextOverflow.Ellipsis,
        textAlign = (text.align ?: context.layout.align).textAlign,
        letterSpacing = if (text.spacing != 0f) text.spacing.em else TextUnit.Unspecified,
        lineHeight = if (text.leading > 0f) text.leading.em else TextUnit.Unspecified,
        onTextLayout = onWidth?.let { tell -> { line -> if (line.lineCount > 0) tell(line.getLineRight(0) - line.getLineLeft(0)) } },
        modifier = modifier,
    )
}

/** words fill their line, or hug themselves when the block asks to wrap */
internal fun Modifier.textWidth(text: SkinText): Modifier = if (text.wrap) this else fillMaxWidth()

/** the module's own words, with the song and its settings filled in; words naming the song ride the row of songs like the title */
@Composable
private fun SkinLabel(block: SkinBlock.Label, context: SkinContext, modifier: Modifier, inRow: Boolean) {
    val settled = if ("{$" in block.value) fillSettings(block.value, context.values) else block.value
    // the stream's words, the lyrics and the time are read here, so their changes only redraw this one label
    val heard = context.audio?.fill(settled) ?: settled
    val known = context.songInfo?.fill(heard) ?: heard
    val text = rememberPlayerFields(known, context)
    if (!SongField.containsMatchIn(text)) {
        TextLine(text, block.text, context, modifier.textWidth(block.text))
        return
    }
    Box(modifier.then(if (inRow || block.text.wrap) Modifier else Modifier.fillMaxWidth())) {
        StyleSongs(context.carousel, context.track, NoLyrics) { song, slotModifier ->
            TextLine(fillSong(text, song.track), block.text, context, slotModifier.textWidth(block.text))
        }
    }
}

private fun fillSettings(text: String, values: Map<String, String>): String =
    SettingField.replace(text) { values[it.groupValues[1]].orEmpty() }

private fun fillSong(text: String, track: StyleTrack): String = text
    .replace("{title}", track.title, ignoreCase = true)
    .replace("{artist}", track.artist, ignoreCase = true)
    .replace("{album}", track.album, ignoreCase = true)

@Composable
private fun SkinPicture(block: SkinBlock.Picture, context: SkinContext, modifier: Modifier) {
    val model = when (val source = block.source) {
        is SkinPictureSource.Asset -> context.skin.resolve(source.path)
        SkinPictureSource.CurrentCover -> context.track.artwork ?: block.fallback?.let(context.skin::resolve)
        is SkinPictureSource.QueueCover -> context.queue?.itemAt(source.offset)?.artworkUri ?: block.fallback?.let(context.skin::resolve)
    }
    val box = modifier
        .then(block.width?.let { Modifier.width(it) } ?: Modifier.fillMaxWidth())
        .height(block.height)
        .clip(RoundedCornerShape(block.corner))
    if (model == null) {
        Box(box.background(context.tones.chip))
        return
    }
    val scale = if (block.fit) ContentScale.Fit else ContentScale.Crop
    val tint = block.tint?.let { ColorFilter.tint(context.color(it)) }
    if (block.source !is SkinPictureSource.Asset || !isMovingPicture(model)) {
        AsyncImage(model = model, contentDescription = null, contentScale = scale, colorFilter = tint, modifier = box)
        return
    }
    // the module's gif or webp: its first frame at once, the loop over it while the player is open
    Box(box) {
        AsyncImage(model = model, contentDescription = null, contentScale = scale, colorFilter = tint, modifier = Modifier.matchParentSize())
        MovingPictureOverlay(model, context, scale, tint, Modifier.matchParentSize())
    }
}

/** a bar the song plays along, drawn off the frame's clock so it never recomposes, tapped or dragged to seek */
@Composable
private fun SkinProgress(block: SkinBlock.Progress, context: SkinContext, modifier: Modifier) {
    val connection = LocalPlayerConnection.current
    val interactive = LocalStyleInteractive.current
    val played = context.color(block.color)
    val rest = context.color(block.track)
    // where a drag holds the bar, so it follows the finger instead of the song until it's let go
    val held = remember { mutableFloatStateOf(-1f) }
    val dragging = held.floatValue >= 0f
    val dynamicThickness by androidx.compose.animation.core.animateDpAsState(
        targetValue = when (block.style) {
            ProgressStyle.Line -> 3.dp
            ProgressStyle.Thick -> 7.dp
            ProgressStyle.Pill -> 14.dp
            ProgressStyle.Thin -> if (dragging) 12.dp else 7.dp
        },
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "skinProgressThickness",
    )
    val baseHeight = when (block.style) {
        ProgressStyle.Line -> 3.dp
        ProgressStyle.Thick -> 7.dp
        ProgressStyle.Pill -> 14.dp
        ProgressStyle.Thin -> 12.dp
    }
    val duration = context.duration
    val seekable = block.seek && !context.preview && connection != null
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(baseHeight + 20.dp)
                .then(
                    if (!seekable) Modifier else Modifier
                        .pointerInput(duration) {
                            whileStyleInteractive(interactive) {
                                detectTapGestures { offset ->
                                    connection?.player?.seekTo((offset.x / size.width * duration).toLong().coerceIn(0L, duration))
                                }
                            }
                        }
                        .pointerInput(duration) {
                            whileStyleInteractive(interactive) {
                                detectHorizontalDragGestures(
                                    onDragStart = { held.floatValue = (it.x / size.width).coerceIn(0f, 1f) },
                                    onDragEnd = {
                                        connection?.player?.seekTo((held.floatValue * duration).toLong())
                                        held.floatValue = -1f
                                    },
                                    onDragCancel = { held.floatValue = -1f },
                                ) { change, _ ->
                                    change.consume()
                                    held.floatValue = (change.position.x / size.width).coerceIn(0f, 1f)
                                }
                            }
                        }
                )
                .drawBehind {
                    val fraction = held.floatValue.takeIf { it >= 0f }
                        ?: (context.position.positionMs().toFloat() / duration).coerceIn(0f, 1f)
                    val stroke = dynamicThickness.toPx()
                    val y = size.height / 2f
                    val start = stroke / 2f
                    val end = size.width - stroke / 2f
                    drawLine(rest, Offset(start, y), Offset(end, y), stroke, StrokeCap.Round)
                    if (fraction > 0f) drawLine(played, Offset(start, y), Offset(start + (end - start) * fraction, y), stroke, StrokeCap.Round)
                },
        )
        if (block.times) {
            val style = LocalTextStyle.current.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            val color = context.color(SkinColor.InkSoft)
            Row(Modifier.fillMaxWidth()) {
                PlayedTime(context.position, color, style, Modifier)
                Spacer(Modifier.weight(1f))
                Text(makeTimeString(duration), color = color, style = style, maxLines = 1)
            }
        }
    }
}

@Composable
private fun SkinControls(block: SkinBlock.Controls, context: SkinContext, modifier: Modifier) {
    val fill = if (block.plain) Color.Transparent else block.color?.let(context::color) ?: context.tones.chip
    val icon = block.icon?.let(context::color) ?: context.tones.ink
    val tones = remember(context.tones, fill, icon) { context.tones.copy(chip = fill, ink = icon) }
    Box(modifier) {
        TransportCircles(tones = tones, size = block.size, spacing = block.size * 0.35f)
    }
}

@Composable
private fun SkinLyrics(block: SkinBlock.Lyrics, context: SkinContext, modifier: Modifier) {
    val color = context.color(block.color)
    Box(modifier.fillMaxWidth().height(block.height)) {
        // each song's words ride the row with it, and a song with no synced lyrics leaves the space empty
        StyleSongs(context.carousel, context.track, context.lyrics) { song, slotModifier ->
            val custom = block.custom
            if (song.lines.isNotEmpty() && custom != null) {
                SkinCustomLyrics(song.lines, custom, context, Modifier.fillMaxSize().then(slotModifier))
            } else if (song.lines.isNotEmpty() && block.flow) {
                SkinFlowLyrics(song.lines, block, context, Modifier.fillMaxSize().then(slotModifier))
            } else if (song.lines.isNotEmpty()) {
                ExpressiveLyrics(
                    lines = song.lines,
                    position = context.lyricsPosition,
                    color = color,
                    baseSize = block.size,
                    modifier = Modifier.fillMaxSize().then(slotModifier),
                )
            }
        }
    }
}

// ---- helpers ---------------------------------------------------------------------------------

/** the cover's turn at a record's 33⅓ rpm, only while the song plays and the style can be seen */
@Composable
private fun rememberRecordTurn(preview: Boolean, speed: Float): () -> Float {
    val angle = remember { mutableFloatStateOf(0f) }
    val connection = LocalPlayerConnection.current
    val showing = rememberStyleShowing()
    val obscured = LocalAppContentObscured.current
    LaunchedEffect(connection, preview, speed) {
        if (preview || connection == null) return@LaunchedEffect
        val playing = connection.uiState.transportState.map { it.isPlaying }.distinctUntilChanged()
        combine(playing, snapshotFlow { showing() && !obscured.value }) { on, shown -> on && shown }
            .distinctUntilChanged()
            .collectLatest { turning ->
                if (!turning) return@collectLatest
                var last = 0L
                while (true) {
                    withFrameNanos { now ->
                        if (last != 0L) angle.floatValue = (angle.floatValue + (now - last) / 1_000_000_000f * DegreesPerSecond * speed) % 360f
                        last = now
                    }
                }
            }
    }
    return remember { { angle.floatValue } }
}

/** the block under any styling, for deciding how it's laid out */
internal val SkinBlock.plain: SkinBlock get() = if (this is SkinBlock.Styled) inner.plain else this

private val SkinBlock.stretches: Boolean
    get() = (this is SkinBlock.Title && !text.wrap) || (this is SkinBlock.Artist && !text.wrap) || (this is SkinBlock.Album && !text.wrap) ||
        (this is SkinBlock.Label && !text.wrap) || (this is SkinBlock.Time && !text.wrap) ||
        this is SkinBlock.Progress || this is SkinBlock.Volume || this is SkinBlock.Lyrics || this is SkinBlock.Column || this is SkinBlock.Stack ||
        this is SkinBlock.Visualizer || (this is SkinBlock.Shape && width == null) ||
        (this is SkinBlock.Shader && width == null) || (this is SkinBlock.Surface && width == null) ||
        (this is SkinBlock.Blur && width == null) ||
        (this is SkinBlock.Box && width == null) || this is SkinBlock.BottomBar || this is SkinBlock.QueueList ||
        this is SkinBlock.Scroll || this is SkinBlock.MochyLyrics || this is SkinBlock.MochyQueue

internal val SkinAlign.horizontal: Alignment.Horizontal
    get() = when (this) {
        SkinAlign.Start -> Alignment.Start
        SkinAlign.Center -> Alignment.CenterHorizontally
        SkinAlign.End -> Alignment.End
    }

internal val SkinAlign.textAlign: TextAlign
    get() = when (this) {
        SkinAlign.Start -> TextAlign.Start
        SkinAlign.Center -> TextAlign.Center
        SkinAlign.End -> TextAlign.End
    }

// lyrics take their side from the song: start is the right edge for one in arabic, hebrew..., for its latin lines and translations too
internal fun SkinAlign.lyricTextAlign(rtl: Boolean): TextAlign = when (this) {
    SkinAlign.Start -> if (rtl) TextAlign.Right else TextAlign.Left
    SkinAlign.Center -> TextAlign.Center
    SkinAlign.End -> if (rtl) TextAlign.Left else TextAlign.Right
}

// the edge a lyric line grows from, the one it sits on
internal fun SkinAlign.lyricOrigin(rtl: Boolean): TransformOrigin = when (lyricTextAlign(rtl)) {
    TextAlign.Left -> TransformOrigin(0f, 0.5f)
    TextAlign.Right -> TransformOrigin(1f, 0.5f)
    else -> TransformOrigin(0.5f, 0.5f)
}

private val NoLyrics = StyleLyrics(null, emptyList())
// the uniforms that need the lyrics loaded even when no block shows them
private val LyricUniformNames = setOf("line", "lineCount", "lineProgress", "wordProgress", "singing")
// android's regex engine refuses a bare closing brace, so both are escaped or the player crashes on open
private val SongField = Regex("""\{(title|artist|album)\}""", RegexOption.IGNORE_CASE)
private val SettingField = Regex("""\{\$([A-Za-z0-9_.-]{1,60})\}""")
// room at the top for the player's handle and the ••• button
private val TopRoom = 64.dp
private val MenuButton = 36.dp
// 33⅓ turns a minute
private const val DegreesPerSecond = 200f

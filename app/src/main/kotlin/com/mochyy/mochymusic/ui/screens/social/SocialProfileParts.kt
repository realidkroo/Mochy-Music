// social profile building blocks: banner, avatar, name, counts, main pill, stats, active room card, actions, and responsive wide layout

package com.mochyy.mochymusic.ui.screens.social

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.social.ListeningTime
import com.mochyy.mochymusic.social.PeopleKind
import com.mochyy.mochymusic.social.SocialProfile
import com.mochyy.mochymusic.social.SocialShare
import com.mochyy.mochymusic.together.RoomMember
import com.mochyy.mochymusic.together.RoomUi
import com.mochyy.mochymusic.ui.component.RemoteFocus
import com.mochyy.mochymusic.ui.component.pressBounce
import com.mochyy.mochymusic.ui.screens.profile.ProfileMorphState
import com.mochyy.mochymusic.ui.screens.profile.landedOnly
import com.mochyy.mochymusic.ui.screens.profile.reveal
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape

internal class ProfileActions(
    val openPeople: (PeopleKind) -> Unit,
    val openShare: (SocialShare) -> Unit,
    val hideShare: ((SocialShare) -> Unit)? = null,
    val copyLink: () -> Unit,
    val follow: () -> Unit,
    val edit: () -> Unit,
    val signOut: () -> Unit,
    val delete: () -> Unit,
    val listenTogether: ((Boolean) -> Unit)?,
    val activeRoom: RoomUi? = null,
    val openRoom: (() -> Unit)? = null,
)

private val BannerFade = Brush.verticalGradient(0.42f to Color.Transparent, 1f to Color.Black)
private val WideCardFade = Brush.verticalGradient(0.42f to Color.Transparent, 1f to Color(0xFF131314))

// banner across the top fading into the page; blurs, zooms out and fades smoothly on scroll without recomposing
@Composable
internal fun BannerHeader(
    banner: String?,
    avatar: Any?,
    height: Dp = 270.dp,
    avatarSize: Dp = 120.dp,
    showAvatar: Boolean = true,
    fade: Brush = BannerFade,
    scrollProgress: (() -> Float)? = null,
    bannerModifier: Modifier = Modifier,
    avatarModifier: Modifier = Modifier,
) {
    Box(Modifier.fillMaxWidth().height(height)) {
        Box(
            bannerModifier
                .fillMaxWidth()
                .height(if (showAvatar) height - avatarSize / 2 else height)
                .clipToBounds()
                .then(if (banner == null) Modifier.background(Color(0xFF1A1A1C)) else Modifier)
                .drawWithContent {
                    drawContent()
                    drawRect(fade)
                },
        ) {
            if (banner != null) {
                AsyncImage(
                    model = banner,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = scrollProgress?.invoke()?.coerceIn(0f, 1f) ?: 0f
                            val scale = 1.16f - 0.16f * p
                            scaleX = scale
                            scaleY = scale
                            translationY = p * size.height * 0.22f
                            alpha = (1f - p * 0.85f).coerceIn(0.12f, 1f)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                val blurPx = p * 22.dp.toPx()
                                renderEffect = if (blurPx > 0.5f) BlurEffect(blurPx, blurPx, TileMode.Clamp) else null
                            }
                        },
                )
            }
        }
        if (showAvatar) {
            SocialAvatar(avatar, avatarSize, avatarModifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
internal fun NameRow(
    profile: SocialProfile,
    copyLink: () -> Unit,
    size: Int = 34,
    textModifier: Modifier = Modifier,
    copyModifier: Modifier = Modifier,
    onNameLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, start = 16.dp, end = 16.dp),
    ) {
        SocialText(
            text = profile.name,
            size = size.sp,
            weight = FontWeight.Bold,
            tracking = -0.045f,
            onTextLayout = onNameLayout,
            modifier = textModifier.weight(1f, fill = false),
        )
        Icon(
            painterResource(R.drawable.content_copy),
            contentDescription = stringResource(R.string.social_copy_profile_link),
            tint = Color.White,
            modifier = copyModifier.padding(start = 6.dp).size(18.dp).clickable(onClick = copyLink),
        )
    }
}

// "42 mutuals | 23 followers", each opening its list; a private profile just says so
@Composable
internal fun Counts(profile: SocialProfile, openPeople: (PeopleKind) -> Unit, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = modifier.fillMaxWidth().padding(top = 2.dp)) {
        if (profile.hidden) {
            SocialText(stringResource(R.string.social_private), 14.sp, color = SocialColors.Soft, weight = FontWeight.Medium)
            return@Row
        }
        SocialText(
            pluralStringResource(R.plurals.social_mutuals, profile.mutuals, profile.mutuals), 14.sp, color = SocialColors.Soft, weight = FontWeight.Medium,
            modifier = Modifier.clickable { openPeople(PeopleKind.Mutuals) }.padding(horizontal = 6.dp, vertical = 4.dp),
        )
        Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(18.dp).background(SocialColors.Line))
        SocialText(
            pluralStringResource(R.plurals.social_followers, profile.followers, profile.followers), 14.sp, color = SocialColors.Soft, weight = FontWeight.Medium,
            modifier = Modifier.clickable { openPeople(PeopleKind.Followers) }.padding(horizontal = 6.dp, vertical = 4.dp),
        )
    }
}

// "+ Edit profile" on your own, "+ follow handle on mochy" on anyone else's
@Composable
internal fun MainPill(profile: SocialProfile, actions: ProfileActions, modifier: Modifier = Modifier) {
    val text = when {
        profile.self -> stringResource(R.string.social_edit_profile)
        profile.following -> stringResource(R.string.social_following, profile.handle)
        else -> stringResource(R.string.social_follow, profile.handle)
    }
    SocialPill(
        text = text,
        onClick = if (profile.self) actions.edit else actions.follow,
        icon = if (profile.following && !profile.self) R.drawable.check else R.drawable.add,
        modifier = modifier.animateContentSize(spring(dampingRatio = 0.7f, stiffness = 500f)),
    )
}

// horizontal strip of listening time cards across all available periods: all time, this week, this month, this year, and past years
@Composable
internal fun StatsRow(
    time: ListeningTime,
    edge: Dp = 16.dp,
    cardWidth: Dp = 156.dp,
    modifier: Modifier = Modifier,
) {
    val pastYears = remember(time.years, time.year) {
        val current = time.year.toString()
        time.years.entries
            .filter { (key, value) -> key != current && value > 0L }
            .sortedByDescending { (key, _) -> key.toIntOrNull() ?: 0 }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.horizontalScroll(rememberScrollState()).padding(horizontal = edge),
    ) {
        StatCard(stringResource(R.string.social_all_time), listenedText(time.allMs), width = cardWidth)
        if (time.weekMs > 0L) {
            StatCard(stringResource(R.string.social_this_week), listenedText(time.weekMs), width = cardWidth)
        }
        if (time.monthMs > 0L) {
            StatCard(stringResource(R.string.social_this_month), listenedText(time.monthMs), width = cardWidth)
        }
        val yearLabel = if (time.year > 0) time.year.toString() else stringResource(R.string.social_this_year)
        StatCard(yearLabel, listenedText(time.yearMs), width = cardWidth)
        for ((year, ms) in pastYears) {
            StatCard(year, listenedText(ms), width = cardWidth)
        }
    }
}

@Composable
internal fun ActionTiles(listenTogether: (Boolean) -> Unit, height: Dp = 72.dp, modifier: Modifier = Modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier) {
        SocialTile(R.drawable.connect_people, stringResource(R.string.social_listen_together), { listenTogether(false) }, Modifier.weight(1f), height)
        SocialTile(R.drawable.connect_people, stringResource(R.string.social_local_listen_together), { listenTogether(true) }, Modifier.weight(1f), height)
    }
}

// replaces the listen together tiles while in a room: stacked listener avatars on the left (up to 4) and "{host}'s Room" on the right
@Composable
internal fun ActiveRoomCard(
    room: RoomUi,
    myAvatarFallback: Any?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val spread by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "activeRoomSpread",
    )
    val ordered = remember(room.members) {
        room.members.sortedWith(compareByDescending<RoomMember> { it.host }.thenBy { it.away }).take(4)
    }
    val avatars: List<Any?> = if (ordered.isEmpty()) {
        listOf(myAvatarFallback)
    } else {
        ordered.map { m -> m.avatar ?: if (m.id == room.memberId) myAvatarFallback else null }
    }
    val face = 30.dp
    val hostName = room.host?.name ?: room.me?.name ?: "?"

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .pressBounce(interaction, pressedScale = 0.97f)
            .clip(RoundedCornerShape(18.dp))
            .background(SocialColors.Card)
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Box(Modifier.size(width = face + face * 0.42f * (avatars.size - 1).coerceAtLeast(0), height = face)) {
            avatars.forEachIndexed { index, model ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(face)
                        .graphicsLayer { translationX = index * face.toPx() * (0.42f + 0.28f * spread) }
                        .clip(CircleShape)
                        .background(SocialColors.Blank)
                        .border(1.5.dp, SocialColors.Card, CircleShape),
                ) {
                    if (model != null) {
                        AsyncImage(
                            model = model,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                    } else {
                        Icon(
                            painterResource(R.drawable.person),
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        SocialText(
            text = stringResource(R.string.together_room_title, hostName),
            size = 15.sp,
            weight = FontWeight.Bold,
            tracking = -0.025f,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun Shelves(
    profile: SocialProfile,
    openShare: (SocialShare) -> Unit,
    onHideShare: ((SocialShare) -> Unit)? = null,
    edge: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        ShareShelf(stringResource(R.string.social_shared_playlists), profile.shares.playlists, openShare, onHideShare, edge = edge)
        ShareShelf(stringResource(R.string.social_shared_albums), profile.shares.albums, openShare, onHideShare, edge = edge)
        ShareShelf(stringResource(R.string.social_shared_artists), profile.shares.artists, openShare, onHideShare, round = true, edge = edge)
    }
}

// tablets, foldables, and landscape windows: profile actions and shelves on the left, scrollable floating card on the right
@Composable
internal fun WideProfile(
    profile: SocialProfile,
    displayAvatar: Any?,
    actions: ProfileActions,
    maxWidth: Dp,
    maxHeight: Dp,
    top: Dp,
    bottom: Dp,
    morphState: ProfileMorphState? = null,
) {
    val cardWidth = (maxWidth * 0.36f).coerceIn(272.dp, 396.dp)
    val bannerHeight = (maxHeight * 0.27f).coerceIn(132.dp, 210.dp)
    val horizontalPad = if (maxWidth >= 900.dp) 36.dp else 20.dp
    val columnGap = if (maxWidth >= 900.dp) 32.dp else 18.dp
    val avatarSize = if (maxWidth >= 840.dp) 96.dp else 80.dp
    Row(
        Modifier.fillMaxSize().padding(start = horizontalPad, end = (horizontalPad - 4.dp).coerceAtLeast(16.dp)),
        horizontalArrangement = Arrangement.spacedBy(columnGap),
    ) {
        LazyColumn(Modifier.weight(1f).fillMaxSize(), contentPadding = PaddingValues(top = top + 62.dp, bottom = bottom + 24.dp)) {
            item(key = "who", contentType = "who") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    SocialAvatar(
                        url = displayAvatar,
                        size = avatarSize,
                        modifier = if (morphState != null) {
                            Modifier.onPlaced { morphState.target.photo = it }.landedOnly(morphState)
                        } else Modifier,
                    )
                    Column(Modifier.weight(1f)) {
                        SocialText(
                            text = profile.name,
                            size = if (maxWidth >= 840.dp) 34.sp else 28.sp,
                            weight = FontWeight.Bold,
                            tracking = -0.045f,
                            onTextLayout = if (morphState != null) { { morphState.target.nameLayout = it } } else null,
                            modifier = if (morphState != null) {
                                Modifier.onPlaced { morphState.target.name = it }.landedOnly(morphState)
                            } else Modifier,
                        )
                        Spacer(Modifier.height(8.dp))
                        if (!profile.hidden) {
                            MainPill(profile, actions, modifier = morphState?.let { Modifier.reveal(it, row = 1) } ?: Modifier)
                        }
                    }
                }
            }
            if (profile.self && (actions.activeRoom != null || actions.listenTogether != null)) {
                item(key = "actions", contentType = "actions") {
                    val revealMod = (morphState?.let { Modifier.reveal(it, row = 2) } ?: Modifier)
                        .padding(top = 26.dp)
                        .fillMaxWidth()
                        .widthIn(max = 580.dp)
                    val live = actions.activeRoom
                    val open = actions.openRoom
                    if (live != null && open != null) {
                        ActiveRoomCard(room = live, myAvatarFallback = displayAvatar, onClick = open, modifier = revealMod)
                    } else if (actions.listenTogether != null) {
                        ActionTiles(
                            listenTogether = actions.listenTogether,
                            height = if (maxWidth >= 840.dp) 90.dp else 76.dp,
                            modifier = revealMod,
                        )
                    }
                }
            }
            item(key = "shelves", contentType = "shelves") {
                Shelves(
                    profile = profile,
                    openShare = actions.openShare,
                    onHideShare = actions.hideShare,
                    edge = 0.dp,
                    modifier = morphState?.let { Modifier.reveal(it, row = 3) } ?: Modifier,
                )
            }
        }
        val cardScroll = rememberScrollState()
        val bannerPx = with(LocalDensity.current) { bannerHeight.toPx().coerceAtLeast(1f) }
        Column(
            (morphState?.let { Modifier.reveal(it, row = 1, order = 1) } ?: Modifier)
                .width(cardWidth)
                .padding(top = top + 16.dp, bottom = bottom + 16.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF131314))
                .verticalScroll(cardScroll),
        ) {
            BannerHeader(
                banner = profile.banner,
                avatar = null,
                height = bannerHeight,
                showAvatar = false,
                fade = WideCardFade,
                scrollProgress = { (cardScroll.value / (bannerPx * 0.85f)).coerceIn(0f, 1f) },
            )
            NameRow(profile, actions.copyLink, size = 28)
            Counts(profile, actions.openPeople)
            Spacer(Modifier.height(16.dp))
            profile.time?.let { StatsRow(it, edge = 18.dp, cardWidth = 140.dp) }
            if (profile.self) {
                Box(Modifier.padding(horizontal = 18.dp, vertical = 16.dp).fillMaxWidth().height(1.dp).background(SocialColors.Line))
                CardRow(R.drawable.logout, stringResource(R.string.social_logout), Color.White, actions.signOut)
                CardRow(R.drawable.delete, stringResource(R.string.social_delete_profile), Color(0xFFFF7A7A), actions.delete)
                Spacer(Modifier.height(14.dp))
            } else {
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

// a row on the tablet right-hand card with a crisp icon and label
@Composable
private fun CardRow(@DrawableRes icon: Int, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .padding(horizontal = 18.dp, vertical = 5.dp)
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SocialColors.Card)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        SocialText(label, 14.sp, color = tint)
    }
}

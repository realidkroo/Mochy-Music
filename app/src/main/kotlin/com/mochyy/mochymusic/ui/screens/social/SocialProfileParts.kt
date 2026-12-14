// social profile building blocks: banner, avatar, name, counts, main pill, stats, actions, and responsive wide layout

package com.mochyy.mochymusic.ui.screens.social

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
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
import com.mochyy.mochymusic.ui.screens.profile.ProfileMorphState
import com.mochyy.mochymusic.ui.screens.profile.landedOnly
import com.mochyy.mochymusic.ui.screens.profile.reveal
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
)

private val BannerFade = Brush.verticalGradient(0.42f to Color.Transparent, 1f to Color.Black)
private val WideCardFade = Brush.verticalGradient(0.42f to Color.Transparent, 1f to Color(0xFF131314))

// banner across the top fading into the page, with an optional centered overlapping avatar
@Composable
internal fun BannerHeader(
    banner: String?,
    avatar: Any?,
    height: Dp = 300.dp,
    showAvatar: Boolean = true,
    fade: Brush = BannerFade,
    bannerModifier: Modifier = Modifier,
    avatarModifier: Modifier = Modifier,
) {
    Box(Modifier.fillMaxWidth().height(height)) {
        Box(
            bannerModifier
                .fillMaxWidth()
                .height(if (showAvatar) height - 62.dp else height)
                .background(Color(0xFF1A1A1C))
                .drawWithContent {
                    drawContent()
                    drawRect(fade)
                },
        ) {
            if (banner != null) AsyncImage(banner, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        if (showAvatar) {
            SocialAvatar(avatar, 124.dp, avatarModifier.align(Alignment.BottomCenter))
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

@Composable
internal fun StatsRow(time: ListeningTime, edge: Dp = 16.dp, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.horizontalScroll(rememberScrollState()).padding(horizontal = edge),
    ) {
        StatCard(stringResource(R.string.social_all_time), listenedText(time.allMs))
        StatCard(stringResource(R.string.social_this_year), listenedText(time.yearMs))
    }
}

@Composable
internal fun ActionTiles(listenTogether: (Boolean) -> Unit, height: Dp = 72.dp, modifier: Modifier = Modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier) {
        SocialTile(R.drawable.connect_people, stringResource(R.string.social_listen_together), { listenTogether(false) }, Modifier.weight(1f), height)
        SocialTile(R.drawable.connect_people, stringResource(R.string.social_local_listen_together), { listenTogether(true) }, Modifier.weight(1f), height)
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

// tablets and wide windows: profile actions and shelves on the left, floating card with banner and stats on the right
@Composable
internal fun WideProfile(
    profile: SocialProfile,
    displayAvatar: Any?,
    actions: ProfileActions,
    maxWidth: Dp,
    top: Dp,
    bottom: Dp,
    morphState: ProfileMorphState? = null,
) {
    val cardWidth = (maxWidth * 0.36f).coerceIn(290.dp, 400.dp)
    val horizontalPad = if (maxWidth >= 900.dp) 36.dp else 24.dp
    Row(
        Modifier.fillMaxSize().padding(start = horizontalPad, end = horizontalPad - 4.dp),
        horizontalArrangement = Arrangement.spacedBy(if (maxWidth >= 900.dp) 36.dp else 22.dp),
    ) {
        LazyColumn(Modifier.weight(1f).fillMaxSize(), contentPadding = PaddingValues(top = top + 64.dp, bottom = bottom + 24.dp)) {
            item(key = "who", contentType = "who") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    SocialAvatar(
                        url = displayAvatar,
                        size = 96.dp,
                        modifier = if (morphState != null) {
                            Modifier.onPlaced { morphState.target.photo = it }.landedOnly(morphState)
                        } else Modifier,
                    )
                    Column {
                        SocialText(
                            text = profile.name,
                            size = 34.sp,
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
            if (profile.self && actions.listenTogether != null) {
                item(key = "actions", contentType = "actions") {
                    ActionTiles(
                        listenTogether = actions.listenTogether,
                        height = 96.dp,
                        modifier = (morphState?.let { Modifier.reveal(it, row = 2) } ?: Modifier)
                            .padding(top = 30.dp)
                            .fillMaxWidth()
                            .widthIn(max = 580.dp),
                    )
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
        Column(
            (morphState?.let { Modifier.reveal(it, row = 1, order = 1) } ?: Modifier)
                .width(cardWidth)
                .padding(top = top + 20.dp, bottom = bottom + 20.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(Color(0xFF131314)),
        ) {
            BannerHeader(profile.banner, null, height = 210.dp, showAvatar = false, fade = WideCardFade)
            NameRow(profile, actions.copyLink, size = 30)
            Counts(profile, actions.openPeople)
            Spacer(Modifier.height(18.dp))
            profile.time?.let { StatsRow(it, edge = 20.dp) }
            if (profile.self) {
                Box(Modifier.padding(horizontal = 20.dp, vertical = 18.dp).fillMaxWidth().height(1.dp).background(SocialColors.Line))
                CardRow(R.drawable.logout, stringResource(R.string.social_logout), Color.White, actions.signOut)
                CardRow(R.drawable.delete, stringResource(R.string.social_delete_profile), Color(0xFFFF7A7A), actions.delete)
                Spacer(Modifier.height(14.dp))
            } else {
                Spacer(Modifier.height(20.dp))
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
            .padding(horizontal = 20.dp, vertical = 5.dp)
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

// the pieces of a social profile: banner and avatar, name, counts, the main pill, listening time, actions, and the two-pane wide layout

package com.mochyy.mochymusic.ui.screens.social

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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape

/** Everything a profile page can do, handed down as one bundle. */
internal class ProfileActions(
    val openPeople: (PeopleKind) -> Unit,
    val openShare: (SocialShare) -> Unit,
    val copyLink: () -> Unit,
    val follow: () -> Unit,
    val edit: () -> Unit,
    val signOut: () -> Unit,
    val delete: () -> Unit,
    val listenTogether: ((Boolean) -> Unit)?,
)

private val BannerFade = Brush.verticalGradient(0.42f to Color.Transparent, 1f to Color.Black)

/** The banner across the top, fading into the page, with the avatar sitting on its lower edge. */
@Composable
internal fun BannerHeader(banner: String?, avatar: String?, height: Dp = 300.dp) {
    Box(Modifier.fillMaxWidth().height(height)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(height - 62.dp)
                .background(Color(0xFF1A1A1C))
                .drawWithContent {
                    drawContent()
                    drawRect(BannerFade)
                },
        ) {
            if (banner != null) AsyncImage(banner, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        SocialAvatar(avatar, 124.dp, Modifier.align(Alignment.BottomCenter), border = Color.Black)
    }
}

@Composable
internal fun NameRow(profile: SocialProfile, copyLink: () -> Unit, size: Int = 34) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp, start = 16.dp, end = 16.dp)) {
        SocialText(profile.name, size.sp, weight = FontWeight.Bold, tracking = -0.045f, modifier = Modifier.weight(1f, fill = false))
        Icon(
            painterResource(R.drawable.content_copy),
            contentDescription = stringResource(R.string.social_copy_profile_link),
            tint = Color.White,
            modifier = Modifier.padding(start = 6.dp).size(18.dp).clickable(onClick = copyLink),
        )
    }
}

/** "42 mutuals | 23 followers", each opening its list; a private profile just says so. */
@Composable
internal fun Counts(profile: SocialProfile, openPeople: (PeopleKind) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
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

/** "+ Edit profile" on your own, "+ follow roo on mochy" on anyone else's. */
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
internal fun StatsRow(time: ListeningTime, edge: Dp = 16.dp) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = edge),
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
internal fun Shelves(profile: SocialProfile, openShare: (SocialShare) -> Unit, edge: Dp = 16.dp) {
    Column {
        ShareShelf(stringResource(R.string.social_shared_playlists), profile.shares.playlists, openShare, edge = edge)
        ShareShelf(stringResource(R.string.social_shared_albums), profile.shares.albums, openShare, edge = edge)
        ShareShelf(stringResource(R.string.social_shared_artists), profile.shares.artists, openShare, round = true, edge = edge)
    }
}

/** Tablets and wide windows: the profile on the left, the card with banner, counts and time on the right (mockup open-3). */
@Composable
internal fun WideProfile(profile: SocialProfile, actions: ProfileActions, top: Dp, bottom: Dp) {
    Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 32.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        LazyColumn(Modifier.weight(1f).fillMaxSize(), contentPadding = PaddingValues(top = top + 64.dp, bottom = bottom + 24.dp)) {
            item(key = "who", contentType = "who") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    SocialAvatar(profile.avatar, 96.dp)
                    Column {
                        SocialText(profile.name, 34.sp, weight = FontWeight.Bold, tracking = -0.045f)
                        Spacer(Modifier.height(8.dp))
                        if (!profile.hidden) MainPill(profile, actions)
                    }
                }
            }
            if (profile.self && actions.listenTogether != null) {
                item(key = "actions", contentType = "actions") {
                    ActionTiles(actions.listenTogether, height = 108.dp, modifier = Modifier.padding(top = 34.dp).width(660.dp))
                }
            }
            item(key = "shelves", contentType = "shelves") { Shelves(profile, actions.openShare, edge = 0.dp) }
        }
        Column(
            Modifier
                .width(400.dp)
                .padding(top = top + 20.dp, bottom = bottom + 20.dp)
                .clip(RoundedCornerShape(34.dp))
                .background(Color(0xFF131314)),
        ) {
            BannerHeader(profile.banner, null, height = 250.dp)
            NameRow(profile, actions.copyLink)
            Counts(profile, actions.openPeople)
            Spacer(Modifier.height(20.dp))
            profile.time?.let { StatsRow(it, edge = 22.dp) }
            if (profile.self) {
                Box(Modifier.padding(22.dp).fillMaxWidth().height(1.dp).background(SocialColors.Line))
                CardRow(stringResource(R.string.social_logout), actions.signOut)
                CardRow(stringResource(R.string.social_delete_profile), actions.delete)
            }
        }
    }
}

// a row on the wide card, a dot and a label like the mockup
@Composable
private fun CardRow(label: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .padding(horizontal = 22.dp, vertical = 5.dp)
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SocialColors.Card)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
    ) {
        Box(Modifier.size(20.dp).clip(com.mochyy.mochymusic.ui.theme.CircleShape).background(Color(0xFFD9D9D9)))
        SocialText(label, 14.sp)
    }
}

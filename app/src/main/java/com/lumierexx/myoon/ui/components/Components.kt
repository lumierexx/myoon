// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import android.util.LruCache
import androidx.compose.animation.core.animate
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import coil3.compose.AsyncImagePainter
import coil3.decode.DataSource
import com.lumierexx.myoon.ui.theme.IconSize
import kotlin.math.roundToInt
import com.lumierexx.myoon.core.discover.CoverCrop
import coil3.request.ImageRequest
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.lumierexx.myoon.core.model.Covers
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lumierexx.myoon.core.discover.CoverFrame
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.ui.theme.Motion
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** A 48 dp circular icon button (`w-3xl h-3xl rounded-full`). */
@Composable
fun IconButton48(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
    tint: Color = MyoonColors.TextSecondary,
    size: Dp = 48.dp,
    background: Modifier = Modifier,
    /** Cross-fade and scale between icons when [icon] changes (play/pause and other toggles). */
    animateIcon: Boolean = false,
    /** A light tick when tapped, for buttons that change something: toggles, play and skip. */
    haptic: Boolean = animateIcon,
) {
    val press = rememberPressSource()
    val haptics = LocalHapticFeedback.current
    val tap = {
        // Off with the system's touch vibration setting.
        if (haptic) haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        onClick()
    }
    Box(
        modifier
            .size(size)
            .pressScale(press)
            .then(background)
            .clip(CircleShape)
            .clickable(press, LocalIndication.current, onClick = tap, role = Role.Button, onClickLabel = null)
            .then(if (contentDescription != null) Modifier.semanticsLabel(contentDescription) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (animateIcon) {
            AnimatedContent(
                targetState = icon,
                transitionSpec = {
                    (fadeIn(Motion.small()) + scaleIn(Motion.small(), initialScale = 0.6f)) togetherWith
                        (fadeOut(Motion.small()) + scaleOut(Motion.small(), targetScale = 0.6f)) using SizeTransform(clip = false)
                },
                contentAlignment = Alignment.Center,
                label = "icon",
            ) { Icon(it, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize)) }
        } else {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
        }
    }
}

private fun Modifier.semanticsLabel(label: String) = semantics { contentDescription = label }

/** Round button in a page header: flat card colour, white icon. */
@Composable
fun HeaderButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) = IconButton48(
    icon = icon,
    contentDescription = contentDescription,
    onClick = onClick,
    modifier = modifier,
    iconSize = IconSize.button,
    tint = MyoonColors.TextPrimary,
    background = Modifier.background(MyoonColors.Card, CircleShape),
)

/** Profil has something to tell that was not looked at yet. */
val LocalProfileNews = compositionLocalOf { false }

/** Header account button, with a dot while there is news in Profil. */
@Composable
fun AccountButton(onClick: () -> Unit, modifier: Modifier = Modifier) = Box(modifier) {
    val news = LocalProfileNews.current
    HeaderButton(Symbols.Person, stringResource(if (news) R.string.action_account_news else R.string.action_account), onClick)
    // On the edge of the round button.
    if (news) Box(Modifier.align(Alignment.TopEnd).padding(Space.xs).size(8.dp).background(MyoonColors.TextPrimary, CircleShape))
}

/** Top of a page opened from another one: back, and the page's one large title under it. */
@Composable
fun BackHeader(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(top = Space.sm, bottom = Space.md)) {
        // The arrow itself lines up with the page edge, not its 48 dp target.
        IconButton48(
            Symbols.ArrowBack,
            stringResource(R.string.action_back),
            onBack,
            Modifier.padding(start = Space.page - Space.md),
            iconSize = IconSize.button,
            tint = MyoonColors.TextPrimary,
        )
        Text(
            title,
            style = MyoonType.PageHeading,
            color = MyoonColors.TextPrimary,
            modifier = Modifier.padding(horizontal = Space.page).padding(top = Space.xs).androidxHeading(),
        )
    }
}

/** A flat card: colour only, no line, sheen or shadow. */
fun Modifier.card(): Modifier = clip(CardShape).background(MyoonColors.Card)

private val CardShape = RoundedCornerShape(Radius.card)

/** Screen header: `px-page pt-xl pb-md`, page heading plus trailing actions. */
@Composable
fun PageHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = Space.page, end = Space.page, top = Space.xl, bottom = Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MyoonType.PageHeading,
                color = MyoonColors.TextPrimary,
                modifier = Modifier.androidxHeading(),
            )
            if (subtitle != null) {
                Text(subtitle, style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), content = actions)
    }
}

fun Modifier.androidxHeading() = semantics { heading() }

/** Section heading. */
@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MyoonType.SectionHeading, color = MyoonColors.TextPrimary, modifier = modifier.androidxHeading())
}

/** How much of a cover is there: one that had to be fetched fades in, one from memory is there at once. */
@Stable
internal class Arrival(private val scope: CoroutineScope) {
    private var light by mutableFloatStateOf(1f)
    val complete: Boolean get() = light == 1f
    val modifier: Modifier = Modifier.graphicsLayer { alpha = light }

    fun of(picture: AsyncImagePainter.State.Success) {
        if (picture.result.dataSource == DataSource.MEMORY_CACHE) return
        light = 0f
        scope.launch { animate(0f, 1f, animationSpec = Motion.small()) { v, _ -> light = v } }
    }
}

@Composable
internal fun rememberArrival(): Arrival {
    val scope = rememberCoroutineScope()
    return remember { Arrival(scope) }
}

/** Album art from the provider: a plain tile until it is there, one with a note if there is none. */
@Composable
fun Artwork(url: String?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(Radius.cover), px: Int = Covers.DEFAULT_PX) {
    val source = rememberCoverSource(url, px)
    CoverTile(modifier, shape, missing = source.missing) {
        source.url?.let { address ->
            key(source.round) {
                val arrival = rememberArrival()
                AsyncImage(
                    address, contentDescription = null, contentScale = ContentScale.Crop,
                    onError = { source.onError() }, onSuccess = arrival::of, modifier = Modifier.matchParentSize().then(arrival.modifier),
                )
            }
        }
    }
}

/**
 * The cover as the background of a large box: black bars in its file are out of sight, and
 * writing on it is not cut at the sides if a small shift or a slightly smaller picture helps.
 */
@Composable
fun HeroArtwork(url: String?, modifier: Modifier = Modifier) {
    val source = rememberCoverSource(url, Covers.HERO_PX)
    // Seen before, on another screen for instance: placed right from the first frame.
    var loaded by remember(url) { mutableStateOf(source.url?.takeIf { sizes.get(it) != null }) }
    val frame = rememberCoverFrame(loaded)
    val crop = rememberCoverCrop(loaded)
    var picture by remember(url) { mutableStateOf(source.url?.let(sizes::get) ?: Size.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val place = remember(crop, frame, picture, box) {
        if (crop == null || frame != CoverFrame.WHOLE || picture == Size.Zero || box == IntSize.Zero) CoverCrop.Place.CENTRE
        else crop.place(box.width / box.height.toFloat())
    }
    CoverTile(modifier.onSizeChanged { box = it }, RectangleShape, missing = source.missing) {
        source.url?.let { address ->
            key(source.round) {
                val arrival = rememberArrival()
                // The cover from the lists, until the large one is there.
                if (loaded == null || !arrival.complete) {
                    AsyncImage(remember(url) { Covers.candidates(url).firstOrNull() }, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                }
                // Goes on above a smaller picture, soft: a copy of a few pixels.
                if (place.scale < 1f) {
                    val tiny = ImageRequest.Builder(LocalContext.current).data(address).size(TINY_PX).build()
                    AsyncImage(tiny, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                }
                AsyncImage(
                    model = address,
                    contentDescription = null,
                    // The size and place it had while loading must not matter, so both follow [place].
                    contentScale = remember(place) { ScaledCrop(place.scale) },
                    alignment = remember(place) { PlacedCrop(place.shift) },
                    onError = { source.onError() },
                    onSuccess = {
                        picture = Size(it.result.image.width.toFloat(), it.result.image.height.toFloat())
                        sizes.put(address, picture)
                        loaded = address
                        arrival.of(it)
                    },
                    modifier = Modifier
                        .matchParentSize()
                        .then(arrival.modifier)
                        .then(if (place.scale < 1f) Modifier.fadedTop(1f - place.scale) else Modifier)
                        .then(
                            if (frame == CoverFrame.WHOLE) Modifier else Modifier.graphicsLayer {
                                val zoom = frame.zoom(picture.width, picture.height, size.width, size.height)
                                scaleX = zoom.scale
                                scaleY = zoom.scale
                                translationX = zoom.dx
                                translationY = zoom.dy
                            },
                        ),
                )
            }
        }
    }
}

/** Sizes of the pictures [HeroArtwork] has shown, by address. */
private val sizes = LruCache<String, Size>(64)

/** Fills the box like [ContentScale.Crop], times [scale]. */
private class ScaledCrop(private val scale: Float) : ContentScale {
    override fun computeScaleFactor(srcSize: Size, dstSize: Size): ScaleFactor {
        val full = ContentScale.Crop.computeScaleFactor(srcSize, dstSize)
        // A picture no wider than the box cannot be smaller.
        val least = dstSize.width / srcSize.width
        return maxOf(full.scaleX * scale, least).let { ScaleFactor(it, it) }
    }
}

/** At the bottom of the box, moved sideways by [shift] of the picture's width. */
private class PlacedCrop(private val shift: Float) : Alignment {
    override fun align(size: IntSize, space: IntSize, layoutDirection: LayoutDirection): IntOffset {
        val spare = space.width - size.width
        val x = (spare / 2f - shift * size.width).roundToInt().coerceIn(minOf(spare, 0), maxOf(spare, 0))
        return IntOffset(x, if (size.height < space.height) space.height - size.height else (space.height - size.height) / 2)
    }
}

/** The picture starts [gap] of the height down and comes in softly from there. */
private fun Modifier.fadedTop(gap: Float) = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val top = size.height * gap
        drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = top, endY = top + 48.dp.toPx()), blendMode = BlendMode.DstIn)
    }

private const val TINY_PX = 24

@Composable
private fun CoverTile(modifier: Modifier, shape: Shape, missing: Boolean, picture: @Composable BoxScope.() -> Unit) = Box(
    modifier
        .clip(shape)
        .background(MyoonColors.SurfaceElevated)
        .clearAndSetSemantics { },
    contentAlignment = Alignment.Center,
) {
    if (missing) Icon(Symbols.MusicNote, null, tint = MyoonColors.TextTertiary, modifier = Modifier.size(IconSize.inline))
    picture()
}

/** `mm:ss` with two-digit minutes, as in the design ("03:42"). */
fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    return if (h > 0) "%d:%02d:%02d".format(h, total % 3600 / 60, total % 60) else "%02d:%02d".format(total / 60, total % 60)
}

/**
 * A song in a list: 56 dp cover, title and one dimmer line, and a more button with working
 * actions only. The song that is playing has moving bars on its cover.
 */
@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrent: Boolean = false,
    menu: List<Pair<String, () -> Unit>> = emptyList(),
    showDuration: Boolean = false,
    /** Place on an album, shown instead of the cover every song there shares. */
    number: Int? = null,
    /** Second line when it is not "artist · album" or "artist · duration". */
    subtitle: String? = null,
) {
    val nowPlaying = stringResource(R.string.now_playing)
    val name = track.shown
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        val missing = LocalTrackMissing.current(track.id.value)
        Row(
            Modifier
                .weight(1f)
                .alpha(if (missing) 0.45f else 1f)
                .clip(RoundedCornerShape(Radius.sm))
                .pressClickable(pressedScale = PressScale.Wide, onClick = onClick)
                .semantics { if (isCurrent) stateDescription = nowPlaying },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            if (number == null) {
                SongCover(track.artworkUrl, isCurrent)
            } else {
                Box(Modifier.size(width = 32.dp, height = 48.dp), contentAlignment = Alignment.Center) {
                    if (isCurrent) EqualizerBars() else Text("$number", style = MyoonType.MetaSmTabular, color = MyoonColors.TextSecondary)
                }
            }
            Column(Modifier.weight(1f)) {
                OneLine(name.title, MyoonType.SongTitle, MyoonColors.TextPrimary)
                // "Artist · Album"; "Artist · 04:42" in a playlist, or when there is no album.
                val album = track.album?.takeIf { it.isNotBlank() && !showDuration }
                val second = album ?: track.durationMs?.let(::formatDuration)
                val sub = when {
                    missing -> stringResource(R.string.device_missing)
                    subtitle != null -> subtitle
                    else -> second?.let { stringResource(R.string.track_subtitle, name.artist, it) } ?: name.artist
                }
                val openArtist = LocalOpenArtist.current
                OneLine(
                    sub,
                    MyoonType.ArtistName,
                    MyoonColors.TextSecondary,
                    // Tapping the artist opens the artist page; the rest of the row plays.
                    if (openArtist != null && subtitle == null && track.artist.isNotBlank() && !track.id.value.startsWith("local:")) {
                        Modifier.pressClickable(pressedScale = PressScale.Wide, role = Role.Button) { openArtist(name.artist) }
                    } else Modifier,
                )
            }
        }
        if (menu.isNotEmpty()) {
            var open by remember { mutableStateOf(false) }
            Box {
                IconButton48(Symbols.MoreVert, stringResource(R.string.action_more, name.title), { open = true })
                MyoonMenu(open, { open = false }, menu)
            }
        }
    }
}

/** Opens an artist page by name (provided by the app shell); null where there is none. */
val LocalOpenArtist = androidx.compose.runtime.staticCompositionLocalOf<((String) -> Unit)?> { null }

/** True for a device song whose file is gone (provided by the app shell). */
val LocalTrackMissing = androidx.compose.runtime.staticCompositionLocalOf<(String) -> Boolean> { { false } }

/** Pill buttons: the screen's one white button, or a grey one. */
enum class PillStyle { Primary, Elevated }

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PillStyle = PillStyle.Elevated,
    icon: ImageVector? = null,
    horizontalPadding: Dp = Space.xl,
    minHeight: Dp = 48.dp,
) {
    val (bg, fg) = when (style) {
        PillStyle.Primary -> MyoonColors.Primary to MyoonColors.OnPrimary
        PillStyle.Elevated -> MyoonColors.Active to MyoonColors.TextPrimary
    }
    val press = rememberPressSource()
    Row(
        modifier
            .defaultMinSize(minHeight = minHeight)
            .pressScale(press)
            .clip(CircleShape)
            .background(bg)
            .clickable(press, LocalIndication.current, onClick = onClick, role = Role.Button)
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(IconSize.inline))
        Text(text, style = MyoonType.LabelMd, color = fg)
    }
}

/** Centered empty / error state: 40 dp icon, title-lg, body and one action. */
@Composable
fun StatePanel(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    iconTint: Color = MyoonColors.TextSecondary,
    action: Pair<String, () -> Unit>? = null,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = Space.x3l),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Icon(icon, null, tint = iconTint, modifier = Modifier.size(40.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(title, style = MyoonType.TitleLg, color = MyoonColors.TextPrimary, textAlign = TextAlign.Center)
            Text(body, style = MyoonType.BodyMd, color = MyoonColors.TextSecondary, textAlign = TextAlign.Center)
        }
        if (action != null) PillButton(action.first, action.second)
    }
}

/** Songs on their way: rows of the size and shape of [TrackRow], so nothing moves when they arrive. */
@Composable
fun LoadingSongs(label: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = Space.page).semantics { contentDescription = label; liveRegion = LiveRegionMode.Polite }) {
        listOf(0.66f to 0.40f, 0.52f to 0.33f, 0.74f to 0.45f, 0.45f to 0.36f, 0.60f to 0.30f).forEach { (title, artist) ->
            Row(
                Modifier.heightIn(min = 64.dp).padding(vertical = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                SkeletonBlock(Modifier.size(56.dp), RoundedCornerShape(Radius.cover))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    SkeletonBlock(Modifier.fillMaxWidth(title).height(Space.lg), RoundedCornerShape(Radius.sm))
                    SkeletonBlock(Modifier.fillMaxWidth(artist).height(Space.md), RoundedCornerShape(Radius.sm))
                }
            }
        }
    }
}

/** A place that is still being filled; breathes slowly. */
@Composable
fun SkeletonBlock(modifier: Modifier, shape: Shape) {
    val pulse = rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 1f,
        targetValue = 0.5f,
        animationSpec = infiniteRepeatable(tween(1_000), RepeatMode.Reverse),
        label = "alpha",
    )
    Box(modifier.graphicsLayer { alpha = pulse.value }.background(MyoonColors.Card, shape))
}

/** Text style helper for single-line labels. */
@Composable
fun OneLine(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) =
    Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)

/** Height spacer shortcut. */
@Composable
fun VSpace(h: Dp) = Box(Modifier.height(h))

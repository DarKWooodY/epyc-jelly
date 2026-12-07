package app.epyc.jelly.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import app.epyc.jelly.ui.LocalNav
import org.jellyfin.sdk.model.api.BaseItemKind
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Subtitles
import app.epyc.jelly.data.mediaBadges
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.epyc.jelly.data.Img
import app.epyc.jelly.data.displaySubtitle
import app.epyc.jelly.data.displayTitle
import app.epyc.jelly.data.progress
import app.epyc.jelly.ui.theme.Abyss
import app.epyc.jelly.ui.theme.Edge
import app.epyc.jelly.ui.theme.LocalLayout
import app.epyc.jelly.ui.theme.ContentColor
import app.epyc.jelly.ui.theme.LocalContentColor
import app.epyc.jelly.ui.theme.T
import app.epyc.jelly.ui.theme.Type
import coil3.compose.AsyncImage
import org.jellyfin.sdk.model.api.BaseItemDto

/**
 * Remembers which element had focus on a screen so it can be given back when the screen returns
 * (after closing details or the player).
 */
class FocusMemory {
	var key: String? = null
	var restore: Boolean = false

	/** True once the screen gave its initial focus to the element that asked for it. */
	var initialised: Boolean = false
}

val LocalFocusMemory = compositionLocalOf { FocusMemory() }

/**
 * What a screen loaded, kept for as long as the screen stays in the history: coming back to it shows
 * the very same titles at once, so the list scrolls back to the line that was left instead of jumping
 * while it loads again.
 */
val LocalKept = compositionLocalOf<MutableMap<String, Any?>> { HashMap() }

@Composable
fun <T> rememberKept(key: String, vararg inputs: Any?, init: () -> T): androidx.compose.runtime.MutableState<T> {
	val store = LocalKept.current
	val fullKey = if (inputs.isEmpty()) key else "$key#${inputs.contentHashCode()}"
	@Suppress("UNCHECKED_CAST")
	return remember(store, fullKey) { store.getOrPut(fullKey) { androidx.compose.runtime.mutableStateOf(init()) } as androidx.compose.runtime.MutableState<T> }
}

@Composable
fun <T> rememberKeptList(key: String, vararg inputs: Any?): androidx.compose.runtime.snapshots.SnapshotStateList<T> {
	val store = LocalKept.current
	val fullKey = if (inputs.isEmpty()) key else "$key#${inputs.contentHashCode()}"
	@Suppress("UNCHECKED_CAST")
	return remember(store, fullKey) { store.getOrPut(fullKey) { androidx.compose.runtime.mutableStateListOf<T>() } as androidx.compose.runtime.snapshots.SnapshotStateList<T> }
}

@Composable
fun Icon(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = Color.Unspecified, size: Dp = 20.dp) {
	val color = if (tint != Color.Unspecified) tint else LocalContentColor.current
	Image(
		painter = rememberVectorPainter(icon),
		contentDescription = null,
		colorFilter = ColorFilter.tint(color),
		modifier = modifier.size(size),
	)
}

@Composable
fun NetImage(url: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop, alignment: Alignment = Alignment.Center) {
	AsyncImage(
		model = url,
		contentDescription = null,
		contentScale = contentScale,
		alignment = alignment,
		modifier = modifier,
	)
}

/**
 * Base of every interactive element. Handles remote (D-pad) focus and touch the same way: the
 * element grows with a spring, gets a bright outline and reports focus so screens can react.
 */
@Composable
fun Focusable(
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	shape: Shape = Abyss.CardShape,
	focusKey: String? = null,
	autoFocus: Boolean = false,
	scale: Float = 1.06f,
	outline: Boolean = true,
	onFocused: () -> Unit = {},
	onLongClick: (() -> Unit)? = null,
	content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
	val interaction = remember { MutableInteractionSource() }
	val focused by interaction.collectIsFocusedAsState()
	val pressed by interaction.collectIsPressedAsState()
	val animatedScale by animateFloatAsState(
		targetValue = when {
			pressed -> scale - 0.04f
			focused -> scale
			else -> 1f
		},
		animationSpec = spring(dampingRatio = 0.65f, stiffness = 380f),
		label = "focusScale",
	)
	val outlineAlpha by animateFloatAsState(if (focused && outline) 1f else 0f, tween(180), label = "outline")

	val memory = LocalFocusMemory.current
	val requester = remember { FocusRequester() }
	val currentOnFocused by rememberUpdatedState(onFocused)

	LaunchedEffect(focused) {
		if (focused) {
			memory.key = focusKey
			currentOnFocused()
		}
	}
	LaunchedEffect(Unit) {
		val shouldRestore = focusKey != null && memory.restore && memory.key == focusKey
		val shouldAutoFocus = autoFocus && !memory.initialised && !memory.restore
		if (shouldRestore || shouldAutoFocus) {
			memory.restore = false
			memory.initialised = true
			// The request is lost when it comes before the element is laid out or before the window
			// itself has focus (cold start): insist for a short while until it holds
			repeat(8) {
				runCatching { requester.requestFocus() }
				delay(90)
				if (focused) return@LaunchedEffect
			}
		}
	}

	Box(
		modifier = modifier
			.zIndex(if (focused) 1f else 0f)
			.graphicsLayer {
				scaleX = animatedScale
				scaleY = animatedScale
			}
			.focusRequester(requester)
			.clip(shape)
			.border(2.dp, Abyss.Accent.copy(alpha = outlineAlpha), shape)
			// The Menu key of TV remotes opens the same options as a long press
			.onKeyEvent { event ->
				if (onLongClick != null && event.type == KeyEventType.KeyUp && event.key == Key.Menu) {
					onLongClick()
					true
				} else false
			}
			.combinedClickable(interactionSource = interaction, indication = null, onLongClick = onLongClick, onClick = onClick),
		content = { content(focused) },
	)
}

/** Glass pill button that turns solid white when focused, like Abyss' buttons. */
@Composable
fun PillButton(
	text: String,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	icon: ImageVector? = null,
	focusKey: String? = null,
	autoFocus: Boolean = false,
	prominent: Boolean = false,
) {
	Focusable(
		onClick = onClick,
		modifier = modifier,
		shape = Abyss.PillShape,
		focusKey = focusKey,
		autoFocus = autoFocus,
		scale = 1.08f,
		outline = false,
	) { focused ->
		val background by animateColorAsState(
			when {
				focused -> Abyss.Accent
				prominent -> Abyss.GlassStrong
				else -> Abyss.Glass
			},
			tween(180), label = "pillBg",
		)
		val content by animateColorAsState(if (focused) Abyss.OnLight else Abyss.Text, tween(180), label = "pillFg")
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
			modifier = Modifier
				.background(background)
				.border(if (prominent && !focused) 1.5.dp else 1.dp, if (focused) Color.Transparent else if (prominent) Abyss.TextDim else Abyss.GlassBorder, Abyss.PillShape)
				.padding(horizontal = if (text.isEmpty()) 11.dp else 18.dp, vertical = 10.dp),
		) {
			if (icon != null) Icon(icon, tint = content, size = 18.dp)
			if (text.isNotEmpty()) T(text, style = Type.BodyStrong, color = content, maxLines = 1)
		}
	}
}

@Composable
fun RoundIconButton(
	icon: ImageVector,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	tint: Color = Abyss.Text,
	focusKey: String? = null,
) {
	Focusable(onClick = onClick, modifier = modifier, shape = CircleShape, focusKey = focusKey, scale = 1.12f, outline = false) { focused ->
		val background by animateColorAsState(if (focused) Abyss.Accent else Abyss.Glass, tween(180), label = "roundBg")
		Box(
			contentAlignment = Alignment.Center,
			modifier = Modifier
				.size(40.dp)
				.background(background)
				.border(1.dp, if (focused) Color.Transparent else Abyss.GlassBorder, CircleShape),
		) {
			Icon(icon, tint = if (focused && tint == Abyss.Text) Abyss.OnLight else tint, size = 20.dp)
		}
	}
}

/** Small informative chip (rating, runtime, score). */
@Composable
fun MetaPill(text: String, icon: ImageVector? = null) {
	Row(
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(5.dp),
		modifier = Modifier
			.clip(RoundedCornerShape(7.dp))
			.background(Abyss.Glass)
			.border(1.dp, Abyss.GlassBorder, RoundedCornerShape(7.dp))
			.padding(horizontal = 8.dp, vertical = 4.dp),
	) {
		if (icon != null) Icon(icon, tint = Abyss.Text, size = 12.dp)
		T(text, style = Type.Caption, color = Abyss.Text, maxLines = 1)
	}
}

@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier) {
	Box(
		modifier
			.height(4.dp)
			.clip(Abyss.PillShape)
			.background(Abyss.ProgressTrack),
	) {
		Box(
			Modifier
				.fillMaxHeight()
				.fillMaxWidth(progress.coerceIn(0f, 1f))
				.clip(Abyss.PillShape)
				.background(Abyss.Progress),
		)
	}
}

@Composable
private fun WatchedBadge(modifier: Modifier = Modifier) {
	Box(
		contentAlignment = Alignment.Center,
		modifier = modifier
			.size(20.dp)
			.clip(CircleShape)
			.background(Abyss.Accent),
	) {
		Icon(Icons.Rounded.Check, tint = Abyss.OnLight, size = 13.dp)
	}
}

@Composable
private fun CountBadge(count: Int, modifier: Modifier = Modifier) {
	Box(
		contentAlignment = Alignment.Center,
		modifier = modifier
			.clip(Abyss.PillShape)
			.background(Abyss.Accent)
			.padding(horizontal = 6.dp, vertical = 2.dp),
	) {
		T(count.toString(), style = Type.Caption, color = Abyss.OnLight)
	}
}

@Composable
private fun CardLabels(title: String, subtitle: String?, focused: Boolean) {
	val titleColor by animateColorAsState(if (focused) Abyss.Text else Abyss.TextDim, tween(180), label = "cardTitle")
	Column(Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp)) {
		T(title, style = Type.BodyStrong, color = titleColor, maxLines = 1)
		if (!subtitle.isNullOrEmpty()) T(subtitle, style = Type.Label, color = Abyss.TextFaint, maxLines = 1)
	}
}

/** Portrait poster card (movies, shows). */
@Composable
fun PosterCard(
	item: BaseItemDto,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	width: Dp = 118.dp,
	focusKey: String? = null,
	autoFocus: Boolean = false,
	onFocused: () -> Unit = {},
) {
	val interaction = remember { mutableFocusFlag() }
	Column(modifier.width(width)) {
		Focusable(
			onClick = onClick,
			focusKey = focusKey,
			autoFocus = autoFocus,
			scale = 1.08f,
			onFocused = onFocused,
			onLongClick = menuAction(item),
			// Record covers are square, film posters are not
			modifier = Modifier.fillMaxWidth().aspectRatio(if (item.isMusic()) 1f else 2f / 3f),
		) { focused ->
			interaction.value = focused
			Box(Modifier.fillMaxSize().background(Abyss.BackgroundRaised)) {
				NetImage(if (item.isMusic()) Img.cover(item) else Img.poster(item), Modifier.fillMaxSize())
				val userData = item.userData
				when {
					userData?.played == true -> WatchedBadge(Modifier.align(Alignment.TopEnd).padding(6.dp))
					(userData?.unplayedItemCount ?: 0) > 0 ->
						CountBadge(userData?.unplayedItemCount ?: 0, Modifier.align(Alignment.TopEnd).padding(6.dp))
				}
				item.progress()?.let {
					ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(8.dp).fillMaxWidth())
				}
				// In a photo folder, tells a home video from a photo at a glance
				if (item.type == org.jellyfin.sdk.model.api.BaseItemKind.VIDEO) {
					Box(
						Modifier
							.align(Alignment.BottomStart)
							.padding(6.dp)
							.size(28.dp)
							.clip(androidx.compose.foundation.shape.CircleShape)
							.background(Color(0xB3000000)),
						contentAlignment = Alignment.Center,
					) {
						Icon(Icons.Rounded.Videocam, size = 18.dp, tint = Color.White)
					}
				}
			}
		}
		CardLabels(item.displayTitle(), item.displaySubtitle(), interaction.value)
	}
}

private fun BaseItemDto.isMusic() =
	type == org.jellyfin.sdk.model.api.BaseItemKind.MUSIC_ALBUM || type == org.jellyfin.sdk.model.api.BaseItemKind.AUDIO ||
		type == org.jellyfin.sdk.model.api.BaseItemKind.MUSIC_ARTIST

/** Landscape card with artwork, progress and a two line caption: used for continue watching and episodes. */
@Composable
fun LandscapeCard(
	item: BaseItemDto,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	width: Dp = 224.dp,
	focusKey: String? = null,
	autoFocus: Boolean = false,
	badge: String? = null,
	onFocused: () -> Unit = {},
) {
	val interaction = remember { mutableFocusFlag() }
	Column(modifier.width(width)) {
		Focusable(
			onClick = onClick,
			focusKey = focusKey,
			autoFocus = autoFocus,
			onFocused = onFocused,
			onLongClick = menuAction(item),
			modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
		) { focused ->
			interaction.value = focused
			Box(Modifier.fillMaxSize().background(Abyss.BackgroundRaised)) {
				NetImage(Img.landscape(item), Modifier.fillMaxSize())
				// Soft shade so the progress line and badge stay readable on bright artwork
				Box(
					Modifier
						.fillMaxSize()
						.background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0x99000000)))
				)
				if (badge != null) {
					Box(
						Modifier
							.align(Alignment.TopStart)
							.padding(8.dp)
							.clip(Abyss.PillShape)
							.background(Abyss.Accent)
							.padding(horizontal = 8.dp, vertical = 3.dp)
					) { T(badge, style = Type.Caption, color = Abyss.OnLight) }
				}
				if (item.userData?.played == true) WatchedBadge(Modifier.align(Alignment.TopEnd).padding(8.dp))
				item.progress()?.let {
					ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth())
				}
			}
		}
		CardLabels(item.displayTitle(), item.displaySubtitle(), interaction.value)
	}
}

private fun mutableFocusFlag() = androidx.compose.runtime.mutableStateOf(false)

/** Titled horizontal list. Vertical padding leaves room for the focused card to grow without clipping. */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun <I> SectionRow(
	title: String,
	items: List<I>,
	modifier: Modifier = Modifier,
	key: ((I) -> Any)? = null,
	card: @Composable (index: Int, item: I) -> Unit,
) {
	Column(modifier) {
		ContentColor(Abyss.Text) {
			T(title, style = Type.Section, modifier = Modifier.padding(start = Edge, bottom = 2.dp))
		}
		// With a remote the focused card always settles at the same place, at the left edge: every press
		// slides the row by exactly one card, instead of the default "just enough to show it" jumps.
		val pivot = with(androidx.compose.ui.platform.LocalDensity.current) { Edge.toPx() }
		val pivotSpec = remember(pivot) {
			object : androidx.compose.foundation.gestures.BringIntoViewSpec {
				override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = offset - pivot
			}
		}
		androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides pivotSpec) {
			LazyRow(
				contentPadding = PaddingValues(horizontal = Edge, vertical = 12.dp),
				horizontalArrangement = Arrangement.spacedBy(16.dp),
				// Coming back to a row lands on the card it was left on, as on the home screen of the TV
				modifier = Modifier.focusRestorer(),
			) {
				items(items.size, key = if (key != null) { index -> key(items[index]) } else null) { index ->
					card(index, items[index])
				}
			}
		}
	}
}

/**
 * Inside [content], a list that scrolls to follow the focus keeps the focused row in its middle:
 * the rows before and after stay in view, instead of the focus riding the edge of the list.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun CenteredFocusScroll(content: @Composable () -> Unit) {
	val spec = remember {
		object : androidx.compose.foundation.gestures.BringIntoViewSpec {
			override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = offset - (containerSize - size) / 2f
		}
	}
	androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides spec, content = content)
}

/** Pulsing placeholders shown while a screen loads. */
@Composable
fun SkeletonRow(modifier: Modifier = Modifier, landscape: Boolean = true) {
	val transition = rememberInfiniteTransition(label = "skeleton")
	val alpha by transition.animateFloat(0.35f, 0.9f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "skeletonAlpha")
	Column(modifier.padding(start = Edge)) {
		Box(
			Modifier
				.width(160.dp)
				.height(16.dp)
				.clip(Abyss.PillShape)
				.background(Abyss.Glass.copy(alpha = 0.12f * alpha))
		)
		Spacer(Modifier.height(14.dp))
		// As wide as a real row: the cards run off the edge of the screen instead of being squeezed into
		// a narrow grey block on the right
		Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
			repeat(5) {
				Box(
					Modifier
						.width(if (landscape) 224.dp else 118.dp)
						.aspectRatio(if (landscape) 16f / 9f else 2f / 3f)
						.clip(Abyss.CardShape)
						.background(Color.White.copy(alpha = 0.06f * alpha))
				)
			}
		}
	}
}

private val menuTypes = setOf(
	BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.EPISODE, BaseItemKind.SEASON,
	BaseItemKind.VIDEO, BaseItemKind.MUSIC_VIDEO, BaseItemKind.BOX_SET,
	BaseItemKind.MUSIC_ALBUM, BaseItemKind.AUDIO, BaseItemKind.MUSIC_ARTIST, BaseItemKind.PLAYLIST,
)

/** Long press (or the Menu key) on a title opens its options. Libraries and folders have none. */
@Composable
private fun menuAction(item: BaseItemDto): (() -> Unit)? {
	val nav = LocalNav.current
	return if (item.type in menuTypes) {
		{ nav.menuItem = item }
	} else null
}

/**
 * Picture and sound quality of a title at a glance (4K, Dolby Vision, Atmos…), followed by the
 * languages it can be heard in. Subtitles are listed in the file details of the title page.
 */
@Composable
fun MediaBadgeRow(item: BaseItemDto, modifier: Modifier = Modifier) {
	val badges = remember(item.id, item.mediaStreams, item.mediaSources) { item.mediaBadges() } ?: return
	Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
		badges.video.forEach { QualityBadge(it) }
		badges.audio?.let { QualityBadge(it) }
		if (badges.audioLanguages.isNotEmpty()) {
			Icon(Icons.AutoMirrored.Rounded.VolumeUp, tint = Abyss.TextDim, size = 15.dp, modifier = Modifier.padding(start = 6.dp))
			T(badges.audioLanguages.joinToString(" "), style = Type.Body, color = Abyss.Text, maxLines = 1)
		}
	}
}

/** Outlined badge, visually distinct from the grey fact pills (year, runtime…). */
@Composable
private fun QualityBadge(text: String) {
	Box(
		Modifier
			.clip(RoundedCornerShape(6.dp))
			.border(1.2.dp, Abyss.TextDim, RoundedCornerShape(6.dp))
			.padding(horizontal = 7.dp, vertical = 2.dp)
	) {
		T(text.uppercase(), style = Type.Caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = Abyss.Text, maxLines = 1)
	}
}

/** Lays its children side by side on wide screens and one under the other on phones. */
@Composable
fun Stack(vertical: Boolean, spacing: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
	if (vertical) {
		Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing), horizontalAlignment = Alignment.CenterHorizontally) { content() }
	} else {
		Row(modifier, horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically) { content() }
	}
}

/**
 * Remote presses toward these sides stay inside the group: at the bottom of a wall of posters, down
 * no longer sends the focus to whatever happens to lie further away (the alphabet, a button…).
 */
fun Modifier.keepFocusInside(down: Boolean = true, right: Boolean = false): Modifier = this
	.focusProperties {
		onExit = {
			val direction = requestedFocusDirection
			if ((down && direction == androidx.compose.ui.focus.FocusDirection.Down) || (right && direction == androidx.compose.ui.focus.FocusDirection.Right)) cancelFocusChange()
		}
	}
	.focusGroup()

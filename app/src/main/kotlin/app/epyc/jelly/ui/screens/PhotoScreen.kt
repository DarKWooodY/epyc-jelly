package app.epyc.jelly.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.epyc.jelly.R
import app.epyc.jelly.data.Img
import app.epyc.jelly.data.Repo
import app.epyc.jelly.data.str
import app.epyc.jelly.ui.LocalNav
import app.epyc.jelly.ui.components.Icon
import app.epyc.jelly.ui.components.rememberKept
import app.epyc.jelly.ui.components.JellyLoader
import app.epyc.jelly.ui.components.NetImage
import app.epyc.jelly.ui.components.PillButton
import app.epyc.jelly.ui.theme.Abyss
import app.epyc.jelly.ui.theme.T
import app.epyc.jelly.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import java.util.UUID

// Seconds a photo stays on screen in a slideshow; up and down pick another, kept while the app runs
private val slideChoices = listOf(3, 5, 10, 20, 30)
private var slideSeconds by mutableStateOf(5)

private val viewable = setOf(BaseItemKind.PHOTO, BaseItemKind.VIDEO)

/**
 * Full screen viewer for the photos and home videos of a folder. Left and right (or a swipe) go
 * from one to the next, OK (or a tap) starts and stops the slideshow on a photo and plays a video,
 * up and down set how long a photo stays, back closes it. A video played from here comes back
 * here when it ends; in a slideshow the show then moves on.
 */
@Composable
fun PhotoScreen(folderId: UUID?, startId: UUID?, autoplay: Boolean = false) {
	val nav = LocalNav.current
	var items by rememberKept("items") { null as List<BaseItemDto>? }
	var error by remember { mutableStateOf<String?>(null) }
	// Survive a trip to the video player and back: the screen is composed anew on return
	var currentId by rememberSaveable { mutableStateOf(startId?.toString()) }
	var slideshow by rememberSaveable { mutableStateOf(false) }
	var playedVideo by rememberSaveable { mutableStateOf<String?>(null) }

	LaunchedEffect(folderId, startId) {
		runCatching {
			suspend fun inFolder(id: UUID) = Repo.children(id).filter { it.type in viewable }
			var siblings = folderId?.let { inFolder(it) }.orEmpty()
			// Not found among the folder given: the full item knows the folder it really sits in
			val start = if (startId != null && siblings.none { it.id == startId }) Repo.item(startId) else null
			val parent = start?.parentId
			if (parent != null && parent != folderId) siblings = runCatching { inFolder(parent) }.getOrDefault(emptyList())
			items = siblings.ifEmpty { listOfNotNull(start) }
		}.onFailure { error = it.message ?: str(R.string.could_not_load) }
	}

	Box(Modifier.fillMaxSize().background(Color.Black)) {
		val list = items
		when {
			error != null -> Column(
				horizontalAlignment = Alignment.CenterHorizontally,
				verticalArrangement = Arrangement.spacedBy(14.dp),
				modifier = Modifier.align(Alignment.Center),
			) {
				T(error.orEmpty(), style = Type.Section)
				PillButton(str(R.string.back), onClick = { nav.pop() }, autoFocus = true)
			}
			list == null -> JellyLoader(88.dp, Modifier.align(Alignment.Center))
			list.isEmpty() -> Column(
				horizontalAlignment = Alignment.CenterHorizontally,
				verticalArrangement = Arrangement.spacedBy(14.dp),
				modifier = Modifier.align(Alignment.Center),
			) {
				T(str(R.string.no_photo_here), style = Type.Section)
				PillButton(str(R.string.back), onClick = { nav.pop() }, autoFocus = true)
			}
			else -> {
				val start = list.indexOfFirst { it.id.toString() == currentId }.coerceAtLeast(0)
				// A video picked in the grid plays at once, a single time: back in the viewer it waits
				LaunchedEffect(Unit) {
					val first = list[start]
					if (autoplay && first.type == BaseItemKind.VIDEO && playedVideo == null) {
						playedVideo = first.id.toString()
						nav.play(first, fromStart = true)
					}
				}
				MediaPager(
					items = list,
					start = start,
					slideshow = slideshow,
					playedVideo = playedVideo,
					onSlideshow = { slideshow = it },
					onShown = { currentId = it.id.toString() },
					onPlay = { video ->
						playedVideo = video.id.toString()
						nav.play(video, fromStart = true)
					},
				)
			}
		}
	}
}

@Composable
private fun MediaPager(
	items: List<BaseItemDto>,
	start: Int,
	slideshow: Boolean,
	playedVideo: String?,
	onSlideshow: (Boolean) -> Unit,
	onShown: (BaseItemDto) -> Unit,
	onPlay: (BaseItemDto) -> Unit,
) {
	val pager = rememberPagerState(initialPage = start) { items.size }
	val scope = rememberCoroutineScope()
	val focus = remember { FocusRequester() }
	// The caption shows for a moment after each move, then leaves the picture alone
	var captionShown by remember { mutableStateOf(true) }
	val current = items[pager.currentPage]
	val isVideo = current.type == BaseItemKind.VIDEO

	LaunchedEffect(Unit) {
		repeat(4) {
			runCatching { focus.requestFocus() }
			delay(250)
		}
	}
	LaunchedEffect(pager.settledPage) { onShown(items[pager.settledPage]) }
	LaunchedEffect(pager.currentPage, slideshow, slideSeconds) {
		captionShown = true
		delay(3_000)
		// A video page keeps its "OK to play" hint
		captionShown = items[pager.currentPage].type == BaseItemKind.VIDEO
	}
	// The slideshow waits on the page that has settled and moves from a scope of its own: the move
	// changes the page, which must not cancel the move itself
	LaunchedEffect(slideshow, pager.settledPage, slideSeconds) {
		if (!slideshow) return@LaunchedEffect
		val shown = items[pager.settledPage]
		if (shown.type == BaseItemKind.VIDEO) {
			if (playedVideo != shown.id.toString()) {
				delay(1_200)
				onPlay(shown)
				return@LaunchedEffect
			}
			delay(1_500)
		} else {
			delay(slideSeconds * 1_000L)
		}
		if (items.size > 1) scope.launch { pager.animateScrollToPage((pager.settledPage + 1) % items.size) }
	}

	fun go(step: Int) {
		val target = pager.currentPage + step
		if (target in items.indices) scope.launch { pager.animateScrollToPage(target) }
	}
	fun ok() {
		if (isVideo) onPlay(current) else onSlideshow(!slideshow)
	}

	Box(
		Modifier
			.fillMaxSize()
			.focusRequester(focus)
			.onPreviewKeyEvent { event ->
				if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
				when (event.key) {
					Key.DirectionRight, Key.MediaNext, Key.MediaFastForward -> { go(1); true }
					Key.DirectionLeft, Key.MediaPrevious, Key.MediaRewind -> { go(-1); true }
					Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Spacebar -> { ok(); true }
					Key.MediaPlayPause, Key.MediaPlay -> { onSlideshow(!slideshow); true }
					Key.DirectionUp -> { slideSeconds = slideChoices.firstOrNull { it > slideSeconds } ?: slideChoices.last(); captionShown = true; true }
					Key.DirectionDown -> { slideSeconds = slideChoices.lastOrNull { it < slideSeconds } ?: slideChoices.first(); captionShown = true; true }
					else -> false
				}
			}
			.focusable()
			.pointerInput(isVideo, slideshow) { detectTapGestures { ok() } },
	) {
		HorizontalPager(state = pager, beyondViewportPageCount = 1, modifier = Modifier.fillMaxSize()) { page ->
			val item = items[page]
			Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
				NetImage(Img.primary(item, maxHeight = 2160), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
				if (item.type == BaseItemKind.VIDEO) {
					Box(
						Modifier.size(96.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
						contentAlignment = Alignment.Center,
					) {
						Icon(Icons.Rounded.PlayArrow, size = 64.dp, tint = Color.White)
					}
				}
			}
		}

		AnimatedVisibility(
			visible = captionShown,
			enter = fadeIn(),
			exit = fadeOut(),
			modifier = Modifier.align(Alignment.BottomCenter),
		) {
			Column(
				horizontalAlignment = Alignment.CenterHorizontally,
				verticalArrangement = Arrangement.spacedBy(4.dp),
				modifier = Modifier
					.windowInsetsPadding(WindowInsets.safeDrawing)
					.padding(bottom = 24.dp)
					.background(Color.Black.copy(alpha = 0.55f), Abyss.CardShape)
					.padding(horizontal = 20.dp, vertical = 10.dp),
			) {
				T(current.name.orEmpty(), style = Type.Section)
				val hint = when {
					isVideo -> str(R.string.play_video_hint)
					slideshow -> str(R.string.slideshow_stop_hint)
					else -> str(R.string.slideshow_start_hint)
				}
				T(
					str(R.string.photo_position, pager.currentPage + 1, items.size) + "  ·  " + hint + "  ·  " +
						str(R.string.slideshow_interval, slideSeconds),
					color = Abyss.TextDim,
				)
			}
		}
	}
}

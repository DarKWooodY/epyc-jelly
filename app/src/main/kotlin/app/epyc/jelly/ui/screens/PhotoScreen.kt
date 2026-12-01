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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/**
 * Full screen photo viewer. Left and right (or a swipe) go through the photos of the same folder,
 * OK (or a tap) starts and stops a slideshow, back closes it.
 */
@Composable
fun PhotoScreen(folderId: UUID?, startId: UUID?) {
	val nav = LocalNav.current
	var photos by remember { mutableStateOf<List<BaseItemDto>?>(null) }
	var error by remember { mutableStateOf<String?>(null) }

	LaunchedEffect(folderId, startId) {
		runCatching {
			suspend fun photosIn(id: UUID) = Repo.children(id).filter { it.type == BaseItemKind.PHOTO }
			var siblings = folderId?.let { photosIn(it) }.orEmpty()
			// Not found among the folder given: the full item knows the folder it really sits in
			val start = if (startId != null && siblings.none { it.id == startId }) Repo.item(startId) else null
			val parent = start?.parentId
			if (parent != null && parent != folderId) siblings = runCatching { photosIn(parent) }.getOrDefault(emptyList())
			photos = siblings.ifEmpty { listOfNotNull(start) }
		}.onFailure { error = it.message ?: str(R.string.could_not_load) }
	}

	Box(Modifier.fillMaxSize().background(Color.Black)) {
		val list = photos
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
			else -> PhotoPager(list, list.indexOfFirst { it.id == startId }.coerceAtLeast(0))
		}
	}
}

@Composable
private fun PhotoPager(photos: List<BaseItemDto>, start: Int) {
	val pager = rememberPagerState(initialPage = start) { photos.size }
	val scope = rememberCoroutineScope()
	val focus = remember { FocusRequester() }
	var slideshow by remember { mutableStateOf(false) }
	// The caption shows for a moment after each move, then leaves the photo alone
	var captionShown by remember { mutableStateOf(true) }

	LaunchedEffect(Unit) {
		repeat(4) {
			runCatching { focus.requestFocus() }
			delay(250)
		}
	}
	LaunchedEffect(pager.currentPage, slideshow, slideSeconds) {
		captionShown = true
		delay(3_000)
		captionShown = false
	}
	LaunchedEffect(slideshow, pager.currentPage, slideSeconds) {
		if (!slideshow) return@LaunchedEffect
		delay(slideSeconds * 1_000L)
		pager.animateScrollToPage((pager.currentPage + 1) % photos.size)
	}

	fun go(step: Int) {
		val target = pager.currentPage + step
		if (target in photos.indices) scope.launch { pager.animateScrollToPage(target) }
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
					Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause, Key.MediaPlay, Key.Spacebar -> {
						slideshow = !slideshow; true
					}
					Key.DirectionUp -> { slideSeconds = slideChoices.firstOrNull { it > slideSeconds } ?: slideChoices.last(); captionShown = true; true }
					Key.DirectionDown -> { slideSeconds = slideChoices.lastOrNull { it < slideSeconds } ?: slideChoices.first(); captionShown = true; true }
					else -> false
				}
			}
			.focusable()
			.pointerInput(Unit) { detectTapGestures { slideshow = !slideshow } },
	) {
		HorizontalPager(state = pager, beyondViewportPageCount = 1, modifier = Modifier.fillMaxSize()) { page ->
			val photo = photos[page]
			Box(Modifier.fillMaxSize()) {
				NetImage(Img.primary(photo, maxHeight = 2160), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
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
				val photo = photos[pager.currentPage]
				T(photo.name.orEmpty(), style = Type.Section)
				T(
					str(R.string.photo_position, pager.currentPage + 1, photos.size) + "  ·  " +
						str(if (slideshow) R.string.slideshow_stop_hint else R.string.slideshow_start_hint) + "  ·  " +
						str(R.string.slideshow_interval, slideSeconds),
					color = Abyss.TextDim,
				)
			}
		}
	}
}

package app.epyc.jelly.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.epyc.jelly.data.Img
import app.epyc.jelly.data.Music
import app.epyc.jelly.data.Repo
import app.epyc.jelly.data.artistLine
import app.epyc.jelly.data.formatClock
import app.epyc.jelly.data.ticksToMs
import app.epyc.jelly.ui.LocalNav
import app.epyc.jelly.ui.Screen
import app.epyc.jelly.ui.components.Focusable
import app.epyc.jelly.ui.components.Icon
import app.epyc.jelly.ui.components.JellyLoader
import app.epyc.jelly.ui.components.NetImage
import app.epyc.jelly.ui.components.PillButton
import app.epyc.jelly.ui.theme.Abyss
import app.epyc.jelly.ui.theme.Edge
import app.epyc.jelly.ui.theme.LocalLayout
import app.epyc.jelly.ui.theme.T
import app.epyc.jelly.ui.theme.Type
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.BaseItemDto
import java.util.UUID

/** An album: its cover, what it is, and its tracks. */
@Composable
fun AlbumScreen(id: UUID) {
	val nav = LocalNav.current
	val context = LocalContext.current
	val compact = LocalLayout.current.compact
	var album by remember { mutableStateOf<BaseItemDto?>(null) }
	var tracks by remember { mutableStateOf<List<BaseItemDto>?>(null) }
	var failed by remember { mutableStateOf(false) }
	LaunchedEffect(id) {
		runCatching {
			album = Repo.item(id)
			tracks = Repo.tracks(id)
		}.onFailure { failed = true }
	}

	fun play(index: Int, shuffled: Boolean = false) {
		val list = tracks ?: return
		Music.play(context, list, index, shuffled)
		nav.push(Screen.Music)
	}

	val header: @Composable (Modifier) -> Unit = { modifier ->
		val current = album
		Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
			NetImage(
				current?.let { Img.cover(it, 720) },
				Modifier.widthIn(max = if (compact) 220.dp else 320.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Abyss.BackgroundRaised),
			)
			T(current?.name.orEmpty(), style = Type.Title, maxLines = 2)
			current?.artistLine()?.let { T(it, style = Type.BodyStrong, color = Abyss.TextDim, maxLines = 1) }
			val list = tracks.orEmpty()
			val total = list.sumOf { (it.runTimeTicks ?: 0L).ticksToMs }
			T(
				listOfNotNull(
					current?.productionYear?.toString(),
					if (list.isNotEmpty()) "${list.size} titre${if (list.size > 1) "s" else ""}" else null,
					if (total > 0) "${total / 60_000} min" else null,
				).joinToString(" · "),
				style = Type.Label,
				color = Abyss.TextFaint,
			)
			Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
				PillButton("Lire", icon = Icons.Rounded.PlayArrow, prominent = true, focusKey = "album-play", autoFocus = true, onClick = { play(0) })
				PillButton("Aléatoire", icon = Icons.Rounded.Shuffle, focusKey = "album-shuffle", onClick = {
					val list2 = tracks.orEmpty()
					if (list2.isNotEmpty()) play(list2.indices.random(), shuffled = true)
				})
			}
		}
	}

	Box(Modifier.fillMaxSize()) {
		AuroraBackground()
		when {
			failed -> T("Impossible de charger cet album.", color = Abyss.TextDim, modifier = Modifier.align(Alignment.Center))
			tracks == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { JellyLoader(56.dp) }
			else -> Row(
				horizontalArrangement = Arrangement.spacedBy(36.dp),
				modifier = Modifier
					.fillMaxSize()
					.windowInsetsPadding(WindowInsets.safeDrawing)
					.padding(horizontal = Edge, vertical = if (compact) 12.dp else 36.dp),
			) {
				if (!compact) header(Modifier.width(320.dp))
				LazyColumn(
					verticalArrangement = Arrangement.spacedBy(4.dp),
					contentPadding = PaddingValues(bottom = 24.dp),
					modifier = Modifier.weight(1f).fillMaxHeight(),
				) {
					if (compact) item { header(Modifier.fillMaxWidth().padding(bottom = 12.dp)) }
					itemsIndexed(tracks.orEmpty(), key = { _, track -> track.id }) { index, track ->
						TrackLine(
							number = (track.indexNumber ?: (index + 1)).toString(),
							track = track,
							albumArtist = album?.artistLine(),
							current = Music.current?.id == track.id,
							focusKey = "track-${track.id}",
						) { play(index) }
					}
				}
			}
		}
	}
}

@Composable
private fun TrackLine(number: String, track: BaseItemDto, albumArtist: String?, current: Boolean, focusKey: String, onClick: () -> Unit) {
	Focusable(onClick = onClick, shape = RoundedCornerShape(12.dp), scale = 1.01f, outline = false, focusKey = focusKey, modifier = Modifier.fillMaxWidth()) { focused ->
		val background by animateColorAsState(if (focused) Abyss.Accent else Color.Transparent, tween(140), label = "trackLine")
		val primary = if (focused) Abyss.OnLight else Abyss.Text
		val secondary = if (focused) Abyss.OnLightDim else Abyss.TextDim
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(14.dp),
			modifier = Modifier.fillMaxWidth().background(background).padding(horizontal = 14.dp, vertical = 10.dp),
		) {
			Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
				if (current) Icon(Icons.Rounded.GraphicEq, tint = primary, size = 18.dp) else T(number, style = Type.Label, color = secondary)
			}
			Column(Modifier.weight(1f)) {
				T(track.name.orEmpty(), style = Type.BodyStrong, color = primary, maxLines = 1)
				// The artist is only worth a line when it differs from the album's (compilations, featurings)
				track.artistLine()?.takeIf { it != albumArtist }?.let { T(it, style = Type.Label, color = secondary, maxLines = 1) }
			}
			T(formatClock((track.runTimeTicks ?: 0L).ticksToMs), style = Type.Label, color = secondary)
		}
	}
}

/** What is playing, with the controls and what comes next. */
@Composable
fun NowPlayingScreen() {
	val nav = LocalNav.current
	val compact = LocalLayout.current.compact
	val track = Music.current
	LaunchedEffect(Music.active) { if (!Music.active) nav.pop() }

	// The position moves on its own: read it a few times a second while the screen is shown
	var position by remember { mutableLongStateOf(0L) }
	var duration by remember { mutableLongStateOf(0L) }
	LaunchedEffect(Unit) {
		while (true) {
			position = Music.positionMs
			duration = Music.durationMs
			delay(400)
		}
	}

	val controls: @Composable (Modifier) -> Unit = { modifier ->
		Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
			NetImage(
				track?.let { Img.cover(it, 900) },
				Modifier.widthIn(max = if (compact) 280.dp else 230.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(Abyss.BackgroundRaised),
			)
			T(track?.name.orEmpty(), style = Type.Title, align = TextAlign.Center, maxLines = 2)
			T(listOfNotNull(track?.artistLine(), track?.album).joinToString(" — "), color = Abyss.TextDim, align = TextAlign.Center, maxLines = 2)

			val progress = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
				T(formatClock(position), style = Type.Label)
				Box(
					Modifier
						.weight(1f)
						.height(22.dp)
						// Touch: tap anywhere on the bar to jump there
						.pointerInput(duration) {
							if (duration > 0) detectTapGestures { offset -> Music.seekTo((offset.x / size.width * duration).toLong()) }
						},
					contentAlignment = Alignment.CenterStart,
				) {
					Box(Modifier.fillMaxWidth().height(5.dp).clip(Abyss.PillShape).background(Abyss.ProgressTrack)) {
						Box(Modifier.fillMaxWidth(progress).height(5.dp).background(Abyss.Progress))
					}
				}
				T(if (duration > 0) "-" + formatClock(duration - position) else "--:--", style = Type.Label)
			}
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
				PillButton("", icon = Icons.Rounded.Shuffle, prominent = Music.shuffle, focusKey = "np-shuffle", onClick = { Music.toggleShuffle() })
				PillButton("", icon = Icons.Rounded.SkipPrevious, focusKey = "np-prev", onClick = { Music.previous() })
				PillButton(
					"",
					icon = if (Music.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
					prominent = true,
					autoFocus = true,
					focusKey = "np-play",
					onClick = { Music.toggle() },
				)
				PillButton("", icon = Icons.Rounded.SkipNext, focusKey = "np-next", onClick = { Music.next() })
				PillButton("", icon = Icons.Rounded.Repeat, prominent = Music.repeat, focusKey = "np-repeat", onClick = { Music.toggleRepeat() })
			}
		}
	}

	Box(Modifier.fillMaxSize()) {
		AuroraBackground()
		Row(
			horizontalArrangement = Arrangement.spacedBy(40.dp),
			modifier = Modifier
				.fillMaxSize()
				.windowInsetsPadding(WindowInsets.safeDrawing)
				.padding(horizontal = Edge, vertical = if (compact) 12.dp else 36.dp),
		) {
			if (!compact) controls(Modifier.width(400.dp).fillMaxHeight())
			LazyColumn(
				verticalArrangement = Arrangement.spacedBy(4.dp),
				contentPadding = PaddingValues(bottom = 24.dp),
				modifier = Modifier.weight(1f).fillMaxHeight(),
			) {
				if (compact) item { controls(Modifier.fillMaxWidth().padding(bottom = 16.dp)) }
				item { T("FILE DE LECTURE", style = Type.Caption, color = Abyss.TextFaint, modifier = Modifier.padding(start = 14.dp, bottom = 4.dp)) }
				itemsIndexed(Music.queue, key = { position, queued -> "$position-${queued.id}" }) { position, queued ->
					TrackLine(
						number = (position + 1).toString(),
						track = queued,
						albumArtist = null,
						current = position == Music.index,
						focusKey = "queue-$position",
					) { Music.jumpTo(position) }
				}
			}
		}
	}
}

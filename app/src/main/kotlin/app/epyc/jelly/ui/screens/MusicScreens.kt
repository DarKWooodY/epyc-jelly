package app.epyc.jelly.ui.screens

import app.epyc.jelly.data.counted
import app.epyc.jelly.R
import app.epyc.jelly.data.str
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import app.epyc.jelly.ui.components.PosterCard
import app.epyc.jelly.ui.components.rememberKept
import app.epyc.jelly.ui.theme.Abyss
import app.epyc.jelly.ui.theme.Edge
import app.epyc.jelly.ui.theme.LocalLayout
import app.epyc.jelly.ui.theme.T
import app.epyc.jelly.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import java.util.UUID

/** An album or a playlist: its cover, what it is, and its tracks. */
@Composable
fun AlbumScreen(id: UUID) {
	val nav = LocalNav.current
	val context = LocalContext.current
	val compact = LocalLayout.current.compact
	var album by rememberKept("album") { null as BaseItemDto? }
	var tracks by rememberKept("tracks") { null as List<BaseItemDto>? }
	var failed by remember { mutableStateOf(false) }
	LaunchedEffect(id) {
		runCatching {
			val loaded = Repo.item(id)
			album = loaded
			tracks = Repo.tracksOf(loaded)
		}.onFailure { failed = true }
	}
	val playlist = album?.type == BaseItemKind.PLAYLIST

	fun play(index: Int, shuffled: Boolean = false) {
		val list = tracks.orEmpty()
		if (list.isEmpty()) return
		Music.play(context, list, index, shuffled)
		nav.push(Screen.Music)
	}

	val header: @Composable (Modifier) -> Unit = { modifier ->
		val current = album
		Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
			NetImage(
				current?.let { Img.cover(it, 720) },
				Modifier.widthIn(max = if (compact) 200.dp else 300.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Abyss.BackgroundRaised),
			)
			T(current?.name.orEmpty(), style = Type.Title, maxLines = 2)
			(if (playlist) str(R.string.playlist) else current?.artistLine())?.let { T(it, style = Type.BodyStrong, color = Abyss.TextDim, maxLines = 1) }
			val list = tracks.orEmpty()
			val total = list.sumOf { (it.runTimeTicks ?: 0L).ticksToMs }
			T(
				listOfNotNull(
					current?.productionYear?.toString()?.takeIf { !playlist },
					if (list.isNotEmpty()) counted(list.size, R.string.one_track, R.string.count_tracks) else null,
					if (total > 0) "${total / 60_000} min" else null,
				).joinToString(" · "),
				style = Type.Label,
				color = Abyss.TextFaint,
			)
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				PillButton(str(R.string.play), icon = Icons.Rounded.PlayArrow, prominent = true, focusKey = "album-play", autoFocus = true, onClick = { play(0) })
				PillButton("", icon = Icons.Rounded.Shuffle, focusKey = "album-shuffle", onClick = {
					val size = tracks.orEmpty().size
					if (size > 0) play((0 until size).random(), shuffled = true)
				})
				PillButton("", icon = Icons.Rounded.Download, focusKey = "album-download", onClick = {
					current?.let { nav.downloadTarget = downloadTargetFor(it) }
				})
			}
		}
	}

	Box(Modifier.fillMaxSize()) {
		AuroraBackground()
		when {
			failed -> T(str(R.string.could_not_load_this_page), color = Abyss.TextDim, modifier = Modifier.align(Alignment.Center))
			tracks == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { JellyLoader(56.dp) }
			else -> Row(
				horizontalArrangement = Arrangement.spacedBy(36.dp),
				modifier = Modifier
					.fillMaxSize()
					.windowInsetsPadding(WindowInsets.safeDrawing)
					.padding(horizontal = Edge, vertical = if (compact) 12.dp else 36.dp),
			) {
				if (!compact) header(Modifier.width(300.dp))
				LazyColumn(
					verticalArrangement = Arrangement.spacedBy(4.dp),
					contentPadding = PaddingValues(bottom = 24.dp),
					modifier = Modifier.weight(1f).fillMaxHeight(),
				) {
					if (compact) item { header(Modifier.fillMaxWidth().padding(bottom = 12.dp)) }
					if (tracks.orEmpty().isEmpty()) item { T(str(R.string.no_track_here), color = Abyss.TextDim) }
					itemsIndexed(tracks.orEmpty(), key = { position, track -> "$position-${track.id}" }) { index, track ->
						TrackLine(
							number = if (playlist) (index + 1).toString() else (track.indexNumber ?: (index + 1)).toString(),
							track = track,
							// On an album the artist is only worth a line when it differs (compilations, featurings)
							hideArtist = if (playlist) null else album?.artistLine(),
							current = Music.current?.id == track.id,
							focusKey = "track-$index",
						) { play(index) }
					}
				}
			}
		}
	}
}

@Composable
private fun TrackLine(number: String, track: BaseItemDto, hideArtist: String?, current: Boolean, focusKey: String, onClick: () -> Unit) {
	val nav = LocalNav.current
	Focusable(
		onClick = onClick,
		// Long press: play next, add to the queue, mix, playlist, favourite, download
		onLongClick = { nav.menuItem = track },
		shape = RoundedCornerShape(12.dp),
		scale = 1.01f,
		outline = false,
		focusKey = focusKey,
		modifier = Modifier.fillMaxWidth(),
	) { focused ->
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
				track.artistLine()?.takeIf { it != hideArtist }?.let { T(it, style = Type.Label, color = secondary, maxLines = 1) }
			}
			if (app.epyc.jelly.data.Downloads.playable(track.id) != null) Icon(Icons.Rounded.Download, tint = secondary, size = 15.dp)
			T(formatClock((track.runTimeTicks ?: 0L).ticksToMs), style = Type.Label, color = secondary)
		}
	}
}

/** An artist: every album, and a way to play it all. */
@Composable
fun ArtistScreen(id: UUID) {
	val nav = LocalNav.current
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	val compact = LocalLayout.current.compact
	var artist by rememberKept("artist") { null as BaseItemDto? }
	var albums by rememberKept("albums") { null as List<BaseItemDto>? }
	LaunchedEffect(id) {
		runCatching {
			artist = Repo.item(id)
			albums = Repo.albumsBy(id)
		}.onFailure { albums = emptyList() }
	}

	fun playAll(shuffled: Boolean) {
		scope.launch {
			val tracks = runCatching { Repo.tracksBy(id) }.getOrDefault(emptyList())
			if (tracks.isEmpty()) return@launch
			Music.play(context, tracks, if (shuffled) tracks.indices.random() else 0, shuffled)
			nav.push(Screen.Music)
		}
	}

	Box(Modifier.fillMaxSize()) {
		AuroraBackground()
		LazyVerticalGrid(
			columns = GridCells.Adaptive(if (compact) 104.dp else 150.dp),
			horizontalArrangement = Arrangement.spacedBy(16.dp),
			verticalArrangement = Arrangement.spacedBy(18.dp),
			contentPadding = PaddingValues(horizontal = Edge, vertical = if (compact) 16.dp else 36.dp),
			modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
		) {
			item(span = { GridItemSpan(maxLineSpan) }) {
				Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
					NetImage(
						artist?.let { Img.cover(it, 400) },
						Modifier.width(if (compact) 84.dp else 132.dp).aspectRatio(1f).clip(CircleShape).background(Abyss.BackgroundRaised),
					)
					Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
						T(artist?.name.orEmpty(), style = if (compact) Type.Title else Type.Display, maxLines = 2)
						albums?.let { T(counted(it.size, R.string.one_album, R.string.count_albums), color = Abyss.TextDim) }
						Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
							PillButton(str(R.string.play_all), icon = Icons.Rounded.PlayArrow, prominent = true, focusKey = "artist-play", autoFocus = true, onClick = { playAll(false) })
							PillButton(str(R.string.shuffle), icon = Icons.Rounded.Shuffle, focusKey = "artist-shuffle", onClick = { playAll(true) })
						}
					}
				}
			}
			if (albums == null) item(span = { GridItemSpan(maxLineSpan) }) {
				Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) { JellyLoader(48.dp) }
			}
			gridItemsIndexed(albums.orEmpty(), key = { _, album -> album.id }) { _, album ->
				PosterCard(item = album, width = androidx.compose.ui.unit.Dp.Unspecified, focusKey = "a-${album.id}", onClick = { nav.open(album) })
			}
		}
	}
}

private const val MUSIC_PAGE = 120

/** The artists, the tracks or the playlists of a music library. */
@Composable
fun MusicBrowseScreen(viewId: UUID, title: String, kind: String) {
	val nav = LocalNav.current
	val context = LocalContext.current
	val compact = LocalLayout.current.compact
	var items by rememberKept("items") { emptyList<BaseItemDto>() }
	var total by rememberKept("total") { -1 }
	var wanted by rememberKept("wanted") { MUSIC_PAGE }
	var failed by remember { mutableStateOf(false) }
	// Loaded a page at a time, the next one when the end of the list comes near
	LaunchedEffect(wanted) {
		while (items.size < wanted && (total < 0 || items.size < total)) {
			val page = runCatching {
				when (kind) {
					"artists" -> Repo.artists(viewId, items.size, MUSIC_PAGE)
					"songs" -> Repo.musicItems(viewId, BaseItemKind.AUDIO, items.size, MUSIC_PAGE)
					else -> Repo.musicItems(viewId, BaseItemKind.PLAYLIST, items.size, MUSIC_PAGE)
				}
			}.getOrElse {
				failed = true
				return@LaunchedEffect
			}
			total = page.total
			if (page.items.isEmpty()) break
			items = items + page.items
		}
	}
	val word = when (kind) {
		"artists" -> R.string.one_artist to R.string.count_artists
		"songs" -> R.string.one_track to R.string.count_tracks
		else -> R.string.one_playlist to R.string.count_playlists
	}
	val count = when {
		failed -> str(R.string.could_not_reach_the_server)
		total < 0 -> str(R.string.loading)
		total == 0 -> str(R.string.nothing_to_show)
		else -> counted(total, word.first, word.second)
	}

	Box(Modifier.fillMaxSize()) {
		AuroraBackground()
		Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(top = if (compact) 12.dp else 30.dp)) {
			Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(horizontal = Edge)) {
				T(title, style = if (compact) Type.Title else Type.Display, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
				T(count, color = if (failed) Abyss.Heart else Abyss.TextDim, maxLines = 1, modifier = Modifier.padding(start = 16.dp, bottom = if (compact) 3.dp else 8.dp))
			}
			if (kind == "songs") {
				Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = Edge, top = 10.dp)) {
					PillButton(str(R.string.play_all), icon = Icons.Rounded.PlayArrow, prominent = true, focusKey = "songs-play", autoFocus = true, onClick = {
						if (items.isNotEmpty()) {
							Music.play(context, items)
							nav.push(Screen.Music)
						}
					})
					PillButton(str(R.string.shuffle), icon = Icons.Rounded.Shuffle, focusKey = "songs-shuffle", onClick = {
						if (items.isNotEmpty()) {
							Music.play(context, items, items.indices.random(), shuffled = true)
							nav.push(Screen.Music)
						}
					})
				}
				LazyColumn(
					verticalArrangement = Arrangement.spacedBy(4.dp),
					contentPadding = PaddingValues(horizontal = Edge - 14.dp, vertical = 12.dp),
					modifier = Modifier.fillMaxSize(),
				) {
					itemsIndexed(items, key = { _, track -> track.id }) { index, track ->
						if (index >= items.size - 20 && items.size < total) LaunchedEffect(items.size) { wanted = items.size + MUSIC_PAGE }
						TrackLine((index + 1).toString(), track, hideArtist = null, current = Music.current?.id == track.id, focusKey = "song-${track.id}") {
							// From here to the end of what is loaded, so the music goes on after the chosen track
							Music.play(context, items, index)
							nav.push(Screen.Music)
						}
					}
				}
			} else {
				LazyVerticalGrid(
					columns = GridCells.Adaptive(if (compact) 104.dp else 150.dp),
					horizontalArrangement = Arrangement.spacedBy(16.dp),
					verticalArrangement = Arrangement.spacedBy(18.dp),
					contentPadding = PaddingValues(horizontal = Edge, vertical = 16.dp),
					modifier = Modifier.fillMaxSize(),
				) {
					gridItemsIndexed(items, key = { _, item -> item.id }) { index, item ->
						if (index >= items.size - 20 && items.size < total) LaunchedEffect(items.size) { wanted = items.size + MUSIC_PAGE }
						PosterCard(
							item = item,
							width = androidx.compose.ui.unit.Dp.Unspecified,
							focusKey = "m-${item.id}",
							autoFocus = index == 0,
							onClick = { nav.open(item) },
						)
					}
				}
			}
		}
	}
}

/** What is playing, with the controls and what comes next (or the lyrics). */
@Composable
fun NowPlayingScreen() {
	val nav = LocalNav.current
	val scope = rememberCoroutineScope()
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

	var favorite by remember(track?.id) { mutableStateOf(track?.userData?.isFavorite == true) }
	var showLyrics by remember { mutableStateOf(false) }
	var lyrics by remember(track?.id) { mutableStateOf<List<Pair<Long?, String>>?>(null) }
	LaunchedEffect(track?.id) { lyrics = track?.let { Repo.lyrics(it.id) } }

	val controls: @Composable (Modifier) -> Unit = { modifier ->
		Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
			NetImage(
				track?.let { Img.cover(it, 900) },
				Modifier.widthIn(max = if (compact) 260.dp else 210.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(Abyss.BackgroundRaised),
			)
			T(track?.name.orEmpty(), style = Type.Title, align = TextAlign.Center, maxLines = 2)
			T(listOfNotNull(track?.artistLine(), track?.album).joinToString(" — "), color = Abyss.TextDim, align = TextAlign.Center, maxLines = 2)

			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
				T(formatClock(position), style = Type.Label)
				// Same timeline as the video player: a finger taps or drags it, the remote moves it
				// ten seconds at a time with left and right once it has the focus
				fun jump(target: Long) {
					val clamped = target.coerceIn(0L, (duration - 1_000).coerceAtLeast(0L))
					Music.seekTo(clamped)
					position = clamped
				}
				SeekBar(
					position = position,
					buffered = 0L,
					duration = duration,
					marks = emptyList(),
					onSeekBy = { jump(position + it) },
					onSeekTo = { fraction -> jump((fraction * duration).toLong()) },
					backStepMs = 10_000,
					forwardStepMs = 10_000,
					modifier = Modifier.weight(1f),
				)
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
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
				PillButton(
					"",
					icon = if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
					prominent = favorite,
					focusKey = "np-favorite",
					onClick = {
						val current = track ?: return@PillButton
						val wanted = !favorite
						favorite = wanted
						scope.launch { runCatching { Repo.setFavorite(current.id, wanted) } }
					},
				)
				// Offered only when the server has lyrics for this track
				// Ends the music for good: the queue is emptied and the shortcut leaves the home screen
				PillButton(str(R.string.stop), icon = Icons.Rounded.Stop, focusKey = "np-stop", onClick = { Music.stop() })
				if (!lyrics.isNullOrEmpty()) PillButton(
					if (showLyrics) str(R.string.queue) else str(R.string.lyrics),
					icon = if (showLyrics) Icons.Rounded.QueueMusic else Icons.Rounded.Lyrics,
					focusKey = "np-lyrics",
					onClick = { showLyrics = !showLyrics },
				)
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
				.padding(horizontal = Edge, vertical = if (compact) 12.dp else 30.dp),
		) {
			if (!compact) controls(Modifier.width(400.dp).fillMaxHeight())
			val lines = lyrics.orEmpty()
			if (showLyrics && lines.isNotEmpty()) {
				// The line being sung, when the lyrics are timed
				val timed = lines.any { it.first != null }
				val active = if (timed) lines.indexOfLast { (start, _) -> start != null && start <= position + 300 } else -1
				val listState = rememberLazyListState()
				LaunchedEffect(active) { if (active >= 0) listState.animateScrollToItem((active - 3).coerceAtLeast(0)) }
				LazyColumn(
					state = listState,
					verticalArrangement = Arrangement.spacedBy(10.dp),
					contentPadding = PaddingValues(bottom = 80.dp),
					modifier = Modifier.weight(1f).fillMaxHeight(),
				) {
					if (compact) item { controls(Modifier.fillMaxWidth().padding(bottom = 16.dp)) }
					itemsIndexed(lines) { index, (_, text) ->
						T(
							text.ifBlank { "♪" },
							style = if (index == active) Type.Title else Type.Section,
							color = if (index == active || !timed) Abyss.Text else Abyss.TextFaint,
						)
					}
				}
			} else LazyColumn(
				verticalArrangement = Arrangement.spacedBy(4.dp),
				contentPadding = PaddingValues(bottom = 24.dp),
				modifier = Modifier.weight(1f).fillMaxHeight(),
			) {
				if (compact) item { controls(Modifier.fillMaxWidth().padding(bottom = 16.dp)) }
				item { T(str(R.string.queue_title), style = Type.Caption, color = Abyss.TextFaint, modifier = Modifier.padding(start = 14.dp, bottom = 4.dp)) }
				itemsIndexed(Music.queue, key = { place, queued -> "$place-${queued.id}" }) { place, queued ->
					TrackLine(
						number = (place + 1).toString(),
						track = queued,
						hideArtist = null,
						current = place == Music.index,
						focusKey = "queue-$place",
					) { Music.jumpTo(place) }
				}
			}
		}
	}
}

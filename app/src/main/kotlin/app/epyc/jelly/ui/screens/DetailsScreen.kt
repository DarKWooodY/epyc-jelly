package app.epyc.jelly.ui.screens

import app.epyc.jelly.R
import app.epyc.jelly.data.str
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Download
import app.epyc.jelly.data.streams
import app.epyc.jelly.data.codecLabel
import app.epyc.jelly.data.dynamicRangeLabel
import app.epyc.jelly.data.resolutionLabel
import app.epyc.jelly.data.soundLabel
import app.epyc.jelly.data.languageFlag
import app.epyc.jelly.ui.components.Option
import app.epyc.jelly.ui.components.rememberKept
import app.epyc.jelly.ui.components.OptionsDialog
import org.jellyfin.sdk.model.api.MediaStreamType
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.epyc.jelly.data.Img
import app.epyc.jelly.data.Repo
import app.epyc.jelly.data.endsAt
import app.epyc.jelly.data.episodeCode
import app.epyc.jelly.data.formatRuntime
import app.epyc.jelly.data.progress
import app.epyc.jelly.data.remainingLabel
import app.epyc.jelly.ui.GridSource
import app.epyc.jelly.ui.LocalNav
import app.epyc.jelly.ui.Screen
import app.epyc.jelly.ui.components.DynamicBackdrop
import app.epyc.jelly.ui.components.Focusable
import app.epyc.jelly.ui.components.Icon
import app.epyc.jelly.ui.components.MediaBadgeRow
import app.epyc.jelly.ui.components.MetaPill
import app.epyc.jelly.ui.components.NetImage
import app.epyc.jelly.ui.components.PillButton
import app.epyc.jelly.ui.components.PosterCard
import app.epyc.jelly.ui.components.ProgressLine
import app.epyc.jelly.ui.components.SectionRow
import app.epyc.jelly.ui.theme.Abyss
import app.epyc.jelly.ui.theme.Edge
import app.epyc.jelly.ui.theme.LocalLayout
import app.epyc.jelly.ui.theme.T
import app.epyc.jelly.ui.theme.Type
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.BaseItemPerson
import java.util.UUID

@Composable
fun DetailsScreen(id: UUID) {
	val nav = LocalNav.current
	val scope = rememberCoroutineScope()

	var item by rememberKept("item") { null as BaseItemDto? }
	var error by remember { mutableStateOf<String?>(null) }
	var seasons by rememberKept("seasons") { emptyList<BaseItemDto>() }
	var selectedSeason by rememberKept("season") { null as UUID? }
	var episodes by rememberKept("episodes") { emptyList<BaseItemDto>() }
	var nextUp by rememberKept("nextUp") { null as BaseItemDto? }
	var similar by rememberKept("similar") { emptyList<BaseItemDto>() }
	var trailer by rememberKept("trailer") { null as BaseItemDto? }
	var onlineTrailer by rememberKept("onlineTrailer") { null as String? }
	var highlightedEpisode by rememberKept("highlighted") { null as BaseItemDto? }
	var favorite by rememberKept("favorite") { false }
	var played by rememberKept("played") { false }
	var showTechnical by remember { mutableStateOf(false) }
	val listState = rememberLazyListState()

	// (Re)loaded every time the screen is shown so progress is fresh after playback
	LaunchedEffect(id, nav.dataVersion) {
		runCatching {
			val loaded = Repo.item(id)
			item = loaded
			favorite = loaded.userData?.isFavorite == true
			played = loaded.userData?.played == true

			val seriesId = if (loaded.type == BaseItemKind.SERIES) loaded.id else loaded.seriesId
			if (seriesId != null) {
				seasons = Repo.seasons(seriesId)
				if (loaded.type == BaseItemKind.SERIES) nextUp = Repo.nextUpFor(seriesId)
				if (selectedSeason == null) {
					selectedSeason = loaded.seasonId ?: nextUp?.seasonId ?: seasons.firstOrNull()?.id
				}
			}
			launch { similar = Repo.similar(id) }
			launch { trailer = Repo.localTrailers(id).firstOrNull() }
			// The YouTube trailer, only once YouTube confirmed it can be watched; an episode has none
			// of its own, the show's one is offered instead
			launch {
				val showId = loaded.seriesId
				val owner = if (loaded.type == BaseItemKind.EPISODE && showId != null) runCatching { Repo.item(showId) }.getOrNull() else loaded
				onlineTrailer = owner?.let { app.epyc.jelly.data.Trailers.available(it) }
			}
		}.onFailure { error = it.message ?: str(R.string.could_not_load) }
	}

	val current = item
	val seriesId = current?.let { if (it.type == BaseItemKind.SERIES) it.id else it.seriesId }
	LaunchedEffect(seriesId, selectedSeason, nav.dataVersion) {
		val season = selectedSeason
		if (seriesId != null && season != null) {
			episodes = runCatching { Repo.episodes(seriesId, season) }.getOrDefault(emptyList())
		}
	}

	Box(Modifier.fillMaxSize()) {
		DynamicBackdrop(
			item = current,
			imageUrl = highlightedEpisode?.let { Img.landscape(it, 1920) } ?: current?.let { Img.backdrop(it) },
			dim = 0.18f,
		)

		if (current == null) {
			Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
				if (error != null) T(error.orEmpty(), color = Abyss.TextDim) else app.epyc.jelly.ui.components.JellyLoader(88.dp)
			}
			return@Box
		}

		// What the main button plays: the episode to watch next for a show, the title itself otherwise
		val playTarget = if (current.type == BaseItemKind.SERIES) nextUp ?: episodes.firstOrNull() else current
		val resumable = (playTarget?.userData?.playbackPositionTicks ?: 0) > 0
		if (showTechnical) TechnicalDialog(playTarget ?: current) { showTechnical = false }

		LazyColumn(
			state = listState,
			contentPadding = PaddingValues(bottom = 56.dp),
			modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
		) {
			item(key = "header") {
				Column(
					verticalArrangement = Arrangement.spacedBy(10.dp),
					modifier = Modifier.padding(start = Edge, end = Edge, top = if (LocalLayout.current.compact) 16.dp else 44.dp, bottom = 18.dp).widthIn(max = 560.dp),
				) {
					val logo = Img.logo(current)
					val title = if (current.type == BaseItemKind.EPISODE) current.seriesName ?: current.name.orEmpty() else current.name.orEmpty()
					if (logo != null) {
						NetImage(logo, Modifier.width(320.dp).height(96.dp), ContentScale.Fit, Alignment.BottomStart)
					} else {
						T(title, style = Type.Display, maxLines = 2)
					}
					if (current.type == BaseItemKind.EPISODE) {
						T(listOfNotNull(current.episodeCode(), current.name).joinToString(" — "), style = Type.Title, maxLines = 2)
					}

					Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
						current.productionYear?.let { MetaPill(it.toString()) }
						current.officialRating?.takeIf { it.isNotBlank() }?.let { MetaPill(it) }
						formatRuntime(current.runTimeTicks)?.let { MetaPill(it, Icons.Rounded.Schedule) }
						current.communityRating?.let { MetaPill("%.1f".format(it), Icons.Rounded.Star) }
						if (current.type != BaseItemKind.SERIES) current.endsAt()?.let {
							T(it, style = Type.Label, color = Abyss.TextDim, modifier = Modifier.padding(start = 4.dp))
						}
					}
					// For a show, describe the episode the play button starts
					MediaBadgeRow(if (current.type == BaseItemKind.SERIES) playTarget ?: current else current)
					current.genres?.takeIf { it.isNotEmpty() }?.let {
						T(it.take(4).joinToString(" · "), style = Type.Label, color = Abyss.TextDim, maxLines = 1)
					}
					current.overview?.takeIf { it.isNotBlank() }?.let {
						T(it, color = Abyss.TextDim, maxLines = 5)
					}

					Row(
						horizontalArrangement = Arrangement.spacedBy(10.dp),
						verticalAlignment = Alignment.CenterVertically,
						// Coming back up to the buttons brings the whole header back: without this the list only
						// scrolls far enough to show the buttons and the top of the page stays cut off
						modifier = Modifier
							.padding(top = 6.dp)
							.onFocusChanged { if (it.hasFocus) scope.launch { listState.animateScrollToItem(0) } }
							// Too many buttons for the width of a phone: they scroll sideways there
							// On a wide screen the buttons may run past the column of text: translated labels are longer
							.then(if (LocalLayout.current.compact) Modifier.horizontalScroll(rememberScrollState()) else Modifier.wrapContentWidth(Alignment.Start, unbounded = true)),
					) {
						if (playTarget != null) {
							val code = if (current.type == BaseItemKind.SERIES) playTarget.episodeCode() else null
							PillButton(
								text = listOfNotNull(if (resumable) str(R.string.resume) else str(R.string.play_2), code).joinToString(" "),
								icon = Icons.Rounded.PlayArrow,
								focusKey = "play",
								autoFocus = true,
								prominent = true,
								onClick = { nav.play(playTarget) },
							)
							if (resumable) PillButton(
								text = str(R.string.from_the_beginning),
								icon = Icons.Rounded.Replay,
								focusKey = "restart",
								onClick = { nav.play(playTarget, fromStart = true) },
							)
						}
						// A trailer kept on the server plays here; otherwise the one the server knows on YouTube
						// (an episode borrows the one of its show)
						val context = androidx.compose.ui.platform.LocalContext.current
						trailer?.let {
							PillButton(str(R.string.trailer), icon = Icons.Rounded.Movie, focusKey = "trailer", onClick = { nav.play(it, fromStart = true) })
						} ?: onlineTrailer?.let { video ->
							PillButton(str(R.string.trailer), icon = Icons.Rounded.Movie, focusKey = "trailer", onClick = { app.epyc.jelly.data.Trailers.open(context, video) })
						}
						PillButton(
							text = if (played) str(R.string.watched) else str(R.string.mark_watched),
							icon = Icons.Rounded.Check,
							focusKey = "played",
							prominent = played,
							onClick = {
								played = !played
								scope.launch { runCatching { Repo.setPlayed(current.id, played) } }
							},
						)
						PillButton(
							text = "",
							icon = if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
							focusKey = "favorite",
							prominent = favorite,
							onClick = {
								favorite = !favorite
								scope.launch { runCatching { Repo.setFavorite(current.id, favorite) } }
							},
						)
						if ((playTarget ?: current).streams().isNotEmpty()) {
							PillButton(text = "", icon = Icons.Rounded.Info, focusKey = "technical", onClick = { showTechnical = true })
						}
						downloadTargetFor(current)?.let { target ->
							PillButton(
								text = "",
								icon = androidx.compose.material.icons.Icons.Rounded.Download,
								focusKey = "download",
								prominent = app.epyc.jelly.data.Downloads.find(current.id) != null,
								onClick = { nav.downloadTarget = target },
							)
						}
					}
					if (resumable && current.type != BaseItemKind.SERIES) {
						playTarget?.remainingLabel()?.let { T(it, style = Type.Label, color = Abyss.TextDim) }
					}
				}
			}

			if (seasons.isNotEmpty()) {
				item(key = "seasons") {
					LazyRow(
						horizontalArrangement = Arrangement.spacedBy(8.dp),
						contentPadding = PaddingValues(horizontal = Edge, vertical = 10.dp),
					) {
						items(seasons, key = { it.id }) { season ->
							PillButton(
								text = season.name.orEmpty(),
								focusKey = "season-${season.id}",
								prominent = season.id == selectedSeason,
								onClick = { selectedSeason = season.id },
							)
						}
					}
				}
				items(episodes, key = { "ep-${it.id}" }) { episode ->
					EpisodeRow(
						episode = episode,
						isCurrent = episode.id == current.id,
						onFocused = { highlightedEpisode = episode },
						onClick = { if (current.type == BaseItemKind.EPISODE) nav.replace(Screen.Details(episode.id)) else nav.push(Screen.Details(episode.id)) },
						onLongClick = { nav.menuItem = episode },
						modifier = Modifier.padding(horizontal = Edge - 4.dp, vertical = 5.dp),
					)
				}
			}

			val people = current.people.orEmpty().filter { it.name != null }.take(20)
			if (people.isNotEmpty()) {
				item(key = "cast") {
					SectionRow(str(R.string.cast), people, Modifier.padding(top = 22.dp)) { _, person ->
						PersonCard(person) { nav.push(Screen.Grid(GridSource.Person(person.id, person.name.orEmpty()))) }
					}
				}
			}

			if (similar.isNotEmpty()) {
				item(key = "similar") {
					SectionRow(str(R.string.more_like_this), similar, Modifier.padding(top = 18.dp), key = { it.id }) { _, other ->
						PosterCard(other, focusKey = "sim-${other.id}", onClick = { nav.open(other) })
					}
				}
			}
		}
	}
}

/**
 * Wide episode row in the Abyss manner: still on the left, facts and synopsis on the right. The
 * focused row flips to a bright surface so it reads instantly from the couch.
 */
@Composable
private fun EpisodeRow(
	episode: BaseItemDto,
	isCurrent: Boolean,
	onFocused: () -> Unit,
	onClick: () -> Unit,
	onLongClick: () -> Unit,
	modifier: Modifier = Modifier,
) {
	// The options of an episode are also behind a long press, which few people guess: a visible button says they exist
	Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
	Focusable(
		onClick = onClick,
		onLongClick = onLongClick,
		focusKey = "ep-${episode.id}",
		shape = RoundedCornerShape(18.dp),
		scale = 1.015f,
		outline = false,
		onFocused = onFocused,
		modifier = Modifier.weight(1f).height(104.dp),
	) { focused ->
		val background by animateColorAsState(
			when {
				focused -> Abyss.Accent
				isCurrent -> Abyss.GlassStrong
				else -> Color.Transparent
			},
			tween(200), label = "episodeBg",
		)
		val primary by animateColorAsState(if (focused) Abyss.OnLight else Abyss.Text, tween(200), label = "episodeFg")
		val secondary by animateColorAsState(if (focused) Abyss.OnLightDim else Abyss.TextDim, tween(200), label = "episodeFg2")

		Row(
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier.fillMaxSize().background(background).padding(6.dp),
		) {
			Box(
				Modifier
					.fillMaxHeight()
					.aspectRatio(16f / 9f)
					.clip(RoundedCornerShape(13.dp))
					.background(Abyss.BackgroundRaised),
			) {
				NetImage(Img.landscape(episode, 480), Modifier.fillMaxSize())
				Box(Modifier.fillMaxSize().background(Color(0x33000000)))
				Icon(Icons.Rounded.PlayArrow, Modifier.align(Alignment.Center), tint = Color.White, size = 30.dp)
				episode.progress()?.let {
					ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(8.dp).fillMaxWidth())
				}
			}
			Column(
				verticalArrangement = Arrangement.spacedBy(3.dp),
				modifier = Modifier.weight(1f).padding(horizontal = 18.dp),
			) {
				T(
					listOfNotNull(episode.indexNumber?.let { "$it." }, episode.name).joinToString(" "),
					style = Type.BodyStrong,
					color = primary,
					maxLines = 1,
				)
				T(
					listOfNotNull(
						formatRuntime(episode.runTimeTicks),
						episode.communityRating?.let { "★ %.1f".format(it) },
						episode.remainingLabel(),
					).joinToString("   "),
					style = Type.Label,
					color = secondary,
					maxLines = 1,
				)
				episode.overview?.takeIf { it.isNotBlank() }?.let {
					T(it, style = Type.Label, color = secondary, maxLines = 2)
				}
			}
			if (episode.userData?.played == true) {
				Icon(Icons.Rounded.Check, tint = primary, size = 20.dp)
				Spacer(Modifier.width(16.dp))
			}
		}
	}
	val optionsLabel = str(R.string.more_options)
	app.epyc.jelly.ui.components.RoundIconButton(
		androidx.compose.material.icons.Icons.Rounded.MoreHoriz,
		onClick = onLongClick,
		focusKey = "ep-more-${episode.id}",
		modifier = Modifier.padding(start = 8.dp).semantics { contentDescription = optionsLabel },
	)
	}
}

@Composable
private fun PersonCard(person: BaseItemPerson, onClick: () -> Unit) {
	Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(92.dp)) {
		Focusable(onClick = onClick, shape = CircleShape, scale = 1.1f, focusKey = "person-${person.id}") {
			Box(Modifier.size(84.dp).background(Abyss.BackgroundRaised), contentAlignment = Alignment.Center) {
				T(person.name?.take(1).orEmpty(), style = Type.Title, color = Abyss.TextFaint)
				NetImage(Img.person(person.id, person.primaryImageTag), Modifier.fillMaxSize())
			}
		}
		T(
			person.name.orEmpty(),
			style = Type.Label,
			maxLines = 1,
			modifier = Modifier.padding(top = 8.dp),
		)
		person.role?.takeIf { it.isNotBlank() }?.let {
			T(it, style = Type.Caption, color = Abyss.TextFaint, maxLines = 1)
		}
	}
}

/** Everything the file contains: picture, every audio track and every subtitle track. */
@Composable
private fun TechnicalDialog(item: BaseItemDto, onDismiss: () -> Unit) {
	val streams = item.streams()
	val video = streams.firstOrNull { it.type == MediaStreamType.VIDEO }
	val audios = streams.filter { it.type == MediaStreamType.AUDIO }
	val subtitles = streams.filter { it.type == MediaStreamType.SUBTITLE }

	val lines = buildList {
		if (video != null) add(
			Option(
				label = listOfNotNull(video.resolutionLabel(), video.dynamicRangeLabel() ?: "SDR", video.codecLabel()).joinToString(" · "),
				detail = str(R.string.picture),
				onClick = onDismiss,
			)
		)
		audios.forEach { stream ->
			add(
				Option(
					label = listOfNotNull(languageFlag(stream.language), stream.codecLabel(), stream.soundLabel()).joinToString("  "),
					detail = if (stream.isDefault) str(R.string.audio_default) else str(R.string.audio),
					onClick = onDismiss,
				)
			)
		}
		subtitles.forEach { stream ->
			add(
				Option(
					label = listOfNotNull(languageFlag(stream.language), stream.title ?: stream.codec?.uppercase()).joinToString("  "),
					detail = listOfNotNull(str(R.string.subtitles), str(R.string.forced_2).takeIf { stream.isForced }, "externes".takeIf { stream.isExternal }).joinToString(" · "),
					onClick = onDismiss,
				)
			)
		}
	}
	OptionsDialog(title = str(R.string.file_details), subtitle = item.name, options = lines, onDismiss = onDismiss)
}

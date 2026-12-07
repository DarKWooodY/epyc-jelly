package app.epyc.jelly.ui.screens

import app.epyc.jelly.R
import app.epyc.jelly.data.str
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import app.epyc.jelly.data.displaySubtitle
import app.epyc.jelly.data.displayTitle
import app.epyc.jelly.ui.components.MediaBadgeRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import app.epyc.jelly.ui.components.Focusable
import app.epyc.jelly.ui.components.Option
import app.epyc.jelly.ui.components.OptionsDialog
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.epyc.jelly.data.Repo
import app.epyc.jelly.ui.GridSource
import app.epyc.jelly.ui.LocalNav
import app.epyc.jelly.ui.components.PillButton
import app.epyc.jelly.ui.Screen
import app.epyc.jelly.ui.components.PosterCard
import app.epyc.jelly.ui.components.rememberKept
import app.epyc.jelly.ui.components.keepFocusInside
import androidx.compose.ui.focus.focusRestorer
import app.epyc.jelly.ui.components.rememberKeptList
import app.epyc.jelly.ui.theme.Abyss
import app.epyc.jelly.ui.theme.Edge
import app.epyc.jelly.ui.theme.LocalLayout
import app.epyc.jelly.ui.theme.T
import app.epyc.jelly.ui.theme.Type
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.BaseItemDto

private const val PAGE_SIZE = 60

/** Poster wall for a library, a folder or a person. Loads more as the end gets close. */
@Composable
fun GridScreen(source: GridSource) {
	val nav = LocalNav.current
	// Sorting and filtering only apply to libraries; changing one starts the list over
	var sort by rememberSaveable { mutableStateOf(Repo.LibrarySort.NAME) }
	var filter by rememberSaveable { mutableStateOf(Repo.LibraryFilter.ALL) }
	var genre by rememberSaveable { mutableStateOf<String?>(null) }
	var letter by rememberSaveable { mutableStateOf<String?>(null) }
	var genres by rememberKept("genres") { emptyList<String>() }
	var picker by remember { mutableStateOf<String?>(null) }
	val library = (source as? GridSource.Library)?.view
	val compact = LocalLayout.current.compact
	LaunchedEffect(library?.id) { if (library != null) genres = Repo.genres(library) }

	// The refresh button of the top bar starts the list over with what the server has now
	val generation = HomeStore.generation
	val items = rememberKeptList<BaseItemDto>("items", source, sort, filter, genre, letter, generation)
	var total by rememberKept("total", source, sort, filter, genre, letter, generation) { -1 }
	var requested by rememberKept("requested", source, sort, filter, genre, letter, generation) { PAGE_SIZE }
	var error by remember(source, sort, filter, genre, letter, generation) { mutableStateOf<String?>(null) }
	var focused by rememberKept("focused", source, sort, filter, genre, letter, generation) { null as BaseItemDto? }

	LaunchedEffect(source, sort, filter, genre, letter, generation, requested) {
		if (total in 0..items.size) return@LaunchedEffect
		runCatching {
			when (source) {
				is GridSource.Library -> {
					val random = sort == Repo.LibrarySort.RANDOM
					val page = Repo.libraryItems(source.view, items.size, if (random) 120 else PAGE_SIZE, sort, filter, genre, letter)
					val known = items.mapTo(HashSet()) { it.id }
					items.addAll(page.items.filter { it.id !in known })
					// A random order cannot be paged: every request would shuffle again
					total = if (random) items.size else page.total
				}
				is GridSource.Children -> {
					items.addAll(Repo.children(source.parent.id))
					total = items.size
				}
				is GridSource.Person -> {
					items.addAll(Repo.byPerson(source.id))
					total = items.size
				}
			}
		}.onFailure { error = it.message ?: str(R.string.could_not_load) }
	}

	// Back on the wall (or a title marked as seen from its menu): what changed meanwhile shows up in
	// place, around the title that was left, without the posters moving
	LaunchedEffect(nav.dataVersion) {
		val shown = items.toList()
		if (shown.isEmpty() || sort == Repo.LibrarySort.RANDOM) return@LaunchedEffect
		val fresh = runCatching {
			when (source) {
				is GridSource.Library -> {
					val at = shown.indexOfFirst { it.id == focused?.id }.coerceAtLeast(0)
					val start = (at - PAGE_SIZE).coerceAtLeast(0)
					Repo.libraryItems(source.view, start, PAGE_SIZE * 2, sort, filter, genre, letter).items
				}
				is GridSource.Children -> Repo.children(source.parent.id)
				is GridSource.Person -> Repo.byPerson(source.id)
			}
		}.getOrNull() ?: return@LaunchedEffect
		val byId = fresh.associateBy { it.id }
		shown.forEachIndexed { index, old ->
			val new = byId[old.id] ?: return@forEachIndexed
			if (new != old && items.getOrNull(index)?.id == old.id) items[index] = new
		}
		focused = focused?.let { byId[it.id] ?: it }
	}

	val musicLibrary =(source as? GridSource.Library)?.view?.collectionType == org.jellyfin.sdk.model.api.CollectionType.MUSIC
	Box(Modifier.fillMaxSize()) {
		AuroraBackground()
		Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
			TopBar(selected = (source as? GridSource.Library)?.view?.id)
			// Fixed header: name of the library with its sorting and filters on the right, then the facts
			// of the title under the focus. It stays in place while the wall of posters scrolls.
			Row(
				verticalAlignment = Alignment.CenterVertically,
				modifier = Modifier.fillMaxWidth().padding(start = Edge, end = Edge, top = 2.dp),
			) {
				T(source.title, style = if (compact) Type.Title else Type.Display, maxLines = 1)
				T(
					text = when {
						error != null -> error.orEmpty()
						total > 1 -> str(if (musicLibrary) R.string.count_albums else R.string.count_titles, total)
						total == 1 -> str(if (musicLibrary) R.string.one_album else R.string.one_title, total)
						total == 0 -> str(R.string.nothing_to_show)
						else -> str(R.string.loading)
					},
					color = if (error != null) Abyss.Heart else Abyss.TextDim,
					maxLines = 1,
					modifier = Modifier.weight(1f).padding(start = 16.dp, top = 12.dp),
				)
				if (library != null && !compact) LibraryFilters(sort, filter, genre, genres.isNotEmpty()) { picker = it }
			}
			// A music library is more than its albums: the other ways in sit right under its name
			if (musicLibrary && library != null) Row(
				horizontalArrangement = Arrangement.spacedBy(8.dp),
				modifier = Modifier.padding(start = Edge - 4.dp, end = Edge, top = 6.dp).horizontalScroll(rememberScrollState()),
			) {
				listOf(str(R.string.artists) to "artists", str(R.string.tracks) to "songs", str(R.string.playlists) to "playlists").forEach { (label, kind) ->
					PillButton(label, focusKey = "music-$kind", onClick = {
						nav.push(Screen.MusicBrowse(library.id, "$label · ${library.name.orEmpty()}", kind))
					})
				}
			}
			Row(
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(12.dp),
				modifier = Modifier
					.padding(start = Edge, end = Edge, top = 6.dp)
					.height(if (compact) 46.dp else 28.dp)
					.then(if (compact) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
			) {
				// A phone has no focus to describe: the line holds the filters instead
				if (compact && library != null) LibraryFilters(sort, filter, genre, genres.isNotEmpty()) { picker = it }
				else focused?.let { item ->
					T(item.displayTitle(), style = Type.BodyStrong, maxLines = 1, modifier = Modifier.widthIn(max = 380.dp))
					item.displaySubtitle()?.let { T(it, color = Abyss.TextDim, maxLines = 1) }
					MediaBadgeRow(item)
				}
			}
			Row(Modifier.fillMaxSize()) {
			LazyVerticalGrid(
				columns = GridCells.Adaptive(minSize = 118.dp),
				state = rememberLazyGridState(),
				contentPadding = PaddingValues(start = Edge, end = if (library != null) 14.dp else Edge, top = 10.dp, bottom = 48.dp),
				horizontalArrangement = Arrangement.spacedBy(16.dp),
				verticalArrangement = Arrangement.spacedBy(18.dp),
				modifier = Modifier.weight(1f).fillMaxHeight()
					// Back on the poster that was left when coming down from the filters; down on the last line stays there
					.keepFocusInside()
					.focusRestorer(),
			) {
				itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
					if (index >= items.size - 12 && items.size < total) {
						LaunchedEffect(items.size) { requested = items.size + PAGE_SIZE }
					}
					PosterCard(
						item = item,
						width = Dp.Unspecified,
						focusKey = "g-${item.id}",
						autoFocus = index == 0,
						onFocused = { focused = item },
						onClick = {
							// A photo opens among the others of the folder on screen
							val folderId = when (source) {
								is GridSource.Library -> source.view.id
								is GridSource.Children -> source.parent.id
								is GridSource.Person -> null
							}
							nav.open(item, folderId)
						},
					)
				}
			}
			if (library != null) LetterRail(selected = letter, onSelect = { letter = if (letter == it) null else it })
			}
		}
	}

	when (picker) {
		"sort" -> OptionsDialog(
			title = str(R.string.sort_by),
			options = Repo.LibrarySort.entries.map { choice ->
				Option(choice.label, selected = choice == sort) {
					sort = choice
					picker = null
				}
			},
			onDismiss = { picker = null },
		)
		"filter" -> OptionsDialog(
			title = str(R.string.show),
			options = Repo.LibraryFilter.entries.map { choice ->
				Option(choice.label, selected = choice == filter) {
					filter = choice
					picker = null
				}
			},
			onDismiss = { picker = null },
		)
		"genre" -> OptionsDialog(
			title = str(R.string.genre),
			options = (listOf<String?>(null) + genres).map { choice ->
				Option(choice ?: str(R.string.all_2), selected = choice == genre) {
					genre = choice
					picker = null
				}
			},
			onDismiss = { picker = null },
		)
	}
}

@Composable
fun SearchScreen() {
	val nav = LocalNav.current
	var query by rememberKept("query") { "" }
	var results by rememberKept("results") { null as List<BaseItemDto>? }

	LaunchedEffect(query) {
		val term = query.trim()
		if (term.length < 2) {
			results = null
			return@LaunchedEffect
		}
		delay(350)
		results = runCatching { Repo.search(term) }.getOrDefault(emptyList())
	}

	Box(Modifier.fillMaxSize()) {
		AuroraBackground()
		Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
			LazyVerticalGrid(
				columns = GridCells.Adaptive(minSize = 118.dp),
				contentPadding = PaddingValues(start = Edge, end = Edge, top = 32.dp, bottom = 48.dp),
				horizontalArrangement = Arrangement.spacedBy(16.dp),
				verticalArrangement = Arrangement.spacedBy(18.dp),
				modifier = Modifier.fillMaxSize().keepFocusInside(),
			) {
				item(span = { GridItemSpan(maxLineSpan) }) {
					Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 8.dp)) {
						T(str(R.string.search), style = Type.Display)
						GlassTextField(
							value = query,
							onValueChange = { query = it },
							placeholder = str(R.string.film_show_episode),
							imeAction = androidx.compose.ui.text.input.ImeAction.Search,
							modifier = Modifier.fillMaxWidth(0.6f),
						)
						when {
							results == null -> T(str(R.string.type_at_least_two_letters), color = Abyss.TextDim)
							results.orEmpty().isEmpty() -> T(str(R.string.no_result_for, query.trim()), color = Abyss.TextDim)
						}
						if (results == null) PillButton(str(R.string.back), onClick = { nav.pop() })
					}
				}
				itemsIndexed(results.orEmpty(), key = { _, item -> item.id }) { _, item ->
					PosterCard(
						item = item,
						width = Dp.Unspecified,
						focusKey = "s-${item.id}",
						onClick = { nav.open(item) },
					)
				}
			}
		}
	}
}

/**
 * Alphabet on the right edge of a library: picking a letter keeps only the titles starting with it,
 * picking it again shows everything.
 */
@Composable
private fun LetterRail(selected: String?, onSelect: (String) -> Unit) {
	val letters = remember { listOf("#") + ('A'..'Z').map { it.toString() } }
	Column(
		verticalArrangement = Arrangement.SpaceEvenly,
		horizontalAlignment = Alignment.CenterHorizontally,
		modifier = Modifier.width(44.dp).fillMaxHeight().padding(top = 4.dp, bottom = 14.dp, end = 12.dp).keepFocusInside(down = true, right = true),
	) {
		letters.forEach { letter ->
			Focusable(
				onClick = { onSelect(letter) },
				shape = CircleShape,
				scale = 1.5f,
				outline = false,
				focusKey = "letter-$letter",
				modifier = Modifier.weight(1f).width(26.dp),
			) { focused ->
				val active = letter == selected
				Box(
					contentAlignment = Alignment.Center,
					modifier = Modifier.fillMaxSize().background(
						when {
							focused -> Abyss.Accent
							active -> Abyss.GlassStrong
							else -> Color.Transparent
						}
					),
				) {
					T(
						letter,
						style = Type.Caption,
						color = if (focused) Abyss.OnLight else if (active) Abyss.Text else Abyss.TextDim,
					)
				}
			}
		}
	}
}

@Composable
private fun LibraryFilters(
	sort: Repo.LibrarySort,
	filter: Repo.LibraryFilter,
	genre: String?,
	hasGenres: Boolean,
	onPick: (String) -> Unit,
) {
	Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
		PillButton(str(R.string.sort_choice, sort.label), focusKey = "sort", prominent = sort != Repo.LibrarySort.NAME, onClick = { onPick("sort") })
		PillButton(str(R.string.filter_choice, filter.label), focusKey = "filter", prominent = filter != Repo.LibraryFilter.ALL, onClick = { onPick("filter") })
		if (hasGenres) PillButton(str(R.string.genre_choice, genre ?: str(R.string.all_2)), focusKey = "genre", prominent = genre != null, onClick = { onPick("genre") })
	}
}

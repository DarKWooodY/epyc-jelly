package app.epyc.jelly.ui.screens

import app.epyc.jelly.R
import app.epyc.jelly.data.str
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.epyc.jelly.data.Img
import app.epyc.jelly.data.Jelly
import app.epyc.jelly.data.Repo
import app.epyc.jelly.data.episodeCode
import app.epyc.jelly.data.formatRuntime
import app.epyc.jelly.data.remainingLabel
import app.epyc.jelly.ui.GridSource
import app.epyc.jelly.ui.LocalNav
import app.epyc.jelly.ui.Screen
import app.epyc.jelly.ui.components.DynamicBackdrop
import app.epyc.jelly.ui.components.LandscapeCard
import app.epyc.jelly.ui.components.MediaBadgeRow
import app.epyc.jelly.ui.components.MetaPill
import app.epyc.jelly.ui.components.NetImage
import app.epyc.jelly.ui.components.PillButton
import app.epyc.jelly.ui.components.PosterCard
import app.epyc.jelly.ui.components.RoundIconButton
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import app.epyc.jelly.ui.components.SectionRow
import app.epyc.jelly.ui.components.SkeletonRow
import app.epyc.jelly.ui.theme.Abyss
import app.epyc.jelly.ui.theme.Edge
import app.epyc.jelly.ui.theme.LocalLayout
import app.epyc.jelly.ui.theme.T
import app.epyc.jelly.ui.theme.Type
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import java.util.UUID

/** Home content kept in memory so coming back from a title is instant; refreshed on every visit. */
object HomeStore {
	var views by mutableStateOf<List<BaseItemDto>>(emptyList())
		private set
	var continueWatching by mutableStateOf<List<BaseItemDto>>(emptyList())
		private set
	var nextUp by mutableStateOf<List<BaseItemDto>>(emptyList())
		private set
	val latest = mutableStateMapOf<UUID, List<BaseItemDto>>()
	var loaded by mutableStateOf(false)
		private set
	var error by mutableStateOf<String?>(null)
		private set

	private val latestTypes = setOf(CollectionType.MOVIES, CollectionType.TVSHOWS, CollectionType.MUSIC, null)

	/** The account the content above belongs to: another account never sees it, even for a moment. */
	private var owner: String? = null

	private fun sessionKey() = Jelly.session.value?.let { "${it.serverUrl}|${it.userId}" }

	/** True while the server is being asked again: the refresh button spins meanwhile. */
	var refreshing by mutableStateOf(false)
		private set

	/** Goes up on each refresh asked by hand, so the open library page reloads too. */
	var generation by mutableIntStateOf(0)
		private set

	/** The refresh button: everything shown again from the server, the open library included. */
	suspend fun refreshNow() {
		if (refreshing) return
		generation++
		refresh()
	}

	private val refreshScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)

	/** Refresh asked from a screen that closes right away: it keeps going once that screen is gone. */
	fun refreshInBackground() {
		refreshScope.launch { runCatching { refreshNow() } }
	}

	suspend fun refresh() {
		refreshing = true
		try {
			load()
		} finally {
			refreshing = false
		}
	}

	private suspend fun load() {
		val key = sessionKey()
		if (key != owner) {
			clear()
			owner = key
		}
		// The live connection with the server is opened early, so a group can be used right away
		app.epyc.jelly.data.SyncPlay.listen()
		app.epyc.jelly.data.Settings.syncWithAccount()
		try {
			coroutineScope {
				val viewsJob = async { Repo.views() }
				val continueJob = async { Repo.resume() }
				val nextUpJob = async { Repo.nextUp() }
				val newViews = viewsJob.await()
				val newContinue = continueJob.await()
				// An episode in progress already sits in "continue watching": no need to show it twice
				val resuming = newContinue.mapTo(HashSet()) { it.id }
				val newNextUp = nextUpJob.await().filter { it.id !in resuming }
				val newLatest = newViews
					.filter { it.collectionType in latestTypes || it.collectionType == CollectionType.HOMEVIDEOS }
					.map { view -> async { view.id to runCatching { Repo.latest(view.id) }.getOrDefault(emptyList()) } }
					.awaitAll()
				// The account changed while this was loading: these answers belong to the one that was left
				if (sessionKey() != key) return@coroutineScope
				views = newViews
				continueWatching = newContinue
				nextUp = newNextUp
				latest.clear()
				newLatest.forEach { (id, items) -> latest[id] = items }
			}
			if (sessionKey() != key) return
			error = null
			// The server answers: tell it what was watched from the device while it was out of reach
			app.epyc.jelly.data.Downloads.report()
			// Mirror what the viewer is watching on the home screen of the TV
			app.epyc.jelly.data.TvHome.publish(Jelly.appContext, continueWatching, nextUp, views.flatMap { latest[it.id].orEmpty() })
		} catch (err: Exception) {
			if (sessionKey() != key) return
			if (!loaded) error = err.message ?: str(R.string.server_unreachable)
		}
		if (sessionKey() == key) loaded = true
	}

	fun clear() {
		views = emptyList()
		continueWatching = emptyList()
		nextUp = emptyList()
		latest.clear()
		loaded = false
		error = null
	}
}

@Composable
fun HomeScreen() {
	val nav = LocalNav.current
	val scope = rememberCoroutineScope()
	// Asked again on every visit and every time the app comes back to the screen: what was watched
	// on another device meanwhile shows up without having to do anything
	androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
		scope.launch { HomeStore.refresh() }
	}

	var highlighted by remember { mutableStateOf<BaseItemDto?>(null) }
	val fallback = HomeStore.continueWatching.firstOrNull() ?: HomeStore.nextUp.firstOrNull()
		?: HomeStore.views.firstNotNullOfOrNull { HomeStore.latest[it.id]?.firstOrNull() }
	val hero = highlighted ?: fallback

	val listState = rememberLazyListState()

	Box(Modifier.fillMaxSize()) {
		DynamicBackdrop(hero)

		Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
			TopBar(selected = null)
			// On a TV the highlighted title stays put above the rows; on a phone it scrolls away with them
			val compact = LocalLayout.current.compact
			if (!compact) HeroInfo(hero, Modifier.padding(start = Edge, end = Edge, top = 2.dp).height(188.dp))

			if (!HomeStore.loaded) {
				SkeletonRow(Modifier.padding(top = 12.dp))
			} else if (HomeStore.error != null) {
				Column(Modifier.padding(Edge), verticalArrangement = Arrangement.spacedBy(12.dp)) {
					T(str(R.string.could_not_load_the_home_screen), style = Type.Title)
					T(HomeStore.error.orEmpty(), color = Abyss.TextDim)
					Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
						PillButton(str(R.string.try_again), onClick = { scope.launch { HomeStore.refresh() } }, autoFocus = true)
						// Without a connection, what was downloaded is still there to watch
						PillButton(str(R.string.my_downloads), icon = Icons.Rounded.Download, onClick = { nav.push(Screen.Downloads) })
					}
				}
			} else {
				// Rows are built as a list so each one knows its position: focusing a card brings its row
				// right under the hero, like a carousel of shelves.
				val rows = buildList<@Composable (Int) -> Unit> {
					if (HomeStore.continueWatching.isNotEmpty()) add { rowIndex ->
						SectionRow(str(R.string.continue_watching), HomeStore.continueWatching, key = { "cw-${it.id}" }) { index, item ->
							LandscapeCard(
								item = item,
								focusKey = "cw-${item.id}",
								autoFocus = index == 0,
								onFocused = {
									highlighted = item
									scope.launch { listState.animateScrollToItem(rowIndex) }
								},
								onClick = { nav.open(item) },
							)
						}
					}
					if (HomeStore.nextUp.isNotEmpty()) add { rowIndex ->
						SectionRow(str(R.string.next_up), HomeStore.nextUp, key = { "nu-${it.id}" }) { index, item ->
							LandscapeCard(
								item = item,
								focusKey = "nu-${item.id}",
								autoFocus = rowIndex == 0 && index == 0,
								onFocused = {
									highlighted = item
									scope.launch { listState.animateScrollToItem(rowIndex) }
								},
								onClick = { nav.open(item) },
							)
						}
					}
					HomeStore.views.forEach { view ->
						val items = HomeStore.latest[view.id].orEmpty()
						if (items.isNotEmpty()) add { rowIndex ->
							SectionRow(str(R.string.recently_added_in, view.name.orEmpty()), items, key = { "l-${view.id}-${it.id}" }) { index, item ->
								PosterCard(
									item = item,
									focusKey = "l-${view.id}-${item.id}",
									autoFocus = rowIndex == 0 && index == 0,
									onFocused = {
										highlighted = item
										scope.launch { listState.animateScrollToItem(rowIndex) }
									},
									onClick = { nav.open(item) },
								)
							}
						}
					}
				}

				if (rows.isEmpty()) {
					T(
						str(R.string.nothing_in_progress_right_now_your_libraries),
						color = Abyss.TextDim,
						modifier = Modifier.padding(start = Edge, top = 24.dp),
					)
				}

				LazyColumn(
					state = listState,
					contentPadding = PaddingValues(top = 18.dp, bottom = 220.dp),
					verticalArrangement = Arrangement.spacedBy(10.dp),
					modifier = Modifier.fillMaxSize()
						// Down from the top bar lands back on the card that was left
						.focusRestorer(),
				) {
					if (compact) item { HeroInfo(hero, Modifier.padding(start = Edge, end = Edge).height(188.dp)) }
					items(rows.size) { index -> rows[index](index) }
				}
			}
		}
	}
}

/** Pill tab bar with the libraries, search and the profile button. */
@Composable
fun TopBar(selected: UUID?, modifier: Modifier = Modifier) {
	val nav = LocalNav.current
	val session = Jelly.session.value
	val compact = LocalLayout.current.compact

	// Up from the page reaches the tab of the page being shown, not just the one above the focus
	val current = remember { androidx.compose.ui.focus.FocusRequester() }
	val enterOnTab = Modifier
		.focusProperties {
			onEnter = {
				if (requestedFocusDirection == androidx.compose.ui.focus.FocusDirection.Up && runCatching { current.requestFocus() }.getOrDefault(false)) Unit
			}
		}
		.focusGroup()
	val tabs: @Composable (Modifier) -> Unit = { tabsModifier ->
		LazyRow(
			horizontalArrangement = Arrangement.spacedBy(8.dp),
			contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
			modifier = tabsModifier,
		) {
			item {
				PillButton(str(R.string.home), onClick = { nav.home() }, focusKey = "tab-home", prominent = selected == null, modifier = if (selected == null) Modifier.focusRequester(current) else Modifier)
			}
			items(HomeStore.views, key = { it.id }) { view ->
				PillButton(
					text = view.name.orEmpty(),
					onClick = {
						if (view.collectionType == CollectionType.LIVETV) nav.push(Screen.LiveTv)
						else if (selected != view.id) nav.push(Screen.Grid(GridSource.Library(view)))
					},
					focusKey = "tab-${view.id}",
					prominent = selected == view.id,
					modifier = if (selected == view.id) Modifier.focusRequester(current) else Modifier,
				)
			}
		}
	}
	val actions: @Composable () -> Unit = {
		val gap = if (compact) 8.dp else 10.dp
		// Watch together: tinted while this device is in a group
		RoundIconButton(
			icon = Icons.Rounded.Groups,
			onClick = { nav.syncPanel = true },
			tint = if (app.epyc.jelly.data.SyncPlay.active) app.epyc.jelly.ui.components.JellyMark.Pink else Abyss.Text,
			focusKey = "tab-sync",
		)
		Spacer(Modifier.width(gap))
		if (app.epyc.jelly.data.Cast.offered(androidx.compose.ui.platform.LocalContext.current)) {
			RoundIconButton(
				icon = if (app.epyc.jelly.data.Cast.connected) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
				onClick = { nav.castPanel = true },
				tint = if (app.epyc.jelly.data.Cast.connected) app.epyc.jelly.ui.components.JellyMark.Pink else Abyss.Text,
				focusKey = "tab-cast",
			)
			Spacer(Modifier.width(gap))
		}
		// Music is playing: one press to get back to it
		if (app.epyc.jelly.data.Music.active) {
			RoundIconButton(
				icon = Icons.Rounded.MusicNote,
				onClick = { nav.push(Screen.Music) },
				tint = if (app.epyc.jelly.data.Music.playing) app.epyc.jelly.ui.components.JellyMark.Pink else Abyss.Text,
				focusKey = "tab-music",
			)
			Spacer(Modifier.width(gap))
		}
		// Refresh lives at the top of the settings now: the corner stays light
		RoundIconButton(Icons.Rounded.Download, onClick = { nav.push(Screen.Downloads) }, focusKey = "tab-downloads")
		Spacer(Modifier.width(gap))
		RoundIconButton(Icons.Rounded.Search, onClick = { nav.push(Screen.Search) }, focusKey = "tab-search")
		Spacer(Modifier.width(gap))
		PillButton(
			text = session?.userName?.take(1)?.uppercase().orEmpty().ifEmpty { "?" },
			onClick = { nav.push(Screen.Profile) },
			focusKey = "tab-profile",
		)
	}

	if (compact) {
		// A phone is too narrow for everything on one line: the app and its shortcuts on top,
		// the libraries on a line of their own that scrolls sideways
		Column(modifier.then(enterOnTab).fillMaxWidth().padding(top = 10.dp, bottom = 2.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = Edge - 4.dp, end = Edge)) {
				app.epyc.jelly.ui.components.JellyLogo(34.dp, animated = false)
				if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 400 && !app.epyc.jelly.data.Music.active) {
					app.epyc.jelly.ui.components.JellyWordmark(Modifier.padding(start = 2.dp), fontSize = 17.sp)
				}
				Spacer(Modifier.weight(1f))
				actions()
			}
			tabs(Modifier.fillMaxWidth().padding(start = Edge - 12.dp, end = Edge - 12.dp, top = 4.dp))
		}
	} else {
		Row(
			verticalAlignment = Alignment.CenterVertically,
			modifier = modifier.then(enterOnTab).fillMaxWidth().padding(start = Edge - 12.dp, end = Edge, top = 14.dp, bottom = 4.dp),
		) {
			tabs(Modifier.weight(1f))
			Spacer(Modifier.width(12.dp))
			if (LocalLayout.current.tv) {
				// A TV has no clock on screen: the time sits under the shortcuts
				Column(horizontalAlignment = Alignment.End) {
					Row(verticalAlignment = Alignment.CenterVertically) { actions() }
					Clock(Modifier.padding(top = 6.dp, end = 4.dp))
				}
			} else {
				actions()
			}
		}
	}
}

/** The time of day, in the format the device is set to, kept current. */
@Composable
private fun Clock(modifier: Modifier = Modifier) {
	val context = androidx.compose.ui.platform.LocalContext.current
	val format = remember { android.text.format.DateFormat.getTimeFormat(context) }
	var now by remember { mutableStateOf(format.format(java.util.Date())) }
	LaunchedEffect(Unit) {
		while (true) {
			now = format.format(java.util.Date())
			// Wake up just after the next minute starts
			kotlinx.coroutines.delay(60_000L - System.currentTimeMillis() % 60_000L + 200L)
		}
	}
	T(now, style = Type.BodyStrong, color = Abyss.Text, modifier = modifier)
}

/** Logo (or title), facts and synopsis of the highlighted title. Animates when the highlight changes. */
@Composable
fun HeroInfo(item: BaseItemDto?, modifier: Modifier = Modifier) {
	AnimatedContent(
		targetState = item,
		contentKey = { it?.id },
		transitionSpec = {
			(fadeIn(tween(420, delayMillis = 80)) + slideInVertically(tween(420, easing = Abyss.Ease)) { it / 10 }) togetherWith
				fadeOut(tween(160))
		},
		modifier = modifier,
		label = "hero",
	) { current ->
		if (current == null) {
			Box(Modifier.fillMaxSize())
		} else {
			Column(
				verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
				modifier = Modifier.fillMaxSize().widthIn(max = 460.dp),
			) {
				val logo = Img.logo(current)
				val title = if (current.type == BaseItemKind.EPISODE) current.seriesName ?: current.name.orEmpty() else current.name.orEmpty()
				if (logo != null) {
					NetImage(
						url = logo,
						contentScale = ContentScale.Fit,
						alignment = Alignment.BottomStart,
						modifier = Modifier.width(280.dp).heightIn(max = 78.dp).height(78.dp),
					)
				} else {
					T(title, style = Type.Display, maxLines = 2, modifier = Modifier.widthIn(max = 460.dp))
				}

				if (current.type == BaseItemKind.EPISODE) {
					T(
						listOfNotNull(current.episodeCode(), current.name).joinToString(" — "),
						style = Type.BodyStrong,
						maxLines = 1,
						modifier = Modifier.widthIn(max = 460.dp),
					)
				}

				Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
					current.productionYear?.let { MetaPill(it.toString()) }
					current.officialRating?.takeIf { it.isNotBlank() }?.let { MetaPill(it) }
					formatRuntime(current.runTimeTicks)?.let { MetaPill(it, Icons.Rounded.Schedule) }
					current.communityRating?.let { MetaPill("%.1f".format(it), Icons.Rounded.Star) }
					current.remainingLabel()?.let { T(it, style = Type.Label, color = Abyss.TextDim, modifier = Modifier.padding(start = 4.dp)) }
				}

				MediaBadgeRow(current)

				current.overview?.takeIf { it.isNotBlank() }?.let {
					T(it, color = Abyss.TextDim, maxLines = 2, modifier = Modifier.widthIn(max = 460.dp))
				}
			}
		}
	}
}

/** Shared frosted panel look. */
fun Modifier.glassPanel() = this
	.clip(Abyss.PanelShape)
	.background(Abyss.Glass)
	.border(1.dp, Abyss.GlassBorder, Abyss.PanelShape)

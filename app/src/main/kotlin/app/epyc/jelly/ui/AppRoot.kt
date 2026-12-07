package app.epyc.jelly.ui

import app.epyc.jelly.R
import app.epyc.jelly.data.str
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Home
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.epyc.jelly.ui.components.Option
import app.epyc.jelly.ui.components.OptionsDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import android.content.pm.PackageManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.epyc.jelly.ui.theme.LocalLayout
import app.epyc.jelly.ui.theme.ScreenLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import app.epyc.jelly.data.DeepLink
import app.epyc.jelly.data.SyncPlay
import app.epyc.jelly.data.Jelly
import app.epyc.jelly.data.Updater
import androidx.compose.runtime.LaunchedEffect
import app.epyc.jelly.ui.screens.UpdatePrompt
import app.epyc.jelly.ui.components.LocalFocusMemory
import app.epyc.jelly.ui.screens.DetailsScreen
import app.epyc.jelly.ui.screens.GridScreen
import app.epyc.jelly.ui.screens.HomeScreen
import app.epyc.jelly.ui.screens.LoginScreen
import app.epyc.jelly.ui.screens.PlayerScreen
import app.epyc.jelly.ui.screens.ProfileScreen
import app.epyc.jelly.ui.screens.SearchScreen
import app.epyc.jelly.ui.theme.Abyss
import kotlinx.coroutines.launch

@Composable
fun AppRoot() {
	val session by Jelly.session.collectAsState()

	// A quiet look for a newer release at launch and every time the app comes back to the screen
	val updateScope = androidx.compose.runtime.rememberCoroutineScope()
	androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
		updateScope.launch {
			Updater.continueAfterPermission(Jelly.appContext)
			Updater.checkIfStale()
		}
	}

	val context = LocalContext.current
	val isTv = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) && !DeepLink.asPhone

	BoxWithConstraints(Modifier.fillMaxSize().background(Abyss.Background)) {
		val layout = when {
			maxWidth < 600.dp -> ScreenLayout(compact = true, edge = 16.dp, tv = isTv)
			maxWidth < 900.dp -> ScreenLayout(compact = false, edge = 28.dp, tv = isTv)
			else -> ScreenLayout(compact = false, edge = 48.dp, tv = isTv)
		}
		CompositionLocalProvider(LocalLayout provides layout) {
			val current = session
			if (current == null || Jelly.addingAccount) {
				// Adding an account next to the current one: Back gives up and returns to it
				BackHandler(enabled = current != null) { Jelly.addingAccount = false }
				LoginScreen()
			} else {
				key(current.userId, current.serverUrl) { SignedIn() }
			}
			UpdatePrompt()
			app.epyc.jelly.ui.screens.SyncNotice()
			if (current != null) app.epyc.jelly.ui.screens.SyncInvite()
		}
	}
}

@Composable
private fun SignedIn() {
	val nav = remember { Navigator() }
	val stateHolder = rememberSaveableStateHolder()
	DisposableEffect(nav) {
		nav.onRemoved = { stateHolder.removeState(it.id) }
		onDispose { nav.onRemoved = {} }
	}

	BackHandler(enabled = nav.stack.size > 1) { nav.pop() }

	// On a TV, Back on the home screen asks before leaving: a stray press no longer drops to the launcher
	var confirmExit by remember { mutableStateOf(false) }
	val activity = LocalActivity.current
	BackHandler(enabled = LocalLayout.current.tv && nav.stack.size <= 1 && !confirmExit) { confirmExit = true }
	if (confirmExit) {
		OptionsDialog(
			title = str(R.string.leave_epyc_jelly),
			subtitle = str(R.string.you_will_go_back_to_the_tv_s_home_screen),
			options = listOf(
				Option(str(R.string.stay), Icons.Rounded.Home) { confirmExit = false },
				Option(str(R.string.leave), Icons.AutoMirrored.Rounded.ExitToApp) {
					confirmExit = false
					activity?.finish()
				},
			),
			onDismiss = { confirmExit = false },
		)
	}

	// A title started by the SyncPlay group: open the player on it, replacing one already open
	val groupPlay = SyncPlay.pending
	LaunchedEffect(groupPlay) {
		if (groupPlay != null) {
			SyncPlay.pending = null
			nav.menuItem = null
			nav.syncPanel = false
			val screen = Screen.Player(groupPlay.itemId, syncStartTicks = groupPlay.startTicks)
			if (nav.current.screen is Screen.Player) nav.replace(screen) else nav.push(screen)
		}
	}

	// Opened from the home screen of the TV on a precise title
	val link = DeepLink.pending
	LaunchedEffect(link) {
		if (link != null) {
			DeepLink.pending = null
			nav.menuItem = null
			nav.home()
			nav.push(if (link.play) Screen.Player(link.itemId) else Screen.Details(link.itemId))
		}
	}

	// The music notification was tapped
	val showMusic = DeepLink.openMusic
	LaunchedEffect(showMusic) {
		if (showMusic) {
			DeepLink.openMusic = false
			if (app.epyc.jelly.data.Music.active && nav.current.screen != Screen.Music) nav.push(Screen.Music)
		}
	}

	// Debug builds: a test link opens one screen directly
	val shown = DeepLink.show
	LaunchedEffect(shown) {
		if (shown != null) {
			DeepLink.show = null
			val parts = shown.split(":")
			nav.menuItem = null
			nav.syncPanel = false
			nav.home()
			when (parts[0]) {
				"profile" -> nav.push(Screen.Profile)
				"downloads" -> nav.push(Screen.Downloads)
				"search" -> nav.push(Screen.Search)
				"activity" -> nav.push(Screen.Activity)
				"livetv" -> nav.push(Screen.LiveTv)
				"about" -> nav.push(Screen.About)
				"sync" -> nav.syncPanel = true
				"library" -> app.epyc.jelly.ui.screens.HomeStore.views.getOrNull(parts.getOrNull(1)?.toIntOrNull() ?: 0)?.let { nav.open(it) }
				"album" -> runCatching { java.util.UUID.fromString(parts[1]) }.getOrNull()?.let { nav.push(Screen.Album(it)) }
			}
		}
	}

	val showLiveTv = DeepLink.openLiveTv
	LaunchedEffect(showLiveTv) {
		if (showLiveTv) {
			DeepLink.openLiveTv = false
			if (nav.current.screen != Screen.LiveTv) nav.push(Screen.LiveTv)
		}
	}

	// A download notification was tapped
	val showDownloads = DeepLink.openDownloads
	LaunchedEffect(showDownloads) {
		if (showDownloads) {
			DeepLink.openDownloads = false
			if (nav.current.screen != Screen.Downloads) nav.push(Screen.Downloads)
		}
	}

	CompositionLocalProvider(LocalNav provides nav) {
		nav.menuItem?.let { app.epyc.jelly.ui.screens.ItemMenu(it) }
		if (nav.syncPanel) app.epyc.jelly.ui.screens.SyncPlayPanel()
		nav.downloadTarget?.let { app.epyc.jelly.ui.screens.DownloadDialog(it) }
		if (nav.castPanel) app.epyc.jelly.ui.screens.CastPanel()
		AnimatedContent(
			targetState = nav.current,
			contentKey = { it.id },
			transitionSpec = {
				(fadeIn(tween(320, easing = Abyss.Ease)) + scaleIn(tween(320, easing = Abyss.Ease), initialScale = 1.03f)) togetherWith
					(fadeOut(tween(220)) + scaleOut(tween(220), targetScale = 0.98f))
			},
			label = "screens",
		) { entry ->
			stateHolder.SaveableStateProvider(entry.id) {
				CompositionLocalProvider(LocalFocusMemory provides entry.focus, app.epyc.jelly.ui.components.LocalKept provides entry.kept) {
					when (val screen = entry.screen) {
						Screen.Home -> HomeScreen()
						Screen.Search -> SearchScreen()
						Screen.Profile -> ProfileScreen()
						Screen.QuickConnect -> app.epyc.jelly.ui.screens.QuickConnectScreen()
						Screen.Activity -> app.epyc.jelly.ui.screens.ActivityScreen()
						Screen.Downloads -> app.epyc.jelly.ui.screens.DownloadsScreen()
						Screen.CastRemote -> app.epyc.jelly.ui.screens.CastRemoteScreen()
						is Screen.Album -> app.epyc.jelly.ui.screens.AlbumScreen(screen.id)
						Screen.Music -> app.epyc.jelly.ui.screens.NowPlayingScreen()
					Screen.LiveTv -> app.epyc.jelly.ui.screens.LiveTvScreen()
					Screen.About -> app.epyc.jelly.ui.screens.AboutScreen()
						is Screen.Artist -> app.epyc.jelly.ui.screens.ArtistScreen(screen.id)
						is Screen.MusicBrowse -> app.epyc.jelly.ui.screens.MusicBrowseScreen(screen.viewId, screen.title, screen.kind)
						is Screen.Grid -> GridScreen(screen.source)
						is Screen.Details -> DetailsScreen(screen.id)
						is Screen.Photos -> app.epyc.jelly.ui.screens.PhotoScreen(screen.folderId, screen.startId, screen.autoplay)
						is Screen.Player -> app.epyc.jelly.ui.components.CenteredFocusScroll {
							PlayerScreen(screen.itemId, screen.fromStart, screen.syncStartTicks)
						}
					}
				}
			}
		}
	}
}

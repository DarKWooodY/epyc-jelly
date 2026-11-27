package app.epyc.jelly.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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

@Composable
fun AppRoot() {
	val session by Jelly.session.collectAsState()

	// One quiet look for a newer release per launch
	LaunchedEffect(Unit) { Updater.check() }

	Box(Modifier.fillMaxSize().background(Abyss.Background)) {
		val current = session
		if (current == null) {
			LoginScreen()
		} else {
			key(current.userId, current.serverUrl) { SignedIn() }
		}
		UpdatePrompt()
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

	CompositionLocalProvider(LocalNav provides nav) {
		nav.menuItem?.let { app.epyc.jelly.ui.screens.ItemMenu(it) }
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
				CompositionLocalProvider(LocalFocusMemory provides entry.focus) {
					when (val screen = entry.screen) {
						Screen.Home -> HomeScreen()
						Screen.Search -> SearchScreen()
						Screen.Profile -> ProfileScreen()
						is Screen.Grid -> GridScreen(screen.source)
						is Screen.Details -> DetailsScreen(screen.id)
						is Screen.Player -> PlayerScreen(screen.itemId, screen.fromStart)
					}
				}
			}
		}
	}
}

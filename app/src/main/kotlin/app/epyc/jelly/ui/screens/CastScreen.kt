package app.epyc.jelly.ui.screens

import app.epyc.jelly.R
import app.epyc.jelly.data.str
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.epyc.jelly.data.Cast
import app.epyc.jelly.data.Img
import app.epyc.jelly.data.displaySubtitle
import app.epyc.jelly.data.displayTitle
import app.epyc.jelly.data.formatClock
import app.epyc.jelly.ui.LocalNav
import app.epyc.jelly.ui.Screen
import app.epyc.jelly.ui.components.JellyLoader
import app.epyc.jelly.ui.components.NetImage
import app.epyc.jelly.ui.components.Option
import app.epyc.jelly.ui.components.OptionsDialog
import app.epyc.jelly.ui.components.PillButton
import app.epyc.jelly.ui.theme.Abyss
import app.epyc.jelly.ui.theme.Edge
import app.epyc.jelly.ui.theme.T
import app.epyc.jelly.ui.theme.Type

/** Picks the TV to cast to, or manages the connection once there is one. */
@Composable
fun CastPanel() {
	val nav = LocalNav.current
	val context = LocalContext.current
	var usable by remember { mutableStateOf(true) }
	DisposableEffect(Unit) {
		usable = Cast.startDiscovery(context)
		onDispose { Cast.stopDiscovery() }
	}
	val device = Cast.connectedTo

	val options = when {
		device != null -> listOfNotNull(
			if (Cast.nowPlaying != null) Option(str(R.string.remote), Icons.Rounded.CastConnected, detail = Cast.nowPlaying?.displayTitle()) {
				nav.castPanel = false
				if (nav.current.screen != Screen.CastRemote) nav.push(Screen.CastRemote)
			} else null,
			Option(str(R.string.disconnect), Icons.Rounded.Close, detail = str(R.string.playback_stops_on, device)) {
				Cast.disconnect()
				nav.castPanel = false
			},
			Option(str(R.string.close), detail = str(R.string.start_a_title_on, device)) { nav.castPanel = false },
		)
		else -> Cast.devices.map { found ->
			Option(found.name, Icons.Rounded.Tv) { Cast.connect(found) }
		} + Option(str(R.string.close)) { nav.castPanel = false }
	}
	OptionsDialog(
		title = if (device != null) str(R.string.casting_to, device) else str(R.string.cast_to_a_tv),
		subtitle = when {
			!usable -> str(R.string.casting_is_not_available_on_this_device_goog)
			device != null -> str(R.string.this_device_is_the_remote)
			Cast.error != null -> Cast.error
			Cast.devices.isEmpty() -> str(R.string.looking_for_chromecast_devices_and_tvs_on_th)
			else -> str(R.string.choose_the_device)
		},
		options = options,
		onDismiss = { nav.castPanel = false },
	)
}

/** The remote for what plays on the TV. */
@Composable
fun CastRemoteScreen() {
	val nav = LocalNav.current
	val item = Cast.nowPlaying
	// Nothing left to control: back to where the viewer was
	LaunchedEffect(item, Cast.loading, Cast.connectedTo) {
		if (item == null && !Cast.loading) nav.pop()
	}

	Box(Modifier.fillMaxSize()) {
		AuroraBackground()
		Column(
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
			modifier = Modifier
				.fillMaxSize()
				.windowInsetsPadding(WindowInsets.safeDrawing)
				.verticalScroll(rememberScrollState())
				.padding(horizontal = Edge, vertical = 20.dp),
		) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				app.epyc.jelly.ui.components.Icon(Icons.Rounded.Cast, tint = Abyss.TextDim, size = 18.dp)
				T(str(R.string.casting_to, Cast.connectedTo.orEmpty()), color = Abyss.TextDim)
			}
			if (item != null) {
				NetImage(
					Img.landscape(item, 960),
					Modifier.widthIn(max = 520.dp).fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)).background(Abyss.BackgroundRaised),
				)
				T(item.displayTitle(), style = Type.Title, align = TextAlign.Center, maxLines = 2)
				item.displaySubtitle()?.let { T(it, color = Abyss.TextDim, align = TextAlign.Center, maxLines = 2) }
			}
			if (Cast.loading) {
				JellyLoader(48.dp)
				T(str(R.string.the_server_is_preparing_the_stream), color = Abyss.TextDim)
			} else {
				val progress = if (Cast.durationMs > 0) (Cast.positionMs.toFloat() / Cast.durationMs).coerceIn(0f, 1f) else 0f
				Row(
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(10.dp),
					modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
				) {
					T(formatClock(Cast.positionMs), style = Type.Label)
					Box(Modifier.weight(1f).height(5.dp).clip(Abyss.PillShape).background(Abyss.ProgressTrack)) {
						Box(Modifier.fillMaxWidth(progress).height(5.dp).background(Abyss.Progress))
					}
					T(if (Cast.durationMs > 0) "-" + formatClock(Cast.durationMs - Cast.positionMs) else "--:--", style = Type.Label)
				}
				Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
					PillButton("", icon = Icons.Rounded.Replay10, focusKey = "cast-back", onClick = { Cast.seekBy(-10_000) })
					PillButton(
						"",
						icon = if (Cast.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
						prominent = true,
						autoFocus = true,
						focusKey = "cast-play",
						onClick = { Cast.togglePlay() },
					)
					PillButton("", icon = Icons.Rounded.Forward30, focusKey = "cast-forward", onClick = { Cast.seekBy(30_000) })
					PillButton(str(R.string.stop), icon = Icons.Rounded.Stop, focusKey = "cast-stop", onClick = { Cast.stop() })
				}
			}
			Cast.error?.let { T(it, color = Abyss.Heart, align = TextAlign.Center) }
		}
	}
}

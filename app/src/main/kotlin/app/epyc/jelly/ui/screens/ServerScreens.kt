package app.epyc.jelly.ui.screens

import app.epyc.jelly.R
import app.epyc.jelly.data.str
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.epyc.jelly.data.Img
import app.epyc.jelly.data.Jelly
import app.epyc.jelly.data.codecLabel
import app.epyc.jelly.data.displaySubtitle
import app.epyc.jelly.data.displayTitle
import app.epyc.jelly.data.dynamicRangeLabel
import app.epyc.jelly.data.formatClock
import app.epyc.jelly.data.resolutionLabel
import app.epyc.jelly.data.soundLabel
import app.epyc.jelly.data.streams
import app.epyc.jelly.data.ticksToMs
import app.epyc.jelly.data.transcodeReasonLabel
import app.epyc.jelly.ui.LocalNav
import app.epyc.jelly.ui.components.Focusable
import app.epyc.jelly.ui.components.Icon
import app.epyc.jelly.ui.components.JellyLoader
import app.epyc.jelly.ui.components.MetaPill
import app.epyc.jelly.ui.components.NetImage
import app.epyc.jelly.ui.theme.Abyss
import app.epyc.jelly.ui.theme.Edge
import app.epyc.jelly.ui.theme.LocalLayout
import app.epyc.jelly.ui.theme.T
import app.epyc.jelly.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jellyfin.sdk.api.client.extensions.quickConnectApi
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.SessionInfoDto

/**
 * Lets this device vouch for another one: the other device shows a six-digit Quick Connect code,
 * typing it here signs it in to the same account without any password.
 */
@Composable
fun QuickConnectScreen() {
	val scope = rememberCoroutineScope()
	var code by remember { mutableStateOf("") }
	var busy by remember { mutableStateOf(false) }
	var message by remember { mutableStateOf<String?>(null) }
	var approved by remember { mutableStateOf(false) }

	fun submit() {
		if (code.length != 6 || busy) return
		busy = true
		scope.launch {
			val ok = runCatching {
				Jelly.api.quickConnectApi.authorizeQuickConnect(code = code, userId = Jelly.session.value?.userId).content
			}.getOrDefault(false)
			busy = false
			approved = ok
			message = if (ok) str(R.string.approved_the_other_device_is_signing_in_to_y)
			else str(R.string.unknown_or_expired_code_check_the_one_shown)
			code = ""
		}
	}

	fun type(digit: Char) {
		if (code.length < 6) {
			message = null
			code += digit
		}
	}

	// Number keys of a remote or a keyboard type the code directly
	Box(
		Modifier.fillMaxSize().onPreviewKeyEvent { event ->
			if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
			val digit = event.nativeKeyEvent.unicodeChar.toChar()
			when {
				digit in '0'..'9' -> { type(digit); true }
				event.key == Key.Backspace -> { code = code.dropLast(1); true }
				else -> false
			}
		}
	) {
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
			T(str(R.string.sign_in_another_device), style = Type.Title, align = TextAlign.Center)
			T(
				str(R.string.on_the_other_device_choose_quick_connect_whe),
				color = Abyss.TextDim,
				align = TextAlign.Center,
				modifier = Modifier.widthIn(max = 460.dp),
			)

			Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
				repeat(6) { index ->
					Box(
						contentAlignment = Alignment.Center,
						modifier = Modifier
							.size(width = 42.dp, height = 54.dp)
							.clip(RoundedCornerShape(12.dp))
							.background(Abyss.Glass)
							.border(1.dp, if (index == code.length) Abyss.Accent else Abyss.GlassBorder, RoundedCornerShape(12.dp)),
					) {
						T(code.getOrNull(index)?.toString().orEmpty(), style = Type.Title)
					}
				}
			}

			Box(Modifier.height(22.dp), contentAlignment = Alignment.Center) {
				if (busy) JellyLoader(22.dp)
				else message?.let { T(it, color = if (approved) Abyss.Text else Abyss.Heart, style = Type.BodyStrong, align = TextAlign.Center) }
			}

			// A keypad rather than the system keyboard: it works the same with a remote and with a finger
			Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
				listOf("123", "456", "789").forEach { line ->
					Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
						line.forEach { digit -> KeypadKey(digit.toString(), autoFocus = digit == '1') { type(digit) } }
					}
				}
				Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
					KeypadKey(icon = Icons.AutoMirrored.Rounded.Backspace) {
						message = null
						code = code.dropLast(1)
					}
					KeypadKey("0") { type('0') }
					KeypadKey(icon = Icons.Rounded.Check, highlighted = code.length == 6) { submit() }
				}
			}
		}
	}
}

@Composable
private fun KeypadKey(
	label: String? = null,
	icon: ImageVector? = null,
	autoFocus: Boolean = false,
	highlighted: Boolean = false,
	onClick: () -> Unit,
) {
	Focusable(onClick = onClick, shape = CircleShape, scale = 1.1f, outline = false, autoFocus = autoFocus, focusKey = "key-${label ?: icon?.name}") { focused ->
		val background by animateColorAsState(
			when {
				focused -> Abyss.Accent
				highlighted -> Abyss.GlassStrong
				else -> Abyss.Glass
			},
			tween(140), label = "keyBg",
		)
		val content = if (focused) Abyss.OnLight else Abyss.Text
		Box(Modifier.size(60.dp).background(background), contentAlignment = Alignment.Center) {
			if (icon != null) Icon(icon, tint = content, size = 22.dp) else T(label.orEmpty(), style = Type.Title, color = content)
		}
	}
}

/**
 * Who is watching what right now, and how the server delivers it. An administrator sees every
 * session of the server; the others only see their own devices (the server decides).
 */
@Composable
fun ActivityScreen() {
	val nav = LocalNav.current
	var sessions by remember { mutableStateOf<List<SessionInfoDto>?>(null) }
	var failed by remember { mutableStateOf(false) }
	LaunchedEffect(Unit) {
		while (true) {
			runCatching { Jelly.api.sessionApi.getSessions(activeWithinSeconds = 900).content }
				.onSuccess {
					sessions = it
					failed = false
				}
				.onFailure { failed = sessions == null }
			delay(5000)
		}
	}

	val all = sessions.orEmpty()
	val playing = all.filter { it.nowPlayingItem != null }
	val idle = all.filter { it.nowPlayingItem == null }.sortedByDescending { it.lastActivityDate }
	val compact = LocalLayout.current.compact

	Box(Modifier.fillMaxSize()) {
		AuroraBackground()
		LazyColumn(
			verticalArrangement = Arrangement.spacedBy(12.dp),
			contentPadding = PaddingValues(horizontal = Edge, vertical = if (compact) 16.dp else 36.dp),
			modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
		) {
			item {
				Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
					T(str(R.string.activity), style = if (compact) Type.Title else Type.Display)
					T(
						when {
							sessions == null -> ""
							playing.isEmpty() -> str(R.string.nothing_is_playing)
							playing.size == 1 -> str(R.string.one_stream_playing)
							else -> str(R.string.streams_playing, playing.size)
						},
						color = Abyss.TextDim,
						modifier = Modifier.padding(bottom = if (compact) 3.dp else 8.dp),
					)
				}
			}
			if (sessions == null) item {
				Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) {
					if (failed) T(str(R.string.could_not_read_the_server_s_activity), color = Abyss.TextDim) else JellyLoader(56.dp)
				}
			}
			items(playing, key = { "p-${it.id}" }) { session ->
				PlayingCard(session, compact, autoFocus = session == playing.first()) {
					session.nowPlayingItem?.let(nav::open)
				}
			}
			if (idle.isNotEmpty()) {
				item { T(str(R.string.connected_devices), style = Type.Caption, color = Abyss.TextFaint, modifier = Modifier.padding(top = 10.dp)) }
				items(idle, key = { "i-${it.id}" }) { session ->
					Focusable(onClick = {}, shape = RoundedCornerShape(14.dp), scale = 1.01f, focusKey = "i-${session.id}", autoFocus = playing.isEmpty() && session == idle.first(), modifier = Modifier.fillMaxWidth()) { _ ->
						Row(
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(12.dp),
							modifier = Modifier.fillMaxWidth().background(Abyss.Glass).padding(horizontal = 16.dp, vertical = 11.dp),
						) {
							Icon(Icons.Rounded.Devices, tint = Abyss.TextDim, size = 18.dp)
							Column(Modifier.weight(1f)) {
								T(session.userName ?: str(R.string.nobody_is_connected), style = Type.BodyStrong, maxLines = 1)
								T(session.deviceLine(), style = Type.Label, color = Abyss.TextDim, maxLines = 1)
							}
						}
					}
				}
			}
		}
	}
}

private fun SessionInfoDto.deviceLine(): String =
	listOfNotNull(deviceName, listOfNotNull(client, applicationVersion).joinToString(" ").takeIf { it.isNotBlank() }).joinToString(" · ")

@Composable
private fun PlayingCard(session: SessionInfoDto, compact: Boolean, autoFocus: Boolean, onClick: () -> Unit) {
	val item = session.nowPlayingItem ?: return
	val state = session.playState
	val transcode = session.transcodingInfo
	val streams = item.streams()
	val video = streams.firstOrNull { it.type == MediaStreamType.VIDEO }
	val audio = streams.firstOrNull { it.type == MediaStreamType.AUDIO && it.index == state?.audioStreamIndex }
		?: streams.firstOrNull { it.type == MediaStreamType.AUDIO }

	val positionMs = (state?.positionTicks ?: 0L).ticksToMs
	val durationMs = (item.runTimeTicks ?: 0L).ticksToMs
	val progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

	// What the file is…
	val sourceBadges = listOfNotNull(
		video?.resolutionLabel(), video?.dynamicRangeLabel(), video?.codecLabel(), audio?.soundLabel() ?: audio?.codecLabel(),
	)
	// …and what actually reaches the screen
	val delivery = when (state?.playMethod) {
		PlayMethod.DIRECT_PLAY -> str(R.string.direct_play)
		PlayMethod.DIRECT_STREAM -> str(R.string.direct_stream)
		PlayMethod.TRANSCODE -> str(R.string.transcoding)
		else -> if (transcode != null) str(R.string.transcoding) else str(R.string.direct_play)
	}
	val delivered = transcode?.let {
		listOfNotNull(
			it.height?.takeIf { height -> height > 0 && !it.isVideoDirect }?.let { height -> "${height}p" },
			it.videoCodec?.takeIf { _ -> !it.isVideoDirect }?.uppercase(),
			it.audioCodec?.takeIf { _ -> !it.isAudioDirect }?.uppercase(),
			it.bitrate?.takeIf { rate -> rate > 0 }?.let { rate -> "%.1f Mb/s".format(rate / 1_000_000f).replace('.', ',') },
		).joinToString(" · ")
	}.orEmpty()
	val reasons = transcode?.transcodeReasons.orEmpty().map { transcodeReasonLabel(it.toString()) }.distinct()

	Focusable(onClick = onClick, shape = Abyss.PanelShape, scale = 1.01f, focusKey = "p-${session.id}", autoFocus = autoFocus, modifier = Modifier.fillMaxWidth()) { _ ->
		Row(
			horizontalArrangement = Arrangement.spacedBy(16.dp),
			modifier = Modifier.fillMaxWidth().background(Abyss.Glass).padding(if (compact) 12.dp else 16.dp),
		) {
			if (!compact) NetImage(
				Img.landscape(item, 480),
				Modifier.width(220.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(Abyss.BackgroundRaised),
			)
			Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
				Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					Icon(if (state?.isPaused == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tint = Abyss.Text, size = 18.dp)
					T(session.userName.orEmpty(), style = Type.Section, maxLines = 1)
					T(session.deviceLine(), style = Type.Label, color = Abyss.TextDim, maxLines = 1, modifier = Modifier.weight(1f))
				}
				T(item.displayTitle(), style = Type.BodyStrong, maxLines = 1)
				item.displaySubtitle()?.let { T(it, style = Type.Label, color = Abyss.TextDim, maxLines = 1) }

				Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
					Box(Modifier.weight(1f).height(4.dp).clip(Abyss.PillShape).background(Abyss.ProgressTrack)) {
						Box(Modifier.fillMaxWidth(progress).height(4.dp).background(Abyss.Progress))
					}
					T(formatClock(positionMs) + " / " + formatClock(durationMs), style = Type.Label, color = Abyss.TextDim)
				}

				Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
					sourceBadges.take(if (compact) 3 else 4).forEach { MetaPill(it) }
				}
				T(
					listOf(delivery, delivered).filter { it.isNotBlank() }.joinToString(" → "),
					style = Type.BodyStrong,
					color = if (transcode != null && !transcode.isVideoDirect) Abyss.Heart else Abyss.Text,
					maxLines = 1,
				)
				if (reasons.isNotEmpty()) T(reasons.joinToString(" · "), style = Type.Label, color = Abyss.TextDim, maxLines = 2)
			}
		}
	}
	Spacer(Modifier.height(0.dp))
}

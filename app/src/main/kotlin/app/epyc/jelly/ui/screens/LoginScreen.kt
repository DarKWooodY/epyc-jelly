package app.epyc.jelly.ui.screens

import app.epyc.jelly.R
import app.epyc.jelly.data.str
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.epyc.jelly.data.Jelly
import app.epyc.jelly.ui.components.PillButton
import app.epyc.jelly.ui.theme.Abyss
import app.epyc.jelly.ui.theme.LocalLayout
import app.epyc.jelly.ui.components.Stack
import app.epyc.jelly.ui.theme.T
import app.epyc.jelly.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun GlassTextField(
	value: String,
	onValueChange: (String) -> Unit,
	placeholder: String,
	modifier: Modifier = Modifier,
	password: Boolean = false,
	keyboardType: KeyboardType = KeyboardType.Text,
	imeAction: ImeAction = ImeAction.Next,
	onDone: () -> Unit = {},
) {
	val interaction = remember { MutableInteractionSource() }
	val focused by interaction.collectIsFocusedAsState()
	val border by animateColorAsState(if (focused) Abyss.Accent else Abyss.GlassBorder, tween(180), label = "fieldBorder")
	BasicTextField(
		value = value,
		onValueChange = onValueChange,
		singleLine = true,
		textStyle = Type.Body.copy(color = Abyss.Text, fontSize = 15.sp),
		cursorBrush = SolidColor(Abyss.Accent),
		visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
		keyboardOptions = KeyboardOptions(
			keyboardType = if (password) KeyboardType.Password else keyboardType,
			imeAction = imeAction,
			autoCorrectEnabled = false,
		),
		keyboardActions = KeyboardActions(onDone = { onDone() }, onGo = { onDone() }, onSearch = { onDone() }),
		interactionSource = interaction,
		modifier = modifier,
		decorationBox = { inner ->
			Box(
				contentAlignment = Alignment.CenterStart,
				modifier = Modifier
					.fillMaxWidth()
					.clip(Abyss.PillShape)
					.background(if (focused) Abyss.GlassStrong else Abyss.Glass)
					.border(if (focused) 2.dp else 1.dp, border, Abyss.PillShape)
					.padding(horizontal = 20.dp, vertical = 13.dp),
			) {
				if (value.isEmpty()) T(placeholder, color = Abyss.TextFaint, style = Type.Body.copy(fontSize = 15.sp))
				inner()
			}
		},
	)
}

/** Slow moving glow used behind screens without artwork. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier) {
	// Static on purpose: a full screen gradient that never stops moving is too costly on TV sticks
	val shift = 0.35f
	Box(
		modifier
			.fillMaxSize()
			.graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
			.background(Abyss.Background)
			.background(
				Brush.radialGradient(
					colors = listOf(Color(0xFF1D3440), Color.Transparent),
					center = androidx.compose.ui.geometry.Offset(300f + 900f * shift, 200f + 250f * shift),
					radius = 1100f,
				)
			)
			.background(
				Brush.radialGradient(
					colors = listOf(Color(0x66302A4D), Color.Transparent),
					center = androidx.compose.ui.geometry.Offset(1700f - 700f * shift, 900f - 200f * shift),
					radius = 1000f,
				)
			)
	)
}

@Composable
fun LoginScreen() {
	val scope = rememberCoroutineScope()
	var serverUrl by rememberSaveable { mutableStateOf(Jelly.lastServerUrl) }
	var serverName by rememberSaveable { mutableStateOf<String?>(null) }
	var username by rememberSaveable { mutableStateOf("") }
	var password by remember { mutableStateOf("") }
	var busy by remember { mutableStateOf(false) }
	var error by remember { mutableStateOf<String?>(null) }
	var quickCode by remember { mutableStateOf<String?>(null) }

	fun connect() {
		if (busy) return
		busy = true
		error = null
		scope.launch {
			val url = Jelly.normalizeUrl(serverUrl)
			runCatching { Jelly.probeServer(url) }
				.onSuccess {
					serverUrl = url
					serverName = it
				}
				.onFailure {
					android.util.Log.w("EpycJelly", "Server probe failed", it)
					error = str(R.string.no_jellyfin_server_found_at_this_address)
				}
			busy = false
		}
	}

	fun login() {
		if (busy) return
		busy = true
		error = null
		scope.launch {
			runCatching { Jelly.login(serverUrl, serverName.orEmpty(), username.trim(), password) }
				.onFailure {
					android.util.Log.w("EpycJelly", "Login failed", it)
					error = str(R.string.sign_in_refused_check_the_username_and_the_p)
				}
			busy = false
		}
	}

	// Quick Connect: show a code and wait for it to be approved from another device
	val connectedTo = serverName
	LaunchedEffect(connectedTo) {
		quickCode = null
		if (connectedTo == null) return@LaunchedEffect
		val (secret, code) = runCatching { Jelly.quickConnectStart(serverUrl) }.getOrNull() ?: return@LaunchedEffect
		quickCode = code
		while (true) {
			delay(3000)
			val done = runCatching { Jelly.quickConnectPoll(serverUrl, connectedTo, secret) }.getOrDefault(false)
			if (done) break
		}
	}

	Box(Modifier.fillMaxSize()) {
		AuroraBackground()
		Box(
			contentAlignment = Alignment.Center,
			modifier = Modifier
				.fillMaxSize()
				.windowInsetsPadding(WindowInsets.safeDrawing)
				.imePadding()
				.verticalScroll(rememberScrollState())
				.padding(24.dp),
		) {
			AnimatedContent(
				targetState = serverName != null,
				transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) },
				label = "loginStep",
			) { hasServer ->
				val compact = LocalLayout.current.compact
				Stack(vertical = compact, spacing = if (compact) 16.dp else 24.dp) {
					Column(
						verticalArrangement = Arrangement.spacedBy(14.dp),
						modifier = Modifier.widthIn(max = 430.dp).fillMaxWidth().glassPanel().padding(if (compact) 20.dp else 32.dp),
					) {
						app.epyc.jelly.ui.components.JellyBrand(Modifier.padding(bottom = 4.dp), logoSize = if (compact) 84.dp else 124.dp, fontSize = if (compact) 28.sp else 40.sp)
						if (!hasServer) {
							T(str(R.string.address_of_your_jellyfin_server), color = Abyss.TextDim)
							GlassTextField(
								value = serverUrl,
								onValueChange = { serverUrl = it },
								placeholder = str(R.string.server_address_example),
								keyboardType = KeyboardType.Uri,
								imeAction = ImeAction.Go,
								onDone = ::connect,
							)
							PillButton(if (busy) str(R.string.connecting) else str(R.string.continue_text), onClick = ::connect, autoFocus = true, prominent = true)
						} else {
							T(str(R.string.connected_to, serverName.orEmpty()), color = Abyss.TextDim)
							GlassTextField(username, { username = it }, str(R.string.username))
							GlassTextField(password, { password = it }, str(R.string.password), password = true, imeAction = ImeAction.Go, onDone = ::login)
							Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
								PillButton(if (busy) str(R.string.connecting) else str(R.string.sign_in), onClick = ::login, prominent = true, autoFocus = true)
								PillButton(str(R.string.change_server), onClick = {
									serverName = null
									error = null
								})
							}
						}
						error?.let { T(it, color = Abyss.Heart, style = Type.Label) }
					}

					if (hasServer && quickCode != null) {
						Column(
							verticalArrangement = Arrangement.spacedBy(10.dp),
							horizontalAlignment = Alignment.CenterHorizontally,
							modifier = Modifier.widthIn(max = 300.dp).glassPanel().padding(28.dp),
						) {
							T(str(R.string.quick_connect), style = Type.Section)
							T(
								quickCode.orEmpty(),
								style = Type.Display.copy(letterSpacing = 0.18.em),
							)
							T(
								str(R.string.on_your_phone_or_computer_jellyfin_profile_q),
								color = Abyss.TextDim,
								style = Type.Label,
								align = androidx.compose.ui.text.style.TextAlign.Center,
							)
						}
					}
				}
			}
		}
	}
}


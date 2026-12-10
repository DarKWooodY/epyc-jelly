package app.epyc.jelly.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.epyc.jelly.BuildConfig
import app.epyc.jelly.R
import app.epyc.jelly.data.str
import app.epyc.jelly.ui.components.Focusable
import app.epyc.jelly.ui.theme.Abyss
import app.epyc.jelly.ui.theme.Edge
import app.epyc.jelly.ui.theme.LocalLayout
import app.epyc.jelly.ui.theme.T
import app.epyc.jelly.ui.theme.Type

private const val SOURCE_URL = "https://github.com/dodoepycapps/epyc-jelly"
private const val WEBSITE_URL = "https://epycjelly.com"

/** The free software the app is built with, and the licence each part comes under. */
private val components = listOf(
	"Jellyfin SDK for Kotlin" to "LGPL-3.0",
	"Jellyfin for Android TV (device profile code)" to "GPL-2.0",
	"Jellyfin AndroidX Media3 FFmpeg decoder, FFmpeg" to "GPL-3.0, LGPL-2.1+",
	"AndroidX: Core, Activity, Lifecycle, Compose, Media3, MediaRouter, TV Provider, WorkManager" to "Apache-2.0",
	"Kotlin, kotlinx.coroutines, kotlinx.serialization" to "Apache-2.0",
	"Coil" to "Apache-2.0",
	"OkHttp, Okio" to "Apache-2.0",
	"libass, ass-media" to "ISC, MIT",
	"Timber, SLF4J" to "Apache-2.0, MIT",
	"Material Icons" to "Apache-2.0",
	"Google Sans Flex (font)" to "SIL Open Font License 1.1",
	"Google Cast SDK, Google Play services" to "Android Software Development Kit License",
)

/** Who makes the app, under which licence, what it does with personal data, and what it is built with. */
@Composable
fun AboutScreen() {
	val context = LocalContext.current
	val compact = LocalLayout.current.compact
	// A phone opens the page in its browser; a TV has none, the address is written out instead
	fun open(url: String) {
		runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
	}

	val blocks = listOf(
		Triple("EPYC Jelly " + BuildConfig.VERSION_NAME, str(R.string.about_maker) + "\n" + WEBSITE_URL, WEBSITE_URL),
		Triple(str(R.string.about_independent_title), str(R.string.about_independent), null),
		Triple(str(R.string.about_licence_title), str(R.string.about_licence) + "\n" + SOURCE_URL, SOURCE_URL),
		Triple(str(R.string.about_privacy_title), str(R.string.about_privacy) + "\n" + str(R.string.privacy_url), str(R.string.privacy_url)),
		Triple(str(R.string.about_content_title), str(R.string.about_content), null),
		Triple(str(R.string.about_components_title), components.joinToString("\n") { (name, licence) -> "$name — $licence" }, null),
		Triple(str(R.string.about_warranty_title), str(R.string.about_warranty), null),
	)

	// The page is one long text: the remote scrolls it with up and down, a finger drags it
	val scroll = rememberScrollState()
	val scope = rememberCoroutineScope()
	val focus = remember { FocusRequester() }
	// The screen slides in: the focus is asked for again once it has settled
	LaunchedEffect(Unit) {
		repeat(4) {
			runCatching { focus.requestFocus() }
			kotlinx.coroutines.delay(250)
		}
	}

	Box(Modifier.fillMaxSize()) {
		AuroraBackground()
		Column(
			verticalArrangement = Arrangement.spacedBy(6.dp),
			horizontalAlignment = Alignment.CenterHorizontally,
			modifier = Modifier
				.fillMaxSize()
				.windowInsetsPadding(WindowInsets.safeDrawing)
				.focusRequester(focus)
				.onPreviewKeyEvent { event ->
					if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
					when (event.key) {
						Key.DirectionDown -> { scope.launch { scroll.animateScrollBy(420f) }; true }
						Key.DirectionUp -> { scope.launch { scroll.animateScrollBy(-420f) }; true }
						else -> false
					}
				}
				.focusable()
				.verticalScroll(scroll)
				.padding(horizontal = Edge, vertical = if (compact) 16.dp else 36.dp),
		) {
			T(str(R.string.about_title), style = if (compact) Type.Title else Type.Display, modifier = Modifier.widthIn(max = 900.dp).fillMaxWidth().padding(start = 16.dp, bottom = 10.dp))
			blocks.forEach { (title, text, link) ->
				Column(
					verticalArrangement = Arrangement.spacedBy(4.dp),
					modifier = Modifier
						.widthIn(max = 900.dp)
						.fillMaxWidth()
						// On a touch screen a tap on a block with an address opens it
						.then(if (link != null) Modifier.pointerInput(link) { detectTapGestures { open(link) } } else Modifier)
						.padding(horizontal = 16.dp, vertical = 12.dp),
				) {
					T(title, style = Type.Section)
					T(text, color = Abyss.TextDim)
				}
			}
		}
	}
}

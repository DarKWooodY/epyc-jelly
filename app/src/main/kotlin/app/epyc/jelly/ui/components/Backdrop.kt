package app.epyc.jelly.ui.components

import android.content.Context
import android.view.SurfaceView
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.unit.dp
import androidx.annotation.OptIn
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.epyc.jelly.data.Img
import app.epyc.jelly.data.Jelly
import app.epyc.jelly.data.AmbientMode
import app.epyc.jelly.data.Repo
import app.epyc.jelly.data.Settings
import app.epyc.jelly.ui.theme.Abyss
import kotlinx.coroutines.delay
import org.jellyfin.sdk.api.client.extensions.audioApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.model.api.BaseItemDto
import java.util.UUID

/**
 * Plays the "ambient" media of the highlighted title behind the interface: a theme video or local
 * trailer when the server has one, otherwise its theme music.
 */
@OptIn(UnstableApi::class)
class Ambient(context: Context) {
	private data class Source(val url: String, val video: Boolean)

	private val appContext = context.applicationContext
	private var player: ExoPlayer? = null

	var videoVisible by mutableStateOf(false)
		private set
	var videoAspect by mutableFloatStateOf(16f / 9f)
		private set

	private fun obtainPlayer(): ExoPlayer = player ?: run {
		val http = DefaultHttpDataSource.Factory()
			.setAllowCrossProtocolRedirects(true)
			.setDefaultRequestProperties(mapOf("Authorization" to Jelly.authorizationHeader()))
		ExoPlayer.Builder(appContext)
			.setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(appContext, http)))
			.build()
			.also { created ->
				created.addListener(object : Player.Listener {
					override fun onRenderedFirstFrame() {
						videoVisible = true
					}

					override fun onVideoSizeChanged(videoSize: VideoSize) {
						if (videoSize.width > 0 && videoSize.height > 0) {
							videoAspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
						}
					}

					override fun onPlaybackStateChanged(playbackState: Int) {
						if (playbackState == Player.STATE_ENDED) videoVisible = false
					}

					override fun onPlayerError(error: PlaybackException) {
						videoVisible = false
					}
				})
				player = created
			}
	}

	/** True while a video source is loaded: the screen only creates the video surface then. */
	var videoActive by mutableStateOf(false)
		private set

	fun attach(view: SurfaceView) {
		obtainPlayer().setVideoSurfaceView(view)
	}

	private suspend fun findSource(ownerId: UUID, allowVideo: Boolean): Source? {
		val api = Jelly.api
		val themes = runCatching {
			api.libraryApi.getThemeMedia(itemId = ownerId, inheritFromParent = true).content
		}.getOrNull()

		if (allowVideo) themes?.themeVideosResult?.items?.firstOrNull()?.let {
			return Source(api.videosApi.getVideoStreamUrl(itemId = it.id, static = true), video = true)
		}
		if (allowVideo) Repo.localTrailers(ownerId).firstOrNull()?.let {
			return Source(api.videosApi.getVideoStreamUrl(itemId = it.id, static = true), video = true)
		}
		themes?.themeSongsResult?.items?.firstOrNull()?.let {
			return Source(api.audioApi.getAudioStreamUrl(itemId = it.id, static = true), video = false)
		}
		return null
	}

	/** Suspends while the ambient media fades in. Cancel the caller to abort. */
	suspend fun play(item: BaseItemDto, allowVideo: Boolean = true) {
		val source = findSource(item.seriesId ?: item.id, allowVideo) ?: return
		val exo = obtainPlayer()
		exo.volume = 0f
		exo.repeatMode = Player.REPEAT_MODE_OFF
		videoActive = source.video
		exo.setMediaItem(MediaItem.fromUri(source.url))
		exo.prepare()
		exo.playWhenReady = true

		val target = if (source.video) 0.55f else 0.4f
		val steps = 30
		for (step in 1..steps) {
			exo.volume = target * step / steps
			delay(60)
		}
	}

	fun stop() {
		videoVisible = false
		videoActive = false
		player?.let {
			it.clearVideoSurface()
			it.volume = 0f
			it.stop()
			it.clearMediaItems()
		}
	}

	fun release() {
		videoVisible = false
		videoActive = false
		player?.release()
		player = null
	}
}

/**
 * Full screen artwork of the highlighted title. Cross fades between titles, drifts slowly (Ken Burns)
 * and, after a moment of attention, lets the ambient media take over.
 */
@Composable
fun DynamicBackdrop(
	item: BaseItemDto?,
	modifier: Modifier = Modifier,
	imageUrl: String? = item?.let { Img.backdrop(it) },
	ambient: Boolean = true,
	dim: Float = 0f,
) {
	val context = LocalContext.current
	val controller = remember { Ambient(context) }
	DisposableEffect(Unit) { onDispose { controller.release() } }
	LifecycleEventEffect(Lifecycle.Event.ON_STOP) { controller.stop() }

	// Episodes of the same show share their ambient media: moving between them must not restart it
	val ownerId = item?.let { it.seriesId ?: it.id }
	val mode = Settings.ambient
	LaunchedEffect(ownerId, ambient, mode) {
		controller.stop()
		// No preview sound over the viewer's own music
		if (item != null && ambient && mode != AmbientMode.OFF && !app.epyc.jelly.data.Music.playing) {
			delay(2800)
			controller.play(item, allowVideo = mode == AmbientMode.VIDEO)
		}
	}

	// The artwork sits above the video surface and fades away once the video shows its first frame.
	// Nothing here animates forever: on TV sticks a permanently moving full screen layer costs the
	// whole frame budget, while a still picture costs nothing.
	val imageAlpha by animateFloatAsState(if (controller.videoVisible) 0f else 1f, tween(900), label = "artworkAlpha")

	// The artwork follows the focus only once it rests: flicking through a row stays at full frame rate
	// and the (costly, full screen) cross fade runs a single time.
	var shownUrl by remember { mutableStateOf(imageUrl) }
	LaunchedEffect(imageUrl) {
		if (shownUrl != null) delay(260)
		shownUrl = imageUrl
	}

	BoxWithConstraints(modifier.fillMaxSize().background(Abyss.Background)) {
		// Ambient video on its own hardware surface, sized to cover the screen whatever its ratio.
		// The surface is composed by the system: playing it does not redraw the interface.
		if (controller.videoActive) {
			val aspect = controller.videoAspect.coerceIn(0.5f, 3f)
			val width = maxOf(maxWidth, maxHeight * aspect)
			AndroidView(
				factory = { SurfaceView(it).also(controller::attach) },
				modifier = Modifier.align(Alignment.Center).requiredSize(width, width / aspect),
			)
		}

		// Artwork and scrims are flattened into one cached texture: while they do not change, every frame
		// of a focus animation costs a single blit instead of an image and two full screen gradients.
		// (Not while the video plays: its surface has to show through.)
		Box(
			Modifier.fillMaxSize().graphicsLayer {
				compositingStrategy = if (controller.videoActive) CompositingStrategy.Auto else CompositingStrategy.Offscreen
			}
		) {
		Box(
			Modifier.fillMaxSize().graphicsLayer {
				alpha = imageAlpha
				compositingStrategy = CompositingStrategy.ModulateAlpha
			}
		) {
			Crossfade(targetState = shownUrl, animationSpec = tween(380), label = "backdrop") { url ->
				if (url != null) {
					NetImage(url = url, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
				} else {
					Box(Modifier.fillMaxSize())
				}
			}
		}

		// Scrims never change: they live in their own cached texture, so a cross fade of the artwork
		// does not have to recompute two full screen gradients on every frame.
		Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
		// Scrims: keep text readable on the left and melt the picture into the abyss at the bottom
		Box(
			Modifier.fillMaxSize().background(
				Brush.horizontalGradient(
					0f to Abyss.Background.copy(alpha = 0.92f),
					0.38f to Abyss.Background.copy(alpha = 0.55f),
					0.72f to Color.Transparent,
				)
			)
		)
		Box(
			Modifier.fillMaxSize().background(
				Brush.verticalGradient(
					0f to Abyss.Background.copy(alpha = 0.55f),
					0.18f to Color.Transparent,
					0.42f to Color.Transparent,
					0.82f to Abyss.Background.copy(alpha = 0.94f),
					1f to Abyss.Background,
				)
			)
		)
		if (dim > 0f) Box(Modifier.fillMaxSize().background(Abyss.Background.copy(alpha = dim)))
		}
		}
	}
}

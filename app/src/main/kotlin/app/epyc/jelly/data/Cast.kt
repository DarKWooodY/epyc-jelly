package app.epyc.jelly.data

import app.epyc.jelly.R
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import app.epyc.jelly.playback.profile.createEpycDeviceProfile
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.SessionProvider
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.images.WebImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import org.jellyfin.sdk.model.api.PlaybackOrder
import org.jellyfin.sdk.model.api.PlaybackProgressInfo
import org.jellyfin.sdk.model.api.PlaybackStartInfo
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import org.jellyfin.sdk.model.api.RepeatMode

/** Tells the Cast library which receiver to use: Google's standard media receiver, which plays a plain stream. */
class CastOptionsProvider : OptionsProvider {
	override fun getCastOptions(context: Context): CastOptions =
		CastOptions.Builder()
			.setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
			.build()

	override fun getAdditionalSessionProviders(context: Context): MutableList<SessionProvider>? = null
}

/**
 * Sends a title to a Chromecast or a TV with Google Cast built in.
 *
 * The TV fetches the video straight from the Jellyfin server, converted to a format every Cast
 * device plays (H.264 / AAC over HLS, subtitles burnt into the picture). This device becomes the
 * remote, and keeps telling the server where playback is so "continue watching" stays right.
 */
object Cast {
	class Device(val id: String, val name: String, internal val route: MediaRouter.RouteInfo)

	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
	private var castContext: CastContext? = null
	private var router: MediaRouter? = null
	private var session: CastSession? = null
	private var progressJob: Job? = null
	private var playSessionId: String? = null
	private var mediaSourceId: String? = null

	/** Test hook: shows the Cast button on a device where it would normally be hidden. */
	var forced by mutableStateOf(false)

	/** Cast devices found on the network while the picker is open. */
	var devices by mutableStateOf<List<Device>>(emptyList())
		private set

	/** Name of the device this one is connected to, null when not casting. */
	var connectedTo by mutableStateOf<String?>(null)
		private set

	/** The title playing on the Cast device, if any. */
	var nowPlaying by mutableStateOf<BaseItemDto?>(null)
		private set
	var positionMs by mutableStateOf(0L)
		private set
	var durationMs by mutableStateOf(0L)
		private set
	var playing by mutableStateOf(false)
		private set
	var loading by mutableStateOf(false)
		private set
	var error by mutableStateOf<String?>(null)

	val connected get() = connectedTo != null

	/** Casting is offered on phones and tablets that have Google Play services; a TV is a target, not a remote. */
	fun offered(context: Context): Boolean {
		if (forced) return true
		if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) && !DeepLink.asPhone) return false
		return runCatching {
			GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
		}.getOrDefault(false)
	}

	private val selector by lazy {
		MediaRouteSelector.Builder()
			.addControlCategory(CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID))
			.build()
	}

	private val routerCallback = object : MediaRouter.Callback() {
		override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshDevices()
		override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshDevices()
		override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshDevices()
	}

	private val sessionListener = object : SessionManagerListener<CastSession> {
		override fun onSessionStarted(started: CastSession, sessionId: String) = attach(started)
		override fun onSessionResumed(resumed: CastSession, wasSuspended: Boolean) = attach(resumed)
		override fun onSessionEnded(ended: CastSession, error: Int) = detach()
		override fun onSessionSuspended(suspended: CastSession, reason: Int) = Unit
		override fun onSessionStarting(starting: CastSession) = Unit
		override fun onSessionStartFailed(failed: CastSession, error: Int) {
			this@Cast.error = str(R.string.could_not_connect_to_the_device)
			detach()
		}
		override fun onSessionEnding(ending: CastSession) = Unit
		override fun onSessionResuming(resuming: CastSession, sessionId: String) = Unit
		override fun onSessionResumeFailed(failed: CastSession, error: Int) = detach()
	}

	/** Starts the Cast library. Done the first time the viewer opens the picker, never at launch. */
	private fun ensure(context: Context): Boolean {
		if (castContext != null) return true
		return runCatching {
			val created = CastContext.getSharedInstance(context.applicationContext)
			created.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
			castContext = created
			router = MediaRouter.getInstance(context.applicationContext)
			created.sessionManager.currentCastSession?.let(::attach)
		}.onFailure { android.util.Log.w("EpycJelly", "Cast is not available", it) }.isSuccess
	}

	/** Looks for Cast devices while the picker is open. Returns false when Cast cannot be used here. */
	fun startDiscovery(context: Context): Boolean {
		if (!ensure(context)) return false
		runCatching { router?.addCallback(selector, routerCallback, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY) }
		refreshDevices()
		return true
	}

	fun stopDiscovery() {
		runCatching { router?.removeCallback(routerCallback) }
	}

	private fun refreshDevices() {
		devices = router?.routes.orEmpty()
			.filter { it.matchesSelector(selector) && !it.isDefault && it.isEnabled }
			// Films go to screens: a speaker, or a group of speakers, has no picture to show them on
			.filter { route ->
				val target = runCatching { com.google.android.gms.cast.CastDevice.getFromBundle(route.extras) }.getOrNull()
				target == null || target.hasCapability(com.google.android.gms.cast.CastDevice.CAPABILITY_VIDEO_OUT)
			}
			.map { Device(it.id, it.name, it) }
	}

	fun connect(device: Device) {
		error = null
		runCatching { router?.selectRoute(device.route) }
	}

	fun disconnect() {
		stop()
		runCatching { castContext?.sessionManager?.endCurrentSession(true) }
	}

	private fun attach(started: CastSession) {
		session = started
		connectedTo = started.castDevice?.friendlyName ?: str(R.string.cast_device)
	}

	private fun detach() {
		reportStop()
		session = null
		connectedTo = null
		nowPlaying = null
		playing = false
		loading = false
	}

	private val client get() = session?.remoteMediaClient

	/** Sends [item] to the connected device, from where the viewer left it unless [fromStart]. */
	fun play(context: Context, item: BaseItemDto, fromStart: Boolean) {
		val api = Jelly.api
		reportStop()
		loading = true
		error = null
		nowPlaying = item
		scope.launch {
			runCatching {
				val full = Repo.item(item.id)
				nowPlaying = full
				// A bitrate every Cast device decodes comfortably, whatever the TV
				val bitrate = minOf(Settings.maxBitrateKbps, 8_000) * 1000
				suspend fun ask(audio: Int?, subtitle: Int?) = api.mediaInfoApi.getPostedPlaybackInfo(
					itemId = full.id,
					data = PlaybackInfoDto(
						userId = Jelly.session.value?.userId,
						deviceProfile = createEpycDeviceProfile(context.applicationContext, maxBitrate = bitrate),
						maxStreamingBitrate = bitrate,
						audioStreamIndex = audio,
						subtitleStreamIndex = subtitle,
						enableDirectPlay = false,
						enableDirectStream = false,
						enableTranscoding = true,
						allowVideoStreamCopy = false,
						allowAudioStreamCopy = false,
					),
				).content
				var info = ask(null, null)
				var media = info.mediaSources.firstOrNull() ?: error(str(R.string.no_source_for_this_title))
				val streams = media.mediaStreams.orEmpty()
				val audio = Settings.preferredAudio(streams.filter { it.type == MediaStreamType.AUDIO })
				val subtitle = Settings.preferredSubtitle(streams.filter { it.type == MediaStreamType.SUBTITLE })?.takeIf { it >= 0 }
				if (audio != null || subtitle != null) {
					info = ask(audio, subtitle)
					media = info.mediaSources.firstOrNull() ?: media
				}
				var path = media.transcodingUrl ?: error(str(R.string.the_server_offers_no_stream_to_cast))
				// What every Cast device plays; subtitles are drawn into the picture by the server
				val target = session?.castDevice
				val model = target?.modelName.orEmpty()
				android.util.Log.i("EpycJelly", "cast target model=$model video=${target?.hasCapability(com.google.android.gms.cast.CastDevice.CAPABILITY_VIDEO_OUT)} audio=${target?.hasCapability(com.google.android.gms.cast.CastDevice.CAPABILITY_AUDIO_OUT)}")
				// The small Nest screens only decode up to 720p
				if (model.contains("Nest Hub", ignoreCase = true) || model.contains("Home Hub", ignoreCase = true)) {
					path = path.setQuery("MaxWidth", "1280").setQuery("MaxHeight", "720").setQuery("h264-level", "41")
				}
				path = path.setQuery("EnableSubtitlesInManifest", "false")
				path = path.setQuery("VideoCodec", "h264").setQuery("AudioCodec", "aac").setQuery("TranscodingMaxAudioChannels", "2")
					// Plain stereo AAC: multichannel AAC is not played by every Cast device
					.setQuery("MaxAudioChannels", "2").setQuery("AudioChannels", "2").setQuery("AudioBitrate", "192000").setQuery("aac-audiochannels", "2")
					.setQuery("SegmentContainer", "ts").setQuery("BreakOnNonKeyFrames", "false")
				// The TV fetches the stream by itself: the address must carry the access key
				if (!Regex("[?&](api_key|ApiKey)=", RegexOption.IGNORE_CASE).containsMatchIn(path)) {
					api.accessToken?.let { path = path.setQuery("api_key", it) }
				}
				if (subtitle != null) path = path.setQuery("SubtitleMethod", "Encode")
				val url = api.createUrl(path, ignorePathParameters = true)
				android.util.Log.i("EpycJelly", "casting " + url.replace(Regex("(api_key|ApiKey)=[^&]*", RegexOption.IGNORE_CASE), "$1=…"))
				if (forced) probe(url)

				val startMs = if (fromStart) 0L else (full.userData?.playbackPositionTicks ?: 0L).ticksToMs
				val duration = (full.runTimeTicks ?: 0L).ticksToMs
				val metadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
					putString(MediaMetadata.KEY_TITLE, full.displayTitle())
					full.displaySubtitle()?.let { putString(MediaMetadata.KEY_SUBTITLE, it) }
					(Img.landscape(full, 960) ?: Img.poster(full, 720))?.let { addImage(WebImage(Uri.parse(it))) }
				}
				val mediaInfo = MediaInfo.Builder(url)
					.setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
					.setContentType("application/x-mpegURL")
					.setMetadata(metadata)
					.setStreamDuration(duration)
					.build()
				val remote = client ?: error(str(R.string.the_device_is_no_longer_connected))
				remote.load(MediaLoadRequestData.Builder().setMediaInfo(mediaInfo).setAutoplay(true).setCurrentTime(startMs).build()).setResultCallback { result ->
					val failure = result.mediaError
					android.util.Log.i("EpycJelly", "cast load result: status=${result.status.statusCode} ${result.status.statusMessage} type=${failure?.type} detail=${failure?.detailedErrorCode} reason=${failure?.reason}")
				}

				playSessionId = info.playSessionId
				mediaSourceId = media.id
				positionMs = startMs
				durationMs = duration
				runCatching {
					api.playStateApi.reportPlaybackStart(
						PlaybackStartInfo(
							itemId = full.id,
							mediaSourceId = media.id,
							playSessionId = info.playSessionId,
							positionTicks = startMs.msToTicks,
							canSeek = true,
							isPaused = false,
							isMuted = false,
							playMethod = PlayMethod.TRANSCODE,
							repeatMode = RepeatMode.REPEAT_NONE,
							playbackOrder = PlaybackOrder.DEFAULT,
						)
					)
				}
				watch()
			}.onFailure {
				android.util.Log.w("EpycJelly", "cast failed", it)
				error = it.message ?: str(R.string.casting_failed)
				nowPlaying = null
			}
			loading = false
		}
	}

	/**
	 * Test tool: fetches the stream the way a Cast device does (no sign-in header, from a web page
	 * of Google) and logs what the server answers at each step: playlist, variant, first segment.
	 */
	private suspend fun probe(url: String) = kotlinx.coroutines.withContext(Dispatchers.IO) {
		fun mask(text: String) = text.replace(Regex("(api_key|ApiKey)=[^&\\s]*", RegexOption.IGNORE_CASE), "$1=…")
		fun fetch(step: String, address: String): String? = runCatching {
			val connection = java.net.URL(address).openConnection() as java.net.HttpURLConnection
			connection.setRequestProperty("Origin", "https://www.gstatic.com")
			connection.connectTimeout = 15_000
			connection.readTimeout = 60_000
			val code = connection.responseCode
			val bytes = (if (code in 200..299) connection.inputStream else connection.errorStream)?.use { it.readNBytesCompat(200_000) } ?: ByteArray(0)
			android.util.Log.i(
				"EpycCast",
				"$step -> HTTP $code, type=${connection.contentType}, cors=${connection.getHeaderField("Access-Control-Allow-Origin")}, ${bytes.size} bytes  ${mask(address).take(160)}",
			)
			connection.disconnect()
			if (code in 200..299) String(bytes, Charsets.ISO_8859_1) else {
				android.util.Log.i("EpycCast", "$step body: " + String(bytes, Charsets.UTF_8).take(300))
				null
			}
		}.onFailure { android.util.Log.w("EpycCast", "$step failed: $it") }.getOrNull()

		fun resolve(base: String, line: String) = java.net.URL(java.net.URL(base), line).toString()
		val master = fetch("master", url) ?: return@withContext
		android.util.Log.i("EpycCast", "master text: " + mask(master.lines().filter { it.isNotBlank() }.take(8).joinToString(" | ")))
		val variantLine = master.lines().firstOrNull { it.isNotBlank() && !it.startsWith("#") } ?: return@withContext
		val variantUrl = resolve(url, variantLine.trim())
		val variant = fetch("variant", variantUrl) ?: return@withContext
		android.util.Log.i("EpycCast", "variant text: " + mask(variant.lines().filter { it.isNotBlank() }.take(9).joinToString(" | ")))
		val segmentLine = variant.lines().firstOrNull { it.isNotBlank() && !it.startsWith("#") } ?: return@withContext
		fetch("segment", resolve(variantUrl, segmentLine.trim()))
	}

	private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
		val out = java.io.ByteArrayOutputStream()
		val buffer = ByteArray(16_384)
		while (out.size() < limit) {
			val read = read(buffer)
			if (read < 0) break
			out.write(buffer, 0, read)
		}
		return out.toByteArray()
	}

	private fun String.setQuery(name: String, value: String): String {
		val pattern = Regex("([?&])$name=[^&]*", RegexOption.IGNORE_CASE)
		return if (pattern.containsMatchIn(this)) replace(pattern) { "${it.groupValues[1]}$name=$value" }
		else this + (if (contains('?')) "&" else "?") + "$name=$value"
	}

	/** Follows what the Cast device does, and keeps the server informed. */
	private fun watch() {
		progressJob?.cancel()
		progressJob = scope.launch {
			var ticks = 0
			var started = false
			while (isActive) {
				delay(1000)
				val remote = client ?: break
				val state = remote.playerState
				playing = state == MediaStatus.PLAYER_STATE_PLAYING || state == MediaStatus.PLAYER_STATE_BUFFERING
				if (state != MediaStatus.PLAYER_STATE_IDLE) {
					started = true
					positionMs = remote.approximateStreamPosition
					remote.streamDuration.takeIf { it > 0 }?.let { durationMs = it }
				} else if (remote.idleReason == MediaStatus.IDLE_REASON_ERROR) {
					error = str(R.string.the_tv_could_not_play_this_stream)
					android.util.Log.w("EpycJelly", "the Cast device reported a playback error")
					break
				} else if (started) {
					// The title is over, or was stopped from the TV
					if (remote.idleReason == MediaStatus.IDLE_REASON_FINISHED) positionMs = durationMs
					break
				} else if (ticks > 45) {
					error = str(R.string.the_tv_never_started_playing)
					break
				}
				if (++ticks % 10 == 0) reportProgress()
			}
			reportStop()
			nowPlaying = null
			playing = false
		}
	}

	private fun reportProgress() {
		val item = nowPlaying ?: return
		val info = PlaybackProgressInfo(
			itemId = item.id,
			mediaSourceId = mediaSourceId,
			playSessionId = playSessionId,
			positionTicks = positionMs.msToTicks,
			canSeek = true,
			isPaused = !playing,
			isMuted = false,
			playMethod = PlayMethod.TRANSCODE,
			repeatMode = RepeatMode.REPEAT_NONE,
			playbackOrder = PlaybackOrder.DEFAULT,
		)
		scope.launch { runCatching { Jelly.api.playStateApi.reportPlaybackProgress(info) } }
	}

	private fun reportStop() {
		val item = nowPlaying ?: return
		val session = playSessionId ?: return
		playSessionId = null
		val info = PlaybackStopInfo(itemId = item.id, mediaSourceId = mediaSourceId, playSessionId = session, positionTicks = positionMs.msToTicks, failed = false)
		scope.launch { runCatching { Jelly.api.playStateApi.reportPlaybackStopped(info) } }
	}

	fun togglePlay() {
		val remote = client ?: return
		if (remote.isPlaying) remote.pause() else remote.play()
	}

	fun seekBy(deltaMs: Long) = seekTo(positionMs + deltaMs)

	fun seekTo(targetMs: Long) {
		val bounded = targetMs.coerceIn(0L, if (durationMs > 0) durationMs else Long.MAX_VALUE)
		positionMs = bounded
		runCatching { client?.seek(MediaSeekOptions.Builder().setPosition(bounded).build()) }
	}

	/** Stops the title on the TV but stays connected to it. */
	fun stop() {
		progressJob?.cancel()
		reportStop()
		runCatching { client?.stop() }
		nowPlaying = null
		playing = false
	}
}

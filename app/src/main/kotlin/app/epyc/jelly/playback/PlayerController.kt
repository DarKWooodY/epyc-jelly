package app.epyc.jelly.playback

import app.epyc.jelly.R
import app.epyc.jelly.data.str
import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import app.epyc.jelly.data.Jelly
import app.epyc.jelly.data.Repo
import app.epyc.jelly.data.Settings
import app.epyc.jelly.data.SyncPlay
import app.epyc.jelly.data.SyncTarget
import app.epyc.jelly.data.TranscodeInfo
import app.epyc.jelly.data.parseTranscodeInfo
import app.epyc.jelly.data.msToTicks
import app.epyc.jelly.data.ticksToMs
import app.epyc.jelly.playback.profile.createEpycDeviceProfile
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.factory.AssRenderersFactory
import io.github.peerless2012.ass.media.kt.withAssMkvSupport
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory
import io.github.peerless2012.ass.media.type.AssRenderType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.mediaSegmentsApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.client.extensions.subtitleApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaSegmentDto
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import org.jellyfin.sdk.model.api.PlaybackOrder
import org.jellyfin.sdk.model.api.PlaybackProgressInfo
import org.jellyfin.sdk.model.api.PlaybackStartInfo
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import org.jellyfin.sdk.model.api.RepeatMode
import org.jellyfin.sdk.model.api.SubtitleDeliveryMethod
import java.util.UUID

/**
 * Plays one Jellyfin item with ExoPlayer: negotiates direct play or transcoding with the server,
 * handles audio / subtitle selection and reports progress so "continue watching" stays accurate.
 */
@OptIn(UnstableApi::class)
class PlayerController(context: Context, private val scope: CoroutineScope) : SyncTarget {
	private val appContext = context.applicationContext
	private val api get() = Jelly.api

	// Styled (ASS) subtitles keep their look through libass. When the viewer asked for a background
	// behind subtitles, legibility wins: they are rendered as plain text like every other format.
	val assHandler: AssHandler? =
		if (Settings.subtitleBackground == "outline") AssHandler(AssRenderType.OVERLAY_OPEN_GL) else null

	val exo: ExoPlayer = run {
		val http = DefaultHttpDataSource.Factory()
			.setAllowCrossProtocolRedirects(true)
			.setConnectTimeoutMs(15_000)
			.setReadTimeoutMs(45_000)
			.setDefaultRequestProperties(mapOf("Authorization" to Jelly.authorizationHeader()))
		// A downloaded title is read from the device, everything else from the server
		val dataSourceFactory = DefaultDataSource.Factory(appContext, app.epyc.jelly.data.Downloads.playbackDataSource(http))

		val extractors = DefaultExtractorsFactory().apply {
			setConstantBitrateSeekingEnabled(true)
		}
		val mediaSourceFactory = if (assHandler != null) {
			val assParserFactory = AssSubtitleParserFactory(assHandler)
			DefaultMediaSourceFactory(dataSourceFactory, extractors.withAssMkvSupport(assParserFactory, assHandler)).apply {
				setSubtitleParserFactory(assParserFactory)
			}
		} else {
			DefaultMediaSourceFactory(dataSourceFactory, extractors)
		}

		// Text is rendered against a shifted clock, which is what moves subtitles earlier or later
		val renderers = object : DefaultRenderersFactory(appContext) {
			override fun buildTextRenderers(
				context: Context,
				output: androidx.media3.exoplayer.text.TextOutput,
				outputLooper: android.os.Looper,
				extensionRendererMode: Int,
				out: ArrayList<androidx.media3.exoplayer.Renderer>,
			) {
				val built = ArrayList<androidx.media3.exoplayer.Renderer>()
				super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, built)
				built.forEach { renderer ->
					out += object : androidx.media3.exoplayer.ForwardingRenderer(renderer) {
						override fun render(positionUs: Long, elapsedRealtimeUs: Long) =
							super.render(positionUs - subtitleDelayUs, elapsedRealtimeUs)
					}
				}
			}
		}.apply {
			setEnableDecoderFallback(true)
			setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
		}

		ExoPlayer.Builder(appContext)
			.setRenderersFactory(if (assHandler != null) AssRenderersFactory(assHandler, renderers) else renderers)
			.setMediaSourceFactory(mediaSourceFactory)
			.setAudioAttributes(
				AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
				true,
			)
			.setSeekBackIncrementMs(10_000)
			.setSeekForwardIncrementMs(30_000)
			.build()
			.also { assHandler?.init(it) }
	}

	var item by mutableStateOf<BaseItemDto?>(null)
		private set
	var nextEpisode by mutableStateOf<BaseItemDto?>(null)
		private set
	var loading by mutableStateOf(true)
		private set
	var error by mutableStateOf<String?>(null)
		private set
	var playing by mutableStateOf(false)
		private set
	var buffering by mutableStateOf(false)
		private set
	var ended by mutableStateOf(false)
		private set
	var transcoding by mutableStateOf(false)
		private set

	/** The file being played, as described by the server. */
	var media by mutableStateOf<MediaSourceInfo?>(null)
		private set

	/** Why the server converts the title, null when the file is played as is. */
	var transcodeInfo by mutableStateOf<TranscodeInfo?>(null)
		private set

	/** Quality ceiling of this playback in kb/s: starts from the setting, the viewer can change it on the fly. */
	var qualityKbps by mutableStateOf(Settings.maxBitrateKbps)
		private set

	/** Frame rate of the video, used to match the refresh rate of the screen. */
	var frameRate by mutableStateOf<Float?>(null)
		private set
	var segments by mutableStateOf<List<MediaSegmentDto>>(emptyList())
		private set

	var audioStreams by mutableStateOf<List<MediaStream>>(emptyList())
		private set
	var subtitleStreams by mutableStateOf<List<MediaStream>>(emptyList())
		private set
	var audioIndex by mutableStateOf<Int?>(null)
		private set

	/** Jellyfin stream index of the active subtitles, null when off. */
	var subtitleIndex by mutableStateOf<Int?>(null)
		private set

	private var source: MediaSourceInfo? = null
	private var playSessionId: String? = null
	private var currentUrl: String? = null
	private var startReported = false

	/** Set once playing the file as is has failed: from then on the server converts it. */
	private var directFailed = false
	private var progressJob: Job? = null

	/** True when a SyncPlay group drives this playback: the controls then ask the group instead of acting. */
	var syncMode by mutableStateOf(false)
		private set
	private var syncJob: Job? = null
	private var syncQuietUntil = 0L
	override val syncItemId: UUID? get() = item?.id

	init {
		exo.addListener(object : Player.Listener {
			override fun onIsPlayingChanged(isPlaying: Boolean) {
				playing = isPlaying
				reportProgress()
			}

			override fun onPlaybackStateChanged(playbackState: Int) {
				buffering = playbackState == Player.STATE_BUFFERING
				if (playbackState == Player.STATE_READY) {
					loading = false
					if (!startReported) reportStart()
				}
				if (playbackState == Player.STATE_ENDED) ended = true
				// While catching up with the group, the short reload must not be announced as a new stall
				if (syncMode && System.currentTimeMillis() > syncQuietUntil) when (playbackState) {
					Player.STATE_BUFFERING -> SyncPlay.reportBuffering(exo.currentPosition, exo.playWhenReady)
					Player.STATE_READY -> SyncPlay.reportReady(exo.currentPosition, exo.playWhenReady)
					else -> Unit
				}
			}

			override fun onTracksChanged(tracks: Tracks) = applyTrackSelection()

			override fun onPlayerError(playbackError: PlaybackException) {
				// A file the device could not play as is gets one more try, converted by the server
				val target = item
				if (!live && !offline && !transcoding && !directFailed && target != null) {
					directFailed = true
					val position = exo.currentPosition
					loading = true
					currentUrl = null
					scope.launch {
						try {
							prepare(target, position, audioIndex, subtitleIndex ?: -1, keepDefaults = false)
						} catch (err: Exception) {
							loading = false
							error = str(R.string.playback_failed_code, playbackError.errorCodeName)
						}
					}
					return
				}
				loading = false
				error = if (live) str(R.string.this_channel_is_not_answering_right_now) else str(R.string.playback_failed_code, playbackError.errorCodeName)
			}
		})
	}

	/** True for a television channel: no beginning, no end, and a source that may simply not answer. */
	val live: Boolean get() = item?.type == BaseItemKind.TV_CHANNEL || item?.type == BaseItemKind.LIVE_TV_CHANNEL

	/** Called when a channel has shown nothing for too long: says so instead of loading for ever. */
	fun giveUpIfSilent() {
		if (live && error == null && (loading || exo.playbackState == Player.STATE_BUFFERING) && exo.currentPosition <= 0) {
			loading = false
			exo.stop()
			error = str(R.string.this_channel_is_not_answering_right_now)
		}
	}

	/** @param syncStartMs position imposed by a SyncPlay group; playback then waits for its signal. */
	fun start(itemId: UUID, fromStart: Boolean, syncStartMs: Long? = null) {
		syncMode = syncStartMs != null
		directFailed = false
		// A film starts: the music steps aside
		app.epyc.jelly.data.Music.pause()
		val downloaded = if (syncStartMs == null) app.epyc.jelly.data.Downloads.playable(itemId) else null
		if (downloaded != null) {
			startLocal(downloaded, fromStart)
			return
		}
		scope.launch {
			try {
				val loaded = Repo.item(itemId)
				item = loaded
				val startMs = syncStartMs ?: if (fromStart) 0L else loaded.userData?.playbackPositionTicks?.ticksToMs ?: 0L
				prepare(loaded, startMs, audio = null, subtitle = null, keepDefaults = true)
				// Only now can the group drive this player: an order applied earlier would be undone by the loading above
				if (syncMode) SyncPlay.attach(this@PlayerController)

				launch {
					segments = runCatching { api.mediaSegmentsApi.getItemSegments(itemId = loaded.id).content.items }
						.getOrDefault(emptyList())
				}
				launch { nextEpisode = findNextEpisode(loaded) }
			} catch (err: Exception) {
				loading = false
				error = if (live) str(R.string.this_channel_is_not_answering_right_now) else err.message ?: str(R.string.playback_failed)
			}
		}
	}

	// region Downloaded titles

	private var local: app.epyc.jelly.data.Downloads.Entry? = null

	/** Quality a downloaded title was fetched at, null when playing from the server. */
	val downloadQuality: String? get() = local?.meta?.quality
	val downloadConverted: Boolean get() = local?.meta?.converted == true

	/** True when the title plays from the device: no quality or version to choose. */
	var offline by mutableStateOf(false)
		private set

	private fun startLocal(entry: app.epyc.jelly.data.Downloads.Entry, fromStart: Boolean) {
		val meta = entry.meta
		local = entry
		offline = true
		item = meta.item
		source = meta.source
		media = meta.source
		transcoding = false
		transcodeInfo = null
		val streams = meta.source.mediaStreams.orEmpty()
		val audio = streams.filter { it.type == MediaStreamType.AUDIO }
		// A converted file carries the one audio track chosen when it was downloaded
		audioStreams = if (meta.converted) audio.filter { it.index == meta.audioIndex }.ifEmpty { audio.take(1) } else audio
		val saved = meta.subtitles.mapTo(HashSet()) { it.index }
		subtitleStreams = streams.filter { it.type == MediaStreamType.SUBTITLE && (it.index in saved || (!meta.converted && !it.isExternal)) }
		frameRate = streams.firstOrNull { it.type == MediaStreamType.VIDEO }?.let { it.realFrameRate ?: it.averageFrameRate }
		audioIndex = meta.audioIndex ?: audioStreams.firstOrNull()?.index
		subtitleIndex = when (val preferred = Settings.preferredSubtitle(subtitleStreams)) {
			null -> meta.source.defaultSubtitleStreamIndex?.takeIf { wanted -> subtitleStreams.any { it.index == wanted } }
			-1 -> null
			else -> preferred
		}
		val startMs = if (fromStart) 0L
		else app.epyc.jelly.data.Downloads.savedPosition(meta.item.id) ?: meta.item.userData?.playbackPositionTicks?.ticksToMs ?: 0L
		loadLocal(startMs)

		nextEpisode = app.epyc.jelly.data.Downloads.nextEpisode(meta.item)
		// With a connection the usual extras still apply
		scope.launch {
			segments = runCatching { api.mediaSegmentsApi.getItemSegments(itemId = meta.item.id).content.items }.getOrDefault(emptyList())
		}
		scope.launch { if (nextEpisode == null) nextEpisode = findNextEpisode(meta.item) }
	}

	private fun loadLocal(positionMs: Long) {
		val entry = local ?: return
		val subtitle = entry.meta.subtitles.firstOrNull { it.index == subtitleIndex }
		val mediaItem = entry.download.request.toMediaItem().buildUpon().apply {
			if (subtitle != null) setSubtitleConfigurations(
				listOf(
					MediaItem.SubtitleConfiguration.Builder(android.net.Uri.fromFile(java.io.File(subtitle.file)))
						.setId("ext-${subtitle.index}")
						.setMimeType(subtitleMimeType(subtitle.codec))
						.setLanguage(subtitle.language)
						.setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
						.build()
				)
			)
		}.build()
		ended = false
		exo.setMediaItem(mediaItem, positionMs)
		exo.prepare()
		exo.playWhenReady = true
	}

	// endregion

	private suspend fun findNextEpisode(current: BaseItemDto): BaseItemDto? {
		val seriesId = current.seriesId
		if (current.type != BaseItemKind.EPISODE || seriesId == null) return null
		return runCatching {
			api.tvShowsApi.getEpisodes(seriesId = seriesId, startItemId = current.id, limit = 2)
				.content.items.firstOrNull { it.id != current.id }
		}.getOrNull()
	}

	/**
	 * Asks the server how to play [target] with the wanted streams. When the answer is the stream that
	 * is already playing only the track selection changes, otherwise playback restarts at [positionMs].
	 */
	private suspend fun prepare(target: BaseItemDto, positionMs: Long, audio: Int?, subtitle: Int?, keepDefaults: Boolean) {
		val info = api.mediaInfoApi.getPostedPlaybackInfo(
			itemId = target.id,
			data = PlaybackInfoDto(
				userId = Jelly.session.value?.userId,
				deviceProfile = createEpycDeviceProfile(appContext, maxBitrate = qualityKbps * 1000),
				maxStreamingBitrate = qualityKbps * 1000,
				mediaSourceId = source?.id,
				audioStreamIndex = audio,
				subtitleStreamIndex = subtitle,
				enableDirectPlay = !directFailed,
				enableDirectStream = true,
				enableTranscoding = true,
				allowVideoStreamCopy = true,
				allowAudioStreamCopy = !directFailed,
				autoOpenLiveStream = true,
			),
		).content
		val media = info.mediaSources.firstOrNull() ?: throw IllegalStateException(str(R.string.no_playable_source_for_this_title))

		val transcodingUrl = media.transcodingUrl
		val url = when {
			media.supportsDirectPlay -> api.videosApi.getVideoStreamUrl(
				itemId = target.id,
				container = media.container,
				mediaSourceId = media.id,
				static = true,
				tag = media.eTag,
				liveStreamId = media.liveStreamId,
			)
			transcodingUrl != null -> api.createUrl(transcodingUrl, ignorePathParameters = true)
			else -> throw IllegalStateException(str(R.string.the_server_offers_no_compatible_stream))
		}

		source = media
		playSessionId = info.playSessionId
		transcoding = !media.supportsDirectPlay
		this.media = media
		transcodeInfo = if (transcoding) parseTranscodeInfo(transcodingUrl) else null
		val streams = media.mediaStreams.orEmpty()
		audioStreams = streams.filter { it.type == MediaStreamType.AUDIO }
		subtitleStreams = streams.filter { it.type == MediaStreamType.SUBTITLE }
		frameRate = streams.firstOrNull { it.type == MediaStreamType.VIDEO }?.let { it.realFrameRate ?: it.averageFrameRate }
		if (keepDefaults) {
			val serverAudio = media.defaultAudioStreamIndex
			val serverSubtitle = media.defaultSubtitleStreamIndex?.takeIf { it >= 0 }
			// Language preferences of this device win over the server's pick. The server is asked again
			// with them, since the choice can change how the title has to be played.
			val wantedAudio = Settings.preferredAudio(audioStreams) ?: serverAudio
			val wantedSubtitle = when (val preferred = Settings.preferredSubtitle(subtitleStreams)) {
				null -> serverSubtitle
				-1 -> null
				else -> preferred
			}
			if (wantedAudio != serverAudio || wantedSubtitle != serverSubtitle) {
				return prepare(target, positionMs, wantedAudio, wantedSubtitle ?: -1, keepDefaults = false)
			}
			audioIndex = serverAudio
			subtitleIndex = serverSubtitle
		} else {
			audioIndex = audio
			subtitleIndex = subtitle?.takeIf { it >= 0 }
		}

		// Subtitles that live outside of the video file are attached to the media item
		val external = subtitleStreams.firstOrNull {
			it.index == subtitleIndex && it.deliveryMethod == SubtitleDeliveryMethod.EXTERNAL && it.deliveryUrl != null
		}
		val playbackKey = url + "|" + external?.index
		if (playbackKey == currentUrl) {
			applyTrackSelection()
			return
		}
		currentUrl = playbackKey

		val mediaItem = MediaItem.Builder().setUri(url).apply {
			if (external != null) {
				setSubtitleConfigurations(
					listOf(
						MediaItem.SubtitleConfiguration.Builder(
							android.net.Uri.parse(api.createUrl(external.deliveryUrl!!, ignorePathParameters = true))
						)
							.setId("ext-${external.index}")
							.setMimeType(subtitleMimeType(external.codec))
							.setLanguage(external.language)
							.setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
							.build()
					)
				)
			}
		}.build()

		ended = false
		// In a group nobody starts alone: the first start waits for the signal, a reload keeps its state
		val resume = if (syncMode) startReported && exo.playWhenReady else true
		exo.setMediaItem(mediaItem, positionMs)
		exo.prepare()
		exo.playWhenReady = resume
	}

	private fun subtitleMimeType(codec: String?) = when (codec?.lowercase()) {
		"vtt", "webvtt" -> MimeTypes.TEXT_VTT
		"ass", "ssa" -> MimeTypes.TEXT_SSA
		"ttml" -> MimeTypes.APPLICATION_TTML
		else -> MimeTypes.APPLICATION_SUBRIP
	}

	/** Maps the Jellyfin stream choice onto the tracks ExoPlayer found in the stream. */
	private fun applyTrackSelection() {
		val groups = exo.currentTracks.groups
		if (groups.isEmpty()) return
		val params = exo.trackSelectionParameters.buildUpon()
			.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
			.clearOverridesOfType(C.TRACK_TYPE_TEXT)

		// Audio: when transcoding the server already delivers only the chosen language
		if (!transcoding) {
			val position = audioStreams.indexOfFirst { it.index == audioIndex }
			groups.filter { it.type == C.TRACK_TYPE_AUDIO }.getOrNull(position)?.let {
				params.addOverride(TrackSelectionOverride(it.mediaTrackGroup, 0))
			}
		}

		val wanted = subtitleStreams.firstOrNull { it.index == subtitleIndex }
		val textGroups = groups.filter { it.type == C.TRACK_TYPE_TEXT }
		if (wanted == null || wanted.deliveryMethod == SubtitleDeliveryMethod.ENCODE) {
			// Off, or burned into the picture by the server
			params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
		} else {
			params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
			fun Tracks.Group.isSideLoaded() = getTrackFormat(0).id?.contains("ext-") == true
			val group = when {
				wanted.deliveryMethod == SubtitleDeliveryMethod.EXTERNAL -> textGroups.firstOrNull { it.isSideLoaded() }
				transcoding -> textGroups.firstOrNull()
				else -> {
					val embedded = subtitleStreams.filter { !it.isExternal }
					textGroups.filterNot { it.isSideLoaded() }.getOrNull(embedded.indexOfFirst { it.index == wanted.index })
				}
			}
			group?.let { params.addOverride(TrackSelectionOverride(it.mediaTrackGroup, 0)) }
		}

		val built = params.build()
		if (built != exo.trackSelectionParameters) exo.trackSelectionParameters = built
	}

	fun selectQuality(kbps: Int) {
		if (kbps == qualityKbps || local != null) return
		qualityKbps = kbps
		reselect(audio = audioIndex, subtitle = subtitleIndex ?: -1)
	}

	/** How much later (positive) or earlier (negative) subtitles show than the file says, for this title. */
	var subtitleDelayMs by mutableStateOf(0L)
		private set

	@Volatile
	private var subtitleDelayUs = 0L

	fun shiftSubtitles(deltaMs: Long) {
		subtitleDelayMs = (subtitleDelayMs + deltaMs).coerceIn(-15_000L, 15_000L)
		subtitleDelayUs = subtitleDelayMs * 1000
	}

	/** Subtitles found on the Internet by the server's providers, for [language] (three-letter code). */
	suspend fun searchSubtitles(language: String): Result<List<org.jellyfin.sdk.model.api.RemoteSubtitleInfo>> {
		val target = item ?: return Result.failure(IllegalStateException())
		return runCatching { api.subtitleApi.searchRemoteSubtitles(itemId = target.id, language = language).content }
	}

	/**
	 * Has the server fetch one of those subtitles and attach it to the title, then switches to it.
	 * The server needs a moment to register the new file. Returns false when it never showed up.
	 */
	suspend fun fetchSubtitle(found: org.jellyfin.sdk.model.api.RemoteSubtitleInfo): Boolean {
		val target = item ?: return false
		val id = found.id ?: return false
		val known = subtitleStreams.mapTo(HashSet()) { it.path ?: it.displayTitle }
		val countBefore = (media?.mediaStreams?.size ?: 0)
		if (runCatching { api.subtitleApi.downloadRemoteSubtitles(itemId = target.id, subtitleId = id) }.isFailure) return false
		repeat(10) {
			delay(1500)
			val streams = runCatching {
				api.mediaInfoApi.getPostedPlaybackInfo(
					itemId = target.id,
					data = PlaybackInfoDto(userId = Jelly.session.value?.userId, mediaSourceId = source?.id),
				).content.mediaSources.firstOrNull()?.mediaStreams.orEmpty()
			}.getOrDefault(emptyList())
			val fresh = streams.firstOrNull { it.type == MediaStreamType.SUBTITLE && (it.path ?: it.displayTitle) !in known }
			if (fresh != null) {
				// A file added next to the video takes a place in the numbering: the audio track moves with it
				val shift = streams.size - countBefore
				val audio = audioIndex?.let { current -> if (shift > 0 && fresh.index <= current) current + shift else current }
				val position = exo.currentPosition
				currentUrl = null
				return runCatching { prepare(target, position, audio, fresh.index, keepDefaults = false) }.isSuccess
			}
		}
		return false
	}

	/** Playback speed, 1 being normal. Starts again at normal with every title. */
	var speed by mutableStateOf(1f)
		private set

	fun selectSpeed(value: Float) {
		speed = value
		exo.setPlaybackSpeed(value)
	}

	/** Chapters of the title, in milliseconds from its start. */
	val chapters: List<Pair<String, Long>>
		get() = item?.chapters.orEmpty().mapIndexed { index, chapter ->
			(chapter.name?.takeIf { it.isNotBlank() } ?: str(R.string.chapter_number, index + 1)) to chapter.startPositionTicks.ticksToMs
		}

	fun selectAudio(index: Int) {
		Settings.learnAudio(audioStreams.firstOrNull { it.index == index })
		reselect(audio = index, subtitle = subtitleIndex ?: -1)
	}

	fun selectSubtitle(index: Int?) {
		Settings.learnSubtitle(index?.let { wanted -> subtitleStreams.firstOrNull { it.index == wanted } })
		reselect(audio = audioIndex, subtitle = index ?: -1)
	}

	/** The files of a title that exists in several versions (4K and 1080p, cinema and long cut…). */
	val versions: List<MediaSourceInfo> get() = item?.mediaSources.orEmpty()

	/** Plays another version of the same title from the current position. */
	fun selectVersion(id: String?) {
		val target = item ?: return
		if (local != null) return
		val wanted = versions.firstOrNull { it.id == id } ?: return
		if (wanted.id == media?.id) return
		val position = exo.currentPosition
		source = wanted
		scope.launch {
			// Tracks differ from one file to the other: the usual language preferences pick them again
			runCatching { prepare(target, position, audio = null, subtitle = null, keepDefaults = true) }
				.onFailure { error = it.message ?: str(R.string.could_not_switch_version) }
		}
	}

	private fun reselect(audio: Int?, subtitle: Int) {
		if (local != null) {
			audioIndex = audio
			subtitleIndex = subtitle.takeIf { it >= 0 }
			loadLocal(exo.currentPosition)
			return
		}
		val target = item ?: return
		val position = exo.currentPosition
		scope.launch {
			runCatching { prepare(target, position, audio, subtitle, keepDefaults = false) }
				.onFailure { error = it.message ?: str(R.string.could_not_switch_track) }
		}
	}

	fun togglePlay() {
		if (syncMode) {
			if (exo.playWhenReady) SyncPlay.requestPause() else SyncPlay.requestUnpause()
			return
		}
		if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(0)
		exo.playWhenReady = !exo.playWhenReady
	}

	fun seekBy(deltaMs: Long) {
		val duration = exo.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
		seekTo((exo.currentPosition + deltaMs).coerceIn(0, duration))
	}

	fun seekTo(positionMs: Long) {
		if (syncMode) SyncPlay.requestSeek(positionMs) else exo.seekTo(positionMs.coerceAtLeast(0))
	}

	// region SyncPlay: orders coming from the group

	override fun isPlayingNow() = exo.playWhenReady || syncJob?.isActive == true

	override fun positionMs() = exo.currentPosition

	override fun applyPause(positionMs: Long) {
		syncJob?.cancel()
		exo.setPlaybackSpeed(1f)
		exo.playWhenReady = false
		if (kotlin.math.abs(exo.currentPosition - positionMs) > 400) exo.seekTo(positionMs)
	}

	override fun applyUnpause(positionMs: Long, atLocalMs: Long) {
		syncJob?.cancel()
		syncJob = scope.launch {
			val wait = atLocalMs - System.currentTimeMillis()
			if (wait > 0) {
				if (kotlin.math.abs(exo.currentPosition - positionMs) > 250) exo.seekTo(positionMs)
				delay(wait)
			} else {
				// The signal is already in the past: catch up with where the group is now
				syncQuietUntil = System.currentTimeMillis() + 3000
				exo.seekTo(positionMs - wait)
			}
			exo.playWhenReady = true
		}
	}

	/**
	 * Small corrections while the group plays: a device that drifted a little speeds up or slows down
	 * by a few percent until it is back in step, one that is far off jumps to the right place.
	 */
	private var lastDriftJump = 0L

	override fun correctDrift(driftMs: Long) {
		if (!exo.isPlaying) return
		val off = kotlin.math.abs(driftMs)
		when {
			// A jump is rare on purpose: a device too slow to keep up would otherwise skip forward again and again
			off > 2500 && System.currentTimeMillis() - lastDriftJump > 45_000 -> {
				lastDriftJump = System.currentTimeMillis()
				syncQuietUntil = System.currentTimeMillis() + 3000
				exo.setPlaybackSpeed(1f)
				exo.seekTo(exo.currentPosition - driftMs)
			}
			off > 120 -> exo.setPlaybackSpeed(if (driftMs > 0) 0.95f else 1.05f)
			off < 40 -> exo.setPlaybackSpeed(1f)
		}
	}

	override fun applySeek(positionMs: Long) {
		syncJob?.cancel()
		exo.playWhenReady = false
		exo.seekTo(positionMs)
	}

	override fun applyStop() {
		syncJob?.cancel()
		exo.playWhenReady = false
	}

	// endregion

	// region Reporting

	private fun reportStart() {
		val current = item ?: return
		startReported = true
		scope.launch {
			runCatching {
				api.playStateApi.reportPlaybackStart(
					PlaybackStartInfo(
						itemId = current.id,
						mediaSourceId = source?.id,
						liveStreamId = source?.liveStreamId,
						playSessionId = playSessionId,
						audioStreamIndex = audioIndex,
						subtitleStreamIndex = subtitleIndex,
						positionTicks = exo.currentPosition.msToTicks,
						canSeek = true,
						isPaused = false,
						isMuted = false,
						playMethod = playMethod(),
						repeatMode = RepeatMode.REPEAT_NONE,
						playbackOrder = PlaybackOrder.DEFAULT,
					)
				)
			}
		}
		progressJob?.cancel()
		progressJob = scope.launch {
			while (isActive) {
				delay(10_000)
				reportProgress()
			}
		}
	}

	private fun playMethod() = when {
		source?.supportsDirectPlay == true -> PlayMethod.DIRECT_PLAY
		source?.supportsDirectStream == true -> PlayMethod.DIRECT_STREAM
		else -> PlayMethod.TRANSCODE
	}

	private fun reportProgress() {
		val current = item ?: return
		if (!startReported) return
		val info = PlaybackProgressInfo(
			itemId = current.id,
			mediaSourceId = source?.id,
			liveStreamId = source?.liveStreamId,
			playSessionId = playSessionId,
			audioStreamIndex = audioIndex,
			subtitleStreamIndex = subtitleIndex,
			positionTicks = exo.currentPosition.msToTicks,
			canSeek = true,
			isPaused = !exo.isPlaying,
			isMuted = false,
			playMethod = playMethod(),
			repeatMode = RepeatMode.REPEAT_NONE,
			playbackOrder = PlaybackOrder.DEFAULT,
		)
		scope.launch { runCatching { api.playStateApi.reportPlaybackProgress(info) } }
	}

	/** Stops playback and tells the server where we stopped. Safe to call when the screen goes away. */
	@kotlin.OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
	fun release() {
		progressJob?.cancel()
		syncJob?.cancel()
		SyncPlay.detach(this)
		val current = item
		// Where a downloaded title was left is kept on the device: the server may be out of reach
		if (current != null && local != null) {
			val position = exo.currentPosition
			val duration = exo.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
			val finished = ended || position > duration - 60_000
			app.epyc.jelly.data.Downloads.savePosition(current.id, if (finished) 0L else position)
			app.epyc.jelly.data.Downloads.noteWatched(current.id, position, finished)
		}
		val info = if (current != null && startReported) PlaybackStopInfo(
			itemId = current.id,
			mediaSourceId = source?.id,
			liveStreamId = source?.liveStreamId,
			playSessionId = playSessionId,
			positionTicks = exo.currentPosition.msToTicks,
			failed = false,
		) else null
		exo.release()
		if (info != null) GlobalScope.launch(Dispatchers.IO) {
			runCatching { api.playStateApi.reportPlaybackStopped(info) }
		}
	}

	// endregion
}

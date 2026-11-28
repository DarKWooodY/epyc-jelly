package app.epyc.jelly.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.epyc.jelly.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.client.extensions.universalAudioApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.MediaStreamProtocol
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackOrder
import org.jellyfin.sdk.model.api.PlaybackStartInfo
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import org.jellyfin.sdk.model.api.RepeatMode

/**
 * Music playback. One player for the whole app: it keeps going while the viewer browses, and through
 * [MusicService] while the app is in the background, with the usual controls in the notifications
 * and on the lock screen.
 */
@OptIn(UnstableApi::class)
object Music {
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
	private var exo: ExoPlayer? = null
	private var reported: BaseItemDto? = null

	/** The tracks lined up, in the order they were given. Observable. */
	var queue by mutableStateOf<List<BaseItemDto>>(emptyList())
		private set

	/** Position in [queue] of the track playing now. */
	var index by mutableStateOf(0)
		private set
	var playing by mutableStateOf(false)
		private set
	var shuffle by mutableStateOf(false)
		private set
	var repeat by mutableStateOf(false)
		private set

	val current: BaseItemDto? get() = queue.getOrNull(index)
	val active: Boolean get() = queue.isNotEmpty()

	/** The player, created the first time music is asked for. */
	fun player(context: Context): ExoPlayer {
		exo?.let { return it }
		val appContext = context.applicationContext
		val http = DefaultHttpDataSource.Factory()
			.setAllowCrossProtocolRedirects(true)
			.setDefaultRequestProperties(mapOf("Authorization" to Jelly.authorizationHeader()))
		// A downloaded track is read from the device, the others from the server
		val source = Downloads.playbackDataSource(http)
		val created = ExoPlayer.Builder(appContext)
			.setRenderersFactory(
				DefaultRenderersFactory(appContext).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
			)
			.setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(appContext, source)))
			.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
			// Headphones unplugged: the music stops instead of blasting from the speaker
			.setHandleAudioBecomingNoisy(true)
			.setWakeMode(C.WAKE_MODE_NETWORK)
			.build()
		created.addListener(object : Player.Listener {
			override fun onIsPlayingChanged(isPlaying: Boolean) {
				playing = isPlaying
			}

			override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
				index = created.currentMediaItemIndex
				report()
			}

			override fun onPlaybackStateChanged(playbackState: Int) {
				if (playbackState == Player.STATE_ENDED) reportStop(created.duration.coerceAtLeast(0))
			}
		})
		exo = created
		return created
	}

	/** Plays [tracks] starting at [startIndex]; with [shuffled] the order is mixed from the first track on. */
	fun play(context: Context, tracks: List<BaseItemDto>, startIndex: Int = 0, shuffled: Boolean = false) {
		if (tracks.isEmpty()) return
		val player = player(context)
		val items = tracks.map(::mediaItem)
		queue = tracks
		shuffle = shuffled
		player.shuffleModeEnabled = shuffled
		player.setMediaItems(items, startIndex.coerceIn(0, tracks.lastIndex), 0L)
		index = startIndex.coerceIn(0, tracks.lastIndex)
		player.prepare()
		player.playWhenReady = true
		report()
		// Keeps the music alive, with its controls, once the app leaves the screen
		runCatching { context.applicationContext.startService(Intent(context.applicationContext, MusicService::class.java)) }
	}

	private fun mediaItem(track: BaseItemDto): MediaItem {
		// The address a download was fetched from is also the key to find it again on the device
		val url = Downloads.playable(track.id)?.download?.request?.uri?.toString()
			?: Jelly.api.universalAudioApi.getUniversalAudioStreamUrl(
				itemId = track.id,
				container = listOf("opus", "mp3", "aac", "m4a", "m4b", "flac", "webma", "wav", "ogg"),
				userId = Jelly.session.value?.userId,
				audioCodec = "aac",
				maxStreamingBitrate = 320_000_000,
				transcodingContainer = "mp4",
				transcodingProtocol = MediaStreamProtocol.HLS,
			)
		return MediaItem.Builder()
			.setMediaId(track.id.toString())
			.setUri(url)
			.setMediaMetadata(
				MediaMetadata.Builder()
					.setTitle(track.name)
					.setArtist(track.artistLine())
					.setAlbumTitle(track.album)
					.setArtworkUri(Img.cover(track, 600)?.let(Uri::parse))
					.build()
			)
			.build()
	}

	/** Slips [tracks] in right after the one playing ([next]) or at the end of the queue. Starts playing when nothing was. */
	fun add(context: Context, tracks: List<BaseItemDto>, next: Boolean) {
		if (tracks.isEmpty()) return
		val player = exo
		if (player == null || queue.isEmpty()) {
			play(context, tracks)
			return
		}
		val at = if (next) (player.currentMediaItemIndex + 1).coerceAtMost(queue.size) else queue.size
		player.addMediaItems(at, tracks.map(::mediaItem))
		queue = queue.toMutableList().apply { addAll(at, tracks) }
	}

	fun toggle() {
		val player = exo ?: return
		if (player.playbackState == Player.STATE_ENDED) player.seekTo(0, 0L)
		player.playWhenReady = !player.playWhenReady
	}

	fun pause() {
		exo?.playWhenReady = false
	}

	fun next() {
		exo?.seekToNextMediaItem()
	}

	/** Back to the start of the track, or to the previous one when it has barely begun. */
	fun previous() {
		val player = exo ?: return
		if (player.currentPosition > 4000 || !player.hasPreviousMediaItem()) player.seekTo(0L) else player.seekToPreviousMediaItem()
	}

	fun jumpTo(position: Int) {
		val player = exo ?: return
		player.seekTo(position.coerceIn(0, queue.lastIndex.coerceAtLeast(0)), 0L)
		player.playWhenReady = true
	}

	fun seekTo(positionMs: Long) {
		exo?.seekTo(positionMs.coerceAtLeast(0))
	}

	fun toggleShuffle() {
		shuffle = !shuffle
		exo?.shuffleModeEnabled = shuffle
	}

	fun toggleRepeat() {
		repeat = !repeat
		exo?.repeatMode = if (repeat) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
	}

	val positionMs: Long get() = exo?.currentPosition ?: 0L
	val durationMs: Long get() = exo?.duration?.takeIf { it != C.TIME_UNSET } ?: (current?.runTimeTicks ?: 0L).ticksToMs

	/** Stops and forgets the queue, used when signing out. */
	fun stop() {
		reportStop(positionMs)
		exo?.stop()
		exo?.clearMediaItems()
		exo?.release()
		exo = null
		queue = emptyList()
		playing = false
		index = 0
	}

	// The server counts plays and knows what was listened to last
	private fun report() {
		val track = current ?: return
		val previous = reported
		if (previous?.id == track.id) return
		if (previous != null) reportStop((previous.runTimeTicks ?: 0L).ticksToMs)
		reported = track
		scope.launch {
			runCatching {
				Jelly.api.playStateApi.reportPlaybackStart(
					PlaybackStartInfo(
						itemId = track.id,
						canSeek = true,
						isPaused = false,
						isMuted = false,
						playMethod = PlayMethod.DIRECT_PLAY,
						repeatMode = RepeatMode.REPEAT_NONE,
						playbackOrder = PlaybackOrder.DEFAULT,
					)
				)
			}
		}
	}

	private fun reportStop(positionMs: Long) {
		val track = reported ?: return
		reported = null
		scope.launch {
			runCatching {
				Jelly.api.playStateApi.reportPlaybackStopped(PlaybackStopInfo(itemId = track.id, positionTicks = positionMs.msToTicks, failed = false))
			}
		}
	}
}

/** "Artist" or "Artist, Other artist" of a track or an album. */
fun BaseItemDto.artistLine(): String? =
	artists?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: albumArtist?.takeIf { it.isNotBlank() }

/** Lets the system keep the music playing in the background and shows its controls. */
@OptIn(UnstableApi::class)
class MusicService : MediaSessionService() {
	private var session: MediaSession? = null

	override fun onCreate() {
		super.onCreate()
		val open = PendingIntent.getActivity(
			this,
			1,
			Intent(Intent.ACTION_VIEW, Uri.parse("epycjelly://music")).setClass(this, MainActivity::class.java),
			PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
		)
		session = MediaSession.Builder(this, Music.player(this)).setSessionActivity(open).build().also { addSession(it) }
	}

	override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

	// The app was swiped away: the music goes on only if it was playing
	override fun onTaskRemoved(rootIntent: Intent?) {
		if (!Music.playing) stopSelf()
	}

	override fun onDestroy() {
		session?.release()
		session = null
		super.onDestroy()
	}
}

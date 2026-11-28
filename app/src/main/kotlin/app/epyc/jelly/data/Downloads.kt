package app.epyc.jelly.data

import android.app.Notification
import android.content.Context
import android.net.Uri
import android.os.StatFs
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Requirements
import androidx.media3.exoplayer.scheduler.Scheduler
import app.epyc.jelly.R
import app.epyc.jelly.playback.profile.createEpycDeviceProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jellyfin.sdk.api.client.extensions.audioApi
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import org.jellyfin.sdk.model.api.SubtitleDeliveryMethod
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Titles kept on the device to watch without a connection.
 *
 * The file is either the original one or a version the server converts to the chosen quality while
 * it is being fetched. Everything goes through the download manager of the player library: it
 * resumes after an interruption, waits for the allowed kind of network and keeps going while the
 * app is closed.
 */
@OptIn(UnstableApi::class)
object Downloads {
	const val CHANNEL = "downloads"
	private const val PAUSED_BY_USER = 1

	/** A subtitle track saved next to the video. */
	@Serializable
	class Subtitle(val index: Int, val language: String?, val title: String?, val codec: String?, val file: String)

	/** What is needed to show and play a download with no server at hand. */
	@Serializable
	class Meta(
		val item: BaseItemDto,
		val source: MediaSourceInfo,
		val quality: String,
		val converted: Boolean,
		val audioIndex: Int?,
		val subtitles: List<Subtitle> = emptyList(),
		val estimatedBytes: Long = 0,
		val poster: String? = null,
		val landscape: String? = null,
		/** The account (server and user) that downloaded it; null for downloads made before accounts were told apart. */
		val owner: String? = null,
	)

	class Entry(val download: Download, val meta: Meta) {
		val id: UUID get() = meta.item.id
		val complete get() = download.state == Download.STATE_COMPLETED
		val paused get() = download.state == Download.STATE_STOPPED
		val failed get() = download.state == Download.STATE_FAILED
		val percent: Float get() = if (complete) 100f else download.percentDownloaded.coerceIn(0f, 100f)

		/** Bytes on the device now, and the size expected once finished. */
		val bytes: Long get() = download.bytesDownloaded
		val expectedBytes: Long
			get() = when {
				complete -> bytes
				percent > 2f -> (bytes / (percent / 100f)).toLong()
				else -> meta.estimatedBytes
			}
	}

	/** A quality offered when downloading; null bitrate keeps the original file. */
	class Quality(val label: String, val kbps: Int?)

	val qualities get() = listOf(
		Quality(str(R.string.original), null),
		Quality("1080p", 8_000),
		Quality("720p", 4_000),
		Quality("480p", 1_500),
	)

	private lateinit var context: Context
	private lateinit var cache: Cache
	lateinit var manager: DownloadManager
		private set
	private val json = Json { ignoreUnknownKeys = true }
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
	private var ready = false

	/** Every download on the device, whatever the account, newest first. Observable. */
	private var all by mutableStateOf<List<Entry>>(emptyList())

	/** The signed in account, as downloads remember it. */
	private fun account(): String? = Jelly.session.value?.let { "${it.serverUrl}|${it.userId}" }

	/** The downloads of the signed in account, newest first. Another account on the device does not see them. Observable. */
	val entries: List<Entry>
		get() {
			val account = account()
			return all.filter { it.meta.owner == null || it.meta.owner == account }
		}

	/** Titles being prepared (asking the server how to fetch them), not yet in the list. */
	var preparing by mutableStateOf(0)
		private set

	private fun upstream() = DataSource.Factory {
		DefaultHttpDataSource.Factory()
			.setAllowCrossProtocolRedirects(true)
			.setConnectTimeoutMs(15_000)
			// A converted file is produced as it is fetched: the server can take a while to answer
			.setReadTimeoutMs(120_000)
			.setDefaultRequestProperties(mapOf("Authorization" to Jelly.authorizationHeader()))
			.createDataSource()
	}

	@Synchronized
	fun init(appContext: Context) {
		if (ready) return
		context = appContext.applicationContext
		val database = StandaloneDatabaseProvider(context)
		val directory = File(context.getExternalFilesDir(null) ?: context.filesDir, "downloads")
		cache = SimpleCache(directory, NoOpCacheEvictor(), database)
		// One file at a time, fetched in order: a conversion is heavy work for the server
		manager = DownloadManager(context, database, cache, upstream(), Executors.newSingleThreadExecutor()).apply {
			maxParallelDownloads = 1
			requirements = requirements()
			addListener(object : DownloadManager.Listener {
				override fun onDownloadChanged(manager: DownloadManager, download: Download, finalException: Exception?) {
					refresh()
					announce(download)
				}
				override fun onDownloadRemoved(manager: DownloadManager, download: Download) = refresh()
				override fun onInitialized(manager: DownloadManager) = refresh()
			})
		}
		ready = true
		if (android.os.Build.VERSION.SDK_INT >= 26) {
			notifications().createNotificationChannel(
				android.app.NotificationChannel(CHANNEL, context.getString(R.string.downloads_channel), android.app.NotificationManager.IMPORTANCE_LOW)
			)
		}
		refresh()
	}

	private fun notifications() = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager

	private fun metaOf(download: Download): Meta? =
		runCatching { json.decodeFromString(Meta.serializer(), String(download.request.data, Charsets.UTF_8)) }.getOrNull()

	/** "Coven Academy — S1 · E1 — A Hex Education" */
	private fun Meta.label(): String =
		if (item.type == BaseItemKind.AUDIO) listOfNotNull(item.name, item.artistLine()).joinToString(" — ")
		else listOfNotNull(item.displayTitle(), item.displaySubtitle()).joinToString(" — ")

	/** Opens the app on the list of downloads. */
	private fun openDownloads(): android.app.PendingIntent = android.app.PendingIntent.getActivity(
		context,
		0,
		android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse("epycjelly://downloads")).setClass(context, app.epyc.jelly.MainActivity::class.java),
		android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
	)

	/** A notification of its own when a title is ready to watch, or when it could not be fetched. */
	private fun announce(download: Download) {
		val done = download.state == Download.STATE_COMPLETED
		if (!done && download.state != Download.STATE_FAILED) return
		val meta = metaOf(download) ?: return
		// An album is many files: one notification that keeps count, not one per track
		if (done && meta.item.type == BaseItemKind.AUDIO) {
			val ready = all.count { it.complete && it.meta.item.type == BaseItemKind.AUDIO }
			val summary = androidx.core.app.NotificationCompat.Builder(context, CHANNEL)
				.setSmallIcon(R.drawable.ic_download_done_notification)
				.setContentTitle(str(R.string.music_downloaded))
				.setContentText(if (ready > 1) str(R.string.tracks_ready_offline, ready) else meta.label())
				.setSubText(meta.item.album)
				.setContentIntent(openDownloads())
				.setOnlyAlertOnce(true)
				.setAutoCancel(true)
				.build()
			runCatching { notifications().notify(4203, summary) }
			return
		}
		val notification = androidx.core.app.NotificationCompat.Builder(context, CHANNEL)
			.setSmallIcon(if (done) R.drawable.ic_download_done_notification else R.drawable.ic_download_notification)
			.setContentTitle(if (done) str(R.string.download_complete) else str(R.string.download_interrupted))
			.setContentText(meta.label())
			.setSubText(if (done) "${meta.quality} · ${formatBytes(download.bytesDownloaded)}" else str(R.string.open_the_app_to_try_again))
			.setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(meta.label()))
			.setContentIntent(openDownloads())
			.setAutoCancel(true)
			.build()
		runCatching { notifications().notify(download.request.id.hashCode(), notification) }
	}

	// Speed is measured between two refreshes of the progress notification
	private var speedBytes = 0L
	private var speedAt = 0L
	private var speed = 0L
	private var speedOf: String? = null

	/** What is being fetched right now, with enough detail to know where it stands at a glance. */
	private fun progressNotification(downloads: List<Download>, notMetRequirements: Int): Notification {
		val active = downloads.firstOrNull { it.state == Download.STATE_DOWNLOADING } ?: downloads.firstOrNull()
		val meta = active?.let(::metaOf)
		val waiting = all.count { !it.complete && !it.failed && !it.paused } - 1
		val builder = androidx.core.app.NotificationCompat.Builder(context, CHANNEL)
			.setSmallIcon(R.drawable.ic_download_notification)
			.setContentIntent(openDownloads())
			.setOngoing(true)
			.setOnlyAlertOnce(true)
			.setShowWhen(false)

		if (active == null || meta == null) {
			return builder.setContentTitle(str(R.string.downloads)).setContentText(str(R.string.preparing)).setProgress(0, 0, true).build()
		}
		if (notMetRequirements != 0) {
			return builder
				.setContentTitle(str(R.string.download_waiting))
				.setContentText(meta.label())
				.setSubText(if (Settings.downloadWifiOnly) str(R.string.waiting_for_wi_fi) else str(R.string.waiting_for_the_network))
				.build()
		}

		val now = System.currentTimeMillis()
		val bytes = active.bytesDownloaded
		if (speedOf != active.request.id) {
			speedOf = active.request.id
			speedBytes = bytes
			speedAt = now
			speed = 0
		} else if (now - speedAt >= 3000) {
			// Smoothed: a converted file arrives in bursts
			val fresh = (bytes - speedBytes) * 1000 / (now - speedAt)
			speed = if (speed == 0L) fresh else (speed * 2 + fresh) / 3
			speedBytes = bytes
			speedAt = now
		}
		val percent = active.percentDownloaded.coerceIn(0f, 100f)
		val expected = if (percent > 2f) (bytes / (percent / 100f)).toLong() else meta.estimatedBytes
		val left = (expected - bytes).coerceAtLeast(0)
		val remaining = if (speed > 20_000 && left > 0) left / speed else -1L
		val details = listOfNotNull(
			str(R.string.bytes_of_bytes, formatBytes(bytes), formatBytes(expected)),
			if (speed > 20_000) "${formatBytes(speed)}/s" else null,
			when {
				remaining < 0 -> null
				remaining < 60 -> str(R.string.less_than_a_minute)
				remaining < 3600 -> str(R.string.minutes_remaining, remaining / 60 + 1)
				else -> str(R.string.time_left_hours, remaining / 3600, (remaining % 3600) / 60)
			},
		).joinToString(" · ")
		return builder
			.setContentTitle("${percent.toInt()} % · ${meta.item.displayTitle()}")
			.setContentText(listOfNotNull(meta.item.displaySubtitle(), meta.quality).joinToString(" · "))
			.setStyle(
				androidx.core.app.NotificationCompat.BigTextStyle().bigText(
					listOfNotNull(
						listOfNotNull(meta.item.displaySubtitle(), meta.quality).joinToString(" · "),
						details,
						if (waiting > 0) counted(waiting, R.string.one_other_waiting, R.string.others_waiting) else null,
					).joinToString("\n")
				)
			)
			.setSubText(if (waiting > 0) str(R.string.plus_waiting, waiting) else null)
			.setProgress(100, percent.toInt(), percent < 1f)
			.build()
	}

	private fun requirements() = Requirements(if (Settings.downloadWifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)

	/** Applies the "Wi-Fi only" setting to what is waiting and running. */
	fun applyNetworkSetting() {
		runCatching { DownloadService.sendSetRequirements(context, Service::class.java, requirements(), false) }
	}

	/** The player reads through this: a downloaded title comes from the device, anything else from the server. */
	fun playbackDataSource(online: DataSource.Factory): DataSource.Factory =
		CacheDataSource.Factory()
			.setCache(cache)
			.setUpstreamDataSourceFactory(online)
			.setCacheWriteDataSinkFactory(null)

	/** Reads the list again from the download database. Cheap; called while a list of downloads is on screen. */
	fun refresh() {
		if (!ready) return
		val list = ArrayList<Entry>()
		runCatching {
			manager.downloadIndex.getDownloads().use { cursor ->
				while (cursor.moveToNext()) {
					val download = cursor.download
					if (download.state == Download.STATE_REMOVING) continue
					val meta = runCatching { json.decodeFromString(Meta.serializer(), String(download.request.data, Charsets.UTF_8)) }.getOrNull()
					if (meta != null) list += Entry(download, meta)
				}
			}
		}
		all = list.sortedByDescending { it.download.startTimeMs }
	}

	fun find(itemId: UUID): Entry? = entries.firstOrNull { it.id == itemId }

	/** The local copy of a title, only once it is entirely on the device. */
	fun playable(itemId: UUID): Entry? = find(itemId)?.takeIf { it.complete }

	/** The downloaded episode that follows [item] in its show, if any. */
	fun nextEpisode(item: BaseItemDto): BaseItemDto? {
		val series = item.seriesId ?: return null
		fun BaseItemDto.rank() = (parentIndexNumber ?: 0) * 10_000 + (indexNumber ?: 0)
		return entries.filter { it.complete && it.meta.item.seriesId == series && it.meta.item.rank() > item.rank() }
			.minByOrNull { it.meta.item.rank() }?.meta?.item
	}

	val usedBytes: Long get() = entries.sumOf { it.bytes }

	fun freeBytes(): Long = runCatching {
		StatFs((context.getExternalFilesDir(null) ?: context.filesDir).path).availableBytes
	}.getOrDefault(0L)

	/** Rough size of a title at a quality, to help choosing before anything is fetched. */
	fun estimate(item: BaseItemDto, quality: Quality): Long {
		val seconds = (item.runTimeTicks ?: 0L) / 10_000_000L
		val original = item.mediaSources?.firstOrNull()?.size ?: 0L
		if (quality.kbps == null) return original
		val converted = seconds * (quality.kbps + 192) * 1000L / 8
		// A file already smaller than the target is not blown up
		return if (original in 1 until converted) original else converted
	}

	/** Queues titles. Returns at once: the server is asked in the background, one title after the other. */
	fun enqueue(items: List<BaseItemDto>, quality: Quality) {
		val wanted = items.filter {
			find(it.id) == null && (it.type == BaseItemKind.MOVIE || it.type == BaseItemKind.EPISODE || it.type == BaseItemKind.VIDEO || it.type == BaseItemKind.AUDIO)
		}
		if (wanted.isEmpty()) return
		preparing += wanted.size
		scope.launch {
			var failures = 0
			wanted.forEach { item ->
				runCatching { withContext(Dispatchers.IO) { prepare(item, quality) } }
					.onSuccess { request -> DownloadService.sendAddDownload(context, Service::class.java, request, false) }
					.onFailure {
						failures++
						android.util.Log.w("EpycJelly", "download of ${item.name} could not be prepared", it)
					}
				preparing--
			}
			if (failures > 0) SyncPlay.notice = if (failures == 1) str(R.string.a_download_could_not_start) else str(R.string.downloads_could_not_start, failures)
		}
	}

	/** A track is always kept as the file it is: music is small, and converting it would only cost quality. */
	private suspend fun prepareTrack(item: BaseItemDto): DownloadRequest {
		val api = Jelly.api
		val media = api.mediaInfoApi.getPostedPlaybackInfo(
			itemId = item.id,
			data = PlaybackInfoDto(userId = Jelly.session.value?.userId),
		).content.mediaSources.firstOrNull() ?: throw IllegalStateException(str(R.string.no_source_for_this_title))
		val url = api.audioApi.getAudioStreamUrl(itemId = item.id, container = media.container, mediaSourceId = media.id, static = true)
		val art = File(context.filesDir, "download-art").apply { mkdirs() }
		val cover = fetch(Img.cover(item, 480), File(art, "${artKey(item.id)}-cover.jpg"))
		val meta = Meta(
			item = item.copy(mediaSources = null, mediaStreams = null, people = null),
			source = media,
			quality = str(R.string.original),
			converted = false,
			audioIndex = null,
			estimatedBytes = media.size ?: 0L,
			poster = cover,
			landscape = null,
			owner = account(),
		)
		return DownloadRequest.Builder(requestId(item.id), Uri.parse(url))
			.setData(json.encodeToString(Meta.serializer(), meta).toByteArray(Charsets.UTF_8))
			.build()
	}

	private suspend fun prepare(item: BaseItemDto, quality: Quality): DownloadRequest {
		if (item.type == BaseItemKind.AUDIO) return prepareTrack(item)
		val api = Jelly.api
		val original = quality.kbps == null
		val bitrate = (quality.kbps ?: 200_000) * 1000

		suspend fun ask(audio: Int?) = api.mediaInfoApi.getPostedPlaybackInfo(
			itemId = item.id,
			data = PlaybackInfoDto(
				userId = Jelly.session.value?.userId,
				deviceProfile = createEpycDeviceProfile(context, maxBitrate = bitrate),
				maxStreamingBitrate = bitrate,
				audioStreamIndex = audio,
				enableDirectPlay = original,
				enableDirectStream = original,
				enableTranscoding = true,
				allowVideoStreamCopy = original,
				allowAudioStreamCopy = true,
			),
		).content.mediaSources.firstOrNull() ?: throw IllegalStateException(str(R.string.no_source_for_this_title))

		var media = ask(null)
		// The preferred language is baked into a converted file, which only carries one audio track
		val audioStreams = media.mediaStreams.orEmpty().filter { it.type == MediaStreamType.AUDIO }
		val preferred = Settings.preferredAudio(audioStreams)
		if (preferred != null && preferred != media.defaultAudioStreamIndex && !media.supportsDirectPlay) media = ask(preferred)
		val audioIndex = preferred ?: media.defaultAudioStreamIndex

		val direct = original && media.supportsDirectPlay
		val transcodingUrl = media.transcodingUrl
		val url = when {
			direct -> api.videosApi.getVideoStreamUrl(
				itemId = item.id,
				container = media.container,
				mediaSourceId = media.id,
				static = true,
				tag = media.eTag,
			)
			transcodingUrl != null -> api.createUrl(transcodingUrl, ignorePathParameters = true)
			else -> throw IllegalStateException(str(R.string.the_server_offers_no_stream_to_download))
		}

		val art = File(context.filesDir, "download-art").apply { mkdirs() }
		val poster = fetch(Img.poster(item, 480), File(art, "${artKey(item.id)}-poster.jpg"))
		val landscape = fetch(Img.landscape(item, 640), File(art, "${artKey(item.id)}-wide.jpg"))

		// Text subtitles travel as small separate files; image ones stay inside an original file
		val subtitles = media.mediaStreams.orEmpty()
			.filter { it.type == MediaStreamType.SUBTITLE && it.deliveryMethod == SubtitleDeliveryMethod.EXTERNAL && it.deliveryUrl != null }
			.mapNotNull { stream ->
				val file = File(art, "${artKey(item.id)}-sub-${stream.index}.${stream.codec ?: "srt"}")
				fetch(api.createUrl(stream.deliveryUrl!!, ignorePathParameters = true), file)
					?.let { Subtitle(stream.index, stream.language, stream.displayTitle, stream.codec, it) }
			}

		val meta = Meta(
			item = item.copy(mediaSources = null, mediaStreams = null, people = null),
			source = media,
			quality = if (direct) str(R.string.original) else if (original) str(R.string.original_converted) else quality.label,
			converted = !direct,
			audioIndex = audioIndex,
			subtitles = subtitles,
			estimatedBytes = if (direct) media.size ?: 0L else estimate(item, if (original) Quality("", 20_000) else quality),
			poster = poster,
			landscape = landscape,
			owner = account(),
		)
		return DownloadRequest.Builder(requestId(item.id), Uri.parse(url))
			.setMimeType(if (direct) null else MimeTypes.APPLICATION_M3U8)
			.setData(json.encodeToString(Meta.serializer(), meta).toByteArray(Charsets.UTF_8))
			.build()
	}

	/** Two accounts of the same server may each keep their own copy of a title. */
	private fun requestId(itemId: UUID) = "${account().orEmpty()}/$itemId"

	/** File name prefix of the artwork and subtitles of a copy, so removing one account's copy leaves the other's. */
	private fun artKey(itemId: UUID) = "$itemId-${Integer.toHexString(account().orEmpty().hashCode())}"

	/** Saves a small file (artwork, subtitles). Returns its path, or null when it could not be fetched. */
	private fun fetch(url: String?, target: File): String? {
		if (url == null) return null
		return runCatching {
			val connection = URL(url).openConnection() as HttpURLConnection
			connection.setRequestProperty("Authorization", Jelly.authorizationHeader())
			connection.connectTimeout = 15_000
			connection.readTimeout = 30_000
			try {
				connection.inputStream.use { input -> target.outputStream().use { input.copyTo(it) } }
			} finally {
				connection.disconnect()
			}
			target.path
		}.getOrNull()
	}

	fun pause(entry: Entry) = DownloadService.sendSetStopReason(context, Service::class.java, entry.download.request.id, PAUSED_BY_USER, false)

	fun resume(entry: Entry) = DownloadService.sendSetStopReason(context, Service::class.java, entry.download.request.id, Download.STOP_REASON_NONE, false)

	/** Starts a failed download again from where it stopped. */
	fun retry(entry: Entry) = DownloadService.sendAddDownload(context, Service::class.java, entry.download.request, false)

	fun remove(entry: Entry) {
		DownloadService.sendRemoveDownload(context, Service::class.java, entry.download.request.id, false)
		listOfNotNull(entry.meta.poster, entry.meta.landscape).plus(entry.meta.subtitles.map { it.file }).forEach { runCatching { File(it).delete() } }
		positions().edit().remove(positionKey(entry.id, entry.meta.owner)).apply()
	}

	fun removeAll() = entries.forEach(::remove)

	// Where the viewer stopped in a downloaded title, kept on the device since the server may be out of reach
	private fun positions() = context.getSharedPreferences("download_positions", Context.MODE_PRIVATE)

	/** Positions and notes are kept per account; those saved before accounts were told apart keep the bare id. */
	private fun positionKey(itemId: UUID, owner: String? = account()) = if (owner == null) itemId.toString() else "$owner/$itemId"

	fun savedPosition(itemId: UUID): Long? =
		positions().getLong(positionKey(itemId), -1L).takeIf { it >= 0 }
			?: positions().getLong(itemId.toString(), -1L).takeIf { it >= 0 }

	fun savePosition(itemId: UUID, positionMs: Long) = positions().edit().putLong(positionKey(itemId), positionMs).apply()

	// region What was watched from the device, to tell the server
	//
	// A downloaded title can be watched with no connection at all. Where the viewer stopped is noted
	// here and handed to the server the next time it answers, so "continue watching" and the watched
	// marks stay right on every device.

	private fun pending() = context.getSharedPreferences("download_reports", Context.MODE_PRIVATE)
	private var reporting = false

	/** Notes where a downloaded title was left; [finished] when it was watched to the end. */
	fun noteWatched(itemId: UUID, positionMs: Long, finished: Boolean) {
		pending().edit().putString(positionKey(itemId),"${if (finished) 1 else 0}:$positionMs").apply()
		scope.launch { report() }
	}

	/** Sends the notes to the server. Does nothing when there is none; keeps them when it is out of reach. */
	suspend fun report() {
		if (!ready || reporting || Jelly.session.value == null) return
		// Each note goes to the account that watched the title, and waits until it is signed in again
		val account = account()
		val notes = pending().all.filterKeys { !it.contains('/') || it.substringBeforeLast('/') == account }
		if (notes.isEmpty()) return
		reporting = true
		try {
			for ((key, value) in notes) {
				val id = runCatching { UUID.fromString(key.substringAfterLast('/')) }.getOrNull()
				val parts = (value as? String)?.split(':')
				if (id == null || parts?.size != 2) {
					pending().edit().remove(key).apply()
					continue
				}
				val finished = parts[0] == "1"
				val positionMs = parts[1].toLongOrNull() ?: 0L
				val sent = withContext(Dispatchers.IO) {
					runCatching {
						if (finished) Repo.setPlayed(id, true)
						else Jelly.api.playStateApi.reportPlaybackStopped(
							org.jellyfin.sdk.model.api.PlaybackStopInfo(itemId = id, positionTicks = positionMs.msToTicks, failed = false)
						)
					}.isSuccess
				}
				// Out of reach: everything stays for the next time
				if (!sent) return
				android.util.Log.i("EpycJelly", "told the server about a title watched from the device (finished=$finished, at ${positionMs / 1000}s)")
				pending().edit().remove(key).apply()
				if (finished && Settings.smartDownloads) runCatching { rotate(id) }
			}
		} finally {
			reporting = false
		}
	}

	/** Smart downloads: a watched episode leaves the device and the next one of the show takes its place. */
	private suspend fun rotate(watchedId: UUID) {
		val watched = find(watchedId) ?: return
		val episode = watched.meta.item
		val series = episode.seriesId ?: return
		if (episode.type != BaseItemKind.EPISODE) return
		val following = withContext(Dispatchers.IO) {
			Jelly.api.tvShowsApi.getEpisodes(seriesId = series, startItemId = episode.id, limit = 6).content.items
		}.filter { it.id != episode.id }
		val quality = qualities.firstOrNull { watched.meta.quality.startsWith(it.label) } ?: qualities.first()
		following.firstOrNull { find(it.id) == null }?.let { next ->
			// Queued only when nothing ahead is already waiting on the device
			if (following.none { find(it.id) != null }) enqueue(listOf(next), quality)
		}
		remove(watched)
	}

	// endregion

	/** Keeps downloads going while the app is in the background, with their progress in the notifications. */
	class Service : DownloadService(4201, 1000L, CHANNEL, R.string.downloads_channel, 0) {
		override fun getDownloadManager(): DownloadManager {
			init(applicationContext)
			return manager
		}

		override fun getScheduler(): Scheduler = PlatformScheduler(this, 4202)

		override fun getForegroundNotification(downloads: MutableList<Download>, notMetRequirements: Int): Notification {
			init(applicationContext)
			return progressNotification(downloads, notMetRequirements)
		}
	}
}

/** "1,4 Go", "350 Mo". */
fun formatBytes(bytes: Long): String = when {
	bytes >= 1_000_000_000L -> str(R.string.size_gigabytes, java.text.DecimalFormat("0.0").format(bytes / 1_000_000_000.0))
	bytes >= 1_000_000L -> str(R.string.size_megabytes, bytes / 1_000_000L)
	bytes > 0 -> str(R.string.size_kilobytes, (bytes / 1000L).coerceAtLeast(1))
	else -> "—"
}

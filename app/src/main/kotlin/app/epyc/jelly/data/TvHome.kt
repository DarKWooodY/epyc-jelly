package app.epyc.jelly.data

import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import androidx.tvprovider.media.tv.Channel
import androidx.tvprovider.media.tv.ChannelLogoUtils
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.TvContractCompat.WatchNextPrograms
import androidx.tvprovider.media.tv.WatchNextProgram
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.epyc.jelly.MainActivity
import app.epyc.jelly.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import java.util.UUID
import java.util.concurrent.TimeUnit

/** A title the app was asked to open from outside (home screen of the TV). */
object DeepLink {
	data class Target(val itemId: UUID, val play: Boolean)

	var pending by mutableStateOf<Target?>(null)

	/** Set when a download notification was tapped: the app opens on the list of downloads. */
	var openDownloads by mutableStateOf(false)

	/** Set when the music notification was tapped: the app opens on what is playing. */
	var openMusic by mutableStateOf(false)

	/** Set by the link that opens live television. */
	var openLiveTv by mutableStateOf(false)

	/** Debug builds only: behave as a phone or a tablet even on a TV. */
	var asPhone by mutableStateOf(false)

	/** Debug builds only: the screen a test link asked for ("profile", "library:1", "album:<id>"…). */
	var show by mutableStateOf<String?>(null)

	fun uri(itemId: UUID, play: Boolean): Uri = "epycjelly://item/$itemId?play=${if (play) 1 else 0}".toUri()

	fun handle(intent: Intent?) {
		val data = intent?.data ?: return
		if (data.scheme == "epycjelly" && data.host == "downloads") {
			openDownloads = true
			intent.data = null
			return
		}
		if (data.scheme == "epycjelly" && data.host == "livetv") {
			openLiveTv = true
			intent.data = null
			return
		}
		if (data.scheme == "epycjelly" && data.host == "music") {
			openMusic = true
			intent.data = null
			return
		}
		if (data.scheme == "epycjelly" && data.host == "phone" && app.epyc.jelly.BuildConfig.DEBUG) {
			// Test hook of the debug build: a TV emulator resized to a phone or a tablet shows what those devices show
			asPhone = true
			intent.data = null
			return
		}
		if (data.scheme == "epycjelly" && data.host == "show" && app.epyc.jelly.BuildConfig.DEBUG) {
			// Test hook of the debug build: opens a screen directly, to take the pictures of the store
			show = data.pathSegments.joinToString(":")
			intent.data = null
			return
		}
		if (data.scheme == "epycjelly" && data.host == "cast") {
			// Test hook: shows the Cast button where it is normally hidden
			Cast.forced = true
			intent.data = null
			return
		}
		if (data.scheme != "epycjelly" || data.host != "item") return
		val id = runCatching { UUID.fromString(data.lastPathSegment) }.getOrNull() ?: return
		pending = Target(id, data.getQueryParameter("play") == "1")
		// Consumed: a later recreation of the activity must not replay it
		intent.data = null
	}
}

/**
 * Puts the viewer's titles on the home screen of Android TV / Google TV: what is in progress and
 * what comes next go to the system "continue watching" row, and two rows of the app ("À suivre",
 * "Ajouts récents") can be added to the home screen.
 *
 * Devices without that home screen (Fire TV, phones) simply have no provider: every call is guarded.
 */
@SuppressLint("RestrictedApi")
object TvHome {
	private const val STORE = "tv_home"
	private const val WORK_NAME = "tv_home_sync"

	fun supported(context: Context): Boolean =
		context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) &&
			context.packageManager.resolveContentProvider(TvContractCompat.AUTHORITY, 0) != null

	/** Keeps the rows fresh while the app is closed. */
	fun schedule(context: Context) {
		if (!supported(context)) return
		runCatching {
			WorkManager.getInstance(context).enqueueUniquePeriodicWork(
				WORK_NAME,
				ExistingPeriodicWorkPolicy.KEEP,
				PeriodicWorkRequestBuilder<SyncWorker>(2, TimeUnit.HOURS).build(),
			)
		}
	}

	class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
		override suspend fun doWork(): Result {
			if (Jelly.session.value == null) return Result.success()
			return runCatching {
				val resume = Repo.resume()
				val resuming = resume.mapTo(HashSet()) { it.id }
				val nextUp = Repo.nextUp().filter { it.id !in resuming }
				val latest = Repo.views().flatMap { view -> runCatching { Repo.latest(view.id) }.getOrDefault(emptyList()) }
				publish(applicationContext, resume, nextUp, latest)
				Result.success()
			}.getOrElse { Result.retry() }
		}
	}

	/** Removes everything, used when signing out. */
	suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
		if (!supported(context)) return@withContext
		runCatching {
			context.contentResolver.delete(TvContractCompat.PreviewPrograms.CONTENT_URI, null, null)
			context.contentResolver.delete(WatchNextPrograms.CONTENT_URI, null, null)
		}
	}

	suspend fun publish(context: Context, resume: List<BaseItemDto>, nextUp: List<BaseItemDto>, latest: List<BaseItemDto>) =
		withContext(Dispatchers.IO) {
			if (!supported(context)) return@withContext
			runCatching {
				updateWatchNext(context, resume, nextUp)

				context.contentResolver.delete(TvContractCompat.PreviewPrograms.CONTENT_URI, null, null)
				val upNext = channel(context, "up_next", str(R.string.next_up), default = true)
				val recent = channel(context, "recent", str(R.string.recently_added_2), default = false)
				if (upNext != null) insertPreview(context, upNext, (resume + nextUp).take(20), play = true)
				if (recent != null) insertPreview(context, recent, latest.distinctBy { it.id }.take(30), play = false)
			}.onFailure { android.util.Log.w("EpycJelly", "TV home sync failed", it) }
		}

	private fun channel(context: Context, key: String, name: String, default: Boolean): Long? {
		val store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
		val values = Channel.Builder()
			.setType(TvContractCompat.Channels.TYPE_PREVIEW)
			.setDisplayName(name)
			.setAppLinkIntent(Intent(context, MainActivity::class.java))
			.build()
			.toContentValues()

		var uri = store.getString(key, null)?.toUri()
		if (uri != null && context.contentResolver.update(uri, values, null, null) != 1) uri = null
		if (uri == null) {
			uri = context.contentResolver.insert(TvContractCompat.Channels.CONTENT_URI, values) ?: return null
			store.edit { putString(key, uri.toString()) }
			// The system shows one row of an app without asking; the viewer adds the others
			if (default) TvContractCompat.requestChannelBrowsable(context, ContentUris.parseId(uri))
			context.getDrawable(R.mipmap.ic_launcher)?.let {
				ChannelLogoUtils.storeChannelLogo(context, ContentUris.parseId(uri), it.toBitmap(160, 160))
			}
		}
		return ContentUris.parseId(uri)
	}

	private fun BaseItemDto.programType() = when (type) {
		BaseItemKind.EPISODE -> WatchNextPrograms.TYPE_TV_EPISODE
		BaseItemKind.SERIES -> WatchNextPrograms.TYPE_TV_SERIES
		else -> WatchNextPrograms.TYPE_MOVIE
	}

	private fun BaseItemDto.wide() = type == BaseItemKind.EPISODE

	private fun BaseItemDto.art(): Uri? =
		(if (wide()) Img.landscape(this, 960) else Img.poster(this, 720))?.toUri()

	private fun intent(context: Context, item: BaseItemDto, play: Boolean) =
		Intent(Intent.ACTION_VIEW, DeepLink.uri(item.id, play)).setClass(context, MainActivity::class.java)

	private fun insertPreview(context: Context, channelId: Long, items: List<BaseItemDto>, play: Boolean) {
		val rows = items.map { item ->
			PreviewProgram.Builder().apply {
				setChannelId(channelId)
				setType(item.programType())
				setTitle(item.seriesName ?: item.name)
				if (item.type == BaseItemKind.EPISODE) {
					setEpisodeTitle(item.name)
					item.indexNumber?.takeIf { it > 0 }?.let { setEpisodeNumber(it) }
					item.parentIndexNumber?.takeIf { it > 0 }?.let { setSeasonNumber(it) }
				}
				setDescription(item.overview)
				item.art()?.let { setPosterArtUri(it) }
				setPosterArtAspectRatio(
					if (item.wide()) TvContractCompat.PreviewPrograms.ASPECT_RATIO_16_9
					else TvContractCompat.PreviewPrograms.ASPECT_RATIO_MOVIE_POSTER
				)
				item.runTimeTicks?.let { setDurationMillis(it.ticksToMs.toInt()) }
				item.userData?.playbackPositionTicks?.takeIf { it > 0 }?.let { setLastPlaybackPositionMillis(it.ticksToMs.toInt()) }
				setIntent(intent(context, item, play))
				setInternalProviderId(item.id.toString())
			}.build().toContentValues()
		}
		if (rows.isNotEmpty()) context.contentResolver.bulkInsert(TvContractCompat.PreviewPrograms.CONTENT_URI, rows.toTypedArray())
	}

	private fun updateWatchNext(context: Context, resume: List<BaseItemDto>, nextUp: List<BaseItemDto>) {
		// A title the viewer removed from the system row stays removed
		val dismissed = HashSet<String>()
		context.contentResolver.query(WatchNextPrograms.CONTENT_URI, WatchNextProgram.PROJECTION, null, null, null)?.use { cursor ->
			while (cursor.moveToNext()) {
				val program = WatchNextProgram.fromCursor(cursor)
				val stillWanted = (resume + nextUp).any { it.id.toString() == program.internalProviderId }
				if (!program.isBrowsable && stillWanted) dismissed += program.internalProviderId.orEmpty()
				else context.contentResolver.delete(TvContractCompat.buildWatchNextProgramUri(program.id), null, null)
			}
		}

		val now = System.currentTimeMillis()
		fun program(item: BaseItemDto, index: Int, continuing: Boolean) = WatchNextProgram.Builder().apply {
			setInternalProviderId(item.id.toString())
			setType(item.programType())
			setWatchNextType(if (continuing) WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE else WatchNextPrograms.WATCH_NEXT_TYPE_NEXT)
			// Keeps the order of the app: the first title is the most recent engagement
			setLastEngagementTimeUtcMillis(now - index * 60_000L)
			setTitle(item.seriesName ?: item.name)
			if (item.type == BaseItemKind.EPISODE) {
				setEpisodeTitle(item.name)
				item.indexNumber?.takeIf { it > 0 }?.let { setEpisodeNumber(it) }
				item.parentIndexNumber?.takeIf { it > 0 }?.let { setSeasonNumber(it) }
			}
			setDescription(item.overview)
			item.art()?.let { setPosterArtUri(it) }
			setPosterArtAspectRatio(if (item.wide()) WatchNextPrograms.ASPECT_RATIO_16_9 else WatchNextPrograms.ASPECT_RATIO_MOVIE_POSTER)
			item.runTimeTicks?.let { setDurationMillis(it.ticksToMs.toInt()) }
			if (continuing) setLastPlaybackPositionMillis((item.userData?.playbackPositionTicks ?: 0).ticksToMs.toInt())
			setIntent(intent(context, item, play = true))
		}.build().toContentValues()

		val rows = resume.mapIndexed { index, item -> item to program(item, index, continuing = true) } +
			nextUp.mapIndexed { index, item -> item to program(item, resume.size + index, continuing = false) }
		val fresh = rows.filter { (item, _) -> item.id.toString() !in dismissed }.map { it.second }
		if (fresh.isNotEmpty()) context.contentResolver.bulkInsert(WatchNextPrograms.CONTENT_URI, fresh.toTypedArray())
	}
}

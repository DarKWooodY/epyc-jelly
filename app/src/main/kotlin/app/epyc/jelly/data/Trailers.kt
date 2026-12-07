package app.epyc.jelly.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import app.epyc.jelly.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.BaseItemDto
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/** Trailers the server only knows by their YouTube address, opened on the very video in the YouTube app. */
object Trailers {
	private val youtubeId = Regex("""(?:youtube\.com/(?:watch\?(?:.*&)?v=|embed/|shorts/|v/)|youtu\.be/)([A-Za-z0-9_-]{11})""")

	/** Videos already asked about: a page opened again does not ask YouTube twice. */
	private val known = ConcurrentHashMap<String, Boolean>()

	/** YouTube video ids of the trailers the server knows for a title, in its order. */
	private fun ids(item: BaseItemDto): List<String> =
		item.remoteTrailers.orEmpty()
			.mapNotNull { trailer -> trailer.url?.let { youtubeId.find(it)?.groupValues?.get(1) } }
			.distinct()

	/**
	 * The first trailer of a title that can still be watched on YouTube, or null. Trailers are often
	 * taken down or made private after a while: those are skipped, so no button leads nowhere.
	 */
	suspend fun available(item: BaseItemDto): String? = withContext(Dispatchers.IO) {
		ids(item).take(4).firstOrNull { id -> known.getOrPut(id) { playable(id) } }
	}

	/** Asks YouTube whether the video exists and can be watched by anyone. */
	private fun playable(id: String): Boolean = runCatching {
		// The light answer first: 200 means public and watchable, 404 means gone
		when (get("https://www.youtube.com/oembed?format=json&url=https://www.youtube.com/watch?v=$id").first) {
			200 -> true
			404, 400 -> false
			// 401/403: private, or only its embedding is refused: the video page settles it
			else -> {
				val (code, page) = get("https://www.youtube.com/watch?v=$id&hl=en")
				code == 200 && page.contains("\"playabilityStatus\":{\"status\":\"OK\"")
			}
		}
	}.getOrDefault(false)

	private fun get(address: String): Pair<Int, String> {
		val connection = URL(address).openConnection() as HttpURLConnection
		return try {
			connection.connectTimeout = 6_000
			connection.readTimeout = 8_000
			// Skips the cookie consent page shown in Europe, which would hide the answer
			connection.setRequestProperty("Cookie", "SOCS=CAI")
			connection.setRequestProperty("Accept-Language", "en")
			val code = connection.responseCode
			val body = if (code == 200) connection.inputStream.bufferedReader().use { it.readText() } else ""
			code to body
		} finally {
			connection.disconnect()
		}
	}

	/**
	 * Opens the video itself: in the YouTube app of the TV (Android TV / Google TV, Fire TV) or of the
	 * phone, named outright so it plays the trailer instead of stopping on its home screen.
	 */
	fun open(context: Context, id: String) {
		val web = Uri.parse("https://www.youtube.com/watch?v=$id")
		val tries = buildList {
			for (app in listOf("com.google.android.youtube.tv", "com.amazon.firetv.youtube", "com.google.android.youtube")) {
				if (installed(context, app)) {
					add(Intent(Intent.ACTION_VIEW, web).setPackage(app).putExtra("force_fullscreen", true))
				}
			}
			add(Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$id")).putExtra("force_fullscreen", true))
			add(Intent(Intent.ACTION_VIEW, web))
		}
		for (intent in tries) {
			try {
				context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
				return
			} catch (_: ActivityNotFoundException) {
			} catch (_: SecurityException) {
			}
		}
		SyncPlay.notice = str(R.string.no_app_for_trailer)
	}

	private fun installed(context: Context, app: String) = runCatching {
		context.packageManager.getPackageInfo(app, 0)
		true
	}.getOrDefault(false)
}

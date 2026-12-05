package app.epyc.jelly.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.epyc.jelly.R
import org.jellyfin.sdk.model.api.BaseItemDto

/** Trailers the server only knows by address (YouTube, mostly), opened in the app that plays them. */
object Trailers {
	private val youtubeId = Regex("""(?:youtube\.com/(?:watch\?(?:.*&)?v=|embed/|shorts/|v/)|youtu\.be/)([A-Za-z0-9_-]{11})""")

	/** The first trailer address of a title, if the server has one. */
	fun remote(item: BaseItemDto): String? =
		item.remoteTrailers?.mapNotNull { it.url?.takeIf(String::isNotBlank) }?.let { urls ->
			// A YouTube link first: it opens straight in the YouTube app of the TV or phone
			urls.firstOrNull { youtubeId.containsMatchIn(it) } ?: urls.firstOrNull()
		}

	/**
	 * Opens the trailer: the YouTube app when it is there (TV, phone or Fire TV build), otherwise
	 * whatever handles the web address. Says so when nothing on the device can play it.
	 */
	fun open(context: Context, url: String) {
		val id = youtubeId.find(url)?.groupValues?.get(1)
		val tries = buildList {
			if (id != null) add(Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$id")))
			add(Intent(Intent.ACTION_VIEW, Uri.parse(id?.let { "https://www.youtube.com/watch?v=$it" } ?: url)))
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
}

package app.epyc.jelly.data

import app.epyc.jelly.R
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private const val TICKS_PER_MS = 10_000L
private const val TICKS_PER_MINUTE = 600_000_000L

val Long.ticksToMs: Long get() = this / TICKS_PER_MS
val Long.msToTicks: Long get() = this * TICKS_PER_MS

fun formatRuntime(ticks: Long?): String? {
	if (ticks == null || ticks <= 0) return null
	val minutes = (ticks / TICKS_PER_MINUTE).toInt()
	val h = minutes / 60
	val m = minutes % 60
	return when {
		h > 0 && m > 0 -> "${h} h ${m} min"
		h > 0 -> "${h} h"
		else -> "${maxOf(m, 1)} min"
	}
}

fun formatClock(ms: Long): String {
	val total = (ms / 1000).coerceAtLeast(0)
	val h = total / 3600
	val m = (total % 3600) / 60
	val s = total % 60
	return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** "S1 · E2" for episodes, null otherwise. */
fun BaseItemDto.episodeCode(): String? {
	if (type != BaseItemKind.EPISODE) return null
	val season = parentIndexNumber
	val episode = indexNumber
	return when {
		season != null && episode != null -> "S$season · E$episode"
		episode != null -> str(R.string.episode_number, episode)
		else -> null
	}
}

/** Progress between 0 and 1, or null when the item was not started. */
fun BaseItemDto.progress(): Float? {
	val percent = userData?.playedPercentage ?: return null
	if (percent <= 0.0) return null
	return (percent / 100.0).toFloat().coerceIn(0f, 1f)
}

fun BaseItemDto.remainingLabel(): String? {
	val total = runTimeTicks ?: return null
	val position = userData?.playbackPositionTicks ?: 0
	if (position <= 0) return null
	val minutes = ((total - position) / TICKS_PER_MINUTE).toInt().coerceAtLeast(1)
	return if (minutes >= 60) str(R.string.hours_minutes_left, minutes / 60, minutes % 60) else str(R.string.minutes_left, minutes)
}

fun BaseItemDto.endsAt(): String? {
	val total = runTimeTicks ?: return null
	val position = userData?.playbackPositionTicks ?: 0
	val remainingSeconds = (total - position) / 10_000_000L
	val end = LocalTime.now().plusSeconds(remainingSeconds)
	return str(R.string.ends_at, end.format(DateTimeFormatter.ofPattern("HH:mm")))
}

/** Title shown as the main line of a card. */
fun BaseItemDto.displayTitle(): String = when (type) {
	BaseItemKind.EPISODE, BaseItemKind.SEASON -> seriesName ?: name.orEmpty()
	else -> name.orEmpty()
}

/** Second line of a card. */
fun BaseItemDto.displaySubtitle(): String? = when (type) {
	BaseItemKind.EPISODE -> listOfNotNull(episodeCode(), name).joinToString(" — ")
	BaseItemKind.SEASON -> name
	BaseItemKind.SERIES -> listOfNotNull(
		productionYear?.toString(),
		childCount?.takeIf { it > 0 }?.let { counted(it, R.string.one_season, R.string.seasons) },
	).joinToString(" · ").ifEmpty { null }
	else -> productionYear?.toString()
}

/** "1 film" or "3 films": the right sentence for [count], with the number in it. */
fun counted(count: Int, one: Int, many: Int): String = str(if (count == 1) one else many, count)

/** A text of the app in the language of the device, with its [args] filled in when it has any. */
fun str(id: Int, vararg args: Any?): String {
	val resources = Jelly.appContext.resources
	return if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
}

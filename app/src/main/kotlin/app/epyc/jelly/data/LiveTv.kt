package app.epyc.jelly.data

import org.jellyfin.sdk.api.client.extensions.liveTvApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SeriesTimerInfoDto
import org.jellyfin.sdk.model.api.TimerInfoDto
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/** Live television of the server: channels, what is on, the guide, recordings and what is set to record. */
object LiveTv {
	private val api get() = Jelly.api
	private val userId get() = Jelly.session.value?.userId

	/** The channels as last read, in their order: lets the player move to the one before or after. */
	var known: List<BaseItemDto> = emptyList()
		private set

	/** Every channel, favourites first, each with the programme on right now. */
	suspend fun channels(): List<BaseItemDto> = api.liveTvApi.getLiveTvChannels(
		userId = userId,
		addCurrentProgram = true,
		enableFavoriteSorting = true,
		enableUserData = true,
		fields = listOf(ItemFields.OVERVIEW),
	).content.items.also { known = it }

	/** The channel [step] places after [channelId] (before when negative), going round at the ends. */
	suspend fun neighbour(channelId: UUID, step: Int): BaseItemDto? {
		if (known.isEmpty()) runCatching { channels() }
		val at = known.indexOfFirst { it.id == channelId }
		if (at < 0 || known.size < 2) return null
		return known[((at + step) % known.size + known.size) % known.size]
	}

	/** What [channelId] shows right now, when the server has a guide for it. */
	fun nowOn(channelId: UUID): BaseItemDto? = known.firstOrNull { it.id == channelId }?.currentProgram?.takeIf { it.airProgress() != null }

	/** What [channelIds] show from now and for the next [hours] hours, in the order it airs. */
	suspend fun guide(channelIds: List<UUID>, hours: Long = 12): Map<UUID, List<BaseItemDto>> {
		if (channelIds.isEmpty()) return emptyMap()
		val now = LocalDateTime.now()
		return api.liveTvApi.getLiveTvPrograms(
			channelIds = channelIds,
			userId = userId,
			minEndDate = now,
			maxStartDate = now.plusHours(hours),
			sortBy = listOf(ItemSortBy.START_DATE),
			fields = listOf(ItemFields.OVERVIEW),
			enableTotalRecordCount = false,
			enableUserData = false,
			limit = 4000,
		).content.items.filter { it.channelId != null }.groupBy { it.channelId!! }
	}

	suspend fun recordings(): List<BaseItemDto> = api.liveTvApi.getRecordings(
		userId = userId,
		fields = listOf(ItemFields.OVERVIEW),
		enableTotalRecordCount = false,
		limit = 300,
	).content.items

	suspend fun timers(): List<TimerInfoDto> = api.liveTvApi.getTimers().content.items.sortedBy { it.startDate }

	suspend fun seriesTimers(): List<SeriesTimerInfoDto> = api.liveTvApi.getSeriesTimers().content.items

	/** Records one programme, with the margins the server is set up with. */
	suspend fun record(programId: String) {
		val base = api.liveTvApi.getDefaultTimer(programId).content
		api.liveTvApi.createTimer(
			TimerInfoDto(
				id = base.id,
				type = base.type,
				serverId = base.serverId,
				externalId = base.externalId,
				channelId = base.channelId,
				externalChannelId = base.externalChannelId,
				channelName = base.channelName,
				channelPrimaryImageTag = base.channelPrimaryImageTag,
				programId = base.programId,
				externalProgramId = base.externalProgramId,
				name = base.name,
				overview = base.overview,
				startDate = base.startDate,
				endDate = base.endDate,
				serviceName = base.serviceName,
				priority = base.priority,
				prePaddingSeconds = base.prePaddingSeconds,
				postPaddingSeconds = base.postPaddingSeconds,
				isPrePaddingRequired = base.isPrePaddingRequired,
				parentBackdropItemId = base.parentBackdropItemId,
				parentBackdropImageTags = base.parentBackdropImageTags,
				isPostPaddingRequired = base.isPostPaddingRequired,
				keepUntil = base.keepUntil,
			)
		)
	}

	/** Records every episode of the series this programme belongs to. */
	suspend fun recordSeries(programId: String) {
		api.liveTvApi.createSeriesTimer(api.liveTvApi.getDefaultTimer(programId).content)
	}

	suspend fun cancel(timerId: String) {
		api.liveTvApi.cancelTimer(timerId)
	}

	suspend fun cancelSeries(timerId: String) {
		api.liveTvApi.cancelSeriesTimer(timerId)
	}

	suspend fun deleteRecording(id: UUID) {
		api.liveTvApi.deleteRecording(id)
	}
}

private val hourFormat = DateTimeFormatter.ofPattern("HH:mm")
private val dayFormat get() = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())

fun LocalDateTime.clock(): String = format(hourFormat)

/** "20:50 – 22:35", or with the day in front when it is not today. */
fun airTime(start: LocalDateTime?, end: LocalDateTime?): String? {
	start ?: return null
	val day = if (start.toLocalDate() == java.time.LocalDate.now()) "" else start.format(dayFormat) + " · "
	return day + start.clock() + (end?.let { " – " + it.clock() } ?: "")
}

/** How far a programme on air is, from 0 to 1; null when it is not on now. */
fun BaseItemDto.airProgress(): Float? {
	val start = startDate ?: return null
	val end = endDate ?: return null
	val now = LocalDateTime.now()
	if (now.isBefore(start) || now.isAfter(end)) return null
	val total = java.time.Duration.between(start, end).seconds.coerceAtLeast(1)
	return (java.time.Duration.between(start, now).seconds.toFloat() / total).coerceIn(0f, 1f)
}

/** "Série · S2 · E4 — Titre" style second line of a programme. */
fun BaseItemDto.programLine(): String? =
	listOfNotNull(episodeCode(), episodeTitle?.takeIf { it.isNotBlank() && it != name }).joinToString(" — ").ifEmpty { null }

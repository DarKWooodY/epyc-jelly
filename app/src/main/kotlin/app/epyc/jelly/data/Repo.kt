package app.epyc.jelly.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.jellyfin.sdk.api.client.extensions.genresApi
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.client.extensions.userViewsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.SortOrder
import java.util.UUID

/** Thin layer over the Jellyfin SDK with the queries used by the UI. */
object Repo {
	private val api get() = Jelly.api

	private val fields = listOf(
		ItemFields.OVERVIEW,
		ItemFields.PRIMARY_IMAGE_ASPECT_RATIO,
		ItemFields.GENRES,
		ItemFields.CHILD_COUNT,
	)

	// Home rows also carry the streams of each title, for the quality badges of the highlighted one
	private val richFields = fields + listOf(ItemFields.MEDIA_SOURCES, ItemFields.MEDIA_STREAMS)

	suspend fun views(): List<BaseItemDto> =
		api.userViewsApi.getUserViews(includeHidden = false).content.items

	/** Titles the viewer stopped in the middle of. */
	suspend fun resume(): List<BaseItemDto> = runCatching {
		api.itemsApi.getResumeItems(
			fields = richFields,
			limit = 24,
			mediaTypes = listOf(MediaType.VIDEO),
		).content.items
	}.onFailure { android.util.Log.w("EpycJelly", "Resume items failed", it) }.getOrDefault(emptyList())

	/** The next episode of every show being followed. */
	suspend fun nextUp(): List<BaseItemDto> = runCatching {
		api.tvShowsApi.getNextUp(
			fields = richFields,
			limit = 24,
			enableResumable = false,
		).content.items
	}.onFailure { android.util.Log.w("EpycJelly", "Next up failed", it) }.getOrDefault(emptyList())

	suspend fun latest(parentId: UUID): List<BaseItemDto> =
		api.userLibraryApi.getLatestMedia(
			parentId = parentId,
			fields = richFields,
			limit = 20,
			groupItems = true,
		).content

	suspend fun item(id: UUID): BaseItemDto =
		api.userLibraryApi.getItem(itemId = id).content

	suspend fun seasons(seriesId: UUID): List<BaseItemDto> =
		api.tvShowsApi.getSeasons(seriesId = seriesId, fields = fields).content.items

	suspend fun episodes(seriesId: UUID, seasonId: UUID): List<BaseItemDto> =
		api.tvShowsApi.getEpisodes(seriesId = seriesId, seasonId = seasonId, fields = fields).content.items

	suspend fun nextUpFor(seriesId: UUID): BaseItemDto? = runCatching {
		api.tvShowsApi.getNextUp(seriesId = seriesId, fields = richFields, limit = 1).content.items.firstOrNull()
	}.getOrNull()

	suspend fun similar(id: UUID): List<BaseItemDto> = runCatching {
		api.libraryApi.getSimilarItems(itemId = id, limit = 16, fields = fields).content.items
	}.getOrDefault(emptyList())

	suspend fun localTrailers(id: UUID): List<BaseItemDto> = runCatching {
		api.userLibraryApi.getLocalTrailers(itemId = id).content
	}.getOrDefault(emptyList())

	data class Page(val items: List<BaseItemDto>, val total: Int)

	enum class LibrarySort(val label: String, val by: ItemSortBy, val order: SortOrder) {
		NAME("Nom", ItemSortBy.SORT_NAME, SortOrder.ASCENDING),
		ADDED("Ajout récent", ItemSortBy.DATE_CREATED, SortOrder.DESCENDING),
		RELEASE("Date de sortie", ItemSortBy.PREMIERE_DATE, SortOrder.DESCENDING),
		RATING("Meilleures notes", ItemSortBy.COMMUNITY_RATING, SortOrder.DESCENDING),
		PLAYED("Vus récemment", ItemSortBy.DATE_PLAYED, SortOrder.DESCENDING),
		RANDOM("Au hasard", ItemSortBy.RANDOM, SortOrder.ASCENDING),
	}

	enum class LibraryFilter(val label: String) {
		ALL("Tout"),
		UNPLAYED("Non vus"),
		FAVORITES("Favoris"),
	}

	suspend fun genres(view: BaseItemDto): List<String> = runCatching {
		api.genresApi.getGenres(parentId = view.id).content.items.mapNotNull { it.name }
	}.getOrDefault(emptyList())

	suspend fun libraryItems(
		view: BaseItemDto,
		startIndex: Int,
		limit: Int,
		sort: LibrarySort = LibrarySort.NAME,
		filter: LibraryFilter = LibraryFilter.ALL,
		genre: String? = null,
		letter: String? = null,
	): Page {
		val types = when (view.collectionType) {
			CollectionType.MOVIES -> listOf(BaseItemKind.MOVIE)
			CollectionType.TVSHOWS -> listOf(BaseItemKind.SERIES)
			CollectionType.BOXSETS -> listOf(BaseItemKind.BOX_SET)
			CollectionType.MUSIC -> listOf(BaseItemKind.MUSIC_ALBUM)
			else -> null
		}
		val result = api.itemsApi.getItems(
			parentId = view.id,
			recursive = types != null,
			includeItemTypes = types,
			sortBy = listOf(sort.by),
			sortOrder = listOf(sort.order),
			filters = if (filter == LibraryFilter.UNPLAYED) listOf(ItemFilter.IS_UNPLAYED) else null,
			isFavorite = if (filter == LibraryFilter.FAVORITES) true else null,
			genres = genre?.let { listOf(it) },
			// "#" stands for everything filed before the letter A (digits, symbols)
			nameStartsWith = letter?.takeIf { it != "#" },
			nameLessThan = if (letter == "#") "A" else null,
			startIndex = startIndex,
			limit = limit,
			fields = richFields,
		).content
		return Page(result.items, result.totalRecordCount)
	}

	/** Tracks of an album, in the order of the record (disc, then track number). */
	suspend fun tracks(albumId: UUID): List<BaseItemDto> =
		api.itemsApi.getItems(
			parentId = albumId,
			includeItemTypes = listOf(BaseItemKind.AUDIO),
			sortBy = listOf(ItemSortBy.PARENT_INDEX_NUMBER, ItemSortBy.INDEX_NUMBER, ItemSortBy.SORT_NAME),
			fields = fields,
		).content.items

	suspend fun children(parentId: UUID): List<BaseItemDto> =
		api.itemsApi.getItems(
			parentId = parentId,
			sortBy = listOf(ItemSortBy.SORT_NAME),
			fields = fields,
		).content.items

	suspend fun byPerson(personId: UUID): List<BaseItemDto> =
		api.itemsApi.getItems(
			personIds = listOf(personId),
			recursive = true,
			includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
			sortBy = listOf(ItemSortBy.PREMIERE_DATE),
			sortOrder = listOf(SortOrder.DESCENDING),
			fields = fields,
		).content.items

	suspend fun search(query: String): List<BaseItemDto> =
		api.itemsApi.getItems(
			searchTerm = query,
			recursive = true,
			includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.EPISODE, BaseItemKind.BOX_SET),
			limit = 48,
			fields = fields,
		).content.items

	suspend fun setFavorite(id: UUID, favorite: Boolean) {
		if (favorite) api.userLibraryApi.markFavoriteItem(itemId = id)
		else api.userLibraryApi.unmarkFavoriteItem(itemId = id)
	}

	suspend fun setPlayed(id: UUID, played: Boolean) {
		if (played) api.playStateApi.markPlayedItem(itemId = id)
		else api.playStateApi.markUnplayedItem(itemId = id)
	}
}

/** Image URL helpers. Everything returns null when the item has no suitable artwork. */
object Img {
	private val api get() = Jelly.api

	private fun url(itemId: UUID, type: ImageType, tag: String?, maxWidth: Int? = null, maxHeight: Int? = null, index: Int? = null) =
		api.imageApi.getItemImageUrl(
			itemId = itemId,
			imageType = type,
			tag = tag,
			maxWidth = maxWidth,
			maxHeight = maxHeight,
			imageIndex = index,
			quality = 90,
		)

	/** Square cover of an album, or of the album a track belongs to. */
	fun cover(item: BaseItemDto, size: Int = 480): String? {
		val own = item.imageTags?.get(ImageType.PRIMARY)
		if (own != null) return url(item.id, ImageType.PRIMARY, own, maxHeight = size)
		val albumId = item.albumId
		val albumTag = item.albumPrimaryImageTag
		if (albumId != null && albumTag != null) return url(albumId, ImageType.PRIMARY, albumTag, maxHeight = size)
		return null
	}

	fun primary(item: BaseItemDto, maxHeight: Int = 520): String? {
		val tag = item.imageTags?.get(ImageType.PRIMARY)
		if (tag != null) return url(item.id, ImageType.PRIMARY, tag, maxHeight = maxHeight)
		val seriesId = item.seriesId
		val seriesTag = item.seriesPrimaryImageTag
		if (seriesId != null && seriesTag != null) return url(seriesId, ImageType.PRIMARY, seriesTag, maxHeight = maxHeight)
		return null
	}

	/** Poster of the show for episodes, own poster otherwise. */
	fun poster(item: BaseItemDto, maxHeight: Int = 520): String? {
		val seriesId = item.seriesId
		val seriesTag = item.seriesPrimaryImageTag
		if (item.type == BaseItemKind.EPISODE && seriesId != null && seriesTag != null) {
			return url(seriesId, ImageType.PRIMARY, seriesTag, maxHeight = maxHeight)
		}
		return primary(item, maxHeight)
	}

	fun backdrop(item: BaseItemDto, maxWidth: Int = 1920): String? {
		item.backdropImageTags?.firstOrNull()?.let {
			return url(item.id, ImageType.BACKDROP, it, maxWidth = maxWidth, index = 0)
		}
		val parentId = item.parentBackdropItemId
		val parentTag = item.parentBackdropImageTags?.firstOrNull()
		if (parentId != null && parentTag != null) return url(parentId, ImageType.BACKDROP, parentTag, maxWidth = maxWidth, index = 0)
		return null
	}

	fun logo(item: BaseItemDto, maxWidth: Int = 640): String? {
		item.imageTags?.get(ImageType.LOGO)?.let { return url(item.id, ImageType.LOGO, it, maxWidth = maxWidth) }
		val parentId = item.parentLogoItemId
		val parentTag = item.parentLogoImageTag
		if (parentId != null && parentTag != null) return url(parentId, ImageType.LOGO, parentTag, maxWidth = maxWidth)
		return null
	}

	/** A 16:9 picture for landscape cards. */
	fun landscape(item: BaseItemDto, maxWidth: Int = 720): String? {
		if (item.type == BaseItemKind.EPISODE) {
			item.imageTags?.get(ImageType.PRIMARY)?.let { return url(item.id, ImageType.PRIMARY, it, maxWidth = maxWidth) }
		}
		item.imageTags?.get(ImageType.THUMB)?.let { return url(item.id, ImageType.THUMB, it, maxWidth = maxWidth) }
		backdrop(item, maxWidth)?.let { return it }
		val thumbParent = item.parentThumbItemId
		val thumbTag = item.parentThumbImageTag
		if (thumbParent != null && thumbTag != null) return url(thumbParent, ImageType.THUMB, thumbTag, maxWidth = maxWidth)
		return primary(item)
	}

	fun person(id: UUID, tag: String?): String? =
		tag?.let { url(id, ImageType.PRIMARY, it, maxHeight = 320) }
}

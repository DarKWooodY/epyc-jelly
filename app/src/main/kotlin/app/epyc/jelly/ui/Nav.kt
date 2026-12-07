package app.epyc.jelly.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import app.epyc.jelly.ui.components.FocusMemory
import app.epyc.jelly.data.SyncPlay
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import java.util.UUID

sealed interface GridSource {
	val title: String

	/** A library (user view). */
	data class Library(val view: BaseItemDto) : GridSource {
		override val title get() = view.name.orEmpty()
	}

	/** Direct children of a folder, collection or playlist. */
	data class Children(val parent: BaseItemDto) : GridSource {
		override val title get() = parent.name.orEmpty()
	}

	/** Everything a person took part in. */
	data class Person(val id: UUID, val name: String) : GridSource {
		override val title get() = name
	}
}

sealed interface Screen {
	data object Home : Screen
	data object Search : Screen
	data object Profile : Screen
	data object QuickConnect : Screen
	data object Activity : Screen
	data object Downloads : Screen
	data object CastRemote : Screen
	data class Album(val id: UUID) : Screen
	data class Artist(val id: UUID) : Screen
	data class MusicBrowse(val viewId: UUID, val title: String, val kind: String) : Screen
	data object Music : Screen
	data object LiveTv : Screen
	data object About : Screen
	data class Grid(val source: GridSource) : Screen
	data class Details(val id: UUID) : Screen
	data class Player(val itemId: UUID, val fromStart: Boolean = false, val syncStartTicks: Long? = null) : Screen

	/** Photos of a folder, full screen, starting on one of them. */
	data class Photos(val folderId: UUID?, val startId: UUID?, val autoplay: Boolean = false) : Screen
}

/** Something the viewer asked to download: the titles are fetched when the quality dialog opens. */
class DownloadTarget(val title: String, val load: suspend () -> List<BaseItemDto>)

class Entry(val screen: Screen) {
	val id: Int = nextId++
	val focus = FocusMemory()

	/** What the screen loaded, found again when the viewer comes back to it. */
	val kept = HashMap<String, Any?>()

	private companion object {
		var nextId = 0
	}
}

class Navigator {
	val stack = mutableStateListOf(Entry(Screen.Home))
	val current: Entry get() = stack.last()
	var onRemoved: (Entry) -> Unit = {}

	/** Title whose options menu is open, if any. */
	var menuItem by mutableStateOf<BaseItemDto?>(null)

	/** Grows whenever a title was marked played or favourite, so open screens reload what they show. */
	var dataVersion by mutableStateOf(0)

	fun push(screen: Screen) {
		stack.add(Entry(screen))
	}

	/** Replaces the current screen, used to chain from one player to the next. */
	fun replace(screen: Screen) {
		val removed = stack.removeAt(stack.lastIndex)
		stack.add(Entry(screen))
		onRemoved(removed)
	}

	fun pop(): Boolean {
		if (stack.size <= 1) return false
		val removed = stack.removeAt(stack.lastIndex)
		current.focus.restore = true
		onRemoved(removed)
		return true
	}

	fun home() {
		while (stack.size > 1) onRemoved(stack.removeAt(stack.lastIndex))
		current.focus.restore = true
	}

	/** Opens the screen that fits an item best. */
	fun open(item: BaseItemDto, folderId: UUID? = null) {
		when (item.type) {
			BaseItemKind.SEASON -> push(Screen.Details(item.seriesId ?: item.id))
			// A playlist of music is a list of tracks like an album; one of films is a wall of posters
			BaseItemKind.PLAYLIST ->
				if (item.mediaType == org.jellyfin.sdk.model.api.MediaType.VIDEO) push(Screen.Grid(GridSource.Children(item))) else push(Screen.Album(item.id))
			BaseItemKind.MUSIC_ARTIST -> push(Screen.Artist(item.id))
			BaseItemKind.BOX_SET,
			BaseItemKind.FOLDER,
			BaseItemKind.PHOTO_ALBUM -> push(Screen.Grid(GridSource.Children(item)))
			BaseItemKind.COLLECTION_FOLDER,
			BaseItemKind.USER_VIEW ->
				if (item.collectionType == org.jellyfin.sdk.model.api.CollectionType.LIVETV) push(Screen.LiveTv) else push(Screen.Grid(GridSource.Library(item)))
			// A channel has no page of its own: it plays. A programme leads to its channel.
			BaseItemKind.TV_CHANNEL, BaseItemKind.LIVE_TV_CHANNEL -> play(item)
			BaseItemKind.PROGRAM, BaseItemKind.TV_PROGRAM, BaseItemKind.LIVE_TV_PROGRAM ->
				item.channelId?.let { push(Screen.Player(it, fromStart = true)) } ?: push(Screen.Details(item.id))
			BaseItemKind.MUSIC_ALBUM -> push(Screen.Album(item.id))
			BaseItemKind.AUDIO -> play(item)
			// A photo has nothing to play: it opens full screen among the others of its folder
			// The folder the viewer was browsing comes first: list results do not always carry the parent
			BaseItemKind.PHOTO -> push(Screen.Photos(folderId ?: item.parentId, item.id))
			// A home video (photo or home video library) opens on its picture in the viewer of its folder:
			// OK plays it, left and right reach the photos and videos around it
			BaseItemKind.VIDEO -> if (folderId != null) push(Screen.Photos(folderId, item.id)) else play(item)
			else -> push(Screen.Details(item.id))
		}
	}

	fun play(item: BaseItemDto, fromStart: Boolean = false) {
		if (item.type == BaseItemKind.AUDIO) {
			app.epyc.jelly.data.Music.play(app.epyc.jelly.data.Jelly.appContext, listOf(item))
			if (current.screen != Screen.Music) push(Screen.Music)
			return
		}
		if (item.type == BaseItemKind.MUSIC_ALBUM) {
			push(Screen.Album(item.id))
			return
		}
		// Photos are shown, not streamed: the player would only get a refusal from the server
		if (item.type == BaseItemKind.PHOTO) {
			push(Screen.Photos(item.parentId, item.id))
			return
		}
		if (item.type == BaseItemKind.PHOTO_ALBUM) {
			push(Screen.Photos(item.id, null))
			return
		}
		// In a group the title is proposed to everyone: the server then opens it on every member
		if (SyncPlay.active) {
			SyncPlay.requestPlay(item.id, if (fromStart) 0L else item.userData?.playbackPositionTicks ?: 0L)
		} else if (app.epyc.jelly.data.Cast.connected || app.epyc.jelly.data.Cast.forced) {
			// Connected to a TV: the title plays there and this device shows the remote
			app.epyc.jelly.data.Cast.play(app.epyc.jelly.data.Jelly.appContext, item, fromStart)
			if (current.screen != Screen.CastRemote) push(Screen.CastRemote)
		} else {
			push(Screen.Player(item.id, fromStart))
		}
	}

	/** True while the "cast to a TV" panel is open. */
	var castPanel by mutableStateOf(false)

	/** What the download dialog is asking about, if it is open. */
	var downloadTarget by mutableStateOf<DownloadTarget?>(null)

	/** True while the "watch together" panel is open. */
	var syncPanel by mutableStateOf(false)
}

val LocalNav = staticCompositionLocalOf<Navigator> { error("No navigator") }

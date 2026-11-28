package app.epyc.jelly.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.offline.Download
import app.epyc.jelly.data.Downloads
import app.epyc.jelly.data.Repo
import app.epyc.jelly.data.Settings
import app.epyc.jelly.data.artistLine
import app.epyc.jelly.data.displaySubtitle
import app.epyc.jelly.data.displayTitle
import app.epyc.jelly.data.formatBytes
import app.epyc.jelly.ui.DownloadTarget
import app.epyc.jelly.ui.LocalNav
import app.epyc.jelly.ui.Screen
import app.epyc.jelly.ui.components.Focusable
import app.epyc.jelly.ui.components.NetImage
import app.epyc.jelly.ui.components.Option
import app.epyc.jelly.ui.components.OptionsDialog
import app.epyc.jelly.ui.components.PillButton
import app.epyc.jelly.ui.theme.Abyss
import app.epyc.jelly.ui.theme.Edge
import app.epyc.jelly.ui.theme.LocalLayout
import app.epyc.jelly.ui.theme.T
import app.epyc.jelly.ui.theme.Type
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind

/** What "download" means for an item: itself, or every episode of the show. Null when it cannot be downloaded. */
fun downloadTargetFor(item: BaseItemDto): DownloadTarget? = when (item.type) {
	BaseItemKind.MOVIE, BaseItemKind.EPISODE, BaseItemKind.VIDEO -> DownloadTarget(item.displayTitle()) { listOf(Repo.item(item.id)) }
	BaseItemKind.SERIES -> DownloadTarget("${item.name.orEmpty()} · série complète") {
		Repo.seasons(item.id).flatMap { season -> Repo.episodes(item.id, season.id) }
	}
	BaseItemKind.AUDIO, BaseItemKind.MUSIC_ALBUM, BaseItemKind.MUSIC_ARTIST, BaseItemKind.PLAYLIST ->
		DownloadTarget(item.name.orEmpty()) { Repo.tracksOf(item) }
	else -> null
}

/** Every episode of the season an episode belongs to. */
fun seasonDownloadTarget(episode: BaseItemDto): DownloadTarget? {
	val series = episode.seriesId ?: return null
	val season = episode.seasonId ?: return null
	return DownloadTarget("${episode.seriesName.orEmpty()} · ${episode.seasonName ?: "saison"}") { Repo.episodes(series, season) }
}

/** Asks for the quality, with the room each choice takes, then queues the download. */
@Composable
fun DownloadDialog(target: DownloadTarget) {
	val nav = LocalNav.current
	var items by remember(target) { mutableStateOf<List<BaseItemDto>?>(null) }
	var failed by remember(target) { mutableStateOf(false) }
	LaunchedEffect(target) {
		runCatching { target.load() }
			.onSuccess { loaded -> items = loaded.filter { Downloads.find(it.id) == null } }
			.onFailure { failed = true }
	}
	// Progress shows in the notifications: on recent Android versions that needs the viewer's permission
	val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

	val list = items
	val count = list?.size ?: 0
	val subtitle = when {
		failed -> "Impossible de joindre le serveur"
		list == null -> "Préparation…"
		count == 0 -> "Déjà téléchargé"
		count == 1 -> if (Settings.downloadWifiOnly) "En Wi-Fi uniquement (réglable)" else "Sur n'importe quel réseau"
		else -> if (list.all { it.type == BaseItemKind.AUDIO }) "$count titres" else "$count épisodes"
	}
	val music = !list.isNullOrEmpty() && list.all { it.type == BaseItemKind.AUDIO }
	val options = if (list.isNullOrEmpty()) listOf(Option("Fermer") { nav.downloadTarget = null }) else if (music) listOf(
		// Music is kept as it is: nothing to choose
		Option(if (count == 1) "Télécharger ce titre" else "Télécharger les $count titres", Icons.Rounded.Download, detail = "Fichiers d'origine, sans perte de qualité") {
			Downloads.enqueue(list, Downloads.qualities.first())
			if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
			app.epyc.jelly.data.SyncPlay.notice = if (count == 1) "Téléchargement ajouté" else "$count téléchargements ajoutés"
			nav.downloadTarget = null
		},
		Option("Annuler") { nav.downloadTarget = null },
	) else Downloads.qualities.map { quality ->
		val size = list.sumOf { Downloads.estimate(it, quality) }
		Option(
			label = quality.label,
			icon = Icons.Rounded.Download,
			selected = quality.label == Settings.downloadQuality,
			detail = when {
				size > 0 -> "Environ ${formatBytes(size)}" + if (quality.kbps == null) " · fichier tel quel" else " · converti par le serveur"
				quality.kbps == null -> "Fichier tel quel, la meilleure qualité"
				else -> "Converti par le serveur, plus léger"
			},
		) {
			Settings.saveDownloadQuality(quality.label)
			Downloads.enqueue(list, quality)
			if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
			app.epyc.jelly.data.SyncPlay.notice = if (count == 1) "Téléchargement ajouté" else "$count téléchargements ajoutés"
			nav.downloadTarget = null
		}
	}
	OptionsDialog(title = "Télécharger", subtitle = "${target.title} — $subtitle", options = options, onDismiss = { nav.downloadTarget = null })
}

/** Everything kept on the device: what is ready, what is coming, and the room it takes. */
@Composable
fun DownloadsScreen() {
	val nav = LocalNav.current
	val compact = LocalLayout.current.compact
	var selected by remember { mutableStateOf<Downloads.Entry?>(null) }
	var confirmClear by remember { mutableStateOf(false) }
	// Progress is read from the download database while the list is on screen
	LaunchedEffect(Unit) {
		while (true) {
			Downloads.refresh()
			delay(1000)
		}
	}
	val entries = Downloads.entries
	val context = androidx.compose.ui.platform.LocalContext.current
	fun playDownload(entry: Downloads.Entry) {
		if (entry.meta.item.type != BaseItemKind.AUDIO) {
			nav.push(Screen.Player(entry.id))
			return
		}
		// The album goes on with what else of it is on the device
		val album = Downloads.entries
			.filter { it.complete && it.meta.item.type == BaseItemKind.AUDIO && it.meta.item.albumId == entry.meta.item.albumId }
			.map { it.meta.item }
			.sortedWith(compareBy({ it.parentIndexNumber ?: 0 }, { it.indexNumber ?: 0 }))
		app.epyc.jelly.data.Music.play(context, album, album.indexOfFirst { it.id == entry.id }.coerceAtLeast(0))
		nav.push(Screen.Music)
	}

	Box(Modifier.fillMaxSize()) {
		AuroraBackground()
		LazyColumn(
			verticalArrangement = Arrangement.spacedBy(10.dp),
			contentPadding = PaddingValues(horizontal = Edge, vertical = if (compact) 16.dp else 36.dp),
			modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
		) {
			item {
				Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
					T("Téléchargements", style = if (compact) Type.Title else Type.Display)
					T(
						"${formatBytes(Downloads.usedBytes).replace("—", "0 Mo")} utilisés · ${formatBytes(Downloads.freeBytes())} libres sur l'appareil",
						color = Abyss.TextDim,
					)
					Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
						PillButton(
							text = if (Settings.downloadWifiOnly) "Wi-Fi uniquement" else "Tous les réseaux",
							icon = Icons.Rounded.Wifi,
							focusKey = "dl-wifi",
							autoFocus = entries.isEmpty(),
							onClick = {
								Settings.saveDownloadWifiOnly(!Settings.downloadWifiOnly)
								Downloads.applyNetworkSetting()
							},
						)
						if (entries.isNotEmpty()) PillButton("Tout supprimer", icon = Icons.Rounded.Delete, focusKey = "dl-clear", onClick = { confirmClear = true })
					}
				}
			}
			if (Downloads.preparing > 0) item {
				T("Préparation de ${Downloads.preparing} téléchargement${if (Downloads.preparing > 1) "s" else ""}…", color = Abyss.TextDim)
			}
			if (entries.isEmpty() && Downloads.preparing == 0) item {
				T(
					"Rien pour l'instant. Depuis la fiche d'un film ou d'un épisode, ou par un appui long sur une affiche, choisis « Télécharger » pour le regarder sans connexion.",
					color = Abyss.TextDim,
					modifier = Modifier.padding(top = 24.dp),
				)
			}
			items(entries, key = { it.id }) { entry ->
				DownloadRow(entry, compact, autoFocus = entry == entries.first(), onMenu = { selected = entry }) {
					if (entry.complete) playDownload(entry) else selected = entry
				}
			}
		}
	}

	// Long press or OK on an unfinished one: what can be done with it
	selected?.let { stale ->
		val entry = entries.firstOrNull { it.id == stale.id }
		if (entry == null) selected = null else OptionsDialog(
			title = entry.meta.item.displayTitle(),
			subtitle = entry.meta.item.displaySubtitle(),
			options = buildList {
				if (entry.complete) add(Option("Lire", Icons.Rounded.PlayArrow) {
					selected = null
					playDownload(entry)
				})
				if (entry.failed) add(Option("Réessayer", Icons.Rounded.Refresh) {
					Downloads.retry(entry)
					selected = null
				})
				if (entry.paused) add(Option("Reprendre", Icons.Rounded.Download) {
					Downloads.resume(entry)
					selected = null
				})
				if (!entry.complete && !entry.paused && !entry.failed) add(Option("Mettre en pause", Icons.Rounded.Pause) {
					Downloads.pause(entry)
					selected = null
				})
				add(Option("Supprimer", Icons.Rounded.Delete) {
					Downloads.remove(entry)
					selected = null
				})
			},
			onDismiss = { selected = null },
		)
	}

	if (confirmClear) OptionsDialog(
		title = "Tout supprimer ?",
		subtitle = "Les ${entries.size} téléchargements seront retirés de l'appareil",
		options = listOf(
			Option("Annuler") { confirmClear = false },
			Option("Tout supprimer", Icons.Rounded.Delete) {
				Downloads.removeAll()
				confirmClear = false
			},
		),
		onDismiss = { confirmClear = false },
	)
}

@Composable
private fun DownloadRow(entry: Downloads.Entry, compact: Boolean, autoFocus: Boolean, onMenu: () -> Unit, onClick: () -> Unit) {
	val item = entry.meta.item
	val state = when (entry.download.state) {
		Download.STATE_COMPLETED -> "Prêt · ${formatBytes(entry.bytes)}"
		Download.STATE_DOWNLOADING -> "Téléchargement ${entry.percent.toInt()} % · ${formatBytes(entry.bytes)} sur ${formatBytes(entry.expectedBytes)}"
		Download.STATE_STOPPED -> "En pause · ${entry.percent.toInt()} %"
		Download.STATE_FAILED -> "Échec : appuie pour réessayer"
		else -> if (Settings.downloadWifiOnly) "En attente (Wi-Fi uniquement)" else "En attente"
	}
	Focusable(
		onClick = onClick,
		onLongClick = onMenu,
		shape = Abyss.CardShape,
		scale = 1.01f,
		focusKey = "dl-${entry.id}",
		autoFocus = autoFocus,
		modifier = Modifier.fillMaxWidth(),
	) { _ ->
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(14.dp),
			modifier = Modifier.fillMaxWidth().background(Abyss.Glass).padding(10.dp),
		) {
			NetImage(
				entry.meta.landscape ?: entry.meta.poster,
				if (item.type == BaseItemKind.AUDIO) Modifier.width(if (compact) 64.dp else 94.dp).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(Abyss.BackgroundRaised)
				else Modifier.width(if (compact) 112.dp else 168.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(Abyss.BackgroundRaised),
			)
			Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
				T(if (item.type == BaseItemKind.AUDIO) item.name.orEmpty() else item.displayTitle(), style = Type.BodyStrong, maxLines = 1)
				(if (item.type == BaseItemKind.AUDIO) listOfNotNull(item.artistLine(), item.album).joinToString(" — ").ifBlank { null } else item.displaySubtitle())
					?.let { T(it, style = Type.Label, color = Abyss.TextDim, maxLines = 1) }
				T("${entry.meta.quality} · $state", style = Type.Label, color = if (entry.failed) Abyss.Heart else Abyss.TextDim, maxLines = 1)
				if (!entry.complete) Box(Modifier.fillMaxWidth().padding(top = 3.dp).height(4.dp).clip(Abyss.PillShape).background(Abyss.ProgressTrack)) {
					Box(Modifier.fillMaxWidth(entry.percent / 100f).height(4.dp).background(Abyss.Progress))
				}
			}
		}
	}
}

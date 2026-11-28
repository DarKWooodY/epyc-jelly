package app.epyc.jelly.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.epyc.jelly.BuildConfig
import app.epyc.jelly.data.Choice
import app.epyc.jelly.data.Jelly
import app.epyc.jelly.data.Repo
import app.epyc.jelly.data.Settings
import app.epyc.jelly.data.Updater
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.statusBarsPadding
import app.epyc.jelly.data.artistLine
import app.epyc.jelly.data.displaySubtitle
import app.epyc.jelly.data.displayTitle
import app.epyc.jelly.ui.LocalNav
import app.epyc.jelly.ui.Screen
import app.epyc.jelly.ui.components.Focusable
import app.epyc.jelly.ui.components.JellyBrand
import app.epyc.jelly.ui.components.Option
import app.epyc.jelly.ui.components.OptionsDialog
import app.epyc.jelly.ui.components.PillButton
import app.epyc.jelly.ui.theme.Abyss
import app.epyc.jelly.ui.theme.Edge
import app.epyc.jelly.ui.theme.LocalLayout
import app.epyc.jelly.ui.theme.T
import app.epyc.jelly.ui.theme.Type
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind

private val playableTypes = setOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE, BaseItemKind.VIDEO, BaseItemKind.MUSIC_VIDEO)

/** Options of a title, opened with a long press or the Menu key of the remote. */
@Composable
fun ItemMenu(item: BaseItemDto) {
	val nav = LocalNav.current
	val scope = rememberCoroutineScope()
	fun close() {
		nav.menuItem = null
	}

	if (item.type in musicTypes) {
		MusicMenu(item)
		return
	}

	val playable = item.type in playableTypes
	val resumable = (item.userData?.playbackPositionTicks ?: 0) > 0
	val played = item.userData?.played == true
	val favorite = item.userData?.isFavorite == true
	val seriesId = item.seriesId

	val options = buildList {
		if (playable) add(Option(if (resumable) "Reprendre" else "Lecture", Icons.Rounded.PlayArrow) {
			close()
			nav.play(item)
		})
		if (playable && resumable) add(Option("Lire depuis le début", Icons.Rounded.Replay) {
			close()
			nav.play(item, fromStart = true)
		})
		add(Option("Voir la fiche", Icons.Rounded.Info) {
			close()
			nav.open(item)
		})
		// Pointless when the menu was opened from the page of that very series
		val onSeriesPage = (nav.current.screen as? Screen.Details)?.id == seriesId
		if (item.type == BaseItemKind.EPISODE && seriesId != null && !onSeriesPage) add(Option("Aller à la série", Icons.Rounded.Tv) {
			close()
			nav.push(Screen.Details(seriesId))
		})
		val existing = app.epyc.jelly.data.Downloads.find(item.id)
		if (existing != null) add(Option("Supprimer le téléchargement", Icons.Rounded.Close) {
			app.epyc.jelly.data.Downloads.remove(existing)
			close()
		}) else downloadTargetFor(item)?.let { target ->
			add(Option(if (item.type == BaseItemKind.SERIES) "Télécharger la série" else "Télécharger", Icons.Rounded.Download) {
				close()
				nav.downloadTarget = target
			})
		}
		if (item.type == BaseItemKind.EPISODE) seasonDownloadTarget(item)?.let { target ->
			add(Option("Télécharger la saison", Icons.Rounded.Download) {
				close()
				nav.downloadTarget = target
			})
		}
		add(Option(if (played) "Marquer comme non vu" else "Marquer comme vu", Icons.Rounded.Check) {
			scope.launch {
				runCatching { Repo.setPlayed(item.id, !played) }
				HomeStore.refresh()
				nav.dataVersion++
				close()
			}
		})
		add(Option(
			label = if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
			icon = if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
		) {
			scope.launch {
				runCatching { Repo.setFavorite(item.id, !favorite) }
				HomeStore.refresh()
				nav.dataVersion++
				close()
			}
		})
	}

	OptionsDialog(title = item.displayTitle(), subtitle = item.displaySubtitle(), options = options, onDismiss = ::close)
}

private val musicTypes = setOf(BaseItemKind.AUDIO, BaseItemKind.MUSIC_ALBUM, BaseItemKind.MUSIC_ARTIST, BaseItemKind.PLAYLIST)

/** What can be done with a track, an album, an artist or a playlist. */
@Composable
private fun MusicMenu(item: BaseItemDto) {
	val nav = LocalNav.current
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	val music = app.epyc.jelly.data.Music
	var favorite by remember(item.id) { mutableStateOf(item.userData?.isFavorite == true) }
	var playlists by remember { mutableStateOf<List<BaseItemDto>?>(null) }
	fun close() {
		nav.menuItem = null
	}
	// The tracks behind the item are fetched when an action needs them
	fun withTracks(action: (List<BaseItemDto>) -> Unit) {
		close()
		scope.launch {
			runCatching { Repo.tracksOf(item) }
				.onSuccess { if (it.isEmpty()) app.epyc.jelly.data.SyncPlay.notice = "Aucun titre à lire" else action(it) }
				.onFailure { app.epyc.jelly.data.SyncPlay.notice = "Impossible de joindre le serveur" }
		}
	}

	playlists?.let { list ->
		OptionsDialog(
			title = "Ajouter à une playlist",
			subtitle = if (list.isEmpty()) "Aucune playlist de musique sur ce compte" else item.name,
			options = list.map { playlist ->
				Option(playlist.name.orEmpty(), Icons.Rounded.Add) {
					playlists = null
					close()
					scope.launch {
						val added = runCatching { Repo.addToPlaylist(playlist.id, Repo.tracksOf(item).map { it.id }) }.isSuccess
						app.epyc.jelly.data.SyncPlay.notice = if (added) "Ajouté à « ${playlist.name.orEmpty()} »" else "L'ajout a échoué"
					}
				}
			} + Option("Retour") { playlists = null },
			onDismiss = { playlists = null },
		)
		return
	}

	val single = item.type == BaseItemKind.AUDIO
	val downloaded = if (single) app.epyc.jelly.data.Downloads.find(item.id) else null
	val options = buildList {
		add(Option("Lire", Icons.Rounded.PlayArrow) {
			withTracks { tracks ->
				music.play(context, tracks)
				if (nav.current.screen != Screen.Music) nav.push(Screen.Music)
			}
		})
		if (!single) add(Option("Lecture aléatoire", Icons.Rounded.Replay) {
			withTracks { tracks ->
				music.play(context, tracks, tracks.indices.random(), shuffled = true)
				if (nav.current.screen != Screen.Music) nav.push(Screen.Music)
			}
		})
		add(Option("Lire ensuite", Icons.Rounded.Add, detail = "Juste après le titre en cours") {
			withTracks { tracks ->
				music.add(context, tracks, next = true)
				app.epyc.jelly.data.SyncPlay.notice = "Sera lu ensuite"
			}
		})
		add(Option("Ajouter à la file", Icons.Rounded.Add, detail = "À la fin de la file de lecture") {
			withTracks { tracks ->
				music.add(context, tracks, next = false)
				app.epyc.jelly.data.SyncPlay.notice = "Ajouté à la file de lecture"
			}
		})
		add(Option("Mix instantané", Icons.Rounded.Groups, detail = "Des titres proches, choisis par le serveur") {
			close()
			scope.launch {
				val mix = runCatching { Repo.instantMix(item.id) }.getOrDefault(emptyList())
				if (mix.isEmpty()) app.epyc.jelly.data.SyncPlay.notice = "Le serveur n'a rien trouvé de proche" else {
					music.play(context, mix)
					if (nav.current.screen != Screen.Music) nav.push(Screen.Music)
				}
			}
		})
		if (item.type != BaseItemKind.PLAYLIST) add(Option("Ajouter à une playlist", Icons.Rounded.Add) {
			scope.launch { playlists = runCatching { Repo.musicPlaylists() }.getOrDefault(emptyList()) }
		})
		val albumId = item.albumId
		if (single && albumId != null && (nav.current.screen as? Screen.Album)?.id != albumId) add(Option("Voir l'album", Icons.Rounded.Info) {
			close()
			nav.push(Screen.Album(albumId))
		})
		add(Option(if (favorite) "Retirer des favoris" else "Ajouter aux favoris", if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder) {
			val wanted = !favorite
			favorite = wanted
			close()
			scope.launch { runCatching { Repo.setFavorite(item.id, wanted) } }
		})
		if (downloaded != null) add(Option("Supprimer le téléchargement", Icons.Rounded.Close) {
			app.epyc.jelly.data.Downloads.remove(downloaded)
			close()
		}) else downloadTargetFor(item)?.let { target ->
			add(Option("Télécharger", Icons.Rounded.Download, detail = "Pour écouter sans connexion") {
				close()
				nav.downloadTarget = target
			})
		}
	}
	OptionsDialog(
		title = item.name.orEmpty(),
		subtitle = listOfNotNull(item.artistLine(), if (single) item.album else null).joinToString(" — ").ifBlank { null },
		options = options,
		onDismiss = ::close,
	)
}

/** What belongs to the session that is being left: its home screen, its group, its rows on the TV. */
private fun leaveSession(scope: kotlinx.coroutines.CoroutineScope) {
	HomeStore.clear()
	app.epyc.jelly.data.Music.stop()
	app.epyc.jelly.data.SyncPlay.reset()
	scope.launch { app.epyc.jelly.data.TvHome.clear(Jelly.appContext) }
}

/** Account and preferences. */
@Composable
fun ProfileScreen() {
	val session = Jelly.session.value
	var picker by remember { mutableStateOf<Picker?>(null) }
	val compact = LocalLayout.current.compact
	val onTv = LocalLayout.current.tv
	val nav = LocalNav.current
	var showAccounts by remember { mutableStateOf(false) }
	val scope = rememberCoroutineScope()

	Box(Modifier.fillMaxSize()) {
		AuroraBackground()
		Row(
			horizontalArrangement = Arrangement.spacedBy(28.dp),
			modifier = Modifier
				.fillMaxSize()
				.windowInsetsPadding(WindowInsets.safeDrawing)
				.padding(horizontal = Edge, vertical = if (compact) 12.dp else 36.dp),
		) {
			// On a phone the account block moves to the top of the list instead of sitting beside it
			if (!compact) Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.width(300.dp)) {
				JellyBrand(logoSize = 104.dp, fontSize = 30.sp)
				T(session?.userName.orEmpty(), style = Type.Display, maxLines = 1)
				T(session?.serverName.orEmpty(), color = Abyss.TextDim, maxLines = 1)
				T(session?.serverUrl.orEmpty(), color = Abyss.TextFaint, style = Type.Label, maxLines = 1)
				PillButton(
					text = "Se déconnecter",
					focusKey = "logout",
					onClick = {
						leaveSession(scope)
						Jelly.logout()
					},
				)
				T("Version ${BuildConfig.VERSION_NAME}", color = Abyss.TextFaint, style = Type.Caption)
			}

			LazyColumn(
				verticalArrangement = Arrangement.spacedBy(6.dp),
				contentPadding = PaddingValues(14.dp),
				modifier = Modifier.weight(1f).fillMaxHeight().glassPanel(),
			) {
				if (compact) item {
					Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
						JellyBrand(logoSize = 64.dp, fontSize = 24.sp)
						T(session?.userName.orEmpty(), style = Type.Title, maxLines = 1)
						T("${session?.serverName.orEmpty()} · version ${BuildConfig.VERSION_NAME}", color = Abyss.TextDim, style = Type.Label, maxLines = 1)
						PillButton(
							text = "Se déconnecter",
							focusKey = "logout-compact",
							onClick = {
								leaveSession(scope)
								Jelly.logout()
							},
						)
					}
				}
				item { SectionTitle("Compte") }
				item {
					val count = Jelly.accounts.size
					SettingRow(
						"Changer de compte",
						"Plusieurs personnes, ou plusieurs serveurs, sur le même appareil",
						if (count > 1) "$count comptes" else "Ajouter",
						autoFocus = true,
					) { showAccounts = true }
				}
				item { SectionTitle("Serveur") }
				item {
					SettingRow("Activité", "Qui regarde quoi, sur quel appareil et en quelle qualité", "Voir") {
						nav.push(Screen.Activity)
					}
				}
				item {
					SettingRow("Connecter un autre appareil", "Valider le code Quick Connect affiché sur une TV ou un téléphone", "Saisir le code") {
						nav.push(Screen.QuickConnect)
					}
				}
				item { SectionTitle("Hors ligne") }
				item {
					val count = app.epyc.jelly.data.Downloads.entries.size
					SettingRow("Téléchargements", "Films et épisodes gardés sur l'appareil", if (count == 0) "Aucun" else "$count") {
						nav.push(Screen.Downloads)
					}
				}
				item {
					SettingRow("Télécharger en Wi-Fi uniquement", "Sinon les données mobiles sont aussi utilisées", if (Settings.downloadWifiOnly) "Oui" else "Non") {
						Settings.saveDownloadWifiOnly(!Settings.downloadWifiOnly)
						app.epyc.jelly.data.Downloads.applyNetworkSetting()
					}
				}
				item {
					SettingRow("Téléchargements intelligents", "Un épisode vu est retiré de l'appareil et le suivant est téléchargé", if (Settings.smartDownloads) "Oui" else "Non") {
						Settings.saveSmartDownloads(!Settings.smartDownloads)
					}
				}
				item { SectionTitle("Lecture") }
				item {
					SettingRow("Qualité maximale", "Au-delà, le serveur convertit la vidéo", labelOf(Settings.bitrateChoices, Settings.maxBitrateKbps)) {
						picker = Picker("Qualité maximale", Settings.bitrateChoices.map { it.label to { Settings.saveMaxBitrate(it.value) } }, labelOf(Settings.bitrateChoices, Settings.maxBitrateKbps))
					}
				}
				item {
					SettingRow("Langue audio préférée", null, Settings.languageLabel(Settings.audioChoices, Settings.audioLanguage)) {
						picker = Picker("Langue audio préférée", Settings.audioChoices.map { it.label to { Settings.saveAudioLanguage(it.value) } }, Settings.languageLabel(Settings.audioChoices, Settings.audioLanguage))
					}
				}
				item {
					SettingRow("Épisode suivant automatique", null, if (Settings.autoPlayNext) "Oui" else "Non") {
						Settings.saveAutoPlayNext(!Settings.autoPlayNext)
					}
				}
				item {
					SettingRow("Passer les intros automatiquement", "Quand le serveur les a repérées", if (Settings.autoSkipIntro) "Oui" else "Non") {
						Settings.saveAutoSkipIntro(!Settings.autoSkipIntro)
					}
				}

				item {
					SettingRow("Adapter la fréquence de l'écran", "Supprime les saccades des films en 24 images/s (bref écran noir au lancement)", if (Settings.matchFrameRate) "Oui" else "Non") {
						Settings.saveMatchFrameRate(!Settings.matchFrameRate)
					}
				}

				if (!onTv) item {
					SettingRow("Format de l'image", "Se change aussi pendant la lecture", labelOf(Settings.videoScaleChoices, Settings.videoScale)) {
						picker = Picker("Format de l'image", Settings.videoScaleChoices.map { it.label to { Settings.saveVideoScale(it.value) } }, labelOf(Settings.videoScaleChoices, Settings.videoScale))
					}
				}

				item {
					SettingRow("Mémoriser les choix du lecteur", "La langue audio ou les sous-titres choisis pendant une lecture deviennent la préférence", if (Settings.rememberTracks) "Oui" else "Non") {
						Settings.saveRememberTracks(!Settings.rememberTracks)
					}
				}

				item { SectionTitle("Sous-titres") }
				item {
					SettingRow("Sous-titres préférés", null, Settings.languageLabel(Settings.subtitleChoices, Settings.subtitleLanguage)) {
						picker = Picker("Sous-titres préférés", Settings.subtitleChoices.map { it.label to { Settings.saveSubtitleLanguage(it.value) } }, Settings.languageLabel(Settings.subtitleChoices, Settings.subtitleLanguage))
					}
				}
				item {
					SettingRow("Taille", "Ne s'applique pas aux sous-titres stylisés (ASS)", labelOf(Settings.subtitleSizeChoices, Settings.subtitleSize)) {
						picker = Picker("Taille des sous-titres", Settings.subtitleSizeChoices.map { it.label to { Settings.saveSubtitleSize(it.value) } }, labelOf(Settings.subtitleSizeChoices, Settings.subtitleSize))
					}
				}

				item {
					SettingRow("Fond", "Un fond rend le texte plus lisible ; il remplace alors les styles ASS", labelOf(Settings.subtitleBackgroundChoices, Settings.subtitleBackground)) {
						picker = Picker("Fond des sous-titres", Settings.subtitleBackgroundChoices.map { it.label to { Settings.saveSubtitleBackground(it.value) } }, labelOf(Settings.subtitleBackgroundChoices, Settings.subtitleBackground))
					}
				}

				item { SectionTitle("Interface") }
				item {
					SettingRow("Ambiance derrière les titres", "Extrait vidéo ou musique de thème après quelques secondes", labelOf(Settings.ambientChoices, Settings.ambient)) {
						picker = Picker("Ambiance derrière les titres", Settings.ambientChoices.map { it.label to { Settings.saveAmbient(it.value) } }, labelOf(Settings.ambientChoices, Settings.ambient))
					}
				}

				if (Updater.enabled) {
					item { SectionTitle("Application") }
					item {
						val status = when (val state = Updater.state) {
							Updater.State.Checking -> "Recherche en cours…"
							Updater.State.UpToDate -> "Tu as la dernière version"
							is Updater.State.Available -> "Version ${state.release.version} disponible"
							is Updater.State.Downloading -> "Téléchargement…"
							else -> "Version installée : ${BuildConfig.VERSION_NAME}"
						}
						SettingRow("Mise à jour", status, "Rechercher") {
							scope.launch { Updater.check(manual = true) }
						}
					}
				}
			}
		}
	}

	if (showAccounts) {
		val active = Jelly.current
		OptionsDialog(
			title = "Comptes",
			subtitle = "Chaque compte garde sa connexion sur cet appareil",
			options = Jelly.accounts.map { account ->
				Option(account.userName, Icons.Rounded.Person, selected = account == active, detail = account.serverName.ifBlank { account.serverUrl }) {
					showAccounts = false
					if (account != active) {
						leaveSession(scope)
						Jelly.switchTo(account)
					}
				}
			} + Option("Ajouter un compte", Icons.Rounded.Add, detail = "Un autre utilisateur ou un autre serveur") {
				showAccounts = false
				Jelly.addingAccount = true
			},
			onDismiss = { showAccounts = false },
		)
	}

	picker?.let { current ->
		OptionsDialog(
			title = current.title,
			options = current.entries.map { (label, save) ->
				Option(label, selected = label == current.selected) {
					save()
					picker = null
				}
			},
			onDismiss = { picker = null },
		)
	}
}

private class Picker(val title: String, val entries: List<Pair<String, () -> Unit>>, val selected: String)

private fun <T> labelOf(choices: List<Choice<T>>, value: T): String =
	choices.firstOrNull { it.value == value }?.label ?: choices.first().label

@Composable
private fun SectionTitle(text: String) {
	T(text.uppercase(), style = Type.Caption, color = Abyss.TextFaint, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp))
}

@Composable
private fun SettingRow(title: String, hint: String?, value: String, autoFocus: Boolean = false, onClick: () -> Unit) {
	Focusable(
		onClick = onClick,
		shape = RoundedCornerShape(14.dp),
		scale = 1.015f,
		outline = false,
		focusKey = "setting-$title",
		autoFocus = autoFocus,
		modifier = Modifier.fillMaxWidth(),
	) { focused ->
		val background by animateColorAsState(if (focused) Abyss.Accent else Color.Transparent, tween(160), label = "settingBg")
		val primary = if (focused) Abyss.OnLight else Abyss.Text
		val secondary = if (focused) Abyss.OnLightDim else Abyss.TextDim
		Row(
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier.fillMaxWidth().background(background).padding(horizontal = 16.dp, vertical = 11.dp),
		) {
			Column(Modifier.weight(1f)) {
				T(title, style = Type.BodyStrong, color = primary, maxLines = 1)
				if (hint != null) T(hint, style = Type.Label, color = secondary, maxLines = 1)
			}
			T(value, style = Type.Body, color = secondary, maxLines = 1, modifier = Modifier.padding(start = 16.dp))
		}
	}
}

/** Offers a newer release when there is one, and shows the download while it runs. */
@Composable
fun UpdatePrompt() {
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	when (val state = Updater.state) {
		is Updater.State.Available -> if (!Updater.postponed) {
			val megabytes = state.release.sizeBytes / 1_000_000
			OptionsDialog(
				title = "Mise à jour disponible",
				subtitle = "Version ${state.release.version} · tu as la ${BuildConfig.VERSION_NAME}",
				options = listOf(
					Option("Installer maintenant", Icons.Rounded.Download, detail = if (megabytes > 0) "$megabytes Mo à télécharger" else null) {
						scope.launch {
							Updater.install(context, state.release)
							Updater.postpone()
						}
					},
					Option("Plus tard", Icons.Rounded.Schedule) { Updater.postpone() },
				),
				onDismiss = { Updater.postpone() },
			)
		}

		is Updater.State.Downloading -> Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
			Row(Modifier.padding(top = 20.dp).glassPanel().background(Abyss.Scrim).padding(horizontal = 20.dp, vertical = 12.dp)) {
				T("Téléchargement de la mise à jour… ${(state.progress * 100).toInt()} %", style = Type.BodyStrong)
			}
		}

		is Updater.State.Failed -> OptionsDialog(
			title = "Mise à jour",
			subtitle = null,
			options = listOf(Option(state.message) { Updater.acknowledge() }, Option("Fermer") { Updater.acknowledge() }),
			onDismiss = { Updater.acknowledge() },
		)

		else -> Unit
	}
}

/** Create, join or leave a "watch together" group (Jellyfin SyncPlay). */
@Composable
fun SyncPlayPanel() {
	val nav = LocalNav.current
	val scope = rememberCoroutineScope()
	val group = app.epyc.jelly.data.SyncPlay.group
	var groups by remember { mutableStateOf<List<org.jellyfin.sdk.model.api.GroupInfoDto>>(emptyList()) }
	var inviting by remember { mutableStateOf(false) }
	androidx.compose.runtime.LaunchedEffect(group) {
		if (group == null) groups = app.epyc.jelly.data.SyncPlay.groups()
	}

	val options = if (group != null) {
		listOf(
			Option("Quitter le groupe", Icons.Rounded.Close) {
				scope.launch {
					app.epyc.jelly.data.SyncPlay.leave()
					nav.syncPanel = false
				}
			},
			Option("Inviter un appareil", Icons.Rounded.PersonAdd, detail = "Une invitation s'affiche sur l'appareil choisi") { inviting = true },
			Option("Fermer", detail = "Lance un titre : il démarrera chez tous les membres") { nav.syncPanel = false },
		)
	} else buildList {
		add(Option("Créer un groupe", Icons.Rounded.Add, detail = "Les autres le rejoignent depuis leur appareil") {
			scope.launch {
				val name = "Salon de ${Jelly.session.value?.userName.orEmpty()}".trim()
				runCatching { app.epyc.jelly.data.SyncPlay.create(name) }
					.onFailure { app.epyc.jelly.data.SyncPlay.notice = "Impossible de créer le groupe" }
				nav.syncPanel = false
			}
		})
		groups.forEach { existing ->
			add(Option(existing.groupName, Icons.Rounded.Groups, detail = existing.participants.joinToString(", ")) {
				scope.launch {
					runCatching { app.epyc.jelly.data.SyncPlay.join(existing.groupId) }
						.onFailure { app.epyc.jelly.data.SyncPlay.notice = "Impossible de rejoindre le groupe" }
					nav.syncPanel = false
				}
			})
		}
	}

	if (inviting && group != null) {
		var devices by remember { mutableStateOf<List<org.jellyfin.sdk.model.api.SessionInfoDto>?>(null) }
		androidx.compose.runtime.LaunchedEffect(Unit) { devices = app.epyc.jelly.data.SyncPlay.invitable() }
		val list = devices
		OptionsDialog(
			title = "Inviter",
			subtitle = when {
				list == null -> "Recherche des appareils connectés…"
				list.isEmpty() -> "Aucun autre appareil connecté pour l'instant"
				else -> "L'invitation s'affiche sur l'appareil ; avec EPYC Jelly il suffit de l'accepter"
			},
			options = list.orEmpty().map { device ->
				Option(
					label = listOfNotNull(device.userName, device.deviceName).joinToString(" · "),
					icon = Icons.Rounded.PersonAdd,
					detail = listOfNotNull(device.client, device.applicationVersion).joinToString(" "),
				) {
					app.epyc.jelly.data.SyncPlay.sendInvite(device)
					inviting = false
					nav.syncPanel = false
				}
			} + Option("Retour") { inviting = false },
			onDismiss = { inviting = false },
		)
		return
	}

	OptionsDialog(
		title = if (group != null) group.groupName else "Regarder ensemble",
		subtitle = if (group != null) group.participants.joinToString(", ") else "Lecture synchronisée entre plusieurs appareils",
		options = options,
		onDismiss = { nav.syncPanel = false },
	)
}

/** Brief message from the group, shown at the top of any screen. */
/** Someone asked this device to join their group: accept in one press. */
@Composable
fun SyncInvite() {
	val invite = app.epyc.jelly.data.SyncPlay.invite ?: return
	val scope = rememberCoroutineScope()
	OptionsDialog(
		title = "Regarder ensemble",
		subtitle = "Invitation au groupe « ${invite.groupName} »",
		options = listOf(
			Option("Rejoindre", Icons.Rounded.Groups) {
				app.epyc.jelly.data.SyncPlay.invite = null
				scope.launch {
					val joined = app.epyc.jelly.data.SyncPlay.accept(invite)
					app.epyc.jelly.data.SyncPlay.notice = if (joined) "Tu as rejoint « ${invite.groupName} »" else "Ce groupe n'existe plus"
				}
			},
			Option("Plus tard", Icons.Rounded.Schedule) { app.epyc.jelly.data.SyncPlay.invite = null },
		),
		onDismiss = { app.epyc.jelly.data.SyncPlay.invite = null },
	)
}

@Composable
fun SyncNotice() {
	val message = app.epyc.jelly.data.SyncPlay.notice ?: return
	androidx.compose.runtime.LaunchedEffect(message) {
		kotlinx.coroutines.delay(3500)
		app.epyc.jelly.data.SyncPlay.notice = null
	}
	Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
		Row(Modifier.padding(top = 20.dp).glassPanel().background(Abyss.Scrim).padding(horizontal = 20.dp, vertical = 12.dp)) {
			T(message, style = Type.BodyStrong)
		}
	}
}

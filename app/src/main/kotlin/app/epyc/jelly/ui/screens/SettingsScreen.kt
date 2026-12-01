package app.epyc.jelly.ui.screens

import app.epyc.jelly.R
import app.epyc.jelly.data.str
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
		if (playable) add(Option(if (resumable) str(R.string.resume) else str(R.string.play_2), Icons.Rounded.PlayArrow) {
			close()
			nav.play(item)
		})
		if (playable && resumable) add(Option(str(R.string.play_from_the_beginning), Icons.Rounded.Replay) {
			close()
			nav.play(item, fromStart = true)
		})
		add(Option(str(R.string.open_the_page), Icons.Rounded.Info) {
			close()
			nav.open(item)
		})
		// Pointless when the menu was opened from the page of that very series
		val onSeriesPage = (nav.current.screen as? Screen.Details)?.id == seriesId
		if (item.type == BaseItemKind.EPISODE && seriesId != null && !onSeriesPage) add(Option(str(R.string.go_to_the_show), Icons.Rounded.Tv) {
			close()
			nav.push(Screen.Details(seriesId))
		})
		val existing = app.epyc.jelly.data.Downloads.find(item.id)
		if (existing != null) add(Option(str(R.string.delete_the_download), Icons.Rounded.Close) {
			app.epyc.jelly.data.Downloads.remove(existing)
			close()
		}) else downloadTargetFor(item)?.let { target ->
			add(Option(if (item.type == BaseItemKind.SERIES) str(R.string.download_the_show) else str(R.string.download), Icons.Rounded.Download) {
				close()
				nav.downloadTarget = target
			})
		}
		if (item.type == BaseItemKind.EPISODE) seasonDownloadTarget(item)?.let { target ->
			add(Option(str(R.string.download_the_season), Icons.Rounded.Download) {
				close()
				nav.downloadTarget = target
			})
		}
		add(Option(if (played) str(R.string.mark_as_unwatched) else str(R.string.mark_as_watched), Icons.Rounded.Check) {
			scope.launch {
				runCatching { Repo.setPlayed(item.id, !played) }
				HomeStore.refresh()
				nav.dataVersion++
				close()
			}
		})
		add(Option(
			label = if (favorite) str(R.string.remove_from_favourites) else str(R.string.add_to_favourites),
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
				.onSuccess { if (it.isEmpty()) app.epyc.jelly.data.SyncPlay.notice = str(R.string.no_track_to_play) else action(it) }
				.onFailure { app.epyc.jelly.data.SyncPlay.notice = str(R.string.could_not_reach_the_server) }
		}
	}

	playlists?.let { list ->
		OptionsDialog(
			title = str(R.string.add_to_a_playlist),
			subtitle = if (list.isEmpty()) str(R.string.no_music_playlist_on_this_account) else item.name,
			options = list.map { playlist ->
				Option(playlist.name.orEmpty(), Icons.Rounded.Add) {
					playlists = null
					close()
					scope.launch {
						val added = runCatching { Repo.addToPlaylist(playlist.id, Repo.tracksOf(item).map { it.id }) }.isSuccess
						app.epyc.jelly.data.SyncPlay.notice = if (added) str(R.string.added_to, playlist.name.orEmpty()) else str(R.string.could_not_add_it)
					}
				}
			} + Option(str(R.string.back)) { playlists = null },
			onDismiss = { playlists = null },
		)
		return
	}

	val single = item.type == BaseItemKind.AUDIO
	val downloaded = if (single) app.epyc.jelly.data.Downloads.find(item.id) else null
	val options = buildList {
		add(Option(str(R.string.play), Icons.Rounded.PlayArrow) {
			withTracks { tracks ->
				music.play(context, tracks)
				if (nav.current.screen != Screen.Music) nav.push(Screen.Music)
			}
		})
		if (!single) add(Option(str(R.string.shuffle_2), Icons.Rounded.Replay) {
			withTracks { tracks ->
				music.play(context, tracks, tracks.indices.random(), shuffled = true)
				if (nav.current.screen != Screen.Music) nav.push(Screen.Music)
			}
		})
		add(Option(str(R.string.play_next), Icons.Rounded.Add, detail = str(R.string.right_after_the_current_track)) {
			withTracks { tracks ->
				music.add(context, tracks, next = true)
				app.epyc.jelly.data.SyncPlay.notice = str(R.string.will_play_next)
			}
		})
		add(Option(str(R.string.add_to_the_queue), Icons.Rounded.Add, detail = str(R.string.at_the_end_of_the_queue)) {
			withTracks { tracks ->
				music.add(context, tracks, next = false)
				app.epyc.jelly.data.SyncPlay.notice = str(R.string.added_to_the_queue)
			}
		})
		add(Option(str(R.string.instant_mix), Icons.Rounded.Groups, detail = str(R.string.similar_tracks_picked_by_the_server)) {
			close()
			scope.launch {
				val mix = runCatching { Repo.instantMix(item.id) }.getOrDefault(emptyList())
				if (mix.isEmpty()) app.epyc.jelly.data.SyncPlay.notice = str(R.string.the_server_found_nothing_similar) else {
					music.play(context, mix)
					if (nav.current.screen != Screen.Music) nav.push(Screen.Music)
				}
			}
		})
		if (item.type != BaseItemKind.PLAYLIST) add(Option(str(R.string.add_to_a_playlist), Icons.Rounded.Add) {
			scope.launch { playlists = runCatching { Repo.musicPlaylists() }.getOrDefault(emptyList()) }
		})
		val albumId = item.albumId
		if (single && albumId != null && (nav.current.screen as? Screen.Album)?.id != albumId) add(Option(str(R.string.open_the_album), Icons.Rounded.Info) {
			close()
			nav.push(Screen.Album(albumId))
		})
		add(Option(if (favorite) str(R.string.remove_from_favourites) else str(R.string.add_to_favourites), if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder) {
			val wanted = !favorite
			favorite = wanted
			close()
			scope.launch { runCatching { Repo.setFavorite(item.id, wanted) } }
		})
		if (downloaded != null) add(Option(str(R.string.delete_the_download), Icons.Rounded.Close) {
			app.epyc.jelly.data.Downloads.remove(downloaded)
			close()
		}) else downloadTargetFor(item)?.let { target ->
			add(Option(str(R.string.download), Icons.Rounded.Download, detail = str(R.string.to_listen_offline)) {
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
					text = str(R.string.sign_out),
					focusKey = "logout",
					onClick = {
						leaveSession(scope)
						Jelly.logout()
					},
				)
				T(str(R.string.version_name, BuildConfig.VERSION_NAME), color = Abyss.TextFaint, style = Type.Caption)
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
						T(str(R.string.server_and_version, session?.serverName.orEmpty(), BuildConfig.VERSION_NAME), color = Abyss.TextDim, style = Type.Label, maxLines = 1)
						PillButton(
							text = str(R.string.sign_out),
							focusKey = "logout-compact",
							onClick = {
								leaveSession(scope)
								Jelly.logout()
							},
						)
					}
				}
				// First line: see at once what changed on the server, then back to the home screen
				item {
					SettingRow(
						str(R.string.refresh_now),
						str(R.string.refresh_now_detail),
						if (HomeStore.refreshing) str(R.string.refreshing) else str(R.string.refresh_action),
						autoFocus = true,
					) {
						HomeStore.refreshInBackground()
						nav.home()
					}
				}
				item { SectionTitle(str(R.string.account)) }
				item {
					val count = Jelly.accounts.size
					SettingRow(
						str(R.string.switch_account),
						str(R.string.several_people_or_several_servers_on_the_sam),
						if (count > 1) str(R.string.count_accounts, count) else str(R.string.add),
					) { showAccounts = true }
				}
				item { SectionTitle(str(R.string.server)) }
				item {
					SettingRow(str(R.string.activity), str(R.string.who_is_watching_what_on_which_device_and_in), str(R.string.view)) {
						nav.push(Screen.Activity)
					}
				}
				item {
					SettingRow(str(R.string.sign_in_another_device), str(R.string.approve_the_quick_connect_code_shown_on_a_tv), str(R.string.enter_the_code)) {
						nav.push(Screen.QuickConnect)
					}
				}
				item { SectionTitle(str(R.string.offline)) }
				item {
					val count = app.epyc.jelly.data.Downloads.entries.size
					SettingRow(str(R.string.downloads), str(R.string.films_and_episodes_kept_on_the_device), if (count == 0) str(R.string.none) else "$count") {
						nav.push(Screen.Downloads)
					}
				}
				item {
					SettingRow(str(R.string.download_on_wi_fi_only), str(R.string.otherwise_mobile_data_is_used_too), if (Settings.downloadWifiOnly) str(R.string.yes) else str(R.string.no)) {
						Settings.saveDownloadWifiOnly(!Settings.downloadWifiOnly)
						app.epyc.jelly.data.Downloads.applyNetworkSetting()
					}
				}
				item {
					SettingRow(str(R.string.smart_downloads), str(R.string.a_watched_episode_is_removed_from_the_device), if (Settings.smartDownloads) str(R.string.yes) else str(R.string.no)) {
						Settings.saveSmartDownloads(!Settings.smartDownloads)
					}
				}
				item { SectionTitle(str(R.string.play_2)) }
				item {
					SettingRow(str(R.string.maximum_quality), str(R.string.above_it_the_server_converts_the_video), labelOf(Settings.bitrateChoices, Settings.maxBitrateKbps)) {
						picker = Picker(str(R.string.maximum_quality), Settings.bitrateChoices.map { it.label to { Settings.saveMaxBitrate(it.value) } }, labelOf(Settings.bitrateChoices, Settings.maxBitrateKbps))
					}
				}
				item {
					SettingRow(str(R.string.preferred_audio_language), null, Settings.languageLabel(Settings.audioChoices, Settings.audioLanguage)) {
						picker = Picker(str(R.string.preferred_audio_language), Settings.audioChoices.map { it.label to { Settings.saveAudioLanguage(it.value) } }, Settings.languageLabel(Settings.audioChoices, Settings.audioLanguage))
					}
				}
				item {
					SettingRow(str(R.string.play_the_next_episode_automatically), null, if (Settings.autoPlayNext) str(R.string.yes) else str(R.string.no)) {
						Settings.saveAutoPlayNext(!Settings.autoPlayNext)
					}
				}
				item {
					SettingRow(str(R.string.skip_intros_automatically), str(R.string.when_the_server_has_found_them), if (Settings.autoSkipIntro) str(R.string.yes) else str(R.string.no)) {
						Settings.saveAutoSkipIntro(!Settings.autoSkipIntro)
					}
				}

				item {
					SettingRow(str(R.string.match_the_screen_s_refresh_rate), str(R.string.removes_the_judder_of_24_fps_films_brief_bla), if (Settings.matchFrameRate) str(R.string.yes) else str(R.string.no)) {
						Settings.saveMatchFrameRate(!Settings.matchFrameRate)
					}
				}

				if (!onTv) item {
					SettingRow(str(R.string.picture_format), str(R.string.can_also_be_changed_during_playback), labelOf(Settings.videoScaleChoices, Settings.videoScale)) {
						picker = Picker(str(R.string.picture_format), Settings.videoScaleChoices.map { it.label to { Settings.saveVideoScale(it.value) } }, labelOf(Settings.videoScaleChoices, Settings.videoScale))
					}
				}

				item {
					SettingRow(str(R.string.remember_the_player_s_choices), str(R.string.the_audio_language_or_subtitles_chosen_durin), if (Settings.rememberTracks) str(R.string.yes) else str(R.string.no)) {
						Settings.saveRememberTracks(!Settings.rememberTracks)
					}
				}

				item { SectionTitle(str(R.string.subtitles)) }
				item {
					SettingRow(str(R.string.preferred_subtitles), null, Settings.languageLabel(Settings.subtitleChoices, Settings.subtitleLanguage)) {
						picker = Picker(str(R.string.preferred_subtitles), Settings.subtitleChoices.map { it.label to { Settings.saveSubtitleLanguage(it.value) } }, Settings.languageLabel(Settings.subtitleChoices, Settings.subtitleLanguage))
					}
				}
				item {
					SettingRow(str(R.string.size), str(R.string.does_not_apply_to_styled_subtitles_ass), labelOf(Settings.subtitleSizeChoices, Settings.subtitleSize)) {
						picker = Picker(str(R.string.subtitle_size), Settings.subtitleSizeChoices.map { it.label to { Settings.saveSubtitleSize(it.value) } }, labelOf(Settings.subtitleSizeChoices, Settings.subtitleSize))
					}
				}

				item {
					SettingRow(str(R.string.background), str(R.string.a_background_makes_the_text_easier_to_read_i), labelOf(Settings.subtitleBackgroundChoices, Settings.subtitleBackground)) {
						picker = Picker(str(R.string.subtitle_background), Settings.subtitleBackgroundChoices.map { it.label to { Settings.saveSubtitleBackground(it.value) } }, labelOf(Settings.subtitleBackgroundChoices, Settings.subtitleBackground))
					}
				}

				item { SectionTitle(str(R.string.interface_text)) }
				item {
					SettingRow(str(R.string.ambience_behind_titles), str(R.string.video_clip_or_theme_music_after_a_few_second), labelOf(Settings.ambientChoices, Settings.ambient)) {
						picker = Picker(str(R.string.ambience_behind_titles), Settings.ambientChoices.map { it.label to { Settings.saveAmbient(it.value) } }, labelOf(Settings.ambientChoices, Settings.ambient))
					}
				}

				item { SectionTitle(str(R.string.app)) }
				// The store build has no self-update, but the legal notices must stay reachable everywhere
				if (Updater.enabled) {
					item {
						val status = when (val state = Updater.state) {
							Updater.State.Checking -> str(R.string.checking)
							Updater.State.UpToDate -> str(R.string.you_have_the_latest_version)
							is Updater.State.Available -> str(R.string.version_is_available, state.release.version)
							is Updater.State.Downloading -> str(R.string.downloading)
							else -> str(R.string.installed_version, BuildConfig.VERSION_NAME)
						}
						SettingRow(str(R.string.update), status, str(R.string.check)) {
							scope.launch { Updater.check(manual = true) }
						}
					}
				}
				item {
					SettingRow(str(R.string.about_title), str(R.string.about_row_hint), str(R.string.view)) { nav.push(Screen.About) }
				}
			}
		}
	}

	if (showAccounts) {
		val active = Jelly.current
		OptionsDialog(
			title = str(R.string.accounts),
			subtitle = str(R.string.each_account_stays_signed_in_on_this_device),
			options = Jelly.accounts.map { account ->
				Option(account.userName, Icons.Rounded.Person, selected = account == active, detail = account.serverName.ifBlank { account.serverUrl }) {
					showAccounts = false
					if (account != active) {
						leaveSession(scope)
						Jelly.switchTo(account)
					}
				}
			} + Option(str(R.string.add_an_account), Icons.Rounded.Add, detail = str(R.string.another_user_or_another_server)) {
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
				title = str(R.string.update_available),
				subtitle = str(R.string.version_available, state.release.version, BuildConfig.VERSION_NAME),
				options = listOf(
					Option(str(R.string.install_now), Icons.Rounded.Download, detail = if (megabytes > 0) str(R.string.megabytes_to_download, megabytes) else null) {
						scope.launch {
							Updater.install(context, state.release)
							Updater.postpone()
						}
					},
					Option(str(R.string.later), Icons.Rounded.Schedule) { Updater.postpone() },
				),
				onDismiss = { Updater.postpone() },
			)
		}

		is Updater.State.Downloading -> Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
			Row(Modifier.padding(top = 20.dp).glassPanel().background(Abyss.Scrim).padding(horizontal = 20.dp, vertical = 12.dp)) {
				T(str(R.string.downloading_update, (state.progress * 100).toInt()), style = Type.BodyStrong)
			}
		}

		is Updater.State.Failed -> OptionsDialog(
			title = str(R.string.update),
			subtitle = null,
			options = listOf(Option(state.message) { Updater.acknowledge() }, Option(str(R.string.close)) { Updater.acknowledge() }),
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
			Option(str(R.string.leave_the_group), Icons.Rounded.Close) {
				scope.launch {
					app.epyc.jelly.data.SyncPlay.leave()
					nav.syncPanel = false
				}
			},
			Option(str(R.string.invite_a_device), Icons.Rounded.PersonAdd, detail = str(R.string.an_invitation_appears_on_the_chosen_device)) { inviting = true },
			Option(str(R.string.close), detail = str(R.string.start_a_title_it_will_begin_for_every_member)) { nav.syncPanel = false },
		)
	} else buildList {
		add(Option(str(R.string.create_a_group), Icons.Rounded.Add, detail = str(R.string.the_others_join_it_from_their_device)) {
			scope.launch {
				val name = str(R.string.room_of, Jelly.session.value?.userName.orEmpty()).trim()
				runCatching { app.epyc.jelly.data.SyncPlay.create(name) }
					.onFailure { app.epyc.jelly.data.SyncPlay.notice = str(R.string.could_not_create_the_group) }
				nav.syncPanel = false
			}
		})
		groups.forEach { existing ->
			add(Option(existing.groupName, Icons.Rounded.Groups, detail = existing.participants.joinToString(", ")) {
				scope.launch {
					runCatching { app.epyc.jelly.data.SyncPlay.join(existing.groupId) }
						.onFailure { app.epyc.jelly.data.SyncPlay.notice = str(R.string.could_not_join_the_group) }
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
			title = str(R.string.invite),
			subtitle = when {
				list == null -> str(R.string.looking_for_connected_devices)
				list.isEmpty() -> str(R.string.no_other_device_connected_right_now)
				else -> str(R.string.the_invitation_appears_on_the_device_with_ep)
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
			} + Option(str(R.string.back)) { inviting = false },
			onDismiss = { inviting = false },
		)
		return
	}

	OptionsDialog(
		title = if (group != null) group.groupName else str(R.string.watch_together),
		subtitle = if (group != null) group.participants.joinToString(", ") else str(R.string.playback_kept_in_sync_across_several_devices),
		options = options,
		onDismiss = { nav.syncPanel = false },
	)
}

/** Brief message from the group, shown at the top of any screen. */
/** Someone asked this device to join their group: accept in one press. */
@Composable
fun SyncInvite() {
	val invite = app.epyc.jelly.data.SyncPlay.invite ?: return
	OptionsDialog(
		title = str(R.string.watch_together),
		subtitle = str(R.string.invitation_to_group, invite.groupName),
		options = listOf(
			Option(str(R.string.join), Icons.Rounded.Groups) { app.epyc.jelly.data.SyncPlay.accept(invite) },
			Option(str(R.string.later), Icons.Rounded.Schedule) { app.epyc.jelly.data.SyncPlay.invite = null },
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

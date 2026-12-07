package app.epyc.jelly.ui.screens

import app.epyc.jelly.data.counted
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.epyc.jelly.data.Img
import app.epyc.jelly.data.LiveTv
import app.epyc.jelly.data.airProgress
import app.epyc.jelly.data.airTime
import app.epyc.jelly.data.clock
import app.epyc.jelly.data.programLine
import app.epyc.jelly.ui.LocalNav
import app.epyc.jelly.ui.components.Focusable
import app.epyc.jelly.ui.components.Icon
import app.epyc.jelly.ui.components.rememberKept
import app.epyc.jelly.ui.components.JellyLoader
import app.epyc.jelly.ui.components.LandscapeCard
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
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.SeriesTimerInfoDto
import org.jellyfin.sdk.model.api.TimerInfoDto
import java.util.UUID

private enum class TvTab(val label: String) { Channels(str(R.string.channels)), Guide(str(R.string.guide)), Recordings(str(R.string.recordings)), Timers(str(R.string.scheduled)) }

/** The guide is asked for this many channels at a time, as the list is scrolled. */
private const val GUIDE_CHUNK = 40

/** Live television: the channels and what they show now, the guide, the recordings and what is set to record. */
@Composable
fun LiveTvScreen() {
	val nav = LocalNav.current
	val scope = rememberCoroutineScope()
	val compact = LocalLayout.current.compact

	var tab by rememberKept("tab") { TvTab.Channels }
	var channels by rememberKept("channels") { null as List<BaseItemDto>? }
	var failed by remember { mutableStateOf(false) }
	var guide by rememberKept("guide") { emptyMap<UUID, List<BaseItemDto>>() }
	var guideWanted by remember { mutableIntStateOf(GUIDE_CHUNK) }
	var recordings by rememberKept("recordings") { null as List<BaseItemDto>? }
	var timers by rememberKept("timers") { null as List<TimerInfoDto>? }
	var seriesTimers by remember { mutableStateOf<List<SeriesTimerInfoDto>>(emptyList()) }
	// Grows after something was recorded, cancelled or deleted, so the lists are read again
	var version by remember { mutableIntStateOf(0) }
	var notice by remember { mutableStateOf<String?>(null) }

	/** The programme, the recording or the timer whose choices are shown. */
	var chosenProgram by remember { mutableStateOf<BaseItemDto?>(null) }
	var chosenRecording by remember { mutableStateOf<BaseItemDto?>(null) }
	var chosenTimer by remember { mutableStateOf<TimerInfoDto?>(null) }
	var chosenSeries by remember { mutableStateOf<SeriesTimerInfoDto?>(null) }

	// What is on changes by itself: the channels are read again every minute while the screen is shown
	LaunchedEffect(version) {
		while (true) {
			runCatching { LiveTv.channels() }.onSuccess {
				channels = it
				failed = false
			}.onFailure { if (channels == null) failed = true }
			delay(60_000)
		}
	}
	LaunchedEffect(tab, version, guideWanted, channels?.size) {
		when (tab) {
			TvTab.Guide -> {
				val ids = channels.orEmpty().sortedByDescending { it.currentProgram != null }.take(guideWanted).map { it.id }.filter { it !in guide || version > 0 }
				ids.chunked(GUIDE_CHUNK).forEach { chunk ->
					runCatching { LiveTv.guide(chunk) }.onSuccess { found -> guide = guide + chunk.associateWith { found[it].orEmpty() } }
				}
			}
			TvTab.Recordings -> recordings = runCatching { LiveTv.recordings() }.getOrDefault(emptyList())
			TvTab.Timers -> {
				timers = runCatching { LiveTv.timers() }.getOrDefault(emptyList())
				seriesTimers = runCatching { LiveTv.seriesTimers() }.getOrDefault(emptyList())
			}
			TvTab.Channels -> Unit
		}
	}
	LaunchedEffect(notice) {
		if (notice != null) {
			delay(3500)
			notice = null
		}
	}

	fun act(done: String, action: suspend () -> Unit) {
		scope.launch {
			runCatching { action() }
				.onSuccess {
					notice = done
					version++
				}
				.onFailure { notice = str(R.string.server_refused, it.message ?: str(R.string.unknown_error)) }
		}
	}

	Box(Modifier.fillMaxSize()) {
		AuroraBackground()
		Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(top = if (compact) 12.dp else 30.dp)) {
			Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(horizontal = Edge)) {
				T(str(R.string.live_tv), style = if (compact) Type.Title else Type.Display, maxLines = 1)
				channels?.takeIf { it.isNotEmpty() }?.let {
					T(
						counted(it.size, R.string.one_channel, R.string.count_channels),
						color = Abyss.TextDim,
						modifier = Modifier.padding(start = 16.dp, bottom = if (compact) 3.dp else 8.dp),
					)
				}
			}
			LazyRow(
				horizontalArrangement = Arrangement.spacedBy(8.dp),
				contentPadding = PaddingValues(horizontal = Edge, vertical = 10.dp),
			) {
				items(TvTab.entries) { entry ->
					PillButton(entry.label, prominent = tab == entry, focusKey = "tv-tab-${entry.name}", onClick = { tab = entry })
				}
			}

			val list = channels
			// In the guide the channels that have programmes come first: the others have nothing to show
			val guided = remember(list) { list.orEmpty().sortedByDescending { it.currentProgram != null } }
			when {
				failed -> Empty(str(R.string.could_not_reach_the_server_2))
				list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { JellyLoader(56.dp) }
				list.isEmpty() && tab != TvTab.Recordings -> Empty(
					str(R.string.no_channel_yet_nlive_tv_is_set_up_on_the_jel),
				)
				tab == TvTab.Channels -> LazyVerticalGrid(
					columns = GridCells.Adaptive(if (compact) 280.dp else 250.dp),
					horizontalArrangement = Arrangement.spacedBy(12.dp),
					verticalArrangement = Arrangement.spacedBy(10.dp),
					contentPadding = PaddingValues(start = Edge, end = Edge, top = 6.dp, bottom = 40.dp),
					modifier = Modifier.fillMaxSize(),
				) {
					gridItemsIndexed(list, key = { _, channel -> channel.id }) { index, channel ->
						ChannelCard(
							channel = channel,
							focusKey = "tv-ch-${channel.id}",
							autoFocus = index == 0,
							onClick = { nav.play(channel) },
							onLongClick = { channel.currentProgram?.let { chosenProgram = it } },
						)
					}
				}
				tab == TvTab.Guide -> LazyColumn(
					verticalArrangement = Arrangement.spacedBy(14.dp),
					contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp),
					modifier = Modifier.fillMaxSize(),
				) {
					itemsIndexed(guided, key = { _, channel -> channel.id }) { index, channel ->
						if (index >= guideWanted - 6 && guideWanted < list.size) LaunchedEffect(guideWanted) { guideWanted += GUIDE_CHUNK }
						GuideRow(channel, guide[channel.id], onChannel = { nav.play(channel) }, onProgram = { chosenProgram = it })
					}
				}
				tab == TvTab.Recordings -> {
					val found = recordings
					when {
						found == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { JellyLoader(56.dp) }
						found.isEmpty() -> Empty(str(R.string.no_recording_nchoose_a_programme_in_the_guid))
						else -> LazyVerticalGrid(
							columns = GridCells.Adaptive(if (compact) 150.dp else 224.dp),
							horizontalArrangement = Arrangement.spacedBy(16.dp),
							verticalArrangement = Arrangement.spacedBy(18.dp),
							contentPadding = PaddingValues(start = Edge, end = Edge, top = 6.dp, bottom = 40.dp),
							modifier = Modifier.fillMaxSize(),
						) {
							gridItemsIndexed(found, key = { _, item -> item.id }) { index, item ->
								LandscapeCard(
									item = item,
									width = androidx.compose.ui.unit.Dp.Unspecified,
									focusKey = "tv-rec-${item.id}",
									autoFocus = index == 0,
									onClick = { chosenRecording = item },
								)
							}
						}
					}
				}
				else -> {
					val planned = timers
					when {
						planned == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { JellyLoader(56.dp) }
						planned.isEmpty() && seriesTimers.isEmpty() -> Empty(str(R.string.nothing_is_scheduled_nchoose_an_upcoming_pro))
						else -> LazyColumn(
							verticalArrangement = Arrangement.spacedBy(4.dp),
							contentPadding = PaddingValues(start = Edge - 14.dp, end = Edge - 14.dp, top = 6.dp, bottom = 40.dp),
							modifier = Modifier.fillMaxSize(),
						) {
							if (seriesTimers.isNotEmpty()) item { T(str(R.string.series), style = Type.Section, modifier = Modifier.padding(start = 14.dp, bottom = 4.dp)) }
							itemsIndexed(seriesTimers, key = { _, timer -> "s-" + timer.id }) { _, timer ->
								TimerLine(
									icon = Icons.Rounded.Repeat,
									title = timer.name.orEmpty(),
									detail = listOfNotNull(
										if (timer.recordAnyChannel == true) str(R.string.all_channels) else timer.channelName,
										if (timer.recordNewOnly == true) str(R.string.new_episodes) else str(R.string.all_episodes),
									).joinToString(" · "),
									focusKey = "tv-st-${timer.id}",
									onClick = { chosenSeries = timer },
								)
							}
							if (planned.isNotEmpty()) item { T(str(R.string.upcoming), style = Type.Section, modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 4.dp)) }
							itemsIndexed(planned, key = { _, timer -> "t-" + timer.id }) { _, timer ->
								TimerLine(
									icon = Icons.Rounded.FiberManualRecord,
									title = timer.name.orEmpty(),
									detail = listOfNotNull(timer.channelName, airTime(timer.startDate, timer.endDate)).joinToString(" · "),
									focusKey = "tv-t-${timer.id}",
									onClick = { chosenTimer = timer },
								)
							}
						}
					}
				}
			}
		}

		notice?.let {
			Box(
				Modifier
					.align(Alignment.BottomCenter)
					.windowInsetsPadding(WindowInsets.safeDrawing)
					.padding(bottom = 24.dp)
					.clip(Abyss.PillShape)
					.background(Color(0xF2141820))
					.padding(horizontal = 18.dp, vertical = 10.dp),
			) { T(it, style = Type.BodyStrong) }
		}
	}

	chosenProgram?.let { program ->
		val channel = channels.orEmpty().firstOrNull { it.id == program.channelId }
		val programId = program.id.toString().replace("-", "")
		val onAir = program.airProgress() != null
		OptionsDialog(
			title = program.name.orEmpty(),
			subtitle = listOfNotNull(program.programLine(), channel?.name ?: program.channelName, airTime(program.startDate, program.endDate)).joinToString(" · "),
			onDismiss = { chosenProgram = null },
			options = buildList {
				if (onAir && channel != null) add(Option(str(R.string.watch), Icons.Rounded.PlayArrow, detail = str(R.string.live_on, channel.name.orEmpty())) {
					chosenProgram = null
					nav.play(channel)
				})
				val timerId = program.timerId
				if (timerId != null) add(Option(str(R.string.cancel_the_recording), Icons.Rounded.Close) {
					chosenProgram = null
					act(str(R.string.recording_cancelled)) { LiveTv.cancel(timerId) }
				}) else add(Option(str(R.string.record), Icons.Rounded.FiberManualRecord, detail = if (onAir) str(R.string.from_now_on) else str(R.string.this_programme_only)) {
					chosenProgram = null
					act(str(R.string.recording_scheduled)) { LiveTv.record(programId) }
				})
				val seriesTimerId = program.seriesTimerId
				if (seriesTimerId != null) add(Option(str(R.string.stop_recording_the_series), Icons.Rounded.Close) {
					chosenProgram = null
					act(str(R.string.series_removed_from_the_recordings)) { LiveTv.cancelSeries(seriesTimerId) }
				}) else if (program.isSeries == true) add(Option(str(R.string.record_the_series), Icons.Rounded.Repeat, detail = str(R.string.every_upcoming_episode)) {
					chosenProgram = null
					act(str(R.string.series_scheduled)) { LiveTv.recordSeries(programId) }
				})
				program.overview?.takeIf { it.isNotBlank() }?.let { add(Option(it.take(220) + if (it.length > 220) "…" else "", onClick = {})) }
			},
		)
	}
	chosenRecording?.let { recording ->
		OptionsDialog(
			title = recording.name.orEmpty(),
			subtitle = listOfNotNull(recording.programLine(), recording.channelName, airTime(recording.startDate, recording.endDate)).joinToString(" · "),
			onDismiss = { chosenRecording = null },
			options = listOf(
				Option(str(R.string.play), Icons.Rounded.PlayArrow) {
					chosenRecording = null
					nav.play(recording)
				},
				Option(str(R.string.play_from_the_beginning), Icons.Rounded.PlayArrow) {
					chosenRecording = null
					nav.play(recording, fromStart = true)
				},
				Option(str(R.string.delete), Icons.Rounded.Delete, detail = str(R.string.the_file_is_deleted_from_the_server)) {
					chosenRecording = null
					recordings = recordings?.filter { it.id != recording.id }
					act(str(R.string.recording_deleted)) { LiveTv.deleteRecording(recording.id) }
				},
			),
		)
	}
	chosenTimer?.let { timer ->
		OptionsDialog(
			title = timer.name.orEmpty(),
			subtitle = listOfNotNull(timer.channelName, airTime(timer.startDate, timer.endDate)).joinToString(" · "),
			onDismiss = { chosenTimer = null },
			options = listOf(
				Option(str(R.string.cancel_the_recording), Icons.Rounded.Close) {
					chosenTimer = null
					timer.id?.let { id -> act(str(R.string.recording_cancelled)) { LiveTv.cancel(id) } }
				},
			),
		)
	}
	chosenSeries?.let { timer ->
		OptionsDialog(
			title = timer.name.orEmpty(),
			subtitle = str(R.string.series_recording),
			onDismiss = { chosenSeries = null },
			options = listOf(
				Option(str(R.string.stop_recording_the_series), Icons.Rounded.Close) {
					chosenSeries = null
					timer.id?.let { id -> act(str(R.string.series_removed_from_the_recordings)) { LiveTv.cancelSeries(id) } }
				},
			),
		)
	}
}

@Composable
private fun Empty(text: String) {
	Box(Modifier.fillMaxSize().padding(horizontal = Edge), contentAlignment = Alignment.Center) {
		Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
			Icon(Icons.Rounded.LiveTv, tint = Abyss.TextFaint, size = 44.dp)
			T(text, color = Abyss.TextDim, align = androidx.compose.ui.text.style.TextAlign.Center)
		}
	}
}

@Composable
private fun ChannelLogo(channel: BaseItemDto, modifier: Modifier = Modifier) {
	Box(modifier.clip(RoundedCornerShape(10.dp)).background(Abyss.Glass), contentAlignment = Alignment.Center) {
		val logo = Img.primary(channel, 160)
		if (logo != null) NetImage(logo, Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit)
		else T(channel.channelNumber ?: channel.name.orEmpty().take(3), style = Type.BodyStrong, color = Abyss.TextDim, maxLines = 1)
	}
}

/** A channel with what it shows right now and how far that programme is. */
@Composable
private fun ChannelCard(channel: BaseItemDto, focusKey: String, autoFocus: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
	Focusable(
		onClick = onClick,
		onLongClick = onLongClick,
		shape = RoundedCornerShape(14.dp),
		scale = 1.03f,
		outline = false,
		focusKey = focusKey,
		autoFocus = autoFocus,
		modifier = Modifier.fillMaxWidth(),
	) { focused ->
		val background by animateColorAsState(if (focused) Abyss.Accent else Abyss.Glass, tween(140), label = "channel")
		val primary = if (focused) Abyss.OnLight else Abyss.Text
		val secondary = if (focused) Abyss.OnLightDim else Abyss.TextDim
		val program = channel.currentProgram
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(12.dp),
			modifier = Modifier.fillMaxWidth().background(background).padding(10.dp),
		) {
			ChannelLogo(channel, Modifier.size(width = 64.dp, height = 48.dp))
			Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
				T(
					listOfNotNull(channel.channelNumber, channel.name).joinToString("  "),
					style = if (program?.name != null) Type.Label else Type.BodyStrong,
					color = if (program?.name != null) secondary else primary,
					maxLines = 2,
				)
				// Without a guide there is nothing to say about what is on: the name of the channel is enough
				if (program?.name != null) T(program.name.orEmpty(), style = Type.BodyStrong, color = primary, maxLines = 1)
				val progress = program?.airProgress()
				if (progress != null) {
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						Box(Modifier.weight(1f).height(3.dp).clip(Abyss.PillShape).background(if (focused) Color(0x33000000) else Abyss.ProgressTrack)) {
							Box(Modifier.fillMaxWidth(progress).height(3.dp).background(if (focused) Abyss.OnLight else Abyss.Progress))
						}
						program.endDate?.let { T(str(R.string.ends_short, it.clock()), style = Type.Caption, color = secondary) }
					}
				}
			}
		}
	}
}

/** One channel of the guide: its name, then what it shows from now on, to scroll sideways. */
@Composable
private fun GuideRow(channel: BaseItemDto, programs: List<BaseItemDto>?, onChannel: () -> Unit, onProgram: (BaseItemDto) -> Unit) {
	Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(horizontal = Edge)) {
			ChannelLogo(channel, Modifier.size(width = 44.dp, height = 32.dp))
			T(listOfNotNull(channel.channelNumber, channel.name).joinToString("  "), style = Type.Section, maxLines = 1)
		}
		when {
			programs == null -> Box(Modifier.padding(start = Edge).width(220.dp).height(64.dp).clip(RoundedCornerShape(12.dp)).background(Abyss.Glass))
			programs.isEmpty() -> PillButton(str(R.string.watch_the_channel), icon = Icons.Rounded.PlayArrow, focusKey = "tv-g-${channel.id}", modifier = Modifier.padding(start = Edge), onClick = onChannel)
			else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = Edge)) {
				items(programs, key = { it.id }) { program ->
					ProgramCard(program, focusKey = "tv-p-${program.id}", onClick = { onProgram(program) })
				}
			}
		}
	}
}

@Composable
private fun ProgramCard(program: BaseItemDto, focusKey: String, onClick: () -> Unit) {
	val progress = program.airProgress()
	Focusable(onClick = onClick, shape = RoundedCornerShape(12.dp), scale = 1.04f, outline = false, focusKey = focusKey) { focused ->
		val background by animateColorAsState(
			when {
				focused -> Abyss.Accent
				progress != null -> Abyss.GlassStrong
				else -> Abyss.Glass
			},
			tween(140), label = "program",
		)
		val primary = if (focused) Abyss.OnLight else Abyss.Text
		val secondary = if (focused) Abyss.OnLightDim else Abyss.TextDim
		Column(Modifier.width(220.dp).background(background).padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
				T(
					if (progress != null) str(R.string.on_now) else airTime(program.startDate, null).orEmpty(),
					style = Type.Caption,
					color = secondary,
					maxLines = 1,
				)
				// A red dot marks what is set to record
				if (program.timerId != null || program.seriesTimerId != null) Icon(Icons.Rounded.FiberManualRecord, tint = Abyss.Heart, size = 10.dp)
			}
			T(program.name.orEmpty(), style = Type.BodyStrong, color = primary, maxLines = 1)
			T(program.programLine() ?: program.endDate?.let { str(R.string.until_time, it.clock()) }.orEmpty(), style = Type.Label, color = secondary, maxLines = 1)
			if (progress != null) Box(Modifier.fillMaxWidth().padding(top = 3.dp).height(3.dp).clip(Abyss.PillShape).background(if (focused) Color(0x33000000) else Abyss.ProgressTrack)) {
				Box(Modifier.fillMaxWidth(progress).height(3.dp).background(if (focused) Abyss.OnLight else Abyss.Progress))
			}
		}
	}
}

@Composable
private fun TimerLine(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, detail: String, focusKey: String, onClick: () -> Unit) {
	Focusable(onClick = onClick, shape = RoundedCornerShape(12.dp), scale = 1.01f, outline = false, focusKey = focusKey, modifier = Modifier.fillMaxWidth()) { focused ->
		val background by animateColorAsState(if (focused) Abyss.Accent else Color.Transparent, tween(140), label = "timer")
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(14.dp),
			modifier = Modifier.fillMaxWidth().background(background).padding(horizontal = 14.dp, vertical = 10.dp),
		) {
			Icon(icon, tint = if (focused) Abyss.OnLight else Abyss.Heart, size = 18.dp)
			Column(Modifier.weight(1f)) {
				T(title, style = Type.BodyStrong, color = if (focused) Abyss.OnLight else Abyss.Text, maxLines = 1)
				if (detail.isNotEmpty()) T(detail, style = Type.Label, color = if (focused) Abyss.OnLightDim else Abyss.TextDim, maxLines = 1)
			}
		}
	}
}

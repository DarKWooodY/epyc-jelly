package app.epyc.jelly.ui.screens

import app.epyc.jelly.R
import app.epyc.jelly.data.str
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.HighQuality
import app.epyc.jelly.data.codecLabel
import app.epyc.jelly.data.dynamicRangeLabel
import app.epyc.jelly.data.resolutionLabel
import app.epyc.jelly.data.soundLabel
import app.epyc.jelly.data.languageFlag
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import app.epyc.jelly.data.Img
import app.epyc.jelly.data.Settings
import app.epyc.jelly.data.episodeCode
import app.epyc.jelly.data.formatClock
import app.epyc.jelly.data.trackDetail
import app.epyc.jelly.data.trackTitle
import app.epyc.jelly.data.ticksToMs
import app.epyc.jelly.playback.PlayerController
import app.epyc.jelly.ui.LocalNav
import app.epyc.jelly.ui.Screen
import app.epyc.jelly.ui.components.Focusable
import app.epyc.jelly.ui.components.Icon
import app.epyc.jelly.ui.components.NetImage
import app.epyc.jelly.ui.components.PillButton
import app.epyc.jelly.ui.theme.Abyss
import app.epyc.jelly.ui.theme.Edge
import app.epyc.jelly.ui.theme.LocalLayout
import app.epyc.jelly.ui.theme.T
import app.epyc.jelly.ui.theme.Type
import io.github.peerless2012.ass.media.widget.AssSubtitleView
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaSegmentType
import org.jellyfin.sdk.model.api.MediaStream
import java.util.UUID

/** Almost opaque: what plays behind a panel must not show through its text. */
private val PanelFill = Color(0xF20B0C10)

private enum class Panel { None, Audio, Subtitles, SubtitleSearch, Info, Quality, Speed, Chapters, Version }

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(itemId: UUID, fromStart: Boolean, syncStartTicks: Long? = null) {
	val nav = LocalNav.current
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	val controller = remember { PlayerController(context, scope) }

	LaunchedEffect(Unit) { controller.start(itemId, fromStart, syncStartTicks?.ticksToMs) }
	DisposableEffect(Unit) { onDispose { controller.release() } }
	LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { controller.exo.pause() }

	// Match the refresh rate of the screen to the video (24 images/s films judder on a 60 Hz mode)
	val activity = LocalActivity.current
	LaunchedEffect(controller.frameRate) {
		val fps = controller.frameRate
		if (Settings.matchFrameRate && fps != null && activity != null) matchRefreshRate(activity, fps)
	}
	DisposableEffect(activity) {
		onDispose { activity?.let { resetRefreshRate(it) } }
	}

	// Phones and tablets: play in landscape, full screen, without the system bars
	val isTv = LocalLayout.current.tv
	DisposableEffect(activity, isTv) {
		val window = activity?.window
		if (window != null && !isTv) {
			FullScreen.players++
			FullScreen.enter(activity)
		}
		onDispose {
			if (window != null && !isTv) {
				FullScreen.players--
				// Next episode: the new player is already on screen when the old one leaves, so the
				// bars only come back once no player is left (checked after the switch settles)
				window.decorView.post { if (FullScreen.players == 0) FullScreen.leave(activity) }
			}
		}
	}
	// Back from another app or the notification shade: hide the bars again
	LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
		if (!isTv && activity != null) FullScreen.enter(activity)
	}

	// Position is polled: ExoPlayer does not push it
	var position by remember { mutableLongStateOf(0L) }
	var duration by remember { mutableLongStateOf(0L) }
	var buffered by remember { mutableLongStateOf(0L) }
	LaunchedEffect(Unit) {
		while (true) {
			position = controller.exo.currentPosition
			buffered = controller.exo.bufferedPosition
			duration = controller.exo.duration.takeIf { it != C.TIME_UNSET && it > 0 }
				?: controller.item?.runTimeTicks?.ticksToMs ?: 0L
			delay(400)
		}
	}

	var overlayVisible by remember { mutableStateOf(true) }
	var panel by remember { mutableStateOf(Panel.None) }
	var scaleNotice by remember { mutableStateOf<String?>(null) }
	// A TV always shows the whole picture
	val videoScale = if (LocalLayout.current.tv) "fit" else Settings.videoScale
	var interaction by remember { mutableIntStateOf(0) }
	LaunchedEffect(interaction, overlayVisible, controller.playing, panel) {
		if (overlayVisible && controller.playing && panel == Panel.None) {
			delay(4500)
			overlayVisible = false
		}
	}

	val rootFocus = remember { FocusRequester() }
	val playFocus = remember { FocusRequester() }
	LaunchedEffect(overlayVisible, panel) {
		if (panel != Panel.None) return@LaunchedEffect
		delay(60)
		runCatching { if (overlayVisible) playFocus.requestFocus() else rootFocus.requestFocus() }
	}

	// The part of the video (intro, recap…) the viewer can jump over right now
	val skippable = controller.segments.firstOrNull { segment ->
		(segment.type == MediaSegmentType.INTRO || segment.type == MediaSegmentType.RECAP) &&
			position >= segment.startTicks.ticksToMs && position < segment.endTicks.ticksToMs - 1000
	}
	val next = controller.nextEpisode
	val outro = controller.segments.firstOrNull { it.type == MediaSegmentType.OUTRO }
	// The next episode is announced for the last thirty seconds only: from the start of long credits
	// the card stayed in the way for minutes
	val nearEnd = duration > 0 && next != null && position >= duration - 30_000

	// A channel plays with no beginning and no end: no timeline, and the arrows change channel
	val live = controller.item?.type == BaseItemKind.TV_CHANNEL || controller.item?.type == BaseItemKind.LIVE_TV_CHANNEL
	// A dead channel never sends a picture: after a minute the viewer is told, and can move on
	LaunchedEffect(controller.item?.id, live) {
		if (live) {
			delay(60_000)
			controller.giveUpIfSilent()
		}
	}
	fun zap(step: Int) {
		val channel = controller.item ?: return
		scope.launch {
			app.epyc.jelly.data.LiveTv.neighbour(channel.id, step)?.let { nav.replace(Screen.Player(it.id, fromStart = true)) }
		}
	}

	fun playNext() {
		if (next != null) nav.replace(Screen.Player(next.id, fromStart = true)) else nav.pop()
	}
	LaunchedEffect(controller.ended) {
		if (controller.ended) {
			if (Settings.autoPlayNext && !controller.syncMode) playNext() else nav.pop()
		}
	}
	// Optional: jump over intros and recaps without asking
	LaunchedEffect(skippable?.startTicks) {
		if (Settings.autoSkipIntro && skippable != null) controller.seekTo(skippable.endTicks.ticksToMs)
	}

	BackHandler(enabled = panel != Panel.None || (overlayVisible && controller.playing)) {
		// One press goes straight back to the picture, whether a panel is open or only the controls
		panel = Panel.None
		overlayVisible = false
	}

	Box(
		Modifier
			.fillMaxSize()
			.background(Color.Black)
			.onPreviewKeyEvent { event ->
				if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
				interaction++
				// The information panel has nothing to select: any key puts it away. OK only closes it,
				// the other keys go on to do their usual job (move to another button, play, seek…)
				if (panel == Panel.Info && event.key != Key.Back) {
					panel = Panel.None
					if (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter) return@onPreviewKeyEvent true
				}
				when (event.key) {
					Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> { panel = Panel.None; controller.togglePlay(); overlayVisible = true; true }
					Key.ChannelUp, Key.PageUp -> if (live) { zap(1); true } else false
					Key.ChannelDown, Key.PageDown -> if (live) { zap(-1); true } else false
					Key.MediaFastForward -> { if (!live) controller.seekBy(30_000); overlayVisible = true; true }
					Key.MediaRewind -> { if (!live) controller.seekBy(-10_000); overlayVisible = true; true }
					Key.MediaNext -> { if (live) zap(1) else playNext(); true }
					Key.MediaPrevious -> if (live) { zap(-1); true } else false
					else -> false
				}
			}
			.focusRequester(rootFocus)
			.onKeyEvent { event ->
				// Reached only when nothing in the overlay consumed the key, i.e. the overlay is hidden
				if (event.type != KeyEventType.KeyDown || overlayVisible) return@onKeyEvent false
				when (event.key) {
					Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Spacebar -> {
						if (skippable != null) controller.seekTo(skippable.endTicks.ticksToMs)
						else {
							controller.togglePlay()
							overlayVisible = true
						}
						true
					}
					Key.DirectionLeft -> { if (!live) controller.seekBy(-10_000); overlayVisible = true; true }
					Key.DirectionRight -> { if (!live) controller.seekBy(30_000); overlayVisible = true; true }
					Key.DirectionUp, Key.DirectionDown -> { overlayVisible = true; true }
					else -> false
				}
			}
			.focusable()
			.pointerInput(Unit) {
				detectTapGestures(
					// Touch screens: double tap the left or right half to jump back or forward
					onDoubleTap = { offset ->
						if (controller.item?.type != BaseItemKind.TV_CHANNEL) controller.seekBy(if (offset.x < size.width / 2) -10_000 else 30_000)
						interaction++
					},
					onTap = {
						// With a panel open, a tap on the picture puts it away and returns to the film
						if (panel != Panel.None) {
							panel = Panel.None
							overlayVisible = false
						} else overlayVisible = !overlayVisible
						interaction++
					},
				)
			},
	) {
		AndroidView(
			factory = { viewContext ->
				PlayerView(viewContext).apply {
					useController = false
					keepScreenOn = true
					isFocusable = false
					setShutterBackgroundColor(android.graphics.Color.BLACK)
					player = controller.exo
					subtitleView?.apply {
						// Clean outlined text instead of the default boxed captions
						setStyle(
							CaptionStyleCompat(
								android.graphics.Color.WHITE,
								android.graphics.Color.TRANSPARENT,
								android.graphics.Color.TRANSPARENT,
								CaptionStyleCompat.EDGE_TYPE_OUTLINE,
								android.graphics.Color.BLACK,
								null,
							)
						)
						setFractionalTextSize(0.046f)
						controller.assHandler?.let { addView(AssSubtitleView(viewContext, it)) }
					}
				}
			},
			// Subtitles move up while the controls are shown so they never overlap
			update = { view ->
				view.resizeMode = when (videoScale) {
					"zoom" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
					"fit" -> AspectRatioFrameLayout.RESIZE_MODE_FIT
					// Stretched and forced ratios fill the frame they are given
					else -> AspectRatioFrameLayout.RESIZE_MODE_FILL
				}
				view.subtitleView?.setFractionalTextSize(Settings.subtitleSize)
				view.subtitleView?.setStyle(captionStyle(Settings.subtitleBackground))
				// With a background the viewer's style always wins over the one stored in the file
				view.subtitleView?.setApplyEmbeddedStyles(Settings.subtitleBackground == "outline")
				view.subtitleView?.setBottomPaddingFraction(if (overlayVisible) 0.25f else 0.07f)
			},
			modifier = when (videoScale) {
				"16:9" -> Modifier.align(Alignment.Center).aspectRatio(16f / 9f)
				"4:3" -> Modifier.align(Alignment.Center).aspectRatio(4f / 3f)
				else -> Modifier.fillMaxSize()
			},
		)

		// Loading / error states
		if (controller.error != null) {
			Column(
				horizontalAlignment = Alignment.CenterHorizontally,
				verticalArrangement = Arrangement.spacedBy(14.dp),
				modifier = Modifier.align(Alignment.Center).glassPanel().padding(28.dp),
			) {
				T(controller.error.orEmpty(), style = Type.Section)
				PillButton(str(R.string.back), onClick = { nav.pop() }, autoFocus = true)
			}
		} else if (controller.loading || controller.buffering) {
			app.epyc.jelly.ui.components.JellyLoader(88.dp, Modifier.align(Alignment.Center))
		}

		// Controls
		AnimatedVisibility(
			visible = overlayVisible && controller.error == null,
			enter = fadeIn(tween(220)),
			exit = fadeOut(tween(260)),
		) {
			Box(Modifier.fillMaxSize()) {
				Box(
					Modifier.fillMaxSize().background(
						Brush.verticalGradient(
							0f to Color(0xB3000000),
							0.28f to Color.Transparent,
							0.6f to Color.Transparent,
							1f to Color(0xE6000000),
						)
					)
				)

				val current = controller.item
				Row(
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(16.dp),
					modifier = Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.safeDrawing).padding(start = Edge, top = 32.dp, end = Edge),
				) {
				// A touch screen has no Back key at hand while watching: the way out sits at the top left
				if (!LocalLayout.current.tv) {
					val backLabel = str(R.string.back)
					app.epyc.jelly.ui.components.RoundIconButton(
						androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack,
						onClick = { nav.pop() },
						modifier = Modifier.semantics { contentDescription = backLabel },
					)
				}
				Column(Modifier.weight(1f, fill = false)) {
					if (current != null) {
						val isEpisode = current.type == BaseItemKind.EPISODE
						T(if (isEpisode) current.seriesName ?: current.name.orEmpty() else current.name.orEmpty(), style = Type.Title, maxLines = 1)
						if (isEpisode) {
							T(listOfNotNull(current.episodeCode(), current.name).joinToString(" — "), color = Abyss.TextDim, maxLines = 1)
						}
						if (live) app.epyc.jelly.data.LiveTv.nowOn(current.id)?.let { program ->
							T(
								listOfNotNull(program.name, app.epyc.jelly.data.airTime(program.startDate, program.endDate)).joinToString("  ·  "),
								color = Abyss.TextDim,
								maxLines = 1,
							)
						}
					}
				}
				}

				// Phones and tablets: back, play / pause and forward within thumb reach, in the middle
				if (!LocalLayout.current.tv) Row(
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(if (LocalLayout.current.compact) 40.dp else 64.dp),
					modifier = Modifier.align(Alignment.Center),
				) {
					CenterButton(
						icon = if (live) Icons.Rounded.SkipPrevious else Icons.Rounded.Replay10,
						label = str(if (live) R.string.previous_channel else R.string.back_10_seconds),
						size = 60.dp,
						onClick = { if (live) zap(-1) else controller.seekBy(-10_000); interaction++ },
					)
					// The loader takes this place while the picture waits
					if (controller.loading || controller.buffering) Spacer(Modifier.size(84.dp))
					else CenterButton(
						icon = if (controller.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
						label = str(if (controller.playing) R.string.pause else R.string.play),
						size = 84.dp,
						onClick = { panel = Panel.None; controller.togglePlay(); interaction++ },
					)
					CenterButton(
						icon = if (live) Icons.Rounded.SkipNext else Icons.Rounded.Forward30,
						label = str(if (live) R.string.next_channel else R.string.forward_30_seconds),
						size = 60.dp,
						onClick = { if (live) zap(1) else controller.seekBy(30_000); interaction++ },
					)
				}

				Column(
					verticalArrangement = Arrangement.spacedBy(10.dp),
					modifier = Modifier
						.align(Alignment.BottomCenter)
						.windowInsetsPadding(WindowInsets.safeDrawing)
						.padding(start = Edge, end = Edge, bottom = 30.dp),
				) {
					if (live) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						Box(Modifier.size(9.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Abyss.Heart))
						T(str(R.string.live), style = Type.Label)
					} else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
						T(formatClock(position), style = Type.Label)
						SeekBar(
							position = position,
							buffered = buffered,
							duration = duration,
							marks = controller.chapters.map { it.second },
							onSeekBy = { controller.seekBy(it) },
							onSeekTo = { fraction ->
								controller.seekTo((fraction * duration).toLong())
								interaction++
							},
							modifier = Modifier.weight(1f),
						)
						// Time left, and the time on the clock when the title will be over at the current speed
						val endsAt = if (duration > 0) {
							val left = ((duration - position) / controller.speed).toLong()
							android.text.format.DateFormat.getTimeFormat(LocalContext.current).format(java.util.Date(System.currentTimeMillis() + left))
						} else null
						T(
							if (duration > 0) "-" + formatClock(duration - position) + if (LocalLayout.current.compact) "" else str(R.string.ends_at_inline, endsAt) else "--:--",
							style = Type.Label,
						)
					}
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
						// On a touch screen these three sit large in the middle of the picture instead
						if (LocalLayout.current.tv) {
							if (live) PillButton("", icon = Icons.Rounded.SkipPrevious, onClick = { zap(-1) })
							else PillButton("", icon = Icons.Rounded.Replay10, onClick = { controller.seekBy(-10_000) })
							PillButton(
								text = "",
								icon = if (controller.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
								prominent = true,
								onClick = { panel = Panel.None; controller.togglePlay() },
								modifier = Modifier.focusRequester(playFocus),
							)
							if (live) PillButton("", icon = Icons.Rounded.SkipNext, onClick = { zap(1) })
							else PillButton("", icon = Icons.Rounded.Forward30, onClick = { controller.seekBy(30_000) })
						}
						Spacer(Modifier.weight(1f))
						// On a phone the labels would not fit: the buttons keep their icon only
						val compactBar = LocalLayout.current.compact || !LocalLayout.current.tv
						fun label(text: String) = if (compactBar) "" else text
						PillButton(
							text = if (controller.transcoding) label(str(R.string.transcoding)) else "",
							icon = Icons.Rounded.Info,
							prominent = controller.transcoding,
							onClick = { panel = Panel.Info },
						)
						if (controller.audioStreams.size > 1) {
							PillButton(label(str(R.string.audio)), icon = Icons.Rounded.Audiotrack, onClick = { panel = Panel.Audio })
						}
						if (controller.subtitleStreams.isNotEmpty() || !controller.offline) {
							PillButton(label(str(R.string.subtitles)), icon = Icons.Rounded.Subtitles, prominent = controller.subtitleIndex != null, onClick = { panel = Panel.Subtitles })
						}
						if (!controller.offline) PillButton(
							text = Settings.bitrateChoices.firstOrNull { it.value == controller.qualityKbps }?.label ?: str(R.string.quality),
							icon = Icons.Rounded.HighQuality,
							prominent = controller.qualityKbps < 200_000,
							onClick = { panel = Panel.Quality },
						)
						// Picture format (phones and tablets, whose screens rarely match the video):
						// each press moves to the next one, its name shows briefly
						if (!LocalLayout.current.tv) PillButton(
							text = "",
							icon = Icons.Rounded.AspectRatio,
							prominent = Settings.videoScale != "fit",
							onClick = {
								val choices = Settings.videoScaleChoices
								val following = choices[(choices.indexOfFirst { it.value == Settings.videoScale } + 1) % choices.size]
								Settings.saveVideoScale(following.value)
								scaleNotice = following.label
							},
						)
						if (controller.versions.size > 1 && !controller.syncMode && !controller.offline) {
							PillButton(label(str(R.string.version)), icon = Icons.Rounded.VideoLibrary, onClick = { panel = Panel.Version })
						}
						// The group plays at one speed: no choice while watching together
						if (!controller.syncMode && !live) {
							PillButton(
								text = if (controller.speed != 1f) speedLabel(controller.speed) else "",
								icon = Icons.Rounded.Speed,
								prominent = controller.speed != 1f,
								onClick = { panel = Panel.Speed },
							)
						}
						if (controller.chapters.any { it.second > 0 }) {
							PillButton("", icon = Icons.Rounded.Bookmarks, onClick = { panel = Panel.Chapters })
						}
						if (next != null) {
							PillButton(label(str(R.string.next)), icon = Icons.Rounded.SkipNext, onClick = { playNext() })
						}
					}
				}
			}
		}

		// Name of the picture format just chosen
		scaleNotice?.let { name ->
			LaunchedEffect(name) {
				delay(1600)
				scaleNotice = null
			}
			Box(Modifier.align(Alignment.TopCenter).padding(top = 28.dp).glassPanel().background(PanelFill).padding(horizontal = 22.dp, vertical = 12.dp)) {
				T(str(R.string.format_name, name), style = Type.BodyStrong)
			}
		}

		// Skip intro / recap: reachable with a single press of OK while the controls are hidden
		AnimatedVisibility(
			visible = skippable != null && panel == Panel.None,
			enter = fadeIn() + slideInVertically { it / 2 },
			exit = fadeOut() + slideOutVertically { it / 2 },
			modifier = Modifier.align(Alignment.BottomEnd).padding(end = Edge, bottom = if (overlayVisible) 128.dp else 48.dp),
		) {
			PillButton(
				text = if (skippable?.type == MediaSegmentType.RECAP) str(R.string.skip_recap) else str(R.string.skip_intro),
				icon = Icons.Rounded.SkipNext,
				prominent = true,
				onClick = { skippable?.let { controller.seekTo(it.endTicks.ticksToMs) } },
			)
		}

		// Up next card near the end of an episode
		AnimatedVisibility(
			visible = nearEnd && skippable == null && panel == Panel.None && !overlayVisible,
			enter = fadeIn() + slideInHorizontally { it / 3 },
			exit = fadeOut() + slideOutHorizontally { it / 3 },
			modifier = Modifier.align(Alignment.TopEnd).padding(end = Edge, top = 40.dp),
		) {
			if (next != null) {
				Row(
					verticalAlignment = Alignment.CenterVertically,
					modifier = Modifier.width(360.dp).glassPanel().background(PanelFill).padding(10.dp),
				) {
					NetImage(Img.landscape(next, 320), Modifier.width(130.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)))
					Column(Modifier.padding(start = 14.dp)) {
						T(str(R.string.next_episode), style = Type.Caption, color = Abyss.TextFaint)
						T(listOfNotNull(next.episodeCode(), next.name).joinToString(" — "), style = Type.BodyStrong, maxLines = 2)
						if (duration > 0) T(str(R.string.in_seconds, ((duration - position) / 1000).coerceAtLeast(0)), style = Type.Label, color = Abyss.TextDim)
					}
				}
			}
		}

		// Audio / subtitle picker
		AnimatedVisibility(
			visible = panel != Panel.None,
			enter = fadeIn() + slideInHorizontally { it / 2 },
			exit = fadeOut() + slideOutHorizontally { it / 2 },
			modifier = Modifier.align(Alignment.CenterEnd)
				// The arrows stay inside the open panel instead of sliding to the buttons behind it
				.focusProperties { onExit = { cancelFocusChange() } }
				.focusGroup()
				// A tap on the panel, between two rows, must not count as a tap on the picture behind
				.pointerInput(Unit) { detectTapGestures { } },
		) {
			val audio = panel == Panel.Audio
			if (panel == Panel.Info) PlaybackInfoPanel(controller)
			else if (panel == Panel.Quality) QualityPanel(controller.qualityKbps) { kbps ->
				controller.selectQuality(kbps)
				panel = Panel.None
				overlayVisible = false
			}
			else if (panel == Panel.Version) ChoicePanel(
				title = str(R.string.version),
				rows = controller.versions.mapIndexed { index, version ->
					ChoiceRow(version.name?.takeIf { it.isNotBlank() } ?: str(R.string.version_number, index + 1), version.id == controller.media?.id) {
						controller.selectVersion(version.id)
						panel = Panel.None
						overlayVisible = false
					}
				},
			)
			else if (panel == Panel.Speed) ChoicePanel(
				title = str(R.string.speed),
				rows = speedChoices.map { value ->
					ChoiceRow(speedLabel(value), value == controller.speed) {
						controller.selectSpeed(value)
						panel = Panel.None
						overlayVisible = false
					}
				},
			)
			else if (panel == Panel.Chapters) {
				val chapters = controller.chapters
				val currentChapter = chapters.indexOfLast { it.second <= position + 500 }
				ChoicePanel(
					title = str(R.string.chapters),
					rows = chapters.mapIndexed { index, (name, start) ->
						ChoiceRow(formatClock(start) + "  ·  " + name, index == currentChapter) {
							controller.seekTo(start)
							panel = Panel.None
							interaction++
						}
					},
				)
			}
			else if (panel == Panel.SubtitleSearch) SubtitleSearchPanel(controller) {
				panel = Panel.None
				overlayVisible = false
			}
			else TrackPanel(
				delayMs = controller.subtitleDelayMs,
				onShift = controller::shiftSubtitles,
				onSearch = if (controller.offline || controller.syncMode) null else ({ panel = Panel.SubtitleSearch }),
				title = if (audio) str(R.string.audio) else str(R.string.subtitles),
				streams = if (audio) controller.audioStreams else controller.subtitleStreams,
				selected = if (audio) controller.audioIndex else controller.subtitleIndex,
				allowNone = !audio,
				onSelect = { index ->
					if (audio) index?.let(controller::selectAudio) else controller.selectSubtitle(index)
					panel = Panel.None
					overlayVisible = false
				},
			)
		}
	}
}

/**
 * Timeline of a title, shared by the video player and the music screen. The remote moves it with
 * left and right once it has the focus, a finger taps it or drags the knob along it.
 */
@Composable
fun SeekBar(
	position: Long,
	buffered: Long,
	duration: Long,
	marks: List<Long>,
	onSeekBy: (Long) -> Unit,
	onSeekTo: (Float) -> Unit,
	modifier: Modifier = Modifier,
	backStepMs: Long = 10_000,
	forwardStepMs: Long = 30_000,
) {
	val interaction = remember { MutableInteractionSource() }
	val focused by interaction.collectIsFocusedAsState()
	// While a finger drags along the bar it shows where the title will start again, not where it is
	var dragging by remember { mutableStateOf<Float?>(null) }
	val active = focused || dragging != null
	val height by animateDpAsState(if (active) 10.dp else 5.dp, label = "seekHeight")
	val fill by animateColorAsState(if (active) Abyss.Accent else Abyss.Accent.copy(alpha = 0.85f), label = "seekFill")
	val played = dragging ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
	val loaded = if (duration > 0) (buffered.toFloat() / duration).coerceIn(0f, 1f) else 0f

	Box(
		contentAlignment = Alignment.CenterStart,
		modifier = modifier
			.height(26.dp)
			// Touch: tap anywhere on the bar, or drag along it and release
			.pointerInput(duration) {
				if (duration > 0) detectTapGestures { offset -> onSeekTo((offset.x / size.width).coerceIn(0f, 1f)) }
			}
			.pointerInput(duration) {
				if (duration > 0) {
					var x = 0f
					detectHorizontalDragGestures(
						onDragStart = { x = it.x; dragging = (x / size.width).coerceIn(0f, 1f) },
						onDragEnd = { onSeekTo((x / size.width).coerceIn(0f, 1f)); dragging = null },
						onDragCancel = { dragging = null },
					) { change, amount ->
						change.consume()
						x += amount
						dragging = (x / size.width).coerceIn(0f, 1f)
					}
				}
			}
			.onKeyEvent { event ->
				if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
				when (event.key) {
					Key.DirectionLeft -> { onSeekBy(-backStepMs); true }
					Key.DirectionRight -> { onSeekBy(forwardStepMs); true }
					else -> false
				}
			}
			.focusable(interactionSource = interaction),
	) {
		Box(
			Modifier.fillMaxWidth().height(height).clip(Abyss.PillShape).background(Abyss.ProgressTrack)
				// A thin gap at the start of every chapter
				.drawWithContent {
					drawContent()
					if (duration > 0) marks.forEach { start ->
						if (start in 1 until duration) {
							val x = size.width * start / duration
							drawRect(Color(0xCC000000), Offset(x - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
						}
					}
				}
		) {
			Box(Modifier.fillMaxHeight().fillMaxWidth(loaded).background(Color(0x40FFFFFF)))
			Box(Modifier.fillMaxHeight().fillMaxWidth(played).clip(Abyss.PillShape).background(fill))
		}
		if (active) {
			Row(Modifier.fillMaxWidth()) {
				if (played > 0f) Spacer(Modifier.weight(played))
				Box(Modifier.size(18.dp).clip(CircleShape).background(Abyss.Accent))
				if (played < 1f) Spacer(Modifier.weight(1f - played))
			}
		}
	}
}

@Composable
private fun TrackPanel(
	title: String,
	streams: List<MediaStream>,
	selected: Int?,
	allowNone: Boolean,
	delayMs: Long = 0L,
	onShift: (Long) -> Unit = {},
	onSearch: (() -> Unit)? = null,
	onSelect: (Int?) -> Unit,
) {
	Column(
		modifier = Modifier
			.padding(end = 32.dp)
			.width(340.dp)
			.fillMaxHeight(0.78f)
			.glassPanel()
			.background(PanelFill)
			.padding(vertical = 18.dp),
	) {
		T(title, style = Type.Title, modifier = Modifier.padding(start = 24.dp, bottom = 8.dp))
		// With many languages the current one can be far down: the list opens on it so it can take the focus
		val ordered = remember(streams) { Settings.orderByLanguage(streams, { it.language }, { it.trackTitle() }) }
		// All the rows are laid out at once (a few dozen at most): the arrows always reach the next one
		Column(
			verticalArrangement = Arrangement.spacedBy(4.dp),
			modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
		) {
			// Look of the subtitles, changed on the spot: the picture behind shows the result
			if (allowNone) {
				run { T(str(R.string.header_appearance), style = Type.Caption, color = Abyss.TextFaint, modifier = Modifier.padding(start = 14.dp, bottom = 2.dp)) }
				run {
					val sizes = Settings.subtitleSizeChoices
					val at = sizes.indexOfFirst { it.value == Settings.subtitleSize }.coerceAtLeast(0)
					TrackRow(str(R.string.size_choice, sizes[at].label), selected = false, autoFocus = false) {
						Settings.saveSubtitleSize(sizes[(at + 1) % sizes.size].value)
					}
				}
				run {
					val backgrounds = Settings.subtitleBackgroundChoices
					val at = backgrounds.indexOfFirst { it.value == Settings.subtitleBackground }.coerceAtLeast(0)
					TrackRow(str(R.string.background_choice, backgrounds[at].label), selected = false, autoFocus = false) {
						Settings.saveSubtitleBackground(backgrounds[(at + 1) % backgrounds.size].value)
					}
				}
				// Out of step with the voices: half a second at a time, for this title only
				run {
					val shown = when {
						delayMs == 0L -> str(R.string.none_lower)
						delayMs > 0 -> "+" + (delayMs / 1000f).toString().replace('.', ',') + str(R.string.s_later)
						else -> (delayMs / 1000f).toString().replace('.', ',').replace("-", "−") + str(R.string.s_earlier)
					}
					T(str(R.string.delay_value, shown.uppercase()), style = Type.Caption, color = Abyss.TextFaint, modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 2.dp))
				}
				run { TrackRow(str(R.string.show_earlier_0_25_s), selected = false, autoFocus = false) { onShift(-250) } }
				run { TrackRow(str(R.string.show_later_0_25_s), selected = false, autoFocus = false) { onShift(250) } }
				run { T(str(R.string.header_language), style = Type.Caption, color = Abyss.TextFaint, modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 2.dp)) }
				if (onSearch != null) run { TrackRow(str(R.string.search_online), selected = false, autoFocus = false, onClick = onSearch) }
			}
			if (allowNone) run {
				TrackRow(str(R.string.off), selected == null, autoFocus = selected == null) { onSelect(null) }
			}
			ordered.forEach { stream ->
				TrackRow(
					label = stream.trackTitle(),
					detail = stream.trackDetail(),
					selected = stream.index == selected,
					autoFocus = stream.index == selected || (!allowNone && selected == null && stream == ordered.first()),
				) { onSelect(stream.index) }
			}
		}
	}
}

private val searchLanguages = listOf(
	"fre" to str(R.string.french), "eng" to str(R.string.english), "spa" to str(R.string.spanish), "ger" to str(R.string.german), "ita" to str(R.string.italian), "por" to str(R.string.portuguese),
)

/** Looks for subtitles on the Internet through the server, and adds the chosen ones to the title. */
@Composable
private fun SubtitleSearchPanel(controller: PlayerController, onDone: () -> Unit) {
	val scope = rememberCoroutineScope()
	val preferred = mapOf("fr" to "fre", "en" to "eng", "es" to "spa", "de" to "ger", "it" to "ita")[Settings.subtitleLanguage] ?: "fre"
	var language by remember { mutableStateOf(preferred) }
	var results by remember { mutableStateOf<List<org.jellyfin.sdk.model.api.RemoteSubtitleInfo>?>(null) }
	var failed by remember { mutableStateOf(false) }
	var fetching by remember { mutableStateOf(false) }
	LaunchedEffect(language) {
		results = null
		failed = false
		controller.searchSubtitles(language)
			.onSuccess { found -> results = found.sortedByDescending { it.downloadCount ?: 0 }.take(30) }
			.onFailure { failed = true }
	}

	Column(
		modifier = Modifier
			.padding(end = 32.dp)
			.width(420.dp)
			.fillMaxHeight(0.78f)
			.glassPanel()
			.background(PanelFill)
			.padding(vertical = 18.dp),
	) {
		T(str(R.string.online_subtitles), style = Type.Title, modifier = Modifier.padding(start = 24.dp))
		T(
			when {
				fetching -> str(R.string.the_server_is_downloading)
				failed -> str(R.string.search_failed_the_server_has_no_subtitle_pro)
				results == null -> str(R.string.searching)
				results!!.isEmpty() -> str(R.string.no_result_in_this_language)
				else -> str(R.string.the_server_downloads_the_one_you_choose_and)
			},
			style = Type.Label,
			color = Abyss.TextDim,
			modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 2.dp, bottom = 8.dp),
		)
		Column(
			verticalArrangement = Arrangement.spacedBy(4.dp),
			modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
		) {
			run {
				val at = searchLanguages.indexOfFirst { it.first == language }.coerceAtLeast(0)
				TrackRow(str(R.string.language_choice, searchLanguages[at].second), selected = false, autoFocus = true) {
					if (!fetching) language = searchLanguages[(at + 1) % searchLanguages.size].first
				}
			}
			results.orEmpty().forEach { found ->
				val details = listOfNotNull(
					found.providerName,
					found.format?.uppercase(),
					found.downloadCount?.takeIf { it > 0 }?.let { str(R.string.count_downloads, it) },
					if (found.hearingImpaired == true) str(R.string.hearing_impaired_lower) else null,
					if (found.forced == true) str(R.string.forced_2) else null,
					if (found.machineTranslated == true || found.aiTranslated == true) str(R.string.machine_translation) else null,
				).joinToString(" · ")
				TrackRow(found.name ?: str(R.string.subtitles), selected = false, autoFocus = false, detail = details) {
					if (fetching) return@TrackRow
					fetching = true
					scope.launch {
						val added = controller.fetchSubtitle(found)
						app.epyc.jelly.data.SyncPlay.notice = if (added) str(R.string.subtitles_added) else str(R.string.these_subtitles_could_not_be_added)
						fetching = false
						if (added) onDone()
					}
				}
			}
		}
	}
}

private val speedChoices = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

private fun speedLabel(value: Float) = if (value == 1f) str(R.string.normal) else "× " + value.toString().removeSuffix(".0").replace('.', ',')

private class ChoiceRow(val label: String, val selected: Boolean, val onClick: () -> Unit)

/** A list of choices on the side of the player; the current one is focused when it opens. */
@Composable
private fun ChoicePanel(title: String, rows: List<ChoiceRow>) {
	val start = remember { rows.indexOfFirst { it.selected }.coerceAtLeast(0) }
	Column(
		modifier = Modifier
			.padding(end = 32.dp)
			.width(340.dp)
			.fillMaxHeight(0.78f)
			.glassPanel()
			.background(PanelFill)
			.padding(vertical = 18.dp),
	) {
		T(title, style = Type.Title, modifier = Modifier.padding(start = 24.dp, bottom = 8.dp))
		Column(
			verticalArrangement = Arrangement.spacedBy(4.dp),
			modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
		) {
			repeat(rows.size) { index ->
				val row = rows[index]
				TrackRow(row.label, row.selected, autoFocus = index == start, onClick = row.onClick)
			}
		}
	}
}

@Composable
private fun TrackRow(label: String, selected: Boolean, autoFocus: Boolean, detail: String? = null, onClick: () -> Unit) {
	val requester = remember { FocusRequester() }
	LaunchedEffect(Unit) { if (autoFocus) runCatching { requester.requestFocus() } }
	Focusable(
		onClick = onClick,
		shape = RoundedCornerShape(14.dp),
		scale = 1.02f,
		outline = false,
		modifier = Modifier.fillMaxWidth().focusRequester(requester),
	) { focused ->
		val background by animateColorAsState(if (focused) Abyss.Accent else Color.Transparent, tween(160), label = "trackBg")
		val content = if (focused) Abyss.OnLight else Abyss.Text
		Row(
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier.fillMaxWidth().background(background).padding(horizontal = 14.dp, vertical = 11.dp),
		) {
			Column(Modifier.weight(1f)) {
				T(label, color = content, style = if (detail != null) Type.BodyStrong else Type.Body, maxLines = 2)
				if (!detail.isNullOrBlank()) T(detail, color = if (focused) Abyss.OnLightDim else Abyss.TextDim, style = Type.Label, maxLines = 1)
			}
			if (selected) Icon(Icons.Rounded.Check, tint = content, size = 18.dp)
		}
	}
}

private fun captionStyle(background: String) = when (background) {
	"black" -> CaptionStyleCompat(
		android.graphics.Color.WHITE, android.graphics.Color.BLACK, android.graphics.Color.TRANSPARENT,
		CaptionStyleCompat.EDGE_TYPE_NONE, android.graphics.Color.BLACK, null,
	)
	"dim" -> CaptionStyleCompat(
		android.graphics.Color.WHITE, 0xB3000000.toInt(), android.graphics.Color.TRANSPARENT,
		CaptionStyleCompat.EDGE_TYPE_NONE, android.graphics.Color.BLACK, null,
	)
	else -> CaptionStyleCompat(
		android.graphics.Color.WHITE, android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT,
		CaptionStyleCompat.EDGE_TYPE_OUTLINE, android.graphics.Color.BLACK, null,
	)
}

/**
 * Asks the system for the display mode whose refresh rate is the closest multiple of the video's
 * frame rate, at the current resolution. Does nothing when the current mode is already the best.
 */
private fun matchRefreshRate(activity: android.app.Activity, fps: Float) {
	val display = activity.window.decorView.display ?: return
	val current = display.mode
	val best = display.supportedModes
		.filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
		.minWithOrNull(
			compareBy<android.view.Display.Mode> { mode ->
				(1..3).minOf { multiple -> kotlin.math.abs(mode.refreshRate - fps * multiple) }
			}.thenByDescending { it.refreshRate }
		) ?: return
	val currentError = (1..3).minOf { kotlin.math.abs(current.refreshRate - fps * it) }
	val bestError = (1..3).minOf { kotlin.math.abs(best.refreshRate - fps * it) }
	if (best.modeId == current.modeId || bestError > 0.6f || currentError - bestError < 0.4f) return
	activity.window.attributes = activity.window.attributes.apply { preferredDisplayModeId = best.modeId }
}

private fun resetRefreshRate(activity: android.app.Activity) {
	if (activity.window.attributes.preferredDisplayModeId == 0) return
	activity.window.attributes = activity.window.attributes.apply { preferredDisplayModeId = 0 }
}

/** Answers "why is this being transcoded?" and shows what is actually being played. */
@Composable
private fun PlaybackInfoPanel(controller: PlayerController) {
	val media = controller.media
	val streams = media?.mediaStreams.orEmpty()
	val video = streams.firstOrNull { it.type == org.jellyfin.sdk.model.api.MediaStreamType.VIDEO }
	val audio = controller.audioStreams.firstOrNull { it.index == controller.audioIndex }
	val subtitle = controller.subtitleStreams.firstOrNull { it.index == controller.subtitleIndex }
	val transcode = controller.transcodeInfo

	Column(
		verticalArrangement = Arrangement.spacedBy(12.dp),
		modifier = Modifier
			.padding(end = 32.dp)
			.width(420.dp)
			.glassPanel()
			.background(PanelFill)
			.padding(24.dp),
	) {
		val downloaded = controller.downloadQuality
		T(
			when {
				downloaded != null -> str(R.string.played_from_the_device)
				transcode == null -> str(R.string.direct_play)
				else -> str(R.string.converted_by_the_server_2)
			},
			style = Type.Title,
		)
		if (downloaded != null) {
			T(
				if (controller.downloadConverted) str(R.string.downloaded_converted, downloaded)
				else str(R.string.downloaded_in_original_quality_the_file_play),
				color = Abyss.TextDim,
			)
		} else if (transcode == null) {
			T(str(R.string.the_file_plays_as_it_is_with_no_loss_of_qual), color = Abyss.TextDim)
		} else {
			T(
				if (transcode.videoConverted) str(R.string.the_picture_is_re_encoded_quality_depends_on)
				else str(R.string.the_original_picture_is_kept_only_the_sound),
				color = Abyss.TextDim,
			)
			if (transcode.reasons.isNotEmpty()) {
				T(str(R.string.header_why), style = Type.Caption, color = Abyss.TextFaint)
				transcode.reasons.forEach { T("•  $it") }
			}
		}

		T(str(R.string.header_file), style = Type.Caption, color = Abyss.TextFaint, modifier = Modifier.padding(top = 4.dp))
		InfoLine(str(R.string.format), listOfNotNull(media?.container?.uppercase(), media?.bitrate?.let { "%.1f Mb/s".format(it / 1_000_000f) }).joinToString(" · "))
		if (video != null) InfoLine(
			str(R.string.picture),
			listOfNotNull(
				video.codecLabel(), video.resolutionLabel(), video.dynamicRangeLabel() ?: "SDR",
				controller.frameRate?.let { "%.3f i/s".format(it).replace(",000", "").replace(".000", "") },
			).joinToString(" · "),
		)
		if (audio != null) InfoLine(str(R.string.sound), listOfNotNull(languageFlag(audio.language), audio.codecLabel(), audio.soundLabel()).joinToString(" · "))
		InfoLine(str(R.string.subtitles), subtitle?.let { listOfNotNull(languageFlag(it.language), it.codec?.uppercase()).joinToString(" · ") } ?: str(R.string.off))
	}
}

@Composable
private fun InfoLine(label: String, value: String) {
	Row {
		T(label, color = Abyss.TextDim, modifier = Modifier.width(110.dp))
		T(value.ifEmpty { "—" }, style = Type.BodyStrong, modifier = Modifier.weight(1f))
	}
}

/** Picture quality on the fly: a ceiling below the file's own quality makes the server convert it. */
@Composable
private fun QualityPanel(currentKbps: Int, onSelect: (Int) -> Unit) {
	Column(
		modifier = Modifier
			.padding(end = 32.dp)
			.width(340.dp)
			.glassPanel()
			.background(PanelFill)
			.padding(vertical = 18.dp),
	) {
		T(str(R.string.quality), style = Type.Title, modifier = Modifier.padding(start = 24.dp))
		T(
			str(R.string.maximum_plays_the_original_file_the_others_m),
			style = Type.Label,
			color = Abyss.TextDim,
			modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 2.dp, bottom = 8.dp),
		)
		Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
			Settings.bitrateChoices.forEach { choice ->
				TrackRow(choice.label, selected = choice.value == currentKbps, autoFocus = choice.value == currentKbps) { onSelect(choice.value) }
			}
		}
	}
}

/** Large round touch button laid over the picture (phones and tablets). */
@Composable
private fun CenterButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
	Box(
		contentAlignment = Alignment.Center,
		modifier = Modifier
			.size(size)
			.clip(androidx.compose.foundation.shape.CircleShape)
			.background(Color(0x66000000))
			.then(Modifier.clickable(onClickLabel = label, onClick = onClick))
			.semantics { contentDescription = label },
	) {
		app.epyc.jelly.ui.components.Icon(icon, tint = Color.White, size = size * 0.55f)
	}
}

/** Phones and tablets: landscape without system bars while at least one player is on screen. */
private object FullScreen {
	var players = 0

	fun enter(activity: android.app.Activity) {
		activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
		androidx.core.view.WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
			systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
			hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
		}
	}

	fun leave(activity: android.app.Activity) {
		activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
		androidx.core.view.WindowCompat.getInsetsController(activity.window, activity.window.decorView)
			.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
	}
}

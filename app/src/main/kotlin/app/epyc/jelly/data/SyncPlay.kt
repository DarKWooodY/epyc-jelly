package app.epyc.jelly.data

import app.epyc.jelly.R
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.SyncPlayStateUpdate
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.api.client.extensions.syncPlayApi
import org.jellyfin.sdk.api.client.extensions.timeSyncApi
import org.jellyfin.sdk.api.sockets.subscribe
import org.jellyfin.sdk.model.api.BufferRequestDto
import org.jellyfin.sdk.model.api.GroupInfoDto
import org.jellyfin.sdk.model.api.GroupUpdate
import org.jellyfin.sdk.model.api.JoinGroupRequestDto
import org.jellyfin.sdk.model.api.NewGroupRequestDto
import org.jellyfin.sdk.model.api.PlayQueueUpdateReason
import org.jellyfin.sdk.model.api.PlayRequestDto
import org.jellyfin.sdk.model.api.ReadyRequestDto
import org.jellyfin.sdk.model.api.SeekRequestDto
import org.jellyfin.sdk.model.api.SendCommand
import org.jellyfin.sdk.model.api.SendCommandType
import org.jellyfin.sdk.model.api.SyncPlayCommandMessage
import org.jellyfin.sdk.model.api.SyncPlayGroupDoesNotExistUpdate
import org.jellyfin.sdk.model.api.SyncPlayGroupJoinedUpdate
import org.jellyfin.sdk.model.api.SyncPlayGroupLeftUpdate
import org.jellyfin.sdk.model.api.SyncPlayGroupUpdateMessage
import org.jellyfin.sdk.model.api.SyncPlayNotInGroupUpdate
import org.jellyfin.sdk.model.api.SyncPlayPlayQueueUpdate
import org.jellyfin.sdk.model.api.SyncPlayUserJoinedUpdate
import org.jellyfin.sdk.model.api.SyncPlayUserLeftUpdate
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

/** What a player must be able to do for the group to drive it. */
interface SyncTarget {
	val syncItemId: UUID?
	fun isPlayingNow(): Boolean
	fun positionMs(): Long
	fun applyPause(positionMs: Long)
	fun applyUnpause(positionMs: Long, atLocalMs: Long)
	fun applySeek(positionMs: Long)
	fun applyStop()

	/** [driftMs] is how far ahead of the group this player is (negative when it is late). */
	fun correctDrift(driftMs: Long)
}

/**
 * Watching together (Jellyfin SyncPlay). The server is the conductor: members ask it to play, pause
 * or seek, and it answers every member with a command stamped with the moment to apply it. Clocks
 * are aligned with the server first, so "at 20:15:03.250" means the same instant on every device.
 */
object SyncPlay {
	data class PlayRequest(val itemId: UUID, val startTicks: Long)

	private val api get() = Jelly.api
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
	private var listeners: Job? = null

	/** The group this device is in, null when watching alone. */
	var group by mutableStateOf<GroupInfoDto?>(null)
		private set

	/** A title the group started: the interface opens the player on it. */
	var pending by mutableStateOf<PlayRequest?>(null)

	/** Short message for the viewer ("Léa a rejoint le groupe"). */
	var notice by mutableStateOf<String?>(null)

	val active get() = group != null

	/** An invitation received from another member, waiting for an answer. */
	class Invite(val text: String, val groupName: String)

	var invite by mutableStateOf<Invite?>(null)

	// Jellyfin has no invitation of its own: it travels as a message between devices. Any app shows
	// its text; EPYC Jelly recognises the header and offers to join in one press.
	// The title of an invitation, in every language this app speaks: a member may use another one
	private val INVITE_HEADERS = setOf("Regarder ensemble", "Watch together", "Ver juntos", "Gemeinsam ansehen")

	/** Devices that can be invited: the ones the server lets this account see, apart from this one. */
	suspend fun invitable(): List<org.jellyfin.sdk.model.api.SessionInfoDto> = runCatching {
		api.sessionApi.getSessions(activeWithinSeconds = 900).content
			.filter { it.id != null && (app.epyc.jelly.BuildConfig.DEBUG || it.deviceId != api.deviceInfo.id) }
			.sortedByDescending { it.lastActivityDate }
	}.getOrDefault(emptyList())

	suspend fun invite(device: org.jellyfin.sdk.model.api.SessionInfoDto): Boolean {
		val current = group ?: return false
		val id = device.id ?: return false
		val me = Jelly.session.value?.userName.orEmpty()
		return runCatching {
			api.sessionApi.sendMessageCommand(
				sessionId = id,
				data = org.jellyfin.sdk.model.api.MessageCommand(
					header = str(R.string.watch_together),
					text = str(R.string.invites_you, me, current.groupName),
					timeoutMs = 15_000,
				),
			)
		}.onFailure { android.util.Log.w("EpycSync", "invitation not sent", it) }.isSuccess
	}

	/** Sends the invitation and says how it went. Outlives the panel it was asked from. */
	fun sendInvite(device: org.jellyfin.sdk.model.api.SessionInfoDto) {
		scope.launch {
			val sent = invite(device)
			notice = if (sent) str(R.string.invitation_sent_to, device.userName ?: device.deviceName.orEmpty()) else str(R.string.the_invitation_could_not_be_sent)
		}
	}

	/**
	 * Joins the group an invitation was about and says how it went. Runs in this object's scope:
	 * the invitation dialog closes at once, and its own scope would cancel the join half way.
	 */
	fun accept(invitation: Invite) {
		invite = null
		scope.launch {
			val wanted = groups().firstOrNull { it.groupName == invitation.groupName }
			notice = when {
				wanted == null -> str(R.string.this_group_no_longer_exists)
				runCatching { join(wanted.groupId) }.isSuccess -> str(R.string.you_joined, invitation.groupName)
				else -> str(R.string.could_not_join_the_group)
			}
		}
	}

	private fun onMessage(command: org.jellyfin.sdk.model.api.GeneralCommand) {
		android.util.Log.i("EpycSync", "message ${command.name} keys=${command.arguments.keys}")
		if (command.name != org.jellyfin.sdk.model.api.GeneralCommandType.DISPLAY_MESSAGE) return
		val arguments = command.arguments
		val text = arguments["Text"] ?: arguments["text"] ?: return
		val header = arguments["Header"] ?: arguments["header"]
		val groupName = Regex("[«“„]\\s*(.+?)\\s*[»”“]").find(text)?.groupValues?.get(1)
		if (header in INVITE_HEADERS && groupName != null) {
			if (group?.groupName != groupName || app.epyc.jelly.BuildConfig.DEBUG) invite = Invite(text, groupName)
		} else {
			// Any other message sent to this device (by the administrator for instance) is shown as is
			notice = listOfNotNull(header, text).joinToString(" — ")
		}
	}

	private var playlistItemId: UUID = UUID(0, 0)
	private var target: SyncTarget? = null
	private var heldCommand: SendCommand? = null

	/** Where the group is while it plays: a position and the local time it was reached. */
	private var reference: Pair<Long, Long>? = null
	private var driftJob: Job? = null

	/** Server clock minus local clock, in milliseconds. */
	private var offsetMs = 0L

	private fun LocalDateTime.toMs() = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
	private fun serverNow(): LocalDateTime =
		LocalDateTime.ofInstant(Instant.ofEpochMilli(System.currentTimeMillis() + offsetMs), ZoneId.systemDefault())

	private suspend fun syncClock() {
		var bestTrip = Long.MAX_VALUE
		repeat(4) {
			runCatching {
				val sent = System.currentTimeMillis()
				val response by api.timeSyncApi.getUtcTime()
				val received = System.currentTimeMillis()
				val serverIn = response.requestReceptionTime.toMs()
				val serverOut = response.responseTransmissionTime.toMs()
				val trip = (received - sent) - (serverOut - serverIn)
				// The quickest exchange is the least distorted by the network
				if (trip < bestTrip) {
					bestTrip = trip
					offsetMs = ((serverIn - sent) + (serverOut - received)) / 2
				}
			}.onFailure { android.util.Log.w("EpycSync", "clock sync failed", it) }
		}
	}

	/** Opens the live connection with the server. Called early so it is ready before a group is used. */
	fun listen() {
		if (listeners?.isActive == true) return
		val job = SupervisorJob()
		val listenScope = CoroutineScope(job + Dispatchers.Main)
		api.webSocket.subscribe<SyncPlayGroupUpdateMessage>()
			.onEach { message -> runCatching { message.data?.let(::onUpdate) } }
			.launchIn(listenScope)
		api.webSocket.subscribe<SyncPlayCommandMessage>()
			.onEach { message -> runCatching { message.data?.let(::onCommand) } }
			.launchIn(listenScope)
		api.webSocket.subscribe<org.jellyfin.sdk.model.api.GeneralCommandMessage>()
			.onEach { message -> runCatching { message.data?.let(::onMessage) } }
			.launchIn(listenScope)
		listeners = job
		// Tells the server this device can show messages, so an invitation reaches it
		scope.launch {
			runCatching {
				api.sessionApi.postFullCapabilities(
					data = org.jellyfin.sdk.model.api.ClientCapabilitiesDto(
						playableMediaTypes = listOf(org.jellyfin.sdk.model.api.MediaType.VIDEO, org.jellyfin.sdk.model.api.MediaType.AUDIO),
						supportedCommands = listOf(org.jellyfin.sdk.model.api.GeneralCommandType.DISPLAY_MESSAGE),
						supportsMediaControl = false,
						supportsPersistentIdentifier = true,
					),
				)
			}
		}
	}

	suspend fun groups(): List<GroupInfoDto> = runCatching {
		api.syncPlayApi.syncPlayGetGroups().content
	}.getOrDefault(emptyList())

	suspend fun create(name: String) {
		listen()
		syncClock()
		api.syncPlayApi.syncPlayCreateGroup(NewGroupRequestDto(groupName = name))
		// The confirmation also comes over the live connection, but it may not be listening yet
		if (group == null) group = groups().lastOrNull { it.groupName == name }
	}

	suspend fun join(groupId: UUID) {
		listen()
		syncClock()
		log("joining, clock offset ${offsetMs}ms")
		api.syncPlayApi.syncPlayJoinGroup(JoinGroupRequestDto(groupId = groupId))
		if (group == null) group = groups().firstOrNull { it.groupId == groupId }
	}

	suspend fun leave() {
		runCatching { api.syncPlayApi.syncPlayLeaveGroup() }
		group = null
		heldCommand = null
	}

	/** Forgets everything, used when signing out. */
	fun reset() {
		listeners?.cancel()
		listeners = null
		group = null
		pending = null
		invite = null
		heldCommand = null
		target = null
	}

	private fun log(message: String) = android.util.Log.i("EpycSync", message)

	private fun onUpdate(update: GroupUpdate) {
		log("update ${update.type}" + if (update is SyncPlayPlayQueueUpdate) " reason=${update.data.reason} index=${update.data.playingItemIndex} items=${update.data.playlist.size}" else "")
		when (update) {
			is SyncPlayGroupJoinedUpdate -> group = update.data
			is SyncPlayGroupLeftUpdate, is SyncPlayNotInGroupUpdate, is SyncPlayGroupDoesNotExistUpdate -> {
				group = null
				heldCommand = null
			}
			is SyncPlayUserJoinedUpdate -> {
				notice = str(R.string.joined_the_group, update.data)
				scope.launch { refreshGroup() }
			}
			is SyncPlayUserLeftUpdate -> {
				notice = str(R.string.left_the_group, update.data)
				scope.launch { refreshGroup() }
			}
			is SyncPlayPlayQueueUpdate -> {
				val queue = update.data
				val entry = queue.playlist.getOrNull(queue.playingItemIndex) ?: return
				playlistItemId = entry.playlistItemId
				val startsTitle = queue.reason in setOf(
					PlayQueueUpdateReason.NEW_PLAYLIST, PlayQueueUpdateReason.SET_CURRENT_ITEM,
					PlayQueueUpdateReason.NEXT_ITEM, PlayQueueUpdateReason.PREVIOUS_ITEM,
				)
				if (startsTitle && target?.syncItemId != entry.itemId) {
					// Orders about the previous title no longer apply
					heldCommand = null
					pending = PlayRequest(entry.itemId, queue.startPositionTicks)
				}
			}
			is SyncPlayStateUpdate -> reconcile(update.data.state)
			else -> Unit
		}
	}

	/**
	 * Safety net for an order lost on the way: when the group says it plays (or is paused) and this
	 * device still does the opposite a moment later, it reports to the server, which sends the order again.
	 */
	private fun reconcile(state: GroupStateType) {
		scope.launch {
			delay(1800)
			val player = target ?: return@launch
			when (state) {
				GroupStateType.PLAYING -> if (!player.isPlayingNow()) {
					log("out of step with the group (paused): asking again")
					reportReady(player.positionMs(), playing = false)
				}
				GroupStateType.PAUSED -> if (player.isPlayingNow()) {
					log("out of step with the group (playing): pausing")
					player.applyPause(player.positionMs())
				}
				else -> Unit
			}
		}
	}

	private suspend fun refreshGroup() {
		val id = group?.groupId ?: return
		groups().firstOrNull { it.groupId == id }?.let { group = it }
	}

	private fun onCommand(command: SendCommand) {
		val player = target
		log("command ${command.command} pos=${(command.positionTicks ?: 0L).ticksToMs}ms in=${command.`when`.toMs() - offsetMs - System.currentTimeMillis()}ms player=${player != null}")
		if (player == null) {
			// The player is still opening: it applies the last word of the group once ready
			heldCommand = command
			return
		}
		val positionMs = (command.positionTicks ?: 0L).ticksToMs
		when (command.command) {
			SendCommandType.UNPAUSE -> {
				val atLocalMs = command.`when`.toMs() - offsetMs
				player.applyUnpause(positionMs, atLocalMs)
				reference = positionMs to atLocalMs
				watchDrift()
			}
			SendCommandType.PAUSE -> {
				reference = null
				player.applyPause(positionMs)
			}
			SendCommandType.SEEK -> {
				reference = null
				player.applySeek(positionMs)
			}
			SendCommandType.STOP -> {
				reference = null
				player.applyStop()
			}
		}
	}

	/** While the group plays, compares this player with where the group should be every few seconds. */
	private fun watchDrift() {
		if (driftJob?.isActive == true) return
		driftJob = scope.launch {
			while (true) {
				delay(3000)
				val player = target ?: break
				val (positionMs, atLocalMs) = reference ?: break
				val now = System.currentTimeMillis()
				// The start is still ahead, or was a moment ago: the player is settling
				if (now < atLocalMs + 4000) continue
				val drift = player.positionMs() - (positionMs + (now - atLocalMs))
				if (kotlin.math.abs(drift) > 120) log("drift ${drift}ms")
				player.correctDrift(drift)
			}
		}
	}

	// region Player side

	fun attach(player: SyncTarget) {
		log("player attached, held=${heldCommand?.command}")
		target = player
		heldCommand?.let {
			heldCommand = null
			onCommand(it)
		}
	}

	fun detach(player: SyncTarget) {
		if (target === player) {
			target = null
			reference = null
		}
	}

	/** Asks the group to start a title: every member, this device included, then receives it. */
	fun requestPlay(itemId: UUID, startTicks: Long) {
		scope.launch {
			runCatching {
				api.syncPlayApi.syncPlaySetNewQueue(
					PlayRequestDto(playingQueue = listOf(itemId), playingItemPosition = 0, startPositionTicks = startTicks)
				)
			}.onFailure { notice = str(R.string.the_group_could_not_start_this_title) }
		}
	}

	fun requestPause() {
		scope.launch { runCatching { api.syncPlayApi.syncPlayPause() } }
	}

	fun requestUnpause() {
		scope.launch { runCatching { api.syncPlayApi.syncPlayUnpause() } }
	}

	fun requestSeek(positionMs: Long) {
		scope.launch { runCatching { api.syncPlayApi.syncPlaySeek(SeekRequestDto(positionTicks = positionMs.coerceAtLeast(0).msToTicks)) } }
	}

	fun reportBuffering(positionMs: Long, playing: Boolean) {
		if (!active) return
		scope.launch {
			runCatching {
				api.syncPlayApi.syncPlayBuffering(
					BufferRequestDto(`when` = serverNow(), positionTicks = positionMs.msToTicks, isPlaying = playing, playlistItemId = playlistItemId)
				)
			}
		}
	}

	fun reportReady(positionMs: Long, playing: Boolean) {
		if (!active) return
		log("ready pos=${positionMs}ms playing=$playing")
		scope.launch {
			runCatching {
				api.syncPlayApi.syncPlayReady(
					ReadyRequestDto(`when` = serverNow(), positionTicks = positionMs.msToTicks, isPlaying = playing, playlistItemId = playlistItemId)
				)
			}
		}
	}

	// endregion
}

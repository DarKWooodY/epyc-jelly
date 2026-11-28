package app.epyc.jelly.data

import app.epyc.jelly.R
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jellyfin.sdk.api.client.extensions.displayPreferencesApi
import org.jellyfin.sdk.model.api.MediaStream

/** A choice shown in the settings screen. */
data class Choice<T>(val value: T, val label: String)

/** What plays behind the interface when a title is highlighted. */
enum class AmbientMode { OFF, MUSIC, VIDEO }

/**
 * User preferences, stored on the device. Every property is observable: screens that read one
 * recompose when it changes.
 */
object Settings {
	private lateinit var prefs: SharedPreferences

	/** Quality ceilings, in kilobits per second. Above the ceiling the server converts the video. */
	val bitrateChoices get() = listOf(
		Choice(200_000, str(R.string.maximum)),
		Choice(40_000, "4K"),
		Choice(10_000, "1080p"),
		Choice(4_000, "720p"),
		Choice(1_500, "480p"),
	)
	val audioChoices get() = listOf(
		Choice("", str(R.string.server_s_choice)),
		Choice("fr", str(R.string.french)),
		Choice("en", str(R.string.english)),
		Choice("ja", str(R.string.japanese)),
		Choice("es", str(R.string.spanish)),
		Choice("de", str(R.string.german)),
		Choice("it", str(R.string.italian)),
	)
	val subtitleChoices get() = listOf(
		Choice("", str(R.string.server_s_choice)),
		Choice("off", str(R.string.off)),
		Choice("fr", str(R.string.french)),
		Choice("en", str(R.string.english)),
		Choice("es", str(R.string.spanish)),
		Choice("de", str(R.string.german)),
		Choice("it", str(R.string.italian)),
	)
	val subtitleSizeChoices get() = listOf(
		Choice(0.036f, str(R.string.small)),
		Choice(0.046f, str(R.string.medium)),
		Choice(0.058f, str(R.string.large)),
		Choice(0.072f, str(R.string.very_large)),
	)
	val subtitleBackgroundChoices get() = listOf(
		Choice("outline", str(R.string.none_outline)),
		Choice("dim", str(R.string.dark_background)),
		Choice("black", str(R.string.black_background)),
	)
	/** How the picture fills the screen in the player. */
	val videoScaleChoices get() = listOf(
		Choice("fit", str(R.string.fit)),
		Choice("zoom", str(R.string.fill_the_screen_cropped)),
		Choice("stretch", str(R.string.stretched)),
		Choice("16:9", "16:9"),
		Choice("4:3", "4:3"),
	)
	val ambientChoices get() = listOf(
		Choice(AmbientMode.VIDEO, str(R.string.video_and_music)),
		Choice(AmbientMode.MUSIC, str(R.string.music_only)),
		Choice(AmbientMode.OFF, str(R.string.off_2)),
	)

	var maxBitrateKbps by mutableStateOf(200_000)
		private set
	var audioLanguage by mutableStateOf("")
		private set
	var subtitleLanguage by mutableStateOf("")
		private set
	var subtitleSize by mutableStateOf(0.046f)
		private set
	var ambient by mutableStateOf(AmbientMode.VIDEO)
		private set
	var autoPlayNext by mutableStateOf(true)
		private set
	var autoSkipIntro by mutableStateOf(false)
		private set
	var subtitleBackground by mutableStateOf("outline")
		private set
	var matchFrameRate by mutableStateOf(true)
		private set
	var videoScale by mutableStateOf("fit")
		private set
	/** Downloads wait for an unmetered network (Wi-Fi) unless the viewer allows mobile data. */
	var downloadWifiOnly by mutableStateOf(true)
		private set
	/** A watched downloaded episode is removed and the next one of the show downloaded instead. */
	var smartDownloads by mutableStateOf(false)
		private set
	/** Quality picked for the last download, offered first the next time. */
	var downloadQuality by mutableStateOf("720p")
		private set
	/** A track picked in the player becomes the preferred language for the next titles. */
	var rememberTracks by mutableStateOf(true)
		private set

	fun init(context: Context) {
		prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
		load()
	}

	private fun load() {
		maxBitrateKbps = prefs.getInt("max_bitrate_kbps", 200_000)
		audioLanguage = prefs.getString("audio_language", "").orEmpty()
		subtitleLanguage = prefs.getString("subtitle_language", "").orEmpty()
		subtitleSize = prefs.getFloat("subtitle_size", 0.046f)
		ambient = runCatching { AmbientMode.valueOf(prefs.getString("ambient", null).orEmpty()) }.getOrDefault(AmbientMode.VIDEO)
		autoPlayNext = prefs.getBoolean("auto_play_next", true)
		autoSkipIntro = prefs.getBoolean("auto_skip_intro", false)
		subtitleBackground = prefs.getString("subtitle_background", "outline") ?: "outline"
		matchFrameRate = prefs.getBoolean("match_frame_rate", true)
		videoScale = prefs.getString("video_scale", "fit") ?: "fit"
		rememberTracks = prefs.getBoolean("remember_tracks", true)
		downloadWifiOnly = prefs.getBoolean("download_wifi_only", true)
		smartDownloads = prefs.getBoolean("smart_downloads", false)
		downloadQuality = prefs.getString("download_quality", "720p") ?: "720p"
	}

	fun saveMaxBitrate(value: Int) { maxBitrateKbps = value; prefs.edit().putInt("max_bitrate_kbps", value).apply(); backupSoon() }
	fun saveAudioLanguage(value: String) { audioLanguage = value; prefs.edit().putString("audio_language", value).apply(); backupSoon() }
	fun saveSubtitleLanguage(value: String) { subtitleLanguage = value; prefs.edit().putString("subtitle_language", value).apply(); backupSoon() }
	fun saveSubtitleSize(value: Float) { subtitleSize = value; prefs.edit().putFloat("subtitle_size", value).apply(); backupSoon() }
	fun saveAmbient(value: AmbientMode) { ambient = value; prefs.edit().putString("ambient", value.name).apply(); backupSoon() }
	fun saveAutoPlayNext(value: Boolean) { autoPlayNext = value; prefs.edit().putBoolean("auto_play_next", value).apply(); backupSoon() }
	fun saveAutoSkipIntro(value: Boolean) { autoSkipIntro = value; prefs.edit().putBoolean("auto_skip_intro", value).apply(); backupSoon() }
	fun saveSubtitleBackground(value: String) { subtitleBackground = value; prefs.edit().putString("subtitle_background", value).apply(); backupSoon() }
	fun saveMatchFrameRate(value: Boolean) { matchFrameRate = value; prefs.edit().putBoolean("match_frame_rate", value).apply(); backupSoon() }
	fun saveRememberTracks(value: Boolean) { rememberTracks = value; prefs.edit().putBoolean("remember_tracks", value).apply(); backupSoon() }
	fun saveSmartDownloads(value: Boolean) { smartDownloads = value; prefs.edit().putBoolean("smart_downloads", value).apply(); backupSoon() }
	fun saveDownloadWifiOnly(value: Boolean) { downloadWifiOnly = value; prefs.edit().putBoolean("download_wifi_only", value).apply(); backupSoon() }
	fun saveDownloadQuality(value: String) { downloadQuality = value; prefs.edit().putString("download_quality", value).apply(); backupSoon() }
	fun saveVideoScale(value: String) { videoScale = value; prefs.edit().putString("video_scale", value).apply(); backupSoon() }

	// Jellyfin reports ISO 639-2 codes, sometimes in their bibliographic and sometimes terminologic form
	private val languageCodes = mapOf(
		"fr" to setOf("fr", "fre", "fra"),
		"en" to setOf("en", "eng"),
		"ja" to setOf("ja", "jpn"),
		"es" to setOf("es", "spa"),
		"de" to setOf("de", "ger", "deu"),
		"it" to setOf("it", "ita"),
	)

	/** "fre" and "fra" both become "fr"; a language without a short form keeps its code. */
	private fun shortCode(code: String?): String? {
		val lower = code?.lowercase()?.takeIf { it.isNotBlank() && it != "und" } ?: return null
		return languageCodes.entries.firstOrNull { lower in it.value }?.key ?: lower
	}

	private fun MediaStream.speaks(language: String) = shortCode(this.language) == language

	/** Tracks in the order a viewer looks for them: preferred languages first, then French, English, the rest by name. */
	fun <T> orderByLanguage(tracks: List<T>, language: (T) -> String?, name: (T) -> String): List<T> {
		val device = java.util.Locale.getDefault().language
		val favourites = listOf(subtitleLanguage, audioLanguage, device, "fr", "en").filter { it.length == 2 }.distinct()
		return tracks.sortedWith(
			compareBy<T> { track -> favourites.indexOf(languageCode(language(track))).let { if (it < 0) favourites.size else it } }
				.thenBy { name(it).lowercase() }
		)
	}

	/** Name of a language preference, including one learnt from the player that is not in the list. */
	fun languageLabel(choices: List<Choice<String>>, value: String): String =
		choices.firstOrNull { it.value == value }?.label
			?: java.util.Locale(value).getDisplayLanguage(java.util.Locale.getDefault()).replaceFirstChar { it.uppercase() }

	/** The viewer picked an audio track in the player. */
	fun learnAudio(stream: MediaStream?) {
		if (!rememberTracks) return
		shortCode(stream?.language)?.let { if (it != audioLanguage) saveAudioLanguage(it) }
	}

	/** The viewer picked subtitles in the player, or turned them off ([stream] is null). */
	fun learnSubtitle(stream: MediaStream?) {
		if (!rememberTracks) return
		val wanted = if (stream == null) "off" else shortCode(stream.language) ?: return
		if (wanted != subtitleLanguage) saveSubtitleLanguage(wanted)
	}

	// region Copy kept on the Jellyfin account
	//
	// The settings of this device are also stored with the user on the server, so that reinstalling
	// the app (or clearing its data) brings them back instead of starting from the defaults.

	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
	private var backupJob: Job? = null
	private var synced = false
	private const val PREFS_ID = "epyc-jelly-settings"
	private val client get() = "epyc-jelly-" + android.os.Build.MODEL.replace(Regex("[^A-Za-z0-9]"), "")

	private fun backupSoon() {
		backupJob?.cancel()
		backupJob = scope.launch {
			delay(1500)
			backup()
		}
	}

	private suspend fun backup() {
		val userId = Jelly.session.value?.userId ?: return
		runCatching {
			val api = Jelly.api.displayPreferencesApi
			val current by api.getDisplayPreferences(PREFS_ID, userId, client)
			val values = prefs.all.mapValues { it.value?.toString() }
			api.updateDisplayPreferences(PREFS_ID, userId, client, current.copy(customPrefs = values))
		}.onFailure { android.util.Log.w("EpycJelly", "settings backup failed", it) }
	}

	/** Once per launch, when signed in: restores the settings of a fresh install, else saves them. */
	suspend fun syncWithAccount() {
		if (synced) return
		val userId = Jelly.session.value?.userId ?: return
		synced = true
		if (prefs.all.isNotEmpty()) {
			backup()
			return
		}
		runCatching {
			val saved by Jelly.api.displayPreferencesApi.getDisplayPreferences(PREFS_ID, userId, client)
			val values = saved.customPrefs.filterValues { it != null }
			if (values.isEmpty()) return
			prefs.edit().apply {
				values.forEach { (key, value) ->
					val text = value.orEmpty()
					when (key) {
						"max_bitrate_kbps" -> text.toIntOrNull()?.let { putInt(key, it) }
						"subtitle_size" -> text.toFloatOrNull()?.let { putFloat(key, it) }
						"auto_play_next", "auto_skip_intro", "match_frame_rate", "remember_tracks", "download_wifi_only", "smart_downloads" -> putBoolean(key, text == "true")
						"audio_language", "subtitle_language", "ambient", "subtitle_background", "video_scale", "download_quality" -> putString(key, text)
					}
				}
			}.apply()
			load()
			android.util.Log.i("EpycJelly", "settings restored from the account")
		}.onFailure {
			synced = false
			android.util.Log.w("EpycJelly", "settings restore failed", it)
		}
	}

	// endregion

	/** Index of the audio stream to use, or null to keep what the server picked. */
	fun preferredAudio(streams: List<MediaStream>): Int? {
		if (audioLanguage.isEmpty()) return null
		return streams.firstOrNull { it.speaks(audioLanguage) }?.index
	}

	/**
	 * Subtitle choice: `null` keeps the server's pick, -1 turns subtitles off, otherwise the index of
	 * the stream in the preferred language (full subtitles before "forced" ones).
	 */
	fun preferredSubtitle(streams: List<MediaStream>): Int? = when (subtitleLanguage) {
		"" -> null
		"off" -> -1
		else -> {
			val matching = streams.filter { it.speaks(subtitleLanguage) }
			(matching.firstOrNull { !it.isForced } ?: matching.firstOrNull())?.index
		}
	}
}

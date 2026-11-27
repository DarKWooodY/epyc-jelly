package app.epyc.jelly.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

	val bitrateChoices = listOf(
		Choice(200, "Maximale"),
		Choice(80, "4K · 80 Mb/s"),
		Choice(40, "4K · 40 Mb/s"),
		Choice(20, "1080p · 20 Mb/s"),
		Choice(10, "1080p · 10 Mb/s"),
		Choice(4, "720p · 4 Mb/s"),
	)
	val audioChoices = listOf(
		Choice("", "Choix du serveur"),
		Choice("fr", "Français"),
		Choice("en", "Anglais"),
		Choice("ja", "Japonais"),
		Choice("es", "Espagnol"),
		Choice("de", "Allemand"),
		Choice("it", "Italien"),
	)
	val subtitleChoices = listOf(
		Choice("", "Choix du serveur"),
		Choice("off", "Désactivés"),
		Choice("fr", "Français"),
		Choice("en", "Anglais"),
		Choice("es", "Espagnol"),
		Choice("de", "Allemand"),
		Choice("it", "Italien"),
	)
	val subtitleSizeChoices = listOf(
		Choice(0.036f, "Petits"),
		Choice(0.046f, "Moyens"),
		Choice(0.058f, "Grands"),
		Choice(0.072f, "Très grands"),
	)
	val subtitleBackgroundChoices = listOf(
		Choice("outline", "Aucun (contour)"),
		Choice("dim", "Fond sombre"),
		Choice("black", "Fond noir"),
	)
	val ambientChoices = listOf(
		Choice(AmbientMode.VIDEO, "Vidéo et musique"),
		Choice(AmbientMode.MUSIC, "Musique seulement"),
		Choice(AmbientMode.OFF, "Désactivée"),
	)

	var maxBitrateMbps by mutableStateOf(200)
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

	fun init(context: Context) {
		prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
		maxBitrateMbps = prefs.getInt("max_bitrate", 200)
		audioLanguage = prefs.getString("audio_language", "").orEmpty()
		subtitleLanguage = prefs.getString("subtitle_language", "").orEmpty()
		subtitleSize = prefs.getFloat("subtitle_size", 0.046f)
		ambient = runCatching { AmbientMode.valueOf(prefs.getString("ambient", null).orEmpty()) }.getOrDefault(AmbientMode.VIDEO)
		autoPlayNext = prefs.getBoolean("auto_play_next", true)
		autoSkipIntro = prefs.getBoolean("auto_skip_intro", false)
		subtitleBackground = prefs.getString("subtitle_background", "outline") ?: "outline"
		matchFrameRate = prefs.getBoolean("match_frame_rate", true)
	}

	fun saveMaxBitrate(value: Int) { maxBitrateMbps = value; prefs.edit().putInt("max_bitrate", value).apply() }
	fun saveAudioLanguage(value: String) { audioLanguage = value; prefs.edit().putString("audio_language", value).apply() }
	fun saveSubtitleLanguage(value: String) { subtitleLanguage = value; prefs.edit().putString("subtitle_language", value).apply() }
	fun saveSubtitleSize(value: Float) { subtitleSize = value; prefs.edit().putFloat("subtitle_size", value).apply() }
	fun saveAmbient(value: AmbientMode) { ambient = value; prefs.edit().putString("ambient", value.name).apply() }
	fun saveAutoPlayNext(value: Boolean) { autoPlayNext = value; prefs.edit().putBoolean("auto_play_next", value).apply() }
	fun saveAutoSkipIntro(value: Boolean) { autoSkipIntro = value; prefs.edit().putBoolean("auto_skip_intro", value).apply() }
	fun saveSubtitleBackground(value: String) { subtitleBackground = value; prefs.edit().putString("subtitle_background", value).apply() }
	fun saveMatchFrameRate(value: Boolean) { matchFrameRate = value; prefs.edit().putBoolean("match_frame_rate", value).apply() }

	// Jellyfin reports ISO 639-2 codes, sometimes in their bibliographic and sometimes terminologic form
	private val languageCodes = mapOf(
		"fr" to setOf("fr", "fre", "fra"),
		"en" to setOf("en", "eng"),
		"ja" to setOf("ja", "jpn"),
		"es" to setOf("es", "spa"),
		"de" to setOf("de", "ger", "deu"),
		"it" to setOf("it", "ita"),
	)

	private fun MediaStream.speaks(language: String) =
		this.language?.lowercase() in languageCodes[language].orEmpty()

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

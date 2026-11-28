package app.epyc.jelly.data

import app.epyc.jelly.R
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType

/** The at-a-glance technical facts of a file: picture, sound and available languages. */
data class MediaBadges(
	val video: List<String>,
	val audio: String?,
	val audioLanguages: List<String>,
	val subtitleLanguages: List<String>,
) {
	val isEmpty get() = video.isEmpty() && audio == null && audioLanguages.isEmpty() && subtitleLanguages.isEmpty()
}

private val flags = mapOf(
	"fr" to "🇫🇷", "fre" to "🇫🇷", "fra" to "🇫🇷",
	"en" to "🇬🇧", "eng" to "🇬🇧",
	"ja" to "🇯🇵", "jpn" to "🇯🇵",
	"es" to "🇪🇸", "spa" to "🇪🇸",
	"de" to "🇩🇪", "ger" to "🇩🇪", "deu" to "🇩🇪",
	"it" to "🇮🇹", "ita" to "🇮🇹",
	"pt" to "🇵🇹", "por" to "🇵🇹",
	"ko" to "🇰🇷", "kor" to "🇰🇷",
	"zh" to "🇨🇳", "chi" to "🇨🇳", "zho" to "🇨🇳",
	"ru" to "🇷🇺", "rus" to "🇷🇺",
	"nl" to "🇳🇱", "dut" to "🇳🇱", "nld" to "🇳🇱",
	"ar" to "🇸🇦", "ara" to "🇸🇦",
	"sv" to "🇸🇪", "swe" to "🇸🇪",
	"da" to "🇩🇰", "dan" to "🇩🇰",
	"no" to "🇳🇴", "nor" to "🇳🇴",
	"pl" to "🇵🇱", "pol" to "🇵🇱",
	"tr" to "🇹🇷", "tur" to "🇹🇷",
	"hi" to "🇮🇳", "hin" to "🇮🇳",
	"bg" to "🇧🇬", "bul" to "🇧🇬",
	"cs" to "🇨🇿", "cze" to "🇨🇿", "ces" to "🇨🇿",
	"fi" to "🇫🇮", "fin" to "🇫🇮",
	"el" to "🇬🇷", "gre" to "🇬🇷", "ell" to "🇬🇷",
	"he" to "🇮🇱", "heb" to "🇮🇱",
	"hu" to "🇭🇺", "hun" to "🇭🇺",
	"id" to "🇮🇩", "ind" to "🇮🇩",
	"ro" to "🇷🇴", "rum" to "🇷🇴", "ron" to "🇷🇴",
	"sk" to "🇸🇰", "slo" to "🇸🇰", "slk" to "🇸🇰",
	"th" to "🇹🇭", "tha" to "🇹🇭",
	"uk" to "🇺🇦", "ukr" to "🇺🇦",
	"vi" to "🇻🇳", "vie" to "🇻🇳",
	"hr" to "🇭🇷", "hrv" to "🇭🇷",
)

/** Flag for a language code, or the code itself in capitals when there is no obvious flag. */
fun languageFlag(language: String?): String? {
	val code = language?.lowercase()?.takeIf { it.isNotBlank() && it != "und" } ?: return null
	return flags[code] ?: code.uppercase()
}

fun MediaStream.resolutionLabel(): String? {
	val w = width ?: 0
	val h = height ?: 0
	return when {
		w >= 3800 || h >= 2000 -> "4K"
		w >= 2500 || h >= 1400 -> "1440p"
		w >= 1900 || h >= 1000 -> "1080p"
		w >= 1260 || h >= 700 -> "720p"
		w > 0 || h > 0 -> "SD"
		else -> null
	}
}

fun MediaStream.dynamicRangeLabel(): String? {
	val range = videoRangeType.toString().uppercase().replace("_", "")
	return when {
		range.contains("INVALID") -> null
		range.startsWith("DOVI") -> "Dolby Vision"
		range.contains("HDR10PLUS") -> "HDR10+"
		range.contains("HDR10") -> "HDR10"
		range.contains("HLG") -> "HLG"
		else -> null
	}
}

/** "Atmos", "DTS:X", "TrueHD 7.1", "5.1", "Stéréo"… */
fun MediaStream.soundLabel(): String? {
	val spatial = audioSpatialFormat.toString().uppercase()
	val hints = listOfNotNull(profile, title, displayTitle).joinToString(" ").uppercase()
	val layout = when (channels) {
		null -> null
		1 -> "Mono"
		2 -> str(R.string.stereo)
		6 -> "5.1"
		7 -> "6.1"
		8 -> "7.1"
		else -> str(R.string.audio_channels, channels)
	}
	return when {
		spatial.contains("ATMOS") || hints.contains("ATMOS") -> "Dolby Atmos"
		spatial.contains("DTSX") || hints.contains("DTS:X") || hints.contains("DTS-X") -> "DTS:X"
		codec.equals("truehd", true) -> listOfNotNull("TrueHD", layout).joinToString(" ")
		codec.equals("dts", true) && hints.contains("MA") -> listOfNotNull("DTS-HD MA", layout).joinToString(" ")
		codec.equals("dts", true) -> listOfNotNull("DTS", layout).joinToString(" ")
		else -> layout
	}
}

fun MediaStream.codecLabel(): String = when (codec?.lowercase()) {
	"hevc", "h265" -> "HEVC"
	"h264", "avc" -> "H.264"
	"av1" -> "AV1"
	"vp9" -> "VP9"
	"mpeg2video" -> "MPEG-2"
	"vc1" -> "VC-1"
	"eac3" -> "Dolby Digital+"
	"ac3" -> "Dolby Digital"
	"truehd" -> "TrueHD"
	"dts" -> "DTS"
	"aac" -> "AAC"
	"flac" -> "FLAC"
	"opus" -> "Opus"
	"mp3" -> "MP3"
	null -> "?"
	else -> codec!!.uppercase()
}

/** Streams of the item, whichever way the server attached them. */
fun BaseItemDto.streams(): List<MediaStream> =
	mediaStreams?.takeIf { it.isNotEmpty() } ?: mediaSources?.firstOrNull()?.mediaStreams.orEmpty()

fun BaseItemDto.mediaBadges(): MediaBadges? {
	val all = streams()
	if (all.isEmpty()) return null
	val video = all.firstOrNull { it.type == MediaStreamType.VIDEO }
	val audios = all.filter { it.type == MediaStreamType.AUDIO }
	val subtitles = all.filter { it.type == MediaStreamType.SUBTITLE }
	// The richest track describes what the file can deliver
	val bestAudio = audios.maxWithOrNull(
		compareBy<MediaStream> { if (it.soundLabel()?.let { label -> label.contains("Atmos") || label.contains("DTS:X") } == true) 1 else 0 }
			.thenBy { it.channels ?: 0 }
	)
	return MediaBadges(
		video = listOfNotNull(video?.resolutionLabel(), video?.dynamicRangeLabel()),
		audio = bestAudio?.soundLabel(),
		audioLanguages = audios.mapNotNull { languageFlag(it.language) }.distinct().take(6),
		subtitleLanguages = subtitles.mapNotNull { languageFlag(it.language) }.distinct().take(6),
	).takeUnless { it.isEmpty }
}

private val transcodeReasons = mapOf(
	"ContainerNotSupported" to str(R.string.file_format_this_device_cannot_read),
	"VideoCodecNotSupported" to str(R.string.video_codec_not_supported_by_this_device),
	"AudioCodecNotSupported" to str(R.string.audio_codec_not_supported_by_this_device),
	"SubtitleCodecNotSupported" to str(R.string.subtitles_have_to_be_burnt_into_the_picture),
	"AudioIsExternal" to str(R.string.audio_track_in_a_separate_file),
	"SecondaryAudioNotSupported" to str(R.string.switching_audio_track_is_not_supported),
	"VideoProfileNotSupported" to str(R.string.video_profile_not_supported),
	"VideoLevelNotSupported" to str(R.string.video_level_too_high_for_this_device),
	"VideoResolutionNotSupported" to str(R.string.resolution_too_high_for_this_device),
	"VideoBitDepthNotSupported" to str(R.string.colour_depth_10_bit_not_supported),
	"VideoFramerateNotSupported" to str(R.string.frame_rate_not_supported),
	"RefFramesNotSupported" to str(R.string.too_many_reference_frames_for_this_device),
	"AnamorphicVideoNotSupported" to str(R.string.anamorphic_video_not_supported),
	"InterlacedVideoNotSupported" to str(R.string.interlaced_video_not_supported),
	"AudioChannelsNotSupported" to str(R.string.number_of_audio_channels_not_supported),
	"AudioProfileNotSupported" to str(R.string.audio_profile_not_supported),
	"AudioSampleRateNotSupported" to str(R.string.audio_sample_rate_not_supported),
	"AudioBitDepthNotSupported" to str(R.string.audio_bit_depth_not_supported),
	"ContainerBitrateExceedsLimit" to str(R.string.the_file_s_bitrate_is_above_the_maximum_qual),
	"VideoBitrateNotSupported" to str(R.string.video_bitrate_above_the_limit),
	"AudioBitrateNotSupported" to str(R.string.audio_bitrate_above_the_limit),
	"UnknownVideoStreamInfo" to str(R.string.video_information_missing_on_the_server),
	"UnknownAudioStreamInfo" to str(R.string.audio_information_missing_on_the_server),
	"DirectPlayError" to str(R.string.an_earlier_direct_playback_failed),
	"VideoRangeTypeNotSupported" to str(R.string.hdr_type_not_supported_by_this_device),
	"VideoCodecTagNotSupported" to str(R.string.video_codec_variant_not_supported),
)

/** Plain words for a reason code of the server, the code itself when it is not a known one. */
fun transcodeReasonLabel(code: String): String = transcodeReasons[code] ?: code

private val videoReasons = setOf(
	"VideoCodecNotSupported", "SubtitleCodecNotSupported", "VideoProfileNotSupported", "VideoLevelNotSupported",
	"VideoResolutionNotSupported", "VideoBitDepthNotSupported", "VideoFramerateNotSupported", "RefFramesNotSupported",
	"AnamorphicVideoNotSupported", "InterlacedVideoNotSupported", "ContainerBitrateExceedsLimit", "VideoBitrateNotSupported",
	"UnknownVideoStreamInfo", "VideoRangeTypeNotSupported", "VideoCodecTagNotSupported",
)

/** Why the server converts a title instead of sending the file as is. */
data class TranscodeInfo(val reasons: List<String>, val videoConverted: Boolean)

fun parseTranscodeInfo(transcodingUrl: String?): TranscodeInfo? {
	val url = transcodingUrl ?: return null
	val raw = Regex("[?&]TranscodeReasons=([^&]*)", RegexOption.IGNORE_CASE).find(url)?.groupValues?.get(1).orEmpty()
	val codes = raw.split(',', ' ').map { it.trim() }.filter { it.isNotEmpty() }
	return TranscodeInfo(
		reasons = codes.map { transcodeReasons[it] ?: it },
		videoConverted = codes.isEmpty() || codes.any { it in videoReasons },
	)
}

// Three-letter codes used by Jellyfin that differ from the ones Java derives from its two-letter list
private val bibliographicCodes = mapOf(
	"fre" to "fr", "ger" to "de", "dut" to "nl", "gre" to "el", "chi" to "zh", "cze" to "cs", "ice" to "is", "alb" to "sq",
	"arm" to "hy", "baq" to "eu", "bur" to "my", "geo" to "ka", "mac" to "mk", "mao" to "mi", "may" to "ms", "per" to "fa",
	"rum" to "ro", "slo" to "sk", "tib" to "bo", "wel" to "cy",
)

private val twoLetterCodes: Map<String, String> by lazy {
	java.util.Locale.getISOLanguages().associateBy({ runCatching { java.util.Locale(it).isO3Language }.getOrDefault(it) }, { it }) + bibliographicCodes
}

/** Two-letter code of a language whatever the form the file used ("fre", "fra", "fr" all give "fr"). */
fun languageCode(code: String?): String? {
	val lower = code?.lowercase()?.takeIf { it.isNotBlank() && it != "und" } ?: return null
	return if (lower.length == 2) lower else twoLetterCodes[lower]
}

/** Name of a language in French ("Anglais"), null when the code means nothing. */
fun languageName(code: String?): String? {
	val two = languageCode(code) ?: return null
	val name = java.util.Locale(two).getDisplayLanguage(java.util.Locale.getDefault())
	return name.takeIf { it.isNotBlank() && it != two }?.replaceFirstChar { it.uppercase() }
}

/** What to call a track in a list: its language in French, or whatever the file says when it has none. */
fun MediaStream.trackTitle(): String =
	languageName(language) ?: title?.takeIf { it.isNotBlank() } ?: displayTitle ?: str(R.string.track_number, index)

/** The small print under the name of a track: what sets it apart from the others in the same language. */
fun MediaStream.trackDetail(): String {
	val format = when (type) {
		MediaStreamType.SUBTITLE -> when (codec?.lowercase()) {
			"subrip", "srt" -> "SRT"
			"ass", "ssa" -> str(R.string.ass_styled)
			"pgssub", "hdmv_pgs_subtitle" -> str(R.string.subtitle_pgs)
			"dvdsub", "dvd_subtitle" -> str(R.string.subtitle_dvd)
			"webvtt", "vtt" -> "VTT"
			"mov_text" -> str(R.string.text)
			null -> null
			else -> codec!!.uppercase()
		}
		MediaStreamType.AUDIO -> listOfNotNull(codecLabel().takeIf { it != "?" }, soundLabel()).distinct().joinToString(" ").takeIf { it.isNotBlank() }
		else -> null
	}
	// A name given by whoever made the file ("Commentary", "Signs & songs") is worth showing
	val english = languageCode(language)?.let { java.util.Locale(it).getDisplayLanguage(java.util.Locale.ENGLISH) }
	val named = title?.takeIf {
		it.isNotBlank() && languageName(language) != null &&
			!it.equals(language, true) && !it.equals(languageName(language), true) && !it.equals(english, true)
	}
	return listOfNotNull(
		if (isForced) str(R.string.forced) else null,
		if (isHearingImpaired) str(R.string.hearing_impaired) else null,
		named,
		format,
		if (isExternal) str(R.string.separate_file) else null,
		if (isDefault) str(R.string.default_text) else null,
	).joinToString(" · ")
}

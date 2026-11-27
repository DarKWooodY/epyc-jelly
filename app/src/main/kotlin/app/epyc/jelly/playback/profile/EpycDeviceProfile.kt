package app.epyc.jelly.playback.profile

import android.content.Context
import androidx.media3.common.MimeTypes
import app.epyc.jelly.playback.profile.codec.isPassthroughAudioAvailable
import org.jellyfin.sdk.model.api.DeviceProfile

/**
 * EPYC Jelly entry point: builds the device profile from the capabilities reported by the device.
 */
fun createEpycDeviceProfile(
	context: Context,
	maxBitrateMbps: Int = 200,
	downMixAudio: Boolean = false,
	assDirectPlay: Boolean = true,
	pgsDirectPlay: Boolean = true,
): DeviceProfile {
	val mediaTest = MediaCodecCapabilitiesTest(softwareCodecsEnabled = false)
	fun audio(mime: String) = isPassthroughAudioAvailable(context, mime) || mediaTest.hasAudioDecoder(mime)

	return createDeviceProfile(
		mediaTest = mediaTest,
		maxBitrate = maxBitrateMbps * 1_000_000,
		isAC3PrefEnabled = audio(MimeTypes.AUDIO_AC3),
		isEAC3PrefEnabled = audio(MimeTypes.AUDIO_E_AC3),
		isDTSPrefEnabled = audio(MimeTypes.AUDIO_DTS),
		isTrueHDPrefEnabled = audio(MimeTypes.AUDIO_TRUEHD),
		downMixAudio = downMixAudio,
		assDirectPlay = assDirectPlay,
		pgsDirectPlay = pgsDirectPlay,
		userAVCLevel = null,
		userHEVCLevel = null,
		forceEnabledHdr = emptySet(),
		forceDisabledHdr = emptySet(),
	)
}

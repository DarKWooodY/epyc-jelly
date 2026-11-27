package app.epyc.jelly.data

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings as SystemSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import app.epyc.jelly.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import timber.log.Timber
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * In-app updates from the project's GitHub releases: the newest release is compared with the
 * installed version, its APK is downloaded and handed to the system installer.
 *
 * Nothing about the user or the server is sent: the only request is a public, anonymous read.
 */
object Updater {
	data class Release(val version: String, val notes: String, val apkUrl: String, val sizeBytes: Long)

	sealed interface State {
		data object Idle : State
		data object Checking : State
		data object UpToDate : State
		data class Available(val release: Release) : State
		data class Downloading(val release: Release, val progress: Float) : State
		data class Failed(val message: String) : State
	}

	var state by mutableStateOf<State>(State.Idle)
		private set

	/** True once the viewer said "later": the offer stays in the settings but stops popping up. */
	var postponed by mutableStateOf(false)
		private set

	val enabled get() = BuildConfig.UPDATE_REPO.isNotBlank()

	private var postponedVersion: String? = null
	private var lastCheck = 0L

	fun postpone() {
		postponed = true
		postponedVersion = (state as? State.Available)?.release?.version
	}

	/**
	 * A TV app stays open for days: the look for a newer release is repeated when the app comes back
	 * to the screen, at most once an hour.
	 */
	suspend fun checkIfStale() {
		if (System.currentTimeMillis() - lastCheck > 3_600_000L) check()
	}

	fun acknowledge() {
		state = State.Idle
	}

	/** Looks for a newer release. Quiet failures: being offline must never bother the viewer. */
	suspend fun check(manual: Boolean = false) {
		if (!enabled || state is State.Downloading) return
		lastCheck = System.currentTimeMillis()
		if (manual) {
			state = State.Checking
			postponed = false
		}
		val latest = runCatching { fetchLatest() }
			.onFailure { Timber.w(it, "Update check failed") }
			.getOrNull()
		state = when {
			latest == null -> if (manual) State.Failed("Impossible de joindre le serveur de mises à jour.") else State.Idle
			isNewer(latest.version, BuildConfig.VERSION_NAME) -> State.Available(latest)
			else -> if (manual) State.UpToDate else State.Idle
		}
		// "Later" was said about one release: a newer one is offered again
		if (latest != null && latest.version != postponedVersion) postponed = false
	}

	private suspend fun fetchLatest(): Release = withContext(Dispatchers.IO) {
		val connection = URL("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest").openConnection() as HttpURLConnection
		connection.connectTimeout = 10_000
		connection.readTimeout = 10_000
		connection.setRequestProperty("Accept", "application/vnd.github+json")
		connection.setRequestProperty("User-Agent", "EPYC-Jelly")
		try {
			check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
			val json = Json.parseToJsonElement(connection.inputStream.bufferedReader().use { it.readText() }).jsonObject
			val asset = json["assets"]!!.jsonArray
				.map { it.jsonObject }
				.first { it["name"]!!.jsonPrimitive.content.endsWith(".apk", ignoreCase = true) }
			Release(
				version = json["tag_name"]!!.jsonPrimitive.content.removePrefix("v"),
				notes = json["body"]?.jsonPrimitive?.content.orEmpty().trim(),
				apkUrl = asset["browser_download_url"]!!.jsonPrimitive.content,
				sizeBytes = asset["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
			)
		} finally {
			connection.disconnect()
		}
	}

	private var awaitingPermission: Release? = null

	/** Back in the app after the trip to the settings: installs the release that was waiting for the permission. */
	suspend fun continueAfterPermission(context: Context) {
		val release = awaitingPermission ?: return
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) return
		awaitingPermission = null
		install(context, release)
	}

	/** Compares dotted versions number by number: 0.10.0 is newer than 0.9.2. */
	fun isNewer(candidate: String, installed: String): Boolean {
		fun parts(version: String) = version.split('.', '-').map { it.toIntOrNull() ?: 0 }
		val a = parts(candidate)
		val b = parts(installed)
		for (index in 0 until maxOf(a.size, b.size)) {
			val left = a.getOrElse(index) { 0 }
			val right = b.getOrElse(index) { 0 }
			if (left != right) return left > right
		}
		return false
	}

	/** Downloads the APK then opens the system installer, which asks the viewer to confirm. */
	suspend fun install(context: Context, release: Release) {
		// Android only lets an app start an installation once the viewer allowed it in the settings
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
			val opened = runCatching {
				context.startActivity(
					Intent(SystemSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:${context.packageName}"))
						.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
				)
			}.isSuccess
			// Remembered: the installation goes on by itself once the viewer comes back from the settings
			if (opened) awaitingPermission = release
			state = State.Failed(
				if (opened) "Autorise EPYC Jelly à installer des applications : la mise à jour continuera toute seule au retour."
				else "Autorise d'abord EPYC Jelly dans les réglages de l'appareil : Applications inconnues (sur Fire TV : Ma Fire TV → Options pour les développeurs → Installer des applications inconnues)."
			)
			return
		}

		state = State.Downloading(release, 0f)
		val file = runCatching { download(context, release) }
			.onFailure { Timber.w(it, "Update download failed") }
			.getOrNull()
		if (file == null) {
			state = State.Failed("Le téléchargement de la mise à jour a échoué.")
			return
		}

		val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
		val intent = Intent(Intent.ACTION_VIEW)
			.setDataAndType(uri, "application/vnd.android.package-archive")
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
		state = if (runCatching { context.startActivity(intent) }.isSuccess) State.Available(release)
		else State.Failed("Impossible d'ouvrir l'installateur du système.")
	}

	private suspend fun download(context: Context, release: Release): File = withContext(Dispatchers.IO) {
		val directory = File(context.cacheDir, "updates").apply {
			deleteRecursively()
			mkdirs()
		}
		val target = File(directory, "EPYC-Jelly-${release.version}.apk")
		val connection = URL(release.apkUrl).openConnection() as HttpURLConnection
		connection.connectTimeout = 15_000
		connection.readTimeout = 30_000
		connection.instanceFollowRedirects = true
		connection.setRequestProperty("User-Agent", "EPYC-Jelly")
		try {
			check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
			val total = connection.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
			connection.inputStream.use { input ->
				target.outputStream().use { output ->
					val buffer = ByteArray(64 * 1024)
					var done = 0L
					var lastShown = 0f
					while (true) {
						val read = input.read(buffer)
						if (read < 0) break
						output.write(buffer, 0, read)
						done += read
						val progress = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
						if (progress - lastShown >= 0.02f) {
							lastShown = progress
							state = State.Downloading(release, progress)
						}
					}
				}
			}
			target
		} finally {
			connection.disconnect()
		}
	}
}

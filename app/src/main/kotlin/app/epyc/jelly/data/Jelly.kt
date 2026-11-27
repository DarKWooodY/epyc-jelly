package app.epyc.jelly.data

import android.content.Context
import android.content.SharedPreferences
import app.epyc.jelly.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jellyfin.sdk.Jellyfin
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.authenticateUserByName
import org.jellyfin.sdk.api.client.extensions.authenticateWithQuickConnect
import org.jellyfin.sdk.api.client.extensions.quickConnectApi
import org.jellyfin.sdk.api.client.extensions.systemApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.createJellyfin
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.api.AuthenticationResult
import java.util.UUID

data class Session(
	val serverUrl: String,
	val serverName: String,
	val token: String,
	val userId: UUID,
	val userName: String,
)

/**
 * Application wide access to the Jellyfin SDK and the signed in session.
 */
object Jelly {
	private const val CLIENT_NAME = "EPYC Jelly"

	private lateinit var prefs: SharedPreferences
	lateinit var appContext: Context
		private set
	lateinit var sdk: Jellyfin
		private set
	lateinit var api: ApiClient
		private set

	private val _session = MutableStateFlow<Session?>(null)
	val session: StateFlow<Session?> get() = _session

	val lastServerUrl: String
		get() = prefs.getString("last_server", null) ?: BuildConfig.DEFAULT_SERVER

	fun init(context: Context) {
		appContext = context.applicationContext
		prefs = appContext.getSharedPreferences("session", Context.MODE_PRIVATE)
		sdk = createJellyfin {
			this.context = appContext
			clientInfo = ClientInfo(CLIENT_NAME, BuildConfig.VERSION_NAME)
		}
		api = sdk.createApi()

		// Restore the previous session
		val url = prefs.getString("server", null)
		val token = prefs.getString("token", null)
		val userId = prefs.getString("user_id", null)?.let { runCatching { UUID.fromString(it) }.getOrNull() }
		if (url != null && token != null && userId != null) {
			api.update(baseUrl = url, accessToken = token)
			_session.value = Session(
				serverUrl = url,
				serverName = prefs.getString("server_name", null).orEmpty(),
				token = token,
				userId = userId,
				userName = prefs.getString("user_name", null).orEmpty(),
			)
		}
	}

	/** Header understood by the server for requests made outside of the SDK (media streams). */
	fun authorizationHeader(): String = buildString {
		append("MediaBrowser Client=\"").append(CLIENT_NAME).append('"')
		append(", Device=\"").append(api.deviceInfo.name.filter { it.code in 32..126 && it != '"' }).append('"')
		append(", DeviceId=\"").append(api.deviceInfo.id).append('"')
		append(", Version=\"").append(BuildConfig.VERSION_NAME).append('"')
		api.accessToken?.let { append(", Token=\"").append(it).append('"') }
	}

	fun normalizeUrl(input: String): String {
		var url = input.trim().trimEnd('/')
		if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
		return url
	}

	/** Checks that a Jellyfin server answers at [url], returns its name. */
	suspend fun probeServer(url: String): String {
		val probe = sdk.createApi(baseUrl = url)
		val info by probe.systemApi.getPublicSystemInfo()
		prefs.edit().putString("last_server", url).apply()
		return info.serverName ?: url
	}

	suspend fun login(serverUrl: String, serverName: String, username: String, password: String) {
		val client = sdk.createApi(baseUrl = serverUrl)
		val result by client.userApi.authenticateUserByName(username, password)
		onAuthenticated(serverUrl, serverName, result)
	}

	/** Starts Quick Connect, returns (secret, code shown to the user). */
	suspend fun quickConnectStart(serverUrl: String): Pair<String, String> {
		val client = sdk.createApi(baseUrl = serverUrl)
		val state by client.quickConnectApi.initiateQuickConnect()
		return state.secret to state.code
	}

	/** Returns true once the code was approved and the session is signed in. */
	suspend fun quickConnectPoll(serverUrl: String, serverName: String, secret: String): Boolean {
		val client = sdk.createApi(baseUrl = serverUrl)
		val state by client.quickConnectApi.getQuickConnectState(secret = secret)
		if (!state.authenticated) return false
		val result by client.userApi.authenticateWithQuickConnect(secret)
		onAuthenticated(serverUrl, serverName, result)
		return true
	}

	private fun onAuthenticated(serverUrl: String, serverName: String, result: AuthenticationResult) {
		val token = requireNotNull(result.accessToken) { "No access token returned" }
		val user = requireNotNull(result.user) { "No user returned" }
		api.update(baseUrl = serverUrl, accessToken = token)
		prefs.edit()
			.putString("server", serverUrl)
			.putString("last_server", serverUrl)
			.putString("server_name", serverName)
			.putString("token", token)
			.putString("user_id", user.id.toString())
			.putString("user_name", user.name)
			.apply()
		_session.value = Session(serverUrl, serverName, token, user.id, user.name.orEmpty())
	}

	fun logout() {
		prefs.edit().remove("token").remove("user_id").remove("user_name").apply()
		api.update(accessToken = null)
		_session.value = null
	}
}

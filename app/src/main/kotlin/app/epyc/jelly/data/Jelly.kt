package app.epyc.jelly.data

import android.content.Context
import android.content.SharedPreferences
import app.epyc.jelly.BuildConfig
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

/** An account kept on this device, to come back to it without signing in again. */
@kotlinx.serialization.Serializable
data class Account(
	val serverUrl: String,
	val serverName: String,
	val token: String,
	val userId: String,
	val userName: String,
)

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

	/** Every account signed in on this device. Observable. */
	var accounts by mutableStateOf<List<Account>>(emptyList())
		private set

	/** True while the sign-in screen is shown to add an account next to the current one. */
	var addingAccount by mutableStateOf(false)

	private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
	private val accountList = kotlinx.serialization.builtins.ListSerializer(Account.serializer())

	private fun saveAccounts(list: List<Account>) {
		accounts = list
		prefs.edit().putString("accounts", json.encodeToString(accountList, list)).apply()
	}

	private fun Account.isSame(other: Account) = serverUrl == other.serverUrl && userId == other.userId

	val current: Account?
		get() = _session.value?.let { session ->
			accounts.firstOrNull { it.serverUrl == session.serverUrl && it.userId == session.userId.toString() }
		}

	/** Makes [account] the active one. The screens rebuild themselves for the new session. */
	fun switchTo(account: Account) {
		val userId = runCatching { UUID.fromString(account.userId) }.getOrNull() ?: return
		api.update(baseUrl = account.serverUrl, accessToken = account.token)
		prefs.edit()
			.putString("server", account.serverUrl)
			.putString("last_server", account.serverUrl)
			.putString("server_name", account.serverName)
			.putString("token", account.token)
			.putString("user_id", account.userId)
			.putString("user_name", account.userName)
			.apply()
		addingAccount = false
		_session.value = Session(account.serverUrl, account.serverName, account.token, userId, account.userName)
	}

	val lastServerUrl: String
		get() = prefs.getString("last_server", null) ?: BuildConfig.DEFAULT_SERVER

	fun init(context: Context) {
		appContext = context.applicationContext
		prefs = appContext.getSharedPreferences("session", Context.MODE_PRIVATE)
		sdk = createJellyfin {
			this.context = appContext
			clientInfo = ClientInfo(CLIENT_NAME, BuildConfig.VERSION_NAME)
			val http = org.jellyfin.sdk.api.okhttp.OkHttpFactory()
			apiClientFactory = object : org.jellyfin.sdk.api.client.ApiClientFactory {
				override fun create(
					baseUrl: String?,
					accessToken: String?,
					clientInfo: ClientInfo,
					deviceInfo: org.jellyfin.sdk.model.DeviceInfo,
					httpClientOptions: org.jellyfin.sdk.api.client.HttpClientOptions,
					socketConnectionFactory: org.jellyfin.sdk.api.sockets.SocketConnectionFactory,
				): org.jellyfin.sdk.api.client.ApiClient =
					BackgroundApiClient(http.create(baseUrl, accessToken, clientInfo, deviceInfo, httpClientOptions, socketConnectionFactory))
			}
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

		accounts = runCatching { json.decodeFromString(accountList, prefs.getString("accounts", null).orEmpty()) }.getOrDefault(emptyList())
		// A session from before accounts were kept in a list joins it
		_session.value?.let { session ->
			val own = Account(session.serverUrl, session.serverName, session.token, session.userId.toString(), session.userName)
			if (accounts.none { it.isSame(own) }) saveAccounts(accounts + own)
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
		val account = Account(serverUrl, serverName, token, user.id.toString(), user.name.orEmpty())
		saveAccounts(accounts.filterNot { it.isSame(account) } + account)
		addingAccount = false
		_session.value = Session(serverUrl, serverName, token, user.id, user.name.orEmpty())
	}

	/** Forgets the current account. Another one kept on the device takes over, if any. */
	fun logout() {
		val leaving = current
		val remaining = accounts.filterNot { leaving != null && it.isSame(leaving) }
		saveAccounts(remaining)
		val next = remaining.firstOrNull()
		if (next != null) {
			switchTo(next)
			return
		}
		prefs.edit().remove("token").remove("user_id").remove("user_name").apply()
		api.update(accessToken = null)
		_session.value = null
	}
}

/**
 * Hands every request to a background thread. Over plain HTTP (a server on the home network, without
 * HTTPS) the answer would otherwise be read on the thread that draws the screen, which Android refuses.
 */
private class BackgroundApiClient(private val inner: org.jellyfin.sdk.api.client.ApiClient) : org.jellyfin.sdk.api.client.ApiClient() {
	override val baseUrl get() = inner.baseUrl
	override val accessToken get() = inner.accessToken
	override val clientInfo get() = inner.clientInfo
	override val deviceInfo get() = inner.deviceInfo
	override val httpClientOptions get() = inner.httpClientOptions
	override val webSocket get() = inner.webSocket

	override fun update(baseUrl: String?, accessToken: String?, clientInfo: ClientInfo, deviceInfo: org.jellyfin.sdk.model.DeviceInfo) =
		inner.update(baseUrl, accessToken, clientInfo, deviceInfo)

	override suspend fun request(
		method: org.jellyfin.sdk.api.client.HttpMethod,
		pathTemplate: String,
		pathParameters: Map<String, Any?>,
		queryParameters: Map<String, Any?>,
		requestBody: Any?,
	): org.jellyfin.sdk.api.client.RawResponse = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
		inner.request(method, pathTemplate, pathParameters, queryParameters, requestBody)
	}
}

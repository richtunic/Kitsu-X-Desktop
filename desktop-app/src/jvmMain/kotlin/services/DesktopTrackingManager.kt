package services

import extensions.JvmExtensionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

object DesktopTrackingManager {

    val services = listOf(
        TrackingService(1L, "MyAnimeList", "Anime y manga", TrackingAuthMode.Token, "https://myanimelist.net/apiconfig/references/authorization"),
        TrackingService(2L, "AniList", "Anime y manga", TrackingAuthMode.Token, "https://anilist.co/api/v2/oauth/authorize?client_id=5338&response_type=token"),
        TrackingService(3L, "Kitsu", "Anime y manga", TrackingAuthMode.Token, "https://kitsu.app/settings/applications"),
        TrackingService(4L, "Shikimori", "Anime y manga", TrackingAuthMode.Token, "https://shikimori.one/oauth/applications"),
        TrackingService(5L, "Bangumi", "Anime y manga", TrackingAuthMode.Token, "https://bgm.tv/dev/app"),
        TrackingService(7L, "MangaUpdates", "Manga", TrackingAuthMode.UsernamePassword, "https://www.mangaupdates.com/"),
        TrackingService(101L, "Simkl", "Anime", TrackingAuthMode.Token, "https://simkl.com/settings/developer/"),
    )

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        prettyPrint = true
    }
    private val client = OkHttpClient()
    private val accountFile = File(JvmExtensionManager.baseDir, "tracking-accounts.json")
    private val _accounts = MutableStateFlow(loadAccounts())

    val accounts: StateFlow<List<TrackingAccount>> = _accounts.asStateFlow()

    fun accountFor(serviceId: Long): TrackingAccount? {
        return _accounts.value.firstOrNull { it.serviceId == serviceId }
    }

    suspend fun connectWithToken(serviceId: Long, token: String): Result<TrackingAccount> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanToken = token.trim()
            require(cleanToken.isNotBlank()) { "Token vacío" }
            val username = validateToken(serviceId, cleanToken)
            val account = TrackingAccount(
                serviceId = serviceId,
                username = username,
                token = cleanToken,
                authMode = TrackingAuthMode.Token,
                connectedAt = System.currentTimeMillis(),
            )
            saveAccount(account)
            account
        }
    }

    suspend fun connectWithCredentials(serviceId: Long, username: String, password: String): Result<TrackingAccount> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(serviceId == 7L) { "Este servicio requiere token de acceso" }
                val cleanUsername = username.trim()
                require(cleanUsername.isNotBlank()) { "Usuario vacío" }
                require(password.isNotBlank()) { "Contraseña vacía" }
                val session = loginMangaUpdates(cleanUsername, password)
                val account = TrackingAccount(
                    serviceId = serviceId,
                    username = session.uid,
                    token = session.sessionToken,
                    authMode = TrackingAuthMode.UsernamePassword,
                    connectedAt = System.currentTimeMillis(),
                )
                saveAccount(account)
                account
            }
        }

    fun disconnect(serviceId: Long) {
        val updated = _accounts.value.filterNot { it.serviceId == serviceId }
        _accounts.value = updated
        persist(updated)
    }

    private fun saveAccount(account: TrackingAccount) {
        val updated = _accounts.value.filterNot { it.serviceId == account.serviceId } + account
        _accounts.value = updated.sortedBy { it.serviceId }
        persist(_accounts.value)
    }

    private fun loadAccounts(): List<TrackingAccount> {
        return runCatching {
            if (!accountFile.exists()) return emptyList()
            json.decodeFromString<List<TrackingAccount>>(accountFile.readText())
        }.getOrDefault(emptyList())
    }

    private fun persist(accounts: List<TrackingAccount>) {
        accountFile.parentFile?.mkdirs()
        accountFile.writeText(json.encodeToString(accounts))
    }

    private fun validateToken(serviceId: Long, token: String): String {
        return when (serviceId) {
            1L -> validateMyAnimeList(token)
            2L -> validateAniList(token)
            3L -> validateKitsu(token)
            4L -> validateShikimori(token)
            5L -> validateBangumi(token)
            101L -> validateSimkl(token)
            else -> error("Servicio no soportado")
        }
    }

    private fun validateAniList(token: String): String {
        val body = """{"query":"query { Viewer { id name } }"}"""
            .toRequestBody("application/json".toMediaType())
        val jsonObject = executeJson(
            Request.Builder()
                .url("https://graphql.anilist.co/")
                .post(body)
                .header("Authorization", "Bearer $token")
                .header("Content-Type", "application/json")
                .build(),
        )
        return jsonObject["data"]?.jsonObject
            ?.get("Viewer")?.jsonObject
            ?.get("name")?.jsonPrimitive?.contentOrNull
            ?: error("AniList no devolvió usuario")
    }

    private fun validateMyAnimeList(token: String): String {
        val jsonObject = executeJson(
            Request.Builder()
                .url("https://api.myanimelist.net/v2/users/@me")
                .header("Authorization", "Bearer $token")
                .build(),
        )
        return jsonObject["name"]?.jsonPrimitive?.contentOrNull
            ?: jsonObject["id"]?.jsonPrimitive?.contentOrNull
            ?: error("MyAnimeList no devolvió usuario")
    }

    private fun validateKitsu(token: String): String {
        val jsonObject = executeJson(
            Request.Builder()
                .url("https://kitsu.app/api/edge/users?filter[self]=true")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/vnd.api+json")
                .build(),
        )
        val data = jsonObject["data"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: error("Kitsu no devolvió usuario")
        return data["attributes"]?.jsonObject
            ?.get("name")?.jsonPrimitive?.contentOrNull
            ?: data["id"]?.jsonPrimitive?.contentOrNull
            ?: error("Kitsu no devolvió usuario")
    }

    private fun validateShikimori(token: String): String {
        val jsonObject = executeJson(
            Request.Builder()
                .url("https://shikimori.one/api/users/whoami")
                .header("Authorization", "Bearer $token")
                .header("User-Agent", "Kitsu X Desktop")
                .build(),
        )
        return jsonObject["nickname"]?.jsonPrimitive?.contentOrNull
            ?: jsonObject["id"]?.jsonPrimitive?.contentOrNull
            ?: error("Shikimori no devolvió usuario")
    }

    private fun validateBangumi(token: String): String {
        val jsonObject = executeJson(
            Request.Builder()
                .url("https://api.bgm.tv/v0/me")
                .header("Authorization", "Bearer $token")
                .header("User-Agent", "Kitsu X Desktop")
                .build(),
        )
        return jsonObject["username"]?.jsonPrimitive?.contentOrNull
            ?: jsonObject["id"]?.jsonPrimitive?.contentOrNull
            ?: error("Bangumi no devolvió usuario")
    }

    private fun validateSimkl(token: String): String {
        val jsonObject = executeJson(
            Request.Builder()
                .url("https://api.simkl.com/users/settings")
                .header("Authorization", "Bearer $token")
                .header("simkl-api-key", SIMKL_CLIENT_ID)
                .build(),
        )
        return jsonObject["user"]?.jsonObject
            ?.get("name")?.jsonPrimitive?.contentOrNull
            ?: jsonObject["account"]?.jsonObject
                ?.get("id")?.jsonPrimitive?.contentOrNull
            ?: error("Simkl no devolvió usuario")
    }

    private fun loginMangaUpdates(username: String, password: String): MangaUpdatesSession {
        val body = """{"username":"${escapeJson(username)}","password":"${escapeJson(password)}"}"""
            .toRequestBody("application/vnd.api+json".toMediaType())
        val jsonObject = executeJson(
            Request.Builder()
                .url("https://api.mangaupdates.com/v1/account/login")
                .put(body)
                .header("Content-Type", "application/vnd.api+json")
                .build(),
        )
        val context = jsonObject["context"]?.jsonObject ?: error("MangaUpdates no devolvió sesión")
        val uid = context["uid"]?.jsonPrimitive?.contentOrNull ?: username
        val token = context["session_token"]?.jsonPrimitive?.contentOrNull ?: error("MangaUpdates no devolvió token")
        return MangaUpdatesSession(uid, token)
    }

    private fun executeJson(request: Request): JsonObject {
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code}: ${response.message}")
            }
            val body = response.body?.string().orEmpty()
            return json.parseToJsonElement(body).jsonObject
        }
    }

    private fun escapeJson(value: String): String {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
    }

    private const val SIMKL_CLIENT_ID = "aa62a7da32518aae5d5049a658b87fa4837c3b739e06ed250b315aab6af82b0e"
}

@Serializable
data class TrackingAccount(
    val serviceId: Long,
    val username: String,
    val token: String,
    val authMode: TrackingAuthMode,
    val connectedAt: Long,
)

data class TrackingService(
    val id: Long,
    val name: String,
    val media: String,
    val authMode: TrackingAuthMode,
    val authUrl: String,
)

@Serializable
enum class TrackingAuthMode {
    Token,
    UsernamePassword,
}

private data class MangaUpdatesSession(
    val uid: String,
    val sessionToken: String,
)

package extensions

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.URI

@Serializable
data class RemoteExtension(
    val name: String,
    val pkg: String,
    val apk: String,
    val lang: String,
    val code: Int,
    val version: String,
    val nsfw: Int = 0,
    val icon: String? = null,
    val sources: List<RemoteSource> = emptyList()
)

@Serializable
data class RemoteSource(
    val name: String,
    val lang: String,
    val id: String,
    val baseUrl: String
)

/** Extension with its resolved icon/apk URLs from the repo it came from */
@Serializable
data class ExtensionWithMeta(
    val ext: RemoteExtension,
    val repoBaseUrl: String
) {
    val iconUrl: String get() = "$repoBaseUrl/icon/${ext.pkg}.png"
    val apkUrl:  String get() = "$repoBaseUrl/apk/${ext.apk}"
}

@Serializable
data class ExtensionRepo(
    val url: String,
    val label: String,
    val type: RepoType = RepoType.ANIME
)

@Serializable
data class AppPreferences(
    val extensionLang: String = "all",
    val showNsfw: Boolean = false,
    val onlyDownloaded: Boolean = false,
    val incognitoMode: Boolean = false,
    val autoUpdateExtensions: Boolean = true,
    val autoUpdateLibrary: Boolean = true,
    val updateLibraryOnStartup: Boolean = true,
    val libraryUpdateIntervalHours: Int = 12,
    val lastLibraryUpdateAt: Long = 0L,
    val defaultStartScreen: String = "home",
    val openingSkipSeconds: Int = 85,
    val onboardingComplete: Boolean = false,
    val showHeroBanner: Boolean = true,
    val showRecommendations: Boolean = true,
    val contentMode: ContentMode = ContentMode.BOTH,
    val autoCategorizeLibrary: Boolean = true,
)

@Serializable
data class ExtensionSettings(
    val pkg: String,
    val fields: Map<String, String> = emptyMap()
)

@Serializable
enum class ContentMode { BOTH, ANIME, MANGA }

enum class RepoType { ANIME, MANGA }

object JvmExtensionManager {
    private val client = OkHttpClient()
    val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    val baseDir: File by lazy {
        File(System.getProperty("user.home"), ".local/share/kitsu-x").also { it.mkdirs() }
    }
    private val reposFile: File     by lazy { File(baseDir, "repos.json") }
    private val extensionsDir: File by lazy { File(baseDir, "extensions").also { it.mkdirs() } }
    private val extMetaDir: File    by lazy { File(baseDir, "ext-meta").also { it.mkdirs() } }
    private val extSettingsDir: File by lazy { File(baseDir, "ext-settings").also { it.mkdirs() } }
    private val installedFile: File by lazy { File(baseDir, "installed.json") }
    private val prefsFile: File     by lazy { File(baseDir, "prefs.json") }

    // ── Preferences ──────────────────────────────────────────────────────────
    fun loadPrefs(): AppPreferences = try {
        if (prefsFile.exists()) json.decodeFromString(prefsFile.readText()) else AppPreferences()
    } catch (_: Exception) { AppPreferences() }

    fun savePrefs(prefs: AppPreferences) {
        prefsFile.writeText(json.encodeToString(prefs))
    }

    // ── Repos ────────────────────────────────────────────────────────────────
    fun loadRepos(): List<ExtensionRepo> {
        return try {
            if (reposFile.exists()) json.decodeFromString<List<ExtensionRepo>>(reposFile.readText())
            else emptyList()
        } catch (_: Exception) {
            emptyList()
        }.distinctBy { it.url }
    }

    fun saveRepos(repos: List<ExtensionRepo>) {
        reposFile.writeText(json.encodeToString(repos.distinctBy { it.url }))
    }

    fun addRepo(repo: ExtensionRepo) {
        val current = loadRepos().toMutableList()
        if (current.none { it.url == repo.url }) { current.add(repo); saveRepos(current) }
    }

    fun normalizeRepoUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        return if (trimmed.endsWith("/index.min.json")) trimmed else trimmed.trimEnd('/') + "/index.min.json"
    }

    fun isValidRepoUrl(rawUrl: String): Boolean {
        val normalized = normalizeRepoUrl(rawUrl)
        return runCatching {
            val uri = URI(normalized)
            uri.scheme in setOf("http", "https") &&
                uri.host?.isNotBlank() == true &&
                normalized.endsWith("/index.min.json")
        }.getOrDefault(false)
    }

    fun addRepo(url: String, type: RepoType): ExtensionRepo {
        val normalized = normalizeRepoUrl(url)
        val repo = ExtensionRepo(normalized, inferRepoLabel(normalized), type)
        addRepo(repo)
        return repo
    }

    fun addRepo(url: String): ExtensionRepo {
        val normalized = normalizeRepoUrl(url)
        return addRepo(normalized, inferRepoType(normalized))
    }

    fun updateRepo(originalUrl: String, url: String, type: RepoType): ExtensionRepo {
        val normalized = normalizeRepoUrl(url)
        val updated = ExtensionRepo(normalized, inferRepoLabel(normalized), type)
        val current = loadRepos().toMutableList()
        current.removeAll { it.url == originalUrl || it.url == normalized }
        current.add(updated)
        saveRepos(current)
        return updated
    }

    fun updateRepo(originalUrl: String, url: String): ExtensionRepo {
        val normalized = normalizeRepoUrl(url)
        return updateRepo(originalUrl, normalized, inferRepoType(normalized))
    }

    fun removeRepo(url: String) {
        val current = loadRepos().toMutableList()
        current.removeAll { it.url == url }
        saveRepos(current)
    }

    // ── Installed tracking ───────────────────────────────────────────────────
    fun loadInstalled(): Set<String> = try {
        if (installedFile.exists()) json.decodeFromString<List<String>>(installedFile.readText()).toSet()
        else emptySet()
    } catch (_: Exception) { emptySet() }

    private fun saveInstalled(pkgs: Set<String>) {
        installedFile.writeText(json.encodeToString(pkgs.toList()))
    }

    fun isInstalled(pkg: String): Boolean = File(extensionsDir, pkg).exists()

    // Save full metadata on install so Sources can read it back
    private fun saveExtMeta(ext: ExtensionWithMeta) {
        File(extMetaDir, "${ext.ext.pkg}.json").writeText(json.encodeToString(ext))
    }

    /** All installed extensions with their full metadata */
    fun loadInstalledExtensions(): List<ExtensionWithMeta> {
        return extMetaDir.listFiles { f -> f.extension == "json" }
            ?.mapNotNull { f ->
                try { json.decodeFromString<ExtensionWithMeta>(f.readText()) } catch (_: Exception) { null }
            }
            ?.filter { isInstalled(it.ext.pkg) }
            ?: emptyList()
    }

    fun uninstall(pkg: String) {
        File(extensionsDir, pkg).deleteRecursively()
        File(extMetaDir, "$pkg.json").delete()
        JvmExtensionLoader.unloadExtension(pkg)
        saveInstalled(loadInstalled().toMutableSet().also { it.remove(pkg) })
    }

    fun install(ext: ExtensionWithMeta, onProgress: (Long, Long) -> Unit, onDone: (Boolean) -> Unit) {
        Thread {
            try {
                val request = Request.Builder().url(ext.apkUrl).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) { onDone(false); return@Thread }
                    val body = response.body ?: run { onDone(false); return@Thread }
                    val total = body.contentLength()
                    val destDir = File(extensionsDir, ext.ext.pkg).also { it.mkdirs() }
                    val destFile = File(destDir, ext.ext.apk)
                    var downloaded = 0L
                    body.byteStream().use { input ->
                        destFile.outputStream().use { output ->
                            val buf = ByteArray(8192)
                            var n: Int
                            while (input.read(buf).also { n = it } != -1) {
                                output.write(buf, 0, n)
                                downloaded += n
                                onProgress(downloaded, total)
                            }
                        }
                    }
                    saveExtMeta(ext)
                    saveInstalled(loadInstalled().toMutableSet().also { it.add(ext.ext.pkg) })
                    onDone(true)
                }
            } catch (e: Exception) {
                println("Install error ${ext.ext.name}: ${e.message}")
                onDone(false)
            }
        }.start()
    }

    // ── Extension Settings ───────────────────────────────────────────────────
    fun loadExtSettings(pkg: String): ExtensionSettings {
        val file = File(extSettingsDir, "$pkg.json")
        return try {
            if (file.exists()) json.decodeFromString(file.readText()) else ExtensionSettings(pkg)
        } catch (_: Exception) { ExtensionSettings(pkg) }
    }

    fun saveExtSettings(settings: ExtensionSettings) {
        File(extSettingsDir, "${settings.pkg}.json").writeText(json.encodeToString(settings))
    }

    fun getPreferredPlayer(pkg: String?, sourceId: Long): String {
        if (pkg.isNullOrBlank() || sourceId == 0L) return ""
        return loadExtSettings(pkg).fields[preferredPlayerKey(sourceId)].orEmpty()
    }

    fun savePreferredPlayer(pkg: String?, sourceId: Long, player: String) {
        if (pkg.isNullOrBlank() || sourceId == 0L) return
        val settings = loadExtSettings(pkg)
        val fields = settings.fields.toMutableMap()
        val key = preferredPlayerKey(sourceId)
        if (player.isBlank()) fields.remove(key) else fields[key] = player.trim()
        saveExtSettings(settings.copy(fields = fields))
    }

    private fun preferredPlayerKey(sourceId: Long): String = "preferred_player_$sourceId"

    // ── Fetch from repos ─────────────────────────────────────────────────────
    private fun fetchFromRepo(repo: ExtensionRepo): List<ExtensionWithMeta> {
        val baseUrl = repo.url.removeSuffix("/index.min.json")
        return try {
            val request = Request.Builder().url(repo.url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body?.string() ?: "[]"
                json.decodeFromString<List<RemoteExtension>>(body).map {
                    ExtensionWithMeta(it.copy(name = cleanExtensionName(it.name)), baseUrl)
                }
            }
        } catch (e: Exception) {
            println("Failed ${repo.url}: ${e.message}")
            emptyList()
        }
    }

    fun getAnimeExtensions(): List<ExtensionWithMeta> =
        loadRepos().filter { it.type == RepoType.ANIME }
            .flatMap { fetchFromRepo(it) }
            .distinctBy { it.ext.pkg }

    fun getMangaExtensions(): List<ExtensionWithMeta> =
        loadRepos().filter { it.type == RepoType.MANGA }
            .flatMap { fetchFromRepo(it) }
            .distinctBy { it.ext.pkg }

    private fun cleanExtensionName(name: String): String {
        return name
            .substringAfter("Aniyomi: ")
            .substringAfter("Tachiyomi: ")
            .substringAfter("Mihon: ")
            .trim()
    }

    private fun inferRepoLabel(url: String): String {
        val base = url
            .removePrefix("https://")
            .removePrefix("http://")
            .removeSuffix("/index.min.json")
            .trimEnd('/')

        val parts = base.split('/').filter { it.isNotBlank() }
        return when {
            parts.size >= 3 && parts[0] == "raw.githubusercontent.com" -> "${parts[1]}/${parts[2]}"
            parts.size >= 2 -> parts.takeLast(2).joinToString("/")
            parts.isNotEmpty() -> parts.last()
            else -> "Repositorio"
        }
    }

    private fun inferRepoType(url: String): RepoType {
        return runCatching {
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body?.string().orEmpty()
                val extensions = json.decodeFromString<List<RemoteExtension>>(body)
                if (extensions.any { it.pkg.contains("animeextension", ignoreCase = true) }) {
                    RepoType.ANIME
                } else {
                    RepoType.MANGA
                }
            }
        }.getOrElse {
            if (url.contains("anime", ignoreCase = true) || url.contains("aniyomi", ignoreCase = true)) {
                RepoType.ANIME
            } else {
                RepoType.MANGA
            }
        }
    }
}

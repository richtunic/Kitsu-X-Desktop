package downloads

import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.source.online.HttpSource
import extensions.JvmExtensionLoader
import extensions.JvmExtensionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import okhttp3.Request
import java.io.File

@Serializable
data class DesktopDownloadItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val sourceId: Long,
    val chapterUrl: String,
    val kind: DesktopDownloadKind,
    val videoUrl: String? = null,
    val videoTitle: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val status: DesktopDownloadStatus = DesktopDownloadStatus.QUEUED,
    val progress: Float = 0f,
    val downloaded: Int = 0,
    val total: Int = 0,
    val error: String? = null,
    val folderPath: String? = null,
)

@Serializable
enum class DesktopDownloadKind { MANGA_CHAPTER, ANIME_EPISODE }

@Serializable
enum class DesktopDownloadStatus { QUEUED, DOWNLOADING, COMPLETED, FAILED, CANCELED }

object DesktopDownloadManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueFile = File(JvmExtensionManager.baseDir, "download-queue.json")
    private val downloadsDir = File(JvmExtensionManager.baseDir, "storage/downloads").also { it.mkdirs() }
    private val canceledIds = mutableSetOf<String>()
    private val _items = MutableStateFlow(loadQueue())

    val items: StateFlow<List<DesktopDownloadItem>> = _items

    fun enqueueMangaChapter(title: String, chapterTitle: String, chapterUrl: String, sourceId: Long): DesktopDownloadItem {
        val id = "manga:$sourceId:$chapterUrl"
        _items.value.firstOrNull { it.id == id }?.let { existing ->
            if (existing.status == DesktopDownloadStatus.FAILED || existing.status == DesktopDownloadStatus.CANCELED) {
                updateItem(existing.copy(status = DesktopDownloadStatus.QUEUED, progress = 0f, downloaded = 0, error = null))
                startNext()
                return existing
            }
            return existing
        }

        val item = DesktopDownloadItem(
            id = id,
            title = title.ifBlank { chapterTitle },
            subtitle = chapterTitle,
            sourceId = sourceId,
            chapterUrl = chapterUrl,
            kind = DesktopDownloadKind.MANGA_CHAPTER,
        )
        _items.update { current -> current + item }
        persist()
        startNext()
        return item
    }

    fun enqueueAnimeEpisode(
        title: String,
        episodeTitle: String,
        episodeUrl: String,
        sourceId: Long,
        videoUrl: String,
        videoTitle: String,
        headers: Map<String, String>,
    ): DesktopDownloadItem {
        val id = "anime:$sourceId:$episodeUrl"
        _items.value.firstOrNull { it.id == id }?.let { existing ->
            if (existing.status == DesktopDownloadStatus.FAILED || existing.status == DesktopDownloadStatus.CANCELED) {
                updateItem(
                    existing.copy(
                        status = DesktopDownloadStatus.QUEUED,
                        progress = 0f,
                        downloaded = 0,
                        error = null,
                        videoUrl = videoUrl,
                        videoTitle = videoTitle,
                        headers = headers,
                    ),
                )
                startNext()
                return existing
            }
            return existing
        }

        val item = DesktopDownloadItem(
            id = id,
            title = title.ifBlank { episodeTitle },
            subtitle = episodeTitle,
            sourceId = sourceId,
            chapterUrl = episodeUrl,
            kind = DesktopDownloadKind.ANIME_EPISODE,
            videoUrl = videoUrl,
            videoTitle = videoTitle,
            headers = headers,
        )
        _items.update { current -> current + item }
        persist()
        startNext()
        return item
    }

    fun retry(id: String) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        canceledIds.remove(id)
        updateItem(item.copy(status = DesktopDownloadStatus.QUEUED, progress = 0f, downloaded = 0, error = null))
        startNext()
    }

    fun cancel(id: String) {
        canceledIds.add(id)
        val item = _items.value.firstOrNull { it.id == id } ?: return
        if (item.status == DesktopDownloadStatus.DOWNLOADING || item.status == DesktopDownloadStatus.QUEUED) {
            updateItem(item.copy(status = DesktopDownloadStatus.CANCELED, error = null))
        }
    }

    fun remove(id: String) {
        canceledIds.add(id)
        _items.update { current -> current.filterNot { it.id == id } }
        persist()
    }

    fun itemFolder(item: DesktopDownloadItem): File? {
        return item.folderPath?.let(::File)?.takeIf { it.exists() }
    }

    fun downloadedMangaChapter(sourceId: Long, chapterUrl: String): DesktopDownloadItem? {
        return _items.value.firstOrNull {
            it.kind == DesktopDownloadKind.MANGA_CHAPTER &&
                it.sourceId == sourceId &&
                it.chapterUrl == chapterUrl &&
                it.status == DesktopDownloadStatus.COMPLETED &&
                itemFolder(it) != null
        }
    }

    fun downloadedAnimeEpisode(sourceId: Long, episodeUrl: String): DesktopDownloadItem? {
        return _items.value.firstOrNull {
            it.kind == DesktopDownloadKind.ANIME_EPISODE &&
                it.sourceId == sourceId &&
                it.chapterUrl == episodeUrl &&
                it.status == DesktopDownloadStatus.COMPLETED &&
                itemFolder(it) != null
        }
    }

    fun hasDownloadedAnime(sourceId: Long, title: String): Boolean {
        return _items.value.any {
            it.kind == DesktopDownloadKind.ANIME_EPISODE &&
                it.sourceId == sourceId &&
                it.title.equals(title, ignoreCase = true) &&
                it.status == DesktopDownloadStatus.COMPLETED &&
                itemFolder(it) != null
        }
    }

    fun hasDownloadedManga(sourceId: Long): Boolean {
        return _items.value.any {
            it.kind == DesktopDownloadKind.MANGA_CHAPTER &&
                it.sourceId == sourceId &&
                it.status == DesktopDownloadStatus.COMPLETED &&
                itemFolder(it) != null
        }
    }

    fun hasDownloadedMangaEntry(sourceId: Long, title: String): Boolean {
        return _items.value.any {
            it.kind == DesktopDownloadKind.MANGA_CHAPTER &&
                it.sourceId == sourceId &&
                it.title.equals(title, ignoreCase = true) &&
                it.status == DesktopDownloadStatus.COMPLETED &&
                itemFolder(it) != null
        }
    }

    fun downloadedPages(item: DesktopDownloadItem): List<File> {
        val folder = itemFolder(item) ?: return emptyList()
        return folder.listFiles { file ->
            file.isFile && file.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp")
        }?.sortedBy { it.name } ?: emptyList()
    }

    private fun startNext() {
        if (_items.value.any { it.status == DesktopDownloadStatus.DOWNLOADING }) return
        val next = _items.value.firstOrNull { it.status == DesktopDownloadStatus.QUEUED } ?: return
        scope.launch {
            when (next.kind) {
                DesktopDownloadKind.MANGA_CHAPTER -> downloadMangaChapter(next)
                DesktopDownloadKind.ANIME_EPISODE -> downloadAnimeEpisode(next)
            }
            startNext()
        }
    }

    private fun downloadAnimeEpisode(item: DesktopDownloadItem) {
        updateItem(item.copy(status = DesktopDownloadStatus.DOWNLOADING, progress = 0f, downloaded = 0, error = null))
        val url = item.videoUrl?.takeIf { isDirectVideoUrl(it) }
        if (url == null) {
            updateItem(item.copy(status = DesktopDownloadStatus.FAILED, error = "Servidor no compatible para descarga offline"))
            return
        }

        runCatching {
            val ext = url.substringBefore('?').substringAfterLast('.', "mp4").lowercase()
                .takeIf { it.length in 3..5 } ?: "mp4"
            val folder = File(
                downloadsDir,
                "anime/${safeSegment(item.title)}",
            ).also { it.mkdirs() }
            val output = File(folder, "${safeSegment(item.subtitle)}.$ext")
            val requestBuilder = Request.Builder().url(url)
            item.headers.forEach { (name, value) -> requestBuilder.header(name, value) }
            val request = requestBuilder.build()

            val source = JvmExtensionLoader.getAllAnimeSources()
                .firstOrNull { it.id == item.sourceId }
                as? AnimeHttpSource
                ?: error("Fuente de anime no compatible con descarga directa")

            source.client.newCall(request)
                .execute()
                .use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code} al descargar episodio")
                    val body = response.body ?: error("Respuesta vacía")
                    val total = body.contentLength().coerceAtLeast(0L)
                    var downloaded = 0L
                    output.outputStream().use { stream ->
                        body.byteStream().use { input ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                if (item.id in canceledIds) error("Descarga cancelada")
                                val read = input.read(buffer)
                                if (read == -1) break
                                stream.write(buffer, 0, read)
                                downloaded += read
                                val progress = if (total > 0L) downloaded.toFloat() / total.toFloat() else 0f
                                updateItem(
                                    item.copy(
                                        status = DesktopDownloadStatus.DOWNLOADING,
                                        progress = progress.coerceIn(0f, 1f),
                                        downloaded = downloaded.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                                        total = total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                                        folderPath = output.absolutePath,
                                    ),
                                )
                            }
                        }
                    }
                } ?: error("Fuente de anime no encontrada")

            updateItem(
                item.copy(
                    status = DesktopDownloadStatus.COMPLETED,
                    progress = 1f,
                    downloaded = 1,
                    total = 1,
                    folderPath = output.absolutePath,
                ),
            )
        }.onFailure { throwable ->
            val status = if (item.id in canceledIds) DesktopDownloadStatus.CANCELED else DesktopDownloadStatus.FAILED
            updateItem(item.copy(status = status, error = throwable.message ?: "Error desconocido"))
        }
    }

    private suspend fun downloadMangaChapter(item: DesktopDownloadItem) {
        updateItem(item.copy(status = DesktopDownloadStatus.DOWNLOADING, progress = 0f, downloaded = 0, error = null))
        val source = JvmExtensionLoader.getAllMangaSources().find { it.id == item.sourceId } as? HttpSource
        if (source == null) {
            updateItem(item.copy(status = DesktopDownloadStatus.FAILED, error = "Fuente de manga no encontrada"))
            return
        }

        runCatching {
            val pages = resolvePages(source, item.chapterUrl)
            if (pages.isEmpty()) error("No se encontraron páginas para descargar")

            val folder = File(
                downloadsDir,
                "manga/${safeSegment(item.title)}/${safeSegment(item.subtitle)}",
            ).also { it.mkdirs() }
            updateItem(item.copy(total = pages.size, folderPath = folder.absolutePath))

            pages.forEachIndexed { index, page ->
                if (item.id in canceledIds) error("Descarga cancelada")
                val imageUrl = page.imageUrl?.takeIf { it.isNotBlank() } ?: error("Página ${index + 1} sin imagen")
                val ext = imageUrl.substringBefore('?').substringAfterLast('.', "jpg").lowercase()
                    .takeIf { it.length in 3..5 } ?: "jpg"
                val output = File(folder, "${(index + 1).toString().padStart(3, '0')}.$ext")
                if (!output.exists()) {
                    val request = Request.Builder()
                        .url(imageUrl)
                        .headers(source.headers)
                        .header("Referer", source.baseUrl.trimEnd('/') + item.chapterUrl)
                        .build()
                    source.client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) error("HTTP ${response.code} al descargar página ${index + 1}")
                        val body = response.body ?: error("Respuesta vacía en página ${index + 1}")
                        output.outputStream().use { stream -> body.byteStream().copyTo(stream) }
                    }
                }
                updateItem(
                    item.copy(
                        status = DesktopDownloadStatus.DOWNLOADING,
                        progress = (index + 1).toFloat() / pages.size.toFloat(),
                        downloaded = index + 1,
                        total = pages.size,
                        folderPath = folder.absolutePath,
                    )
                )
            }
            updateItem(
                item.copy(
                    status = DesktopDownloadStatus.COMPLETED,
                    progress = 1f,
                    downloaded = pages.size,
                    total = pages.size,
                    folderPath = folder.absolutePath,
                )
            )
        }.onFailure { throwable ->
            val status = if (item.id in canceledIds) DesktopDownloadStatus.CANCELED else DesktopDownloadStatus.FAILED
            updateItem(item.copy(status = status, error = throwable.message ?: "Error desconocido"))
        }
    }

    private suspend fun resolvePages(source: HttpSource, chapterUrl: String): List<Page> {
        val sChapter = SChapter.create().also { it.url = chapterUrl }
        val pages = if (source.name.equals("Ikigai Mangas", ignoreCase = true)) {
            loadIkigaiPagesFromHtml(source, chapterUrl).ifEmpty { source.getPageList(sChapter) }
        } else {
            source.getPageList(sChapter)
        }
        return pages.map { page ->
            if (page.imageUrl.isNullOrBlank()) {
                runCatching { page.imageUrl = source.getImageUrl(page) }
            }
            page
        }
    }

    private fun loadIkigaiPagesFromHtml(source: HttpSource, chapterUrl: String): List<Page> {
        val chapterId = chapterUrl.trim('/').substringAfterLast('/')
        if (chapterId.isBlank()) return emptyList()

        val request = Request.Builder()
            .url(source.baseUrl.trimEnd('/') + chapterUrl)
            .headers(source.headers)
            .build()

        return source.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            val html = response.body?.string().orEmpty()
            Regex(
                "https://image\\d+\\.ikigaimangas\\.cloud/series/[^\"'<>\\\\\\s]+/$chapterId/[^\"'<>\\\\\\s]+?\\.(?:webp|jpg|jpeg|png)",
                RegexOption.IGNORE_CASE,
            ).findAll(html)
                .map { it.value }
                .distinct()
                .mapIndexed { index, imageUrl -> Page(index, imageUrl = imageUrl) }
                .toList()
        }
    }

    private fun updateItem(updated: DesktopDownloadItem) {
        _items.update { current -> current.map { if (it.id == updated.id) updated else it } }
        persist()
    }

    private fun persist() {
        queueFile.writeText(JvmExtensionManager.json.encodeToString(_items.value))
    }

    private fun loadQueue(): List<DesktopDownloadItem> {
        return runCatching {
            if (queueFile.exists()) {
                JvmExtensionManager.json.decodeFromString<List<DesktopDownloadItem>>(queueFile.readText())
                    .map {
                        if (it.status == DesktopDownloadStatus.DOWNLOADING) {
                            it.copy(status = DesktopDownloadStatus.QUEUED, progress = 0f, downloaded = 0)
                        } else {
                            it
                        }
                    }
            } else {
                emptyList()
            }
        }.getOrDefault(emptyList())
    }

    private fun safeSegment(value: String): String {
        return value
            .replace(Regex("[\\\\/:*?\"<>|]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(96)
            .ifBlank { "Sin titulo" }
    }

    fun isDirectVideoUrl(url: String): Boolean {
        val cleanUrl = url.substringBefore('?').lowercase()
        if (cleanUrl.endsWith(".m3u8") || cleanUrl.endsWith(".mpd")) return false
        return listOf(".mp4", ".mkv", ".webm", ".mov", ".avi").any { cleanUrl.endsWith(it) }
    }
}

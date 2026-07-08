package services

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeUpdateStrategy
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.UpdateStrategy
import eu.kanade.tachiyomi.source.online.HttpSource
import extensions.JvmExtensionLoader
import extensions.JvmExtensionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaUpdate
import tachiyomi.domain.entries.manga.repository.MangaRepository
import tachiyomi.data.items.chapter.ChapterSanitizer
import tachiyomi.data.items.episode.EpisodeSanitizer
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.chapter.model.ChapterUpdate
import tachiyomi.domain.items.chapter.repository.ChapterRepository
import tachiyomi.domain.items.chapter.service.ChapterRecognition
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.items.episode.service.EpisodeRecognition
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.atomic.AtomicBoolean

enum class LibraryUpdateItemStatus {
    SUCCESS,
    FAILED,
    SKIPPED,
}

data class LibraryUpdateItem(
    val title: String,
    val type: String,
    val sourceName: String,
    val coverUrl: String? = null,
    val contentTitle: String? = null,
    val updateDate: Long = 0L,
    val status: LibraryUpdateItemStatus,
    val message: String,
    val added: Int = 0,
    val updated: Int = 0,
)

data class LibraryUpdateReport(
    val reason: String = "",
    val startedAt: Long = 0L,
    val finishedAt: Long? = null,
    val isRunning: Boolean = false,
    val items: List<LibraryUpdateItem> = emptyList(),
) {
    val successCount: Int get() = items.count { it.status == LibraryUpdateItemStatus.SUCCESS }
    val failedCount: Int get() = items.count { it.status == LibraryUpdateItemStatus.FAILED }
    val skippedCount: Int get() = items.count { it.status == LibraryUpdateItemStatus.SKIPPED }
}

object DesktopLibraryUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val started = AtomicBoolean(false)
    private val running = AtomicBoolean(false)
    private val _lastReport = MutableStateFlow(LibraryUpdateReport())
    val lastReport: StateFlow<LibraryUpdateReport> = _lastReport

    fun start() {
        if (!started.compareAndSet(false, true)) return

        val startupPrefs = JvmExtensionManager.loadPrefs()
        if (startupPrefs.updateLibraryOnStartup) {
            scope.launch { updateLibrary("inicio") }
        }

        scope.launch {
            while (isActive) {
                delay(60_000L)
                val prefs = JvmExtensionManager.loadPrefs()
                if (!prefs.autoUpdateLibrary || prefs.libraryUpdateIntervalHours <= 0) continue

                val intervalMs = prefs.libraryUpdateIntervalHours * 60L * 60L * 1000L
                val due = System.currentTimeMillis() - prefs.lastLibraryUpdateAt >= intervalMs
                if (due) {
                    updateLibrary("programada")
                }
            }
        }
    }

    fun runNow() {
        scope.launch { updateLibrary("manual") }
    }

    private suspend fun updateLibrary(reason: String) {
        if (!running.compareAndSet(false, true)) return
        val startedAt = System.currentTimeMillis()
        val rows = mutableListOf<LibraryUpdateItem>()
        _lastReport.value = LibraryUpdateReport(reason = reason, startedAt = startedAt, isRunning = true)
        try {
            println("Actualizando biblioteca ($reason)...")
            rows += updateAnimeLibrary()
            _lastReport.value = LibraryUpdateReport(reason = reason, startedAt = startedAt, isRunning = true, items = rows.toList())
            rows += updateMangaLibrary()
            val prefs = JvmExtensionManager.loadPrefs()
            JvmExtensionManager.savePrefs(prefs.copy(lastLibraryUpdateAt = System.currentTimeMillis()))
            println("Actualización de biblioteca terminada.")
        } catch (e: Throwable) {
            println("Error actualizando biblioteca: ${e.message}")
            e.printStackTrace()
            rows += LibraryUpdateItem(
                title = "Actualización de biblioteca",
                type = "Sistema",
                sourceName = "Desktop",
                status = LibraryUpdateItemStatus.FAILED,
                message = e.message ?: e::class.simpleName.orEmpty(),
            )
        } finally {
            _lastReport.value = LibraryUpdateReport(
                reason = reason,
                startedAt = startedAt,
                finishedAt = System.currentTimeMillis(),
                isRunning = false,
                items = rows.toList(),
            )
            running.set(false)
        }
    }

    private suspend fun updateAnimeLibrary(): List<LibraryUpdateItem> {
        val animeRepo = Injekt.get<AnimeRepository>()
        val episodeRepo = Injekt.get<EpisodeRepository>()
        val sources = JvmExtensionLoader.getAllAnimeSources().associateBy { it.id }
        val rows = mutableListOf<LibraryUpdateItem>()

        animeRepo.getLibraryAnime().map { it.anime }.forEach { anime ->
            if (anime.updateStrategy == AnimeUpdateStrategy.ONLY_FETCH_ONCE) {
                return@forEach
            }
            val source = sources[anime.source]
            if (source == null) {
                rows += LibraryUpdateItem(
                    title = anime.title,
                    type = "Anime",
                    sourceName = anime.source.toString(),
                    coverUrl = anime.thumbnailUrl,
                    status = LibraryUpdateItemStatus.FAILED,
                    message = "Fuente no instalada o no cargada.",
                )
                return@forEach
            }
            runCatching {
                val result = refreshAnime(anime, source, animeRepo, episodeRepo)
                rows += result.newItems.map { newItem ->
                    LibraryUpdateItem(
                        title = anime.title,
                        type = "Anime",
                        sourceName = source.name,
                        coverUrl = result.coverUrl,
                        contentTitle = newItem.title,
                        updateDate = newItem.date,
                        status = LibraryUpdateItemStatus.SUCCESS,
                        message = "Nuevo episodio disponible.",
                        added = 1,
                    )
                }
            }.onFailure { error ->
                println("No se pudo actualizar anime ${anime.title}: ${error.message}")
                rows += LibraryUpdateItem(
                    title = anime.title,
                    type = "Anime",
                    sourceName = source.name,
                    coverUrl = anime.thumbnailUrl,
                    status = LibraryUpdateItemStatus.FAILED,
                    message = error.message ?: error::class.simpleName.orEmpty(),
                )
            }
        }
        return rows
    }

    private suspend fun refreshAnime(
        anime: Anime,
        source: AnimeSource,
        animeRepo: AnimeRepository,
        episodeRepo: EpisodeRepository,
    ): SyncCounts {
        val now = System.currentTimeMillis()
        val sourceAnime = SAnime.create().also {
            it.url = anime.url
            it.title = anime.title
            it.thumbnail_url = anime.thumbnailUrl
        }
        val detailed = source.getAnimeDetails(sourceAnime)
        val detailedUrl = safeString { detailed.url } ?: anime.url
        val detailedTitle = safeString { detailed.title } ?: anime.title
        detailed.url = detailedUrl
        detailed.title = detailedTitle
        val remoteEpisodes = source.getEpisodeList(detailed).distinctBy { it.url }
        val existing = episodeRepo.getEpisodeByAnimeId(anime.id)
        val existingByUrl = existing.associateBy { it.url }

        val newEpisodes = mutableListOf<Episode>()
        val episodeUpdates = mutableListOf<EpisodeUpdate>()

        remoteEpisodes.forEachIndexed { index, remote ->
            if (source is AnimeHttpSource) {
                source.prepareNewEpisode(remote, detailed)
            }
            val episodeName = with(EpisodeSanitizer) { remote.name.sanitize(detailedTitle) }
            val episodeNumber = EpisodeRecognition.parseEpisodeNumber(
                animeTitle = detailedTitle,
                episodeName = episodeName,
                episodeNumber = remote.episode_number.toDouble(),
            )
            val found = existingByUrl[remote.url]
            if (found == null) {
                newEpisodes += Episode.create().copy(
                    animeId = anime.id,
                    url = remote.url,
                    name = episodeName,
                    episodeNumber = episodeNumber,
                    dateUpload = remote.date_upload,
                    dateFetch = now,
                    sourceOrder = index.toLong(),
                    fillermark = remote.fillermark,
                    scanlator = remote.scanlator,
                    summary = remote.summary,
                    previewUrl = remote.preview_url,
                )
            } else if (episodeNeedsUpdate(found, episodeName, episodeNumber, remote.date_upload, index.toLong(), remote.scanlator, remote.summary, remote.preview_url, remote.fillermark)) {
                episodeUpdates += EpisodeUpdate(
                    id = found.id,
                    name = episodeName,
                    episodeNumber = episodeNumber,
                    dateUpload = remote.date_upload,
                    dateFetch = now,
                    sourceOrder = index.toLong(),
                    scanlator = remote.scanlator,
                    summary = remote.summary,
                    previewUrl = remote.preview_url,
                    fillermark = remote.fillermark,
                )
            }
        }

        if (newEpisodes.isNotEmpty()) episodeRepo.addAllEpisodes(newEpisodes)
        if (episodeUpdates.isNotEmpty()) episodeRepo.updateAllEpisodes(episodeUpdates)

        val providerCoverUrl = safeNullable { detailed.thumbnail_url }?.takeIf { it.isNotBlank() }

        animeRepo.updateAnime(
            AnimeUpdate(
                id = anime.id,
                lastUpdate = now,
                url = detailedUrl,
                title = detailedTitle,
                artist = safeNullable { detailed.artist },
                author = safeNullable { detailed.author },
                description = safeNullable { detailed.description },
                genre = safeValue(anime.genre ?: emptyList()) { detailed.getGenres() ?: emptyList() },
                status = safeValue(anime.status) { detailed.status.toLong() },
                thumbnailUrl = providerCoverUrl,
                backgroundUrl = safeNullable { detailed.background_url },
                updateStrategy = safeValue(anime.updateStrategy) { detailed.update_strategy },
                initialized = true,
                fetchType = safeValue(anime.fetchType) { detailed.fetch_type },
                seasonNumber = safeValue(anime.seasonNumber) { detailed.season_number },
            )
        )
        val newItems = newEpisodes.map { episode ->
            SyncNewItem(
                title = episode.name,
                date = episode.dateUpload.takeIf { it > 0L } ?: episode.dateFetch,
            )
        }
        return SyncCounts(newEpisodes.size, episodeUpdates.size, providerCoverUrl ?: anime.thumbnailUrl, newItems)
    }

    private suspend fun updateMangaLibrary(): List<LibraryUpdateItem> {
        val mangaRepo = Injekt.get<MangaRepository>()
        val chapterRepo = Injekt.get<ChapterRepository>()
        val sources = JvmExtensionLoader.getAllMangaSources().associateBy { it.id }
        val rows = mutableListOf<LibraryUpdateItem>()

        mangaRepo.getLibraryManga().map { it.manga }.forEach { manga ->
            if (manga.updateStrategy == UpdateStrategy.ONLY_FETCH_ONCE) {
                return@forEach
            }
            val source = sources[manga.source]
            if (source == null) {
                rows += LibraryUpdateItem(
                    title = manga.title,
                    type = "Manga",
                    sourceName = manga.source.toString(),
                    coverUrl = manga.thumbnailUrl,
                    status = LibraryUpdateItemStatus.FAILED,
                    message = "Fuente no instalada o no cargada.",
                )
                return@forEach
            }
            runCatching {
                val result = refreshManga(manga, source, mangaRepo, chapterRepo)
                rows += result.newItems.map { newItem ->
                    LibraryUpdateItem(
                        title = manga.title,
                        type = "Manga",
                        sourceName = source.name,
                        coverUrl = result.coverUrl,
                        contentTitle = newItem.title,
                        updateDate = newItem.date,
                        status = LibraryUpdateItemStatus.SUCCESS,
                        message = "Nuevo capítulo disponible.",
                        added = 1,
                    )
                }
            }.onFailure { error ->
                println("No se pudo actualizar manga ${manga.title}: ${error.message}")
                rows += LibraryUpdateItem(
                    title = manga.title,
                    type = "Manga",
                    sourceName = source.name,
                    coverUrl = manga.thumbnailUrl,
                    status = LibraryUpdateItemStatus.FAILED,
                    message = error.message ?: error::class.simpleName.orEmpty(),
                )
            }
        }
        return rows
    }

    private suspend fun refreshManga(
        manga: Manga,
        source: MangaSource,
        mangaRepo: MangaRepository,
        chapterRepo: ChapterRepository,
    ): SyncCounts {
        val now = System.currentTimeMillis()
        val sourceManga = SManga.create().also {
            it.url = manga.url
            it.title = manga.title
            it.thumbnail_url = manga.thumbnailUrl
        }
        val detailed = source.getMangaDetails(sourceManga)
        val detailedUrl = safeString { detailed.url } ?: manga.url
        val detailedTitle = safeString { detailed.title } ?: manga.title
        detailed.url = detailedUrl
        detailed.title = detailedTitle
        val remoteChapters = source.getChapterList(detailed).distinctBy { it.url }
        val existing = chapterRepo.getChapterByMangaId(manga.id)
        val existingByUrl = existing.associateBy { it.url }

        val newChapters = mutableListOf<Chapter>()
        val chapterUpdates = mutableListOf<ChapterUpdate>()

        remoteChapters.forEachIndexed { index, remote ->
            if (source is HttpSource) {
                source.prepareNewChapter(remote, detailed)
            }
            val chapterName = with(ChapterSanitizer) { remote.name.sanitize(detailedTitle) }
            val chapterNumber = ChapterRecognition.parseChapterNumber(
                mangaTitle = detailedTitle,
                chapterName = chapterName,
                chapterNumber = remote.chapter_number.toDouble(),
            )
            val found = existingByUrl[remote.url]
            if (found == null) {
                newChapters += Chapter.create().copy(
                    mangaId = manga.id,
                    url = remote.url,
                    name = chapterName,
                    chapterNumber = chapterNumber,
                    dateUpload = remote.date_upload,
                    dateFetch = now,
                    sourceOrder = index.toLong(),
                    scanlator = remote.scanlator,
                )
            } else if (chapterNeedsUpdate(found, chapterName, chapterNumber, remote.date_upload, index.toLong(), remote.scanlator)) {
                chapterUpdates += ChapterUpdate(
                    id = found.id,
                    name = chapterName,
                    chapterNumber = chapterNumber,
                    dateUpload = remote.date_upload,
                    dateFetch = now,
                    sourceOrder = index.toLong(),
                    scanlator = remote.scanlator,
                )
            }
        }

        if (newChapters.isNotEmpty()) chapterRepo.addAllChapters(newChapters)
        if (chapterUpdates.isNotEmpty()) chapterRepo.updateAllChapters(chapterUpdates)

        val providerCoverUrl = safeNullable { detailed.thumbnail_url }?.takeIf { it.isNotBlank() }

        mangaRepo.updateManga(
            MangaUpdate(
                id = manga.id,
                lastUpdate = now,
                url = detailedUrl,
                title = detailedTitle,
                artist = safeNullable { detailed.artist },
                author = safeNullable { detailed.author },
                description = safeNullable { detailed.description },
                genre = safeValue(manga.genre ?: emptyList()) { detailed.getGenres() ?: emptyList() },
                status = safeValue(manga.status) { detailed.status.toLong() },
                thumbnailUrl = providerCoverUrl,
                updateStrategy = safeValue(manga.updateStrategy) { detailed.update_strategy },
                initialized = true,
            )
        )
        val newItems = newChapters.map { chapter ->
            SyncNewItem(
                title = chapter.name,
                date = chapter.dateUpload.takeIf { it > 0L } ?: chapter.dateFetch,
            )
        }
        return SyncCounts(newChapters.size, chapterUpdates.size, providerCoverUrl ?: manga.thumbnailUrl, newItems)
    }

    private data class SyncCounts(
        val added: Int,
        val updated: Int,
        val coverUrl: String?,
        val newItems: List<SyncNewItem>,
    )

    private data class SyncNewItem(
        val title: String,
        val date: Long,
    )

    private fun episodeNeedsUpdate(
        episode: Episode,
        name: String,
        number: Double,
        dateUpload: Long,
        sourceOrder: Long,
        scanlator: String?,
        summary: String?,
        previewUrl: String?,
        filler: Boolean,
    ): Boolean {
        return episode.name != name ||
            episode.episodeNumber != number ||
            episode.dateUpload != dateUpload ||
            episode.sourceOrder != sourceOrder ||
            episode.scanlator != scanlator ||
            episode.summary != summary ||
            episode.previewUrl != previewUrl ||
            episode.fillermark != filler
    }

    private fun chapterNeedsUpdate(
        chapter: Chapter,
        name: String,
        number: Double,
        dateUpload: Long,
        sourceOrder: Long,
        scanlator: String?,
    ): Boolean {
        return chapter.name != name ||
            chapter.chapterNumber != number ||
            chapter.dateUpload != dateUpload ||
            chapter.sourceOrder != sourceOrder ||
            chapter.scanlator != scanlator
    }

    private fun safeString(block: () -> String): String? {
        return runCatching { block() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun <T> safeNullable(block: () -> T?): T? {
        return runCatching { block() }.getOrNull()
    }

    private fun <T> safeValue(default: T, block: () -> T): T {
        return runCatching { block() }.getOrElse { default }
    }
}

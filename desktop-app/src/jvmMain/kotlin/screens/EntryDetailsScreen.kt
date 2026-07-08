package screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import extensions.JvmExtensionLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import services.JikanDesktopService
import tachiyomi.data.items.chapter.ChapterSanitizer
import tachiyomi.data.items.episode.EpisodeSanitizer
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaUpdate
import tachiyomi.domain.entries.manga.repository.MangaRepository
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

private val DetailRed = Color(0xFFE50914)
private val DetailRail = Color(0xFF17000B)
private val DetailSurface = Color(0xFF0F0F0F)

private data class MigrationCandidate(
    val sourceId: Long,
    val sourceName: String,
    val title: String,
    val url: String,
    val thumbnailUrl: String?,
)

private data class MigrationResult(
    val sourceId: Long,
    val sourceName: String,
    val title: String,
    val url: String,
    val thumbnailUrl: String?,
    val description: String?,
    val genres: List<String>,
    val author: String,
)

class EntryDetailsScreen(
    private val entryId: Long,
    private val title: String,
    private val thumbnailUrl: String?,
    private val description: String?,
    private val isAnime: Boolean,
    private val sourceId: Long = 0L,
    private val sourceName: String = "",
    private val entryUrl: String = ""
) : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()

        var chapters by remember { mutableStateOf<List<Chapter>>(emptyList()) }
        var episodes by remember { mutableStateOf<List<Episode>>(emptyList()) }
        var isFetchingFromExtension by remember { mutableStateOf(false) }
        var showOnlyPending by remember { mutableStateOf(false) }
        var isFavorite by remember { mutableStateOf(false) }
        var currentStatus by remember { mutableStateOf<Long?>(null) }
        var effectiveSourceId by remember { mutableStateOf(sourceId) }
        var effectiveSourceName by remember { mutableStateOf(sourceName) }
        var effectiveEntryUrl by remember { mutableStateOf(entryUrl) }
        var currentTitle by remember { mutableStateOf(title) }
        var showMigrationDialog by remember { mutableStateOf(false) }
        var migrationQuery by remember { mutableStateOf(title) }
        var migrationResults by remember { mutableStateOf<List<MigrationCandidate>>(emptyList()) }
        var isSearchingMigration by remember { mutableStateOf(false) }
        var isMigrating by remember { mutableStateOf(false) }
        var migrationError by remember { mutableStateOf<String?>(null) }

        val chapterRepo = remember { Injekt.get<ChapterRepository>() }
        val episodeRepo = remember { Injekt.get<EpisodeRepository>() }
        val mangaRepo = remember { Injekt.get<MangaRepository>() }
        val animeRepo = remember { Injekt.get<AnimeRepository>() }

        // ── Resolved details from extension ───────────────────────────────────
        // Start with what was passed from the browse screen, then update from extension
        var resolvedDescription by remember { mutableStateOf(description) }
        var resolvedThumbnail by remember { mutableStateOf(thumbnailUrl) }
        var resolvedGenres by remember { mutableStateOf<List<String>>(emptyList()) }
        var resolvedAuthor by remember { mutableStateOf("") }
        var isLoadingDetails by remember { mutableStateOf(true) }

        // Find native source
        val nativeMangaSource = remember {
            if (!isAnime) JvmExtensionLoader.getAllMangaSources().find { it.id == sourceId } as? CatalogueSource
            else null
        }
        val nativeAnimeSource = remember {
            if (isAnime) JvmExtensionLoader.getAllAnimeSources().find { it.id == sourceId } as? AnimeCatalogueSource
            else null
        }

        fun sourceNameFor(sourceId: Long): String {
            return if (isAnime) {
                JvmExtensionLoader.getAllAnimeSources().firstOrNull { it.id == sourceId }?.name
            } else {
                JvmExtensionLoader.getAllMangaSources().firstOrNull { it.id == sourceId }?.name
            } ?: sourceName.takeIf { it.isNotBlank() } ?: if (isAnime) "Anime" else "Manga"
        }

        // ── Fetch details eagerly on open ──────────────────────────────────────
        LaunchedEffect(entryUrl, sourceId) {
            if (entryUrl.isEmpty()) { isLoadingDetails = false; return@LaunchedEffect }
            isLoadingDetails = true
            withContext(Dispatchers.IO) {
                try {
                    if (isAnime && nativeAnimeSource != null) {
                        val sAnime = SAnime.create().also { it.url = entryUrl }
                        val details = nativeAnimeSource.getAnimeDetails(sAnime)
                        resolvedDescription = details.description?.takeIf { it.isNotBlank() } ?: description
                        resolvedThumbnail = details.thumbnail_url?.takeIf { it.isNotBlank() } ?: thumbnailUrl
                        resolvedGenres = details.getGenres() ?: emptyList()
                        resolvedAuthor = details.author ?: ""
                    } else if (!isAnime && nativeMangaSource != null) {
                        val sManga = SManga.create().also { it.url = entryUrl }
                        val details = nativeMangaSource.getMangaDetails(sManga)
                        resolvedDescription = details.description?.takeIf { it.isNotBlank() } ?: description
                        resolvedThumbnail = details.thumbnail_url?.takeIf { it.isNotBlank() } ?: thumbnailUrl
                        resolvedGenres = details.getGenres() ?: emptyList()
                        resolvedAuthor = details.author ?: ""
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    // Keep whatever we had from the browse screen
                }
            }
            isLoadingDetails = false
        }

        // ── Resolve the active database ID ──────────────────────────────────────
        var activeDbId by remember { mutableStateOf<Long?>(null) }

        LaunchedEffect(entryUrl, sourceId) {
            if (entryUrl.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    try {
                        if (isAnime) {
                            val existing = animeRepo.getAnimeByUrlAndSourceId(entryUrl, sourceId)
                            if (existing != null) {
                                activeDbId = existing.id
                            } else {
                                val newAnime = Anime.create().copy(
                                    url = entryUrl,
                                    title = title,
                                    source = sourceId,
                                    thumbnailUrl = thumbnailUrl,
                                    description = description
                                )
                                val newId = animeRepo.insertAnime(newAnime)
                                activeDbId = newId ?: entryId
                            }
                        } else {
                            val existing = mangaRepo.getMangaByUrlAndSourceId(entryUrl, sourceId)
                            if (existing != null) {
                                activeDbId = existing.id
                            } else {
                                val newManga = Manga.create().copy(
                                    url = entryUrl,
                                    title = title,
                                    source = sourceId,
                                    thumbnailUrl = thumbnailUrl,
                                    description = description
                                )
                                val newId = mangaRepo.insertManga(newManga)
                                activeDbId = newId ?: entryId
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        activeDbId = entryId
                    }
                }
            } else {
                activeDbId = entryId
            }
        }

        // ── Query chapters/episodes flow using the resolved activeDbId ──────────
        LaunchedEffect(activeDbId) {
            val dbId = activeDbId ?: return@LaunchedEffect

            if (isAnime) {
                animeRepo.getAnimeByIdAsFlow(dbId).collectLatest { anime ->
                    isFavorite = anime.favorite
                    currentStatus = anime.status
                    effectiveSourceId = anime.source.takeIf { it != 0L } ?: effectiveSourceId
                    effectiveSourceName = sourceNameFor(effectiveSourceId)
                    effectiveEntryUrl = anime.url.takeIf { it.isNotBlank() } ?: effectiveEntryUrl
                    currentTitle = anime.title.takeIf { it.isNotBlank() } ?: currentTitle
                    resolvedDescription = resolvedDescription ?: anime.description
                    resolvedThumbnail = resolvedThumbnail ?: anime.thumbnailUrl
                    resolvedGenres = if (resolvedGenres.isEmpty()) anime.genre ?: emptyList() else resolvedGenres
                }
            } else {
                mangaRepo.getMangaByIdAsFlow(dbId).collectLatest { manga ->
                    isFavorite = manga.favorite
                    currentStatus = manga.status
                    effectiveSourceId = manga.source.takeIf { it != 0L } ?: effectiveSourceId
                    effectiveSourceName = sourceNameFor(effectiveSourceId)
                    effectiveEntryUrl = manga.url.takeIf { it.isNotBlank() } ?: effectiveEntryUrl
                    currentTitle = manga.title.takeIf { it.isNotBlank() } ?: currentTitle
                    resolvedDescription = resolvedDescription ?: manga.description
                    resolvedThumbnail = resolvedThumbnail ?: manga.thumbnailUrl
                    resolvedGenres = if (resolvedGenres.isEmpty()) manga.genre ?: emptyList() else resolvedGenres
                }
            }
        }

        suspend fun refreshEpisodesFromSource(dbId: Long, refreshSourceId: Long, refreshEntryUrl: String) {
            val source = JvmExtensionLoader.getAllAnimeSources()
                .find { it.id == refreshSourceId } as? AnimeCatalogueSource ?: return
            if (refreshEntryUrl.isEmpty()) return
            val now = System.currentTimeMillis()
            withContext(Dispatchers.IO) {
                val sAnime = SAnime.create().also {
                    it.url = refreshEntryUrl
                    it.title = currentTitle
                    it.thumbnail_url = resolvedThumbnail
                }
                val detailedAnime = source.getAnimeDetails(sAnime)
                detailedAnime.url = detailedAnime.url.takeIf { it.isNotBlank() } ?: refreshEntryUrl
                detailedAnime.title = detailedAnime.title.takeIf { it.isNotBlank() } ?: currentTitle
                val rawEpisodes = source.getEpisodeList(detailedAnime).distinctBy { it.url }
                val existing = episodeRepo.getEpisodeByAnimeId(dbId)
                val existingByUrl = existing.associateBy { it.url }
                val newEpisodes = mutableListOf<Episode>()
                val episodeUpdates = mutableListOf<EpisodeUpdate>()

                rawEpisodes.forEachIndexed { index, remote ->
                    if (source is AnimeHttpSource) {
                        source.prepareNewEpisode(remote, detailedAnime)
                    }
                    val sourceOrder = index.toLong()
                    val episodeName = with(EpisodeSanitizer) { remote.name.sanitize(detailedAnime.title) }
                    val episodeNumber = EpisodeRecognition.parseEpisodeNumber(
                        animeTitle = detailedAnime.title,
                        episodeName = episodeName,
                        episodeNumber = remote.episode_number.toDouble(),
                    )
                    val found = existingByUrl[remote.url]
                    if (found == null) {
                        newEpisodes += Episode.create().copy(
                            animeId = dbId,
                            url = remote.url,
                            name = episodeName,
                            episodeNumber = episodeNumber,
                            dateUpload = remote.date_upload,
                            dateFetch = now,
                            sourceOrder = sourceOrder,
                            fillermark = remote.fillermark,
                            scanlator = remote.scanlator,
                            summary = remote.summary,
                            previewUrl = remote.preview_url,
                        )
                    } else if (
                        found.name != episodeName ||
                        found.episodeNumber != episodeNumber ||
                        found.dateUpload != remote.date_upload ||
                        found.sourceOrder != sourceOrder ||
                        found.fillermark != remote.fillermark ||
                        found.scanlator != remote.scanlator ||
                        found.summary != remote.summary ||
                        found.previewUrl != remote.preview_url
                    ) {
                        episodeUpdates += EpisodeUpdate(
                            id = found.id,
                            name = episodeName,
                            episodeNumber = episodeNumber,
                            dateUpload = remote.date_upload,
                            dateFetch = now,
                            sourceOrder = sourceOrder,
                            fillermark = remote.fillermark,
                            scanlator = remote.scanlator,
                            summary = remote.summary,
                            previewUrl = remote.preview_url,
                        )
                    }
                }

                if (newEpisodes.isNotEmpty()) episodeRepo.addAllEpisodes(newEpisodes)
                if (episodeUpdates.isNotEmpty()) episodeRepo.updateAllEpisodes(episodeUpdates)
                animeRepo.updateAnime(
                    AnimeUpdate(
                        id = dbId,
                        lastUpdate = now,
                        url = detailedAnime.url,
                        title = detailedAnime.title,
                        artist = detailedAnime.artist,
                        author = detailedAnime.author,
                        genre = detailedAnime.getGenres() ?: emptyList(),
                        description = detailedAnime.description ?: description,
                        thumbnailUrl = detailedAnime.thumbnail_url ?: thumbnailUrl,
                        backgroundUrl = detailedAnime.background_url,
                        status = detailedAnime.status.toLong(),
                        updateStrategy = detailedAnime.update_strategy,
                        initialized = true,
                        fetchType = detailedAnime.fetch_type,
                        seasonNumber = detailedAnime.season_number,
                    )
                )
            }
        }

        suspend fun refreshChaptersFromSource(dbId: Long, refreshSourceId: Long, refreshEntryUrl: String) {
            val source = JvmExtensionLoader.getAllMangaSources()
                .find { it.id == refreshSourceId } as? CatalogueSource ?: return
            if (refreshEntryUrl.isEmpty()) return
            val now = System.currentTimeMillis()
            withContext(Dispatchers.IO) {
                val sManga = SManga.create().also {
                    it.url = refreshEntryUrl
                    it.title = currentTitle
                    it.thumbnail_url = resolvedThumbnail
                }
                val detailedManga = source.getMangaDetails(sManga)
                detailedManga.url = detailedManga.url.takeIf { it.isNotBlank() } ?: refreshEntryUrl
                detailedManga.title = detailedManga.title.takeIf { it.isNotBlank() } ?: currentTitle
                val rawChapters = source.getChapterList(detailedManga).distinctBy { it.url }
                val existing = chapterRepo.getChapterByMangaId(dbId)
                val existingByUrl = existing.associateBy { it.url }
                val newChapters = mutableListOf<Chapter>()
                val chapterUpdates = mutableListOf<ChapterUpdate>()

                rawChapters.forEachIndexed { index, remote ->
                    if (source is HttpSource) {
                        source.prepareNewChapter(remote, detailedManga)
                    }
                    val sourceOrder = index.toLong()
                    val chapterName = with(ChapterSanitizer) { remote.name.sanitize(detailedManga.title) }
                    val chapterNumber = ChapterRecognition.parseChapterNumber(
                        mangaTitle = detailedManga.title,
                        chapterName = chapterName,
                        chapterNumber = remote.chapter_number.toDouble(),
                    )
                    val found = existingByUrl[remote.url]
                    if (found == null) {
                        newChapters += Chapter.create().copy(
                            mangaId = dbId,
                            url = remote.url,
                            name = chapterName,
                            chapterNumber = chapterNumber,
                            dateUpload = remote.date_upload,
                            dateFetch = now,
                            sourceOrder = sourceOrder,
                            scanlator = remote.scanlator,
                        )
                    } else if (
                        found.name != chapterName ||
                        found.chapterNumber != chapterNumber ||
                        found.dateUpload != remote.date_upload ||
                        found.sourceOrder != sourceOrder ||
                        found.scanlator != remote.scanlator
                    ) {
                        chapterUpdates += ChapterUpdate(
                            id = found.id,
                            name = chapterName,
                            chapterNumber = chapterNumber,
                            dateUpload = remote.date_upload,
                            dateFetch = now,
                            sourceOrder = sourceOrder,
                            scanlator = remote.scanlator,
                        )
                    }
                }

                if (newChapters.isNotEmpty()) chapterRepo.addAllChapters(newChapters)
                if (chapterUpdates.isNotEmpty()) chapterRepo.updateAllChapters(chapterUpdates)
                mangaRepo.updateManga(
                    MangaUpdate(
                        id = dbId,
                        lastUpdate = now,
                        url = detailedManga.url,
                        title = detailedManga.title,
                        artist = detailedManga.artist,
                        author = detailedManga.author,
                        genre = detailedManga.getGenres() ?: emptyList(),
                        description = detailedManga.description ?: description,
                        thumbnailUrl = detailedManga.thumbnail_url ?: thumbnailUrl,
                        status = detailedManga.status.toLong(),
                        updateStrategy = detailedManga.update_strategy,
                        initialized = true,
                    )
                )
            }
        }

        // ── Query chapters/episodes flow using the resolved activeDbId ──────────
        LaunchedEffect(activeDbId, isAnime) {
            val dbId = activeDbId ?: return@LaunchedEffect

            if (isAnime) {
                episodeRepo.getEpisodeByAnimeIdAsFlow(dbId).collectLatest { list ->
                    episodes = list.sortedBy { ep -> ep.episodeNumber }
                }
            } else {
                chapterRepo.getChapterByMangaIdAsFlow(dbId).collectLatest { list ->
                    chapters = list.sortedBy { ch -> ch.chapterNumber }
                }
            }
        }

        LaunchedEffect(activeDbId, effectiveEntryUrl, effectiveSourceId, isAnime) {
            val dbId = activeDbId ?: return@LaunchedEffect
            if (effectiveEntryUrl.isEmpty()) return@LaunchedEffect
            isFetchingFromExtension = true
            try {
                if (isAnime) {
                    refreshEpisodesFromSource(dbId, effectiveSourceId, effectiveEntryUrl)
                } else {
                    refreshChaptersFromSource(dbId, effectiveSourceId, effectiveEntryUrl)
                }
            } catch (e: Exception) {
                println("Error refreshing entry from extension:")
                e.printStackTrace()
            } finally {
                isFetchingFromExtension = false
            }
        }

        val visibleEpisodes = remember(episodes, showOnlyPending) {
            val base = if (showOnlyPending) episodes.filterNot { it.seen } else episodes
            base.sortedByDescending { it.episodeNumber }
        }
        val visibleChapters = remember(chapters, showOnlyPending) {
            val base = if (showOnlyPending) chapters.filterNot { it.read } else chapters
            base.sortedByDescending { it.chapterNumber }
        }
        val pendingCount = if (isAnime) episodes.count { !it.seen } else chapters.count { !it.read }
        val totalCount = if (isAnime) episodes.size else chapters.size
        val isCompleted = totalCount > 0 && pendingCount == 0
        val nextEpisodeToWatch = remember(episodes) {
            episodes
                .sortedBy { it.episodeNumber }
                .firstOrNull { !it.seen && it.lastSecondSeen > 0L }
                ?: episodes.sortedBy { it.episodeNumber }.firstOrNull { !it.seen }
                ?: episodes.sortedByDescending { it.episodeNumber }.firstOrNull()
        }
        val nextChapterToRead = remember(chapters) {
            chapters
                .sortedBy { it.chapterNumber }
                .firstOrNull { !it.read }
                ?: chapters.sortedByDescending { it.chapterNumber }.firstOrNull()
        }
        val hasStarted = if (isAnime) {
            episodes.any { it.seen || it.lastSecondSeen > 0L }
        } else {
            chapters.any { it.read || it.lastPageRead > 0L }
        }

        fun toggleFavorite() {
            val dbId = activeDbId ?: return
            scope.launch {
                val addingToLibrary = !isFavorite
                if (isAnime) {
                    val updated = animeRepo.updateAnime(AnimeUpdate(id = dbId, favorite = addingToLibrary))
                    if (updated && addingToLibrary) {
                        withContext(Dispatchers.IO) {
                            JikanDesktopService.autoCategorizeAnime(dbId, currentTitle)
                        }
                    }
                } else {
                    val updated = mangaRepo.updateManga(MangaUpdate(id = dbId, favorite = addingToLibrary))
                    if (updated && addingToLibrary) {
                        withContext(Dispatchers.IO) {
                            JikanDesktopService.autoCategorizeManga(dbId, currentTitle)
                        }
                    }
                }
            }
        }

        fun markComplete() {
            val dbId = activeDbId ?: return
            scope.launch {
                if (isAnime) {
                    episodeRepo.updateAllEpisodes(episodes.map { EpisodeUpdate(id = it.id, seen = true) })
                    animeRepo.updateAnime(AnimeUpdate(id = dbId, status = SAnime.COMPLETED.toLong()))
                } else {
                    chapterRepo.updateAllChapters(chapters.map { ChapterUpdate(id = it.id, read = true) })
                    mangaRepo.updateManga(MangaUpdate(id = dbId, status = SManga.COMPLETED.toLong()))
                }
            }
        }

        fun openWeb() {
            val url = effectiveEntryUrl.takeIf { it.isNotBlank() } ?: return
            runCatching {
                if (java.awt.Desktop.isDesktopSupported()) {
                    java.awt.Desktop.getDesktop().browse(java.net.URI(url))
                }
            }
        }

        fun searchMigrationTargets() {
            val queryText = migrationQuery.trim()
            if (queryText.isBlank()) {
                migrationResults = emptyList()
                migrationError = "Escribe un nombre para buscar."
                return
            }
            scope.launch {
                isSearchingMigration = true
                migrationError = null
                migrationResults = withContext(Dispatchers.IO) {
                    if (isAnime) {
                        JvmExtensionLoader.getAllAnimeSources()
                            .filterIsInstance<AnimeCatalogueSource>()
                            .filter { it.id != effectiveSourceId }
                            .flatMap { source ->
                                runCatching {
                                    source.getSearchAnime(1, queryText, AnimeFilterList()).animes.take(5).map { item ->
                                        MigrationCandidate(
                                            sourceId = source.id,
                                            sourceName = source.name,
                                            title = item.title,
                                            url = item.url,
                                            thumbnailUrl = item.thumbnail_url,
                                        )
                                    }
                                }.getOrElse { emptyList() }
                            }
                    } else {
                        JvmExtensionLoader.getAllMangaSources()
                            .filterIsInstance<CatalogueSource>()
                            .filter { it.id != effectiveSourceId }
                            .flatMap { source ->
                                runCatching {
                                    source.getSearchManga(1, queryText, FilterList()).mangas.take(5).map { item ->
                                        MigrationCandidate(
                                            sourceId = source.id,
                                            sourceName = source.name,
                                            title = item.title,
                                            url = item.url,
                                            thumbnailUrl = item.thumbnail_url,
                                        )
                                    }
                                }.getOrElse { emptyList() }
                            }
                    }.distinctBy { "${it.sourceId}:${it.url}" }.take(40)
                }
                if (migrationResults.isEmpty()) {
                    migrationError = "No se encontraron coincidencias en otras fuentes instaladas."
                }
                isSearchingMigration = false
            }
        }

        fun migrateTo(candidate: MigrationCandidate) {
            val dbId = activeDbId ?: return
            scope.launch {
                isMigrating = true
                migrationError = null
                val currentEpisodes = episodes
                val currentChapters = chapters
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        if (isAnime) {
                            val source = JvmExtensionLoader.getAllAnimeSources()
                                .filterIsInstance<AnimeCatalogueSource>()
                                .firstOrNull { it.id == candidate.sourceId }
                                ?: error("Fuente de anime no disponible.")
                            val animeRef = SAnime.create().also {
                                it.url = candidate.url
                                it.title = candidate.title
                                it.thumbnail_url = candidate.thumbnailUrl
                            }
                            val detailed = source.getAnimeDetails(animeRef).also {
                                it.url = it.url.takeIf { url -> url.isNotBlank() } ?: candidate.url
                                it.title = it.title.takeIf { text -> text.isNotBlank() } ?: candidate.title
                            }
                            val rawEpisodes = source.getEpisodeList(detailed)
                            val oldByNumber = currentEpisodes.filter { it.episodeNumber >= 0.0 }.associateBy { it.episodeNumber }
                            val oldByName = currentEpisodes.associateBy { normalizedMigrationName(it.name) }
                            val migratedEpisodes = rawEpisodes.mapIndexed { index, episode ->
                                val number = episode.episode_number.toDouble()
                                val previous = oldByNumber[number] ?: oldByName[normalizedMigrationName(episode.name)]
                                Episode.create().copy(
                                    animeId = dbId,
                                    url = episode.url,
                                    name = episode.name,
                                    episodeNumber = number,
                                    dateUpload = episode.date_upload,
                                    sourceOrder = index.toLong(),
                                    seen = previous?.seen ?: false,
                                    bookmark = previous?.bookmark ?: false,
                                    lastSecondSeen = previous?.lastSecondSeen ?: 0L,
                                    totalSeconds = previous?.totalSeconds ?: 0L,
                                    fillermark = previous?.fillermark ?: episode.fillermark,
                                    scanlator = episode.scanlator,
                                    summary = episode.summary,
                                    previewUrl = episode.preview_url,
                                )
                            }
                            animeRepo.updateAnime(
                                AnimeUpdate(
                                    id = dbId,
                                    source = candidate.sourceId,
                                    url = detailed.url,
                                    title = detailed.title,
                                    artist = detailed.artist,
                                    author = detailed.author,
                                    description = detailed.description,
                                    genre = detailed.getGenres() ?: emptyList(),
                                    status = detailed.status.toLong(),
                                    thumbnailUrl = detailed.thumbnail_url,
                                    backgroundUrl = detailed.background_url,
                                    updateStrategy = detailed.update_strategy,
                                    initialized = true,
                                    fetchType = detailed.fetch_type,
                                    seasonNumber = detailed.season_number,
                                )
                            )
                            episodeRepo.removeEpisodesWithIds(currentEpisodes.map { it.id })
                            if (migratedEpisodes.isNotEmpty()) {
                                episodeRepo.addAllEpisodes(migratedEpisodes)
                            }
                            MigrationResult(
                                sourceId = candidate.sourceId,
                                sourceName = source.name,
                                title = detailed.title,
                                url = detailed.url,
                                thumbnailUrl = detailed.thumbnail_url,
                                description = detailed.description,
                                genres = detailed.getGenres() ?: emptyList(),
                                author = detailed.author.orEmpty(),
                            )
                        } else {
                            val source = JvmExtensionLoader.getAllMangaSources()
                                .filterIsInstance<CatalogueSource>()
                                .firstOrNull { it.id == candidate.sourceId }
                                ?: error("Fuente de manga no disponible.")
                            val mangaRef = SManga.create().also {
                                it.url = candidate.url
                                it.title = candidate.title
                                it.thumbnail_url = candidate.thumbnailUrl
                            }
                            val detailed = source.getMangaDetails(mangaRef).also {
                                it.url = it.url.takeIf { url -> url.isNotBlank() } ?: candidate.url
                                it.title = it.title.takeIf { text -> text.isNotBlank() } ?: candidate.title
                            }
                            val rawChapters = source.getChapterList(detailed)
                            val oldByNumber = currentChapters.filter { it.chapterNumber >= 0.0 }.associateBy { it.chapterNumber }
                            val oldByName = currentChapters.associateBy { normalizedMigrationName(it.name) }
                            val migratedChapters = rawChapters.mapIndexed { index, chapter ->
                                val number = chapter.chapter_number.toDouble()
                                val previous = oldByNumber[number] ?: oldByName[normalizedMigrationName(chapter.name)]
                                Chapter.create().copy(
                                    mangaId = dbId,
                                    url = chapter.url,
                                    name = chapter.name,
                                    chapterNumber = number,
                                    dateUpload = chapter.date_upload,
                                    sourceOrder = index.toLong(),
                                    read = previous?.read ?: false,
                                    bookmark = previous?.bookmark ?: false,
                                    lastPageRead = previous?.lastPageRead ?: 0L,
                                    scanlator = chapter.scanlator,
                                )
                            }
                            mangaRepo.updateManga(
                                MangaUpdate(
                                    id = dbId,
                                    source = candidate.sourceId,
                                    url = detailed.url,
                                    title = detailed.title,
                                    artist = detailed.artist,
                                    author = detailed.author,
                                    description = detailed.description,
                                    genre = detailed.getGenres() ?: emptyList(),
                                    status = detailed.status.toLong(),
                                    thumbnailUrl = detailed.thumbnail_url,
                                    updateStrategy = detailed.update_strategy,
                                    initialized = true,
                                )
                            )
                            chapterRepo.removeChaptersWithIds(currentChapters.map { it.id })
                            if (migratedChapters.isNotEmpty()) {
                                chapterRepo.addAllChapters(migratedChapters)
                            }
                            MigrationResult(
                                sourceId = candidate.sourceId,
                                sourceName = source.name,
                                title = detailed.title,
                                url = detailed.url,
                                thumbnailUrl = detailed.thumbnail_url,
                                description = detailed.description,
                                genres = detailed.getGenres() ?: emptyList(),
                                author = detailed.author.orEmpty(),
                            )
                        }
                    }
                }
                result.onSuccess { migrated ->
                    effectiveSourceId = migrated.sourceId
                    effectiveSourceName = migrated.sourceName
                    effectiveEntryUrl = migrated.url
                    currentTitle = migrated.title
                    resolvedThumbnail = migrated.thumbnailUrl
                    resolvedDescription = migrated.description
                    resolvedGenres = migrated.genres
                    resolvedAuthor = migrated.author
                    showMigrationDialog = false
                }.onFailure { error ->
                    migrationError = "No se pudo migrar: ${error.message ?: error::class.simpleName}"
                }
                isMigrating = false
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .background(DetailRail)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { navigator.pop() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver",
                        tint = Color.White
                    )
                }
                Text(
                    text = currentTitle,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { showOnlyPending = !showOnlyPending }) {
                    Icon(
                        Icons.Default.FilterList,
                        contentDescription = "Filtrar pendientes",
                        tint = if (showOnlyPending) DetailRed else Color(0xFFE7D6DC)
                    )
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 30.dp, top = 16.dp, end = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(34.dp)
            ) {
                LazyColumn(
                    modifier = Modifier.widthIn(min = 290.dp, max = 360.dp).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    item {
                        AsyncImage(
                            model = resolvedThumbnail,
                            contentDescription = currentTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(264.dp)
                                .height(396.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(0xFF111111))
                        )
                    }

                    item {
                        Spacer(Modifier.height(18.dp))
                        Text(
                            text = currentTitle,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            lineHeight = 24.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item {
                        Spacer(Modifier.height(8.dp))
                        val sourceLabel = effectiveSourceName.takeIf { it.isNotBlank() } ?: if (isAnime) "Anime" else "Manga"
                        Text(
                            text = sourceLabel,
                            color = Color(0xFFB8AAB0),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isAnime) "En publicación" else "En curso",
                            color = Color(0xFFB8AAB0),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item {
                        Spacer(Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.Top,
                        ) {
                            DetailAction(
                                label = if (isFavorite) "Siguiendo" else "Seguir",
                                icon = Icons.Default.Favorite,
                                selected = isFavorite,
                                onClick = ::toggleFavorite,
                            )
                            if (effectiveEntryUrl.isNotBlank()) {
                                DetailAction("WebView", Icons.Default.Public, onClick = ::openWeb)
                            }
                            DetailAction(
                                label = if (isCompleted || currentStatus == if (isAnime) SAnime.COMPLETED.toLong() else SManga.COMPLETED.toLong()) {
                                    "Terminado"
                                } else {
                                    "Terminar"
                                },
                                icon = Icons.Default.Check,
                                selected = isCompleted,
                                onClick = ::markComplete,
                            )
                        }
                    }

                    item {
                        Spacer(Modifier.height(10.dp))
                        MigrationActionButton(
                            label = "Migrar",
                            enabled = !isMigrating,
                            onClick = {
                                migrationQuery = currentTitle
                                migrationResults = emptyList()
                                migrationError = null
                                showMigrationDialog = true
                                searchMigrationTargets()
                            },
                        )
                    }

                    item {
                        Spacer(Modifier.height(22.dp))
                        when {
                            isLoadingDetails -> LoadingDetails()
                            !resolvedDescription.isNullOrBlank() -> DescriptionText(resolvedDescription.orEmpty())
                            else -> Text("Sin descripción disponible.", color = Color(0xFFB8AAB0), fontSize = 13.sp)
                        }
                    }

                    item {
                        if (resolvedGenres.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                resolvedGenres.take(3).forEach { genre ->
                                    GenreChip(genre)
                                }
                            }
                        }
                    }

                    item {
                        if (resolvedAuthor.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Autor: $resolvedAuthor",
                                color = Color.Gray,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 18.dp)
                        ) {
                            Text(
                                text = if (isAnime) {
                                    "${visibleEpisodes.size} de ${episodes.size} episodios"
                                } else {
                                    "${visibleChapters.size} de ${chapters.size} capítulos"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (isFetchingFromExtension) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = Color(0xFFE50914),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text("Cargando desde la fuente...", color = Color.Gray, fontSize = 13.sp)
                            }
                        }
                    }

                    if (isAnime) {
                        if (episodes.isEmpty() && !isFetchingFromExtension) {
                            item {
                                EmptyItems("No hay episodios disponibles.")
                            }
                        } else {
                            items(visibleEpisodes, key = { it.id }) { ep ->
                                ItemRow(
                                    name = ep.name,
                                    number = ep.episodeNumber,
                                    isAnime = true,
                                    statusText = episodeStatusText(ep),
                                    isDone = ep.seen,
                                ) {
                                    navigator.push(
                                        PlayerScreen(
                                            animeTitle = currentTitle,
                                            episodeUrl = ep.url,
                                            sourceId = effectiveSourceId,
                                            episodesList = episodes,
                                            resumeSecond = ep.lastSecondSeen,
                                        )
                                    )
                                }
                            }
                        }
                    } else {
                        if (chapters.isEmpty() && !isFetchingFromExtension) {
                            item {
                                EmptyItems("No hay capítulos disponibles.")
                            }
                        } else {
                            items(visibleChapters, key = { it.id }) { ch ->
                                ItemRow(
                                    name = ch.name,
                                    number = ch.chapterNumber,
                                    isAnime = false,
                                    statusText = if (ch.read) "Leído" else "Pendiente",
                                    isDone = ch.read,
                                ) {
                                    scope.launch {
                                        navigator.push(
                                            ReaderScreen(
                                                chapterTitle = ch.name,
                                                chapterUrl = ch.url,
                                                sourceId = effectiveSourceId,
                                                entryTitle = currentTitle,
                                                chaptersList = chapters,
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    if (isAnime) {
                        val ep = nextEpisodeToWatch ?: return@Button
                        navigator.push(
                            PlayerScreen(
                                animeTitle = currentTitle,
                                episodeUrl = ep.url,
                                sourceId = effectiveSourceId,
                                episodesList = episodes,
                                resumeSecond = ep.lastSecondSeen,
                            )
                        )
                    } else {
                        val ch = nextChapterToRead ?: return@Button
                        navigator.push(
                            ReaderScreen(
                                chapterTitle = ch.name,
                                chapterUrl = ch.url,
                                sourceId = effectiveSourceId,
                                entryTitle = currentTitle,
                                chaptersList = chapters,
                            )
                        )
                    }
                },
                enabled = if (isAnime) nextEpisodeToWatch != null else nextChapterToRead != null,
                colors = ButtonDefaults.buttonColors(containerColor = DetailRed, disabledContainerColor = Color(0xFF3A3035)),
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 22.dp)
                    .widthIn(min = 150.dp, max = 176.dp)
                    .height(52.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (hasStarted) "Continuar" else "Iniciar",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        lineHeight = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            }

            if (showMigrationDialog) {
                MigrationDialog(
                    isAnime = isAnime,
                    query = migrationQuery,
                    results = migrationResults,
                    isSearching = isSearchingMigration,
                    isMigrating = isMigrating,
                    error = migrationError,
                    onQueryChange = { migrationQuery = it },
                    onSearch = ::searchMigrationTargets,
                    onDismiss = {
                        if (!isMigrating) showMigrationDialog = false
                    },
                    onSelect = ::migrateTo,
                )
            }
        }
    }

    @Composable
    private fun DetailAction(
        label: String,
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        selected: Boolean = false,
        onClick: () -> Unit,
    ) {
        Column(
            modifier = Modifier
                .width(84.dp)
                .height(58.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (selected) DetailRed.copy(alpha = 0.12f) else Color.Transparent)
                .border(
                    width = 1.dp,
                    color = if (selected) DetailRed.copy(alpha = 0.65f) else Color.Transparent,
                    shape = RoundedCornerShape(10.dp),
                )
                .clickable { onClick() }
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(icon, null, tint = if (selected) DetailRed else Color(0xFFE7D6DC), modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(5.dp))
            Text(
                label,
                color = if (selected) DetailRed else Color(0xFFE7D6DC),
                fontSize = 10.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    @Composable
    private fun MigrationActionButton(
        label: String,
        enabled: Boolean,
        onClick: () -> Unit,
    ) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = Color(0xFFE7D6DC),
                disabledContentColor = Color(0xFF766970),
            ),
            border = ButtonDefaults.outlinedButtonBorder(enabled = enabled).copy(width = 1.dp),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .width(264.dp)
                .height(38.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Default.SwapHoriz, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    fontSize = 12.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }

    @Composable
    private fun MigrationDialog(
        isAnime: Boolean,
        query: String,
        results: List<MigrationCandidate>,
        isSearching: Boolean,
        isMigrating: Boolean,
        error: String?,
        onQueryChange: (String) -> Unit,
        onSearch: () -> Unit,
        onDismiss: () -> Unit,
        onSelect: (MigrationCandidate) -> Unit,
    ) {
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = Color(0xFF101010),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFD7CDD2),
            title = {
                Text(
                    "Migrar ${if (isAnime) "anime" else "manga"}",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                Column(
                    modifier = Modifier.width(520.dp).heightIn(max = 560.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        enabled = !isSearching && !isMigrating,
                        label = { Text("Buscar en otras fuentes") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = DetailRed,
                            unfocusedBorderColor = Color(0xFF3A3035),
                            focusedContainerColor = Color(0xFF151515),
                            unfocusedContainerColor = Color(0xFF151515),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedLabelColor = DetailRed,
                            unfocusedLabelColor = Color(0xFF9D9297),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (error != null) {
                        Text(
                            text = error,
                            color = Color(0xFFFF8A8A),
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (isSearching) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = DetailRed, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Buscando fuentes...", color = Color(0xFFB8AAB0), fontSize = 13.sp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(results, key = { "${it.sourceId}:${it.url}" }) { candidate ->
                                MigrationCandidateRow(
                                    candidate = candidate,
                                    enabled = !isMigrating,
                                    onClick = { onSelect(candidate) },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onSearch,
                    enabled = !isSearching && !isMigrating,
                    colors = ButtonDefaults.buttonColors(containerColor = DetailRed, disabledContainerColor = Color(0xFF3A3035)),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.width(116.dp).height(40.dp),
                ) {
                    Text(
                        "Buscar",
                        fontSize = 12.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isMigrating,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.width(104.dp).height(40.dp),
                ) {
                    Text(
                        "Cancelar",
                        fontSize = 12.sp,
                        lineHeight = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            },
        )
    }

    @Composable
    private fun MigrationCandidateRow(
        candidate: MigrationCandidate,
        enabled: Boolean,
        onClick: () -> Unit,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF171717))
                .clickable(enabled = enabled) { onClick() }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = candidate.thumbnailUrl,
                contentDescription = candidate.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(44.dp)
                    .height(62.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF222222)),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(
                    candidate.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                SourceBadge(candidate.sourceName)
            }
        }
    }

    @Composable
    private fun SourceBadge(text: String) {
        Box(
            modifier = Modifier
                .height(22.dp)
                .widthIn(min = 72.dp, max = 190.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(DetailRed.copy(alpha = 0.16f))
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                color = Color(0xFFFFA0A6),
                fontSize = 10.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }

    @Composable
    private fun LoadingDetails() {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.5.dp, color = Color(0xFFC2185B))
            Spacer(Modifier.width(8.dp))
            Text("Cargando detalles...", color = Color.Gray, fontSize = 13.sp)
        }
    }

    @Composable
    private fun DescriptionText(text: String) {
        var expanded by remember { mutableStateOf(false) }
        Text(
            text = text,
            color = Color(0xFFD7CDD2),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            maxLines = if (expanded) Int.MAX_VALUE else 7,
            overflow = if (expanded) TextOverflow.Clip else TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
        )
        if (text.length > 220) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (expanded) "Ver menos" else "Ver más",
                color = Color(0xFFFF4D8D),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { expanded = !expanded }
            )
        }
    }

    @Composable
    private fun GenreChip(text: String) {
        Box(
            modifier = Modifier
                .height(28.dp)
                .widthIn(min = 58.dp, max = 148.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF1B1116))
                .border(1.dp, DetailRed.copy(alpha = 0.18f), RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                color = Color(0xFFFF8AB7),
                fontSize = 11.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }

    @Composable
    private fun EmptyItems(message: String) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(message, color = Color.Gray, fontSize = 13.sp)
        }
    }

    @Composable
    private fun ItemRow(
        name: String,
        number: Double,
        isAnime: Boolean,
        statusText: String,
        isDone: Boolean,
        onClick: () -> Unit,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clickable { onClick() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = compactItemName(name, number, isAnime),
                    color = Color(0xFFD7CDD2).copy(alpha = if (isDone) 0.56f else 1f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOf(
                        if (number > 0) itemLabel(number, isAnime) else if (isAnime) "Episodio" else "Capítulo",
                        statusText,
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    color = Color(0xFF83777D),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                Icons.Default.PlayArrow,
                null,
                tint = if (isDone) Color(0xFF5F565A) else Color(0xFF9D9297),
                modifier = Modifier.size(23.dp),
            )
        }
    }

    private fun episodeStatusText(episode: Episode): String {
        return when {
            episode.seen -> "Visto"
            episode.lastSecondSeen > 0L && episode.totalSeconds > 0L -> {
                "${formatDuration(episode.lastSecondSeen)} / ${formatDuration(episode.totalSeconds)}"
            }
            episode.lastSecondSeen > 0L -> "En progreso"
            else -> "Pendiente"
        }
    }

    private fun formatDuration(milliseconds: Long): String {
        val totalSeconds = (milliseconds / 1000).coerceAtLeast(0)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    private fun itemLabel(number: Double, isAnime: Boolean): String {
        val normalized = if (number % 1.0 == 0.0) number.toInt().toString() else number.toString()
        return if (isAnime) "Episodio $normalized" else "Capítulo $normalized"
    }

    private fun compactItemName(name: String, number: Double, isAnime: Boolean): String {
        val fallback = itemLabel(number, isAnime)
        val trimmed = name.trim()
        return trimmed.ifBlank { fallback }.replace(Regex("\\s+"), " ")
    }

    private fun normalizedMigrationName(name: String): String {
        return name.lowercase().replace(Regex("[^a-z0-9áéíóúñ]+"), " ").trim()
    }
}

// Utility to create an empty list of generic type
private fun <T> emptyOfList(): List<T> = emptyList()

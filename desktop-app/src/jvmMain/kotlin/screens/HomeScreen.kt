package screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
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
import extensions.ContentMode
import extensions.JvmExtensionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import services.JikanDesktopService
import services.JikanSeasonAnime
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.history.manga.interactor.GetMangaHistory
import tachiyomi.domain.history.manga.model.MangaHistoryWithRelations
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.chapter.repository.ChapterRepository
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.library.manga.LibraryManga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private val KitsuRed = Color(0xFFE50914)
private val SurfaceBlack = Color(0xFF000000)
private val CardBlack = Color(0xFF141414)

class HomeScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val getLibraryAnime = remember { Injekt.get<GetLibraryAnime>() }
        val getLibraryManga = remember { Injekt.get<GetLibraryManga>() }
        val getAnimeCategories = remember { Injekt.get<GetAnimeCategories>() }
        val getMangaCategories = remember { Injekt.get<GetMangaCategories>() }
        val getAnimeHistory = remember { Injekt.get<GetAnimeHistory>() }
        val getMangaHistory = remember { Injekt.get<GetMangaHistory>() }
        val episodeRepository = remember { Injekt.get<EpisodeRepository>() }
        val chapterRepository = remember { Injekt.get<ChapterRepository>() }
        val prefs = remember { JvmExtensionManager.loadPrefs() }
        val showAnime = prefs.contentMode != ContentMode.MANGA
        val showManga = prefs.contentMode != ContentMode.ANIME

        val rawAnimeList by getLibraryAnime.subscribe().collectAsState(initial = emptyList())
        val rawMangaList by getLibraryManga.subscribe().collectAsState(initial = emptyList())
        val animeList = if (showAnime) rawAnimeList else emptyList()
        val mangaList = if (showManga) rawMangaList else emptyList()
        val animeCategories by getAnimeCategories.subscribe().collectAsState(initial = emptyList())
        val mangaCategories by getMangaCategories.subscribe().collectAsState(initial = emptyList())

        val continueWatching by produceState(initialValue = emptyList<HomeEntry>(), getAnimeHistory, showAnime) {
            if (!showAnime) return@produceState
            getAnimeHistory.subscribe("").collectLatest { histories ->
                value = loadContinueItems(histories, episodeRepository)
            }
        }
        val continueReading by produceState(initialValue = emptyList<HomeEntry>(), getMangaHistory, showManga) {
            if (!showManga) return@produceState
            getMangaHistory.subscribe("").collectLatest { histories ->
                value = loadContinueReadingItems(histories, chapterRepository)
            }
        }
        val seasonalAnime by produceState(initialValue = emptyList<HomeEntry>(), showAnime, prefs.showRecommendations) {
            if (!showAnime || !prefs.showRecommendations) return@produceState
            value = withContext(Dispatchers.IO) {
                JikanDesktopService.fetchSeasonalAnime().map { it.toHomeEntry() }
            }
        }

        val homeState by produceState(
            initialValue = DesktopHomeState(isLoading = true),
            animeList,
            mangaList,
            animeCategories,
            mangaCategories,
            continueWatching,
            continueReading,
            seasonalAnime,
        ) {
            value = buildDesktopHomeState(
                animeList = animeList,
                mangaList = mangaList,
                animeCategories = animeCategories,
                mangaCategories = mangaCategories,
                continueWatching = continueWatching,
                continueReading = continueReading,
                seasonalAnime = seasonalAnime,
                episodeRepository = episodeRepository,
                showHeroBanner = prefs.showHeroBanner,
                showRecommendations = prefs.showRecommendations,
            )
        }

        val openDetails: (HomeEntry) -> Unit = { item ->
            navigator.push(
                EntryDetailsScreen(
                    entryId = item.id,
                    title = item.title,
                    thumbnailUrl = item.imageUrl,
                    description = item.description,
                    isAnime = item.isAnime,
                    sourceId = item.sourceId,
                    sourceName = if (item.isAnime) "Anime" else "Manga",
                    entryUrl = item.entryUrl,
                ),
            )
        }

        val openHomeEntry: (HomeEntry) -> Unit = { item ->
            if (item.isAnime && item.resumeEpisodeUrl != null) {
                navigator.push(
                    PlayerScreen(
                        animeTitle = item.title,
                        episodeUrl = item.resumeEpisodeUrl,
                        sourceId = item.sourceId,
                        episodesList = item.episodes,
                        resumeSecond = item.resumeSecond,
                    ),
                )
            } else if (!item.isAnime && item.resumeChapterUrl != null) {
                navigator.push(
                    ReaderScreen(
                        chapterTitle = item.resumeChapterTitle ?: item.progressText,
                        chapterUrl = item.resumeChapterUrl,
                        sourceId = item.sourceId,
                        entryTitle = item.title,
                        chaptersList = item.chapters,
                    ),
                )
            } else {
                openDetails(item)
            }
        }

        KitsuHomeContent(
            state = homeState,
            onItemClick = openDetails,
            onHeroClick = openHomeEntry,
            onContinueClick = openHomeEntry,
        )
    }

    @Composable
    private fun KitsuHomeContent(
        state: DesktopHomeState,
        onItemClick: (HomeEntry) -> Unit,
        onHeroClick: (HomeEntry) -> Unit,
        onContinueClick: (HomeEntry) -> Unit,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SurfaceBlack),
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(
                    color = KitsuRed,
                    strokeWidth = 3.dp,
                    modifier = Modifier.align(Alignment.Center),
                )
                return@Box
            }

            if (state.isEmpty) {
                EmptyHome()
                return@Box
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 28.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.heroBannerItems.isNotEmpty()) {
                    item {
                        HeroBannerSection(
                            items = state.heroBannerItems,
                            onClick = onHeroClick,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }

                if (state.continueWatching.isNotEmpty()) {
                    item {
                        ContinueWatchingSection(
                            title = "Continuar viendo",
                            items = state.continueWatching,
                            onClick = onContinueClick,
                        )
                    }
                }

                if (state.continueReading.isNotEmpty()) {
                    item {
                        ContinueWatchingSection(
                            title = "Continuar leyendo",
                            items = state.continueReading,
                            onClick = onContinueClick,
                        )
                    }
                }

                if (state.newReleases.isNotEmpty()) {
                    item {
                        ContinueWatchingSection(
                            title = "Nuevos episodios y capítulos",
                            items = state.newReleases,
                            onClick = onContinueClick,
                        )
                    }
                }

                if (state.seasonalAnime.isNotEmpty()) {
                    item {
                        MediaSection(
                            title = "Anime de temporada",
                            items = state.seasonalAnime,
                            onClick = onItemClick,
                        )
                    }
                }

                state.categories.forEach { row ->
                    if (row.items.isNotEmpty()) {
                        item(key = row.name) {
                            MediaSection(
                                title = row.name,
                                items = row.items,
                                onClick = onItemClick,
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun EmptyHome() {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SurfaceBlack)
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.widthIn(max = 420.dp),
            ) {
                Text(
                    text = "Tu biblioteca esta vacia",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Agrega anime o manga desde Explorar para que Home construya tus filas, avances y novedades.",
                    color = Color(0xFF9A9A9A),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }

    @Composable
    private fun HeroBannerSection(
        items: List<HomeEntry>,
        onClick: (HomeEntry) -> Unit,
        modifier: Modifier = Modifier,
    ) {
        val pagerState = rememberPagerState(pageCount = { items.size })

        LaunchedEffect(items.size) {
            while (items.size > 1) {
                delay(6_000)
                pagerState.animateScrollToPage((pagerState.currentPage + 1) % items.size)
            }
        }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(280.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(CardBlack),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val item = items[page]
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { onClick(item) },
                ) {
                    CoverImage(item.imageUrl, item.title, Modifier.fillMaxSize())
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.15f),
                                        Color.Black.copy(alpha = 0.60f),
                                        Color.Black.copy(alpha = 0.96f),
                                    ),
                                ),
                            ),
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 18.dp, end = 96.dp, bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Pill("POPULAR", container = KitsuRed, textColor = Color.White)
                            Text("★ ${item.rating}", color = Color(0xFFFFB300), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = item.title,
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (item.genres.isNotEmpty()) {
                            Text(
                                text = item.genres.take(3).joinToString(" • "),
                                color = Color(0xFFDADADA),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (!item.description.isNullOrBlank()) {
                            Text(
                                text = item.description,
                                color = Color(0xFFAAAAAA),
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 720.dp),
                            )
                        }
                        HeroActionButton(
                            label = if (item.hasStarted && item.isAnime) {
                                "Continuar viendo"
                            } else if (item.hasStarted) {
                                "Continuar leyendo"
                            } else {
                                "Ver ahora"
                            },
                            onClick = { onClick(item) },
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(items.size) { index ->
                    val active = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .size(if (active) 8.dp else 6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (active) KitsuRed else Color.Gray.copy(alpha = 0.5f)),
                    )
                }
            }
        }
    }

    @Composable
    private fun ContinueWatchingSection(
        title: String,
        items: List<HomeEntry>,
        onClick: (HomeEntry) -> Unit,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
        ) {
            SectionTitle(title)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(items.distinctBy { "${it.id}_${it.isAnime}" }, key = { "${it.id}_${it.isAnime}_${itemResumeKey(it)}" }) { item ->
                    ContinueCard(item = item, onClick = onClick)
                }
            }
        }
    }

    @Composable
    private fun ContinueCard(item: HomeEntry, onClick: (HomeEntry) -> Unit) {
        HoverScale(
            modifier = Modifier
                .width(180.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(CardBlack)
                .clickable { onClick(item) },
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.77f),
                ) {
                    CoverImage(item.imageUrl, item.title, Modifier.fillMaxSize())
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.Black.copy(alpha = 0.60f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                    }
                    if (item.hasUpdates) {
                        CountBadge(
                            text = item.badgeText.ifBlank { "NUEVO" },
                            modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                            red = true,
                        )
                    }
                    CountBadge(
                        text = item.progressText,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                        red = false,
                    )
                }
                ProgressBar(item.progress)
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
                )
                Text(
                    text = "${if (item.isAnime) "Anime" else "Manga"} • ${item.progressText}",
                    color = Color.Gray,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                )
            }
        }
    }

    @Composable
    private fun MediaSection(title: String, items: List<HomeEntry>, onClick: (HomeEntry) -> Unit) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
        ) {
            SectionTitle(title)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(items.distinctBy { "${it.id}_${it.isAnime}" }, key = { "${it.id}_${it.isAnime}_poster" }) { item ->
                    PosterCard(item = item, onClick = onClick)
                }
            }
        }
    }

    @Composable
    private fun PosterCard(item: HomeEntry, onClick: (HomeEntry) -> Unit) {
        HoverScale(
            modifier = Modifier
                .width(125.dp)
                .clickable { onClick(item) },
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.67f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(CardBlack),
                ) {
                    CoverImage(item.imageUrl, item.title, Modifier.fillMaxSize())
                    if (item.hasUpdates) {
                        CountBadge(
                            text = "NUEVO",
                            modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
                            red = true,
                        )
                    }
                    if (item.pendingCount > 0) {
                        CountBadge(
                            text = item.pendingCount.toString(),
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                            red = true,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (item.isAnime) "Anime" else "Manga",
                    color = Color.Gray,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    @Composable
    private fun SectionTitle(title: String) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        )
    }

    @Composable
    private fun HoverScale(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
        val interactionSource = remember { MutableInteractionSource() }
        val isHovered by interactionSource.collectIsHoveredAsState()
        val scale by animateFloatAsState(
            targetValue = if (isHovered) 1.025f else 1f,
            animationSpec = tween(durationMillis = 140),
        )
        Box(
            modifier = modifier
                .scale(scale)
                .hoverable(interactionSource)
                .border(
                    width = 1.dp,
                    color = if (isHovered) KitsuRed else Color.Transparent,
                    shape = RoundedCornerShape(6.dp),
                ),
            content = content,
        )
    }

    @Composable
    private fun HeroActionButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
        Box(
            modifier = modifier
                .height(38.dp)
                .widthIn(min = 152.dp, max = 220.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(KitsuRed)
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 12.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    @Composable
    private fun CountBadge(text: String, modifier: Modifier = Modifier, red: Boolean) {
        Box(
            modifier = modifier
                .height(22.dp)
                .widthIn(min = 28.dp, max = 126.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (red) KitsuRed else Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = Color.White,
                fontSize = 9.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    private fun Pill(text: String, container: Color, textColor: Color) {
        Box(
            modifier = Modifier
                .height(18.dp)
                .widthIn(min = 48.dp, max = 84.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(container)
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = textColor,
                fontSize = 8.sp,
                lineHeight = 8.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    private fun ProgressBar(progress: Float) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(Color.Gray.copy(alpha = 0.40f)),
        ) {
            if (progress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .background(KitsuRed),
                )
            }
        }
    }

    @Composable
    private fun CoverImage(imageUrl: String?, title: String, modifier: Modifier) {
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = modifier,
            )
        } else {
            Box(
                modifier = modifier.background(Color(0xFF151515)),
                contentAlignment = Alignment.Center,
            ) {
                Text("Sin portada", color = Color(0xFF555555), fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

private suspend fun buildDesktopHomeState(
    animeList: List<LibraryAnime>,
    mangaList: List<LibraryManga>,
    animeCategories: List<Category>,
    mangaCategories: List<Category>,
    continueWatching: List<HomeEntry>,
    continueReading: List<HomeEntry>,
    seasonalAnime: List<HomeEntry>,
    episodeRepository: EpisodeRepository,
    showHeroBanner: Boolean,
    showRecommendations: Boolean,
): DesktopHomeState = withContext(Dispatchers.IO) {
    val animeEntries = animeList.map { it.toHomeEntry() }
    val mangaEntries = mangaList.map { it.toHomeEntry() }
    val listItems = animeEntries + mangaEntries

    val animeNew = animeList.mapNotNull { libraryAnime ->
        if (libraryAnime.unseenCount <= 0) return@mapNotNull null
        val episodes = episodeRepository.getEpisodeByAnimeId(libraryAnime.anime.id).sortedBy { it.episodeNumber }
        val nextEpisode = episodes.firstOrNull { !it.seen } ?: return@mapNotNull null
        libraryAnime.toHomeEntry(
            pendingLabel = newReleaseLabel(maxOf(libraryAnime.episodeFetchedAt, libraryAnime.latestUpload), "Ep ${nextEpisode.episodeNumber.formatEpisodeNumber()}"),
            episodes = episodes,
            resumeEpisode = nextEpisode,
            progressText = "Ep ${nextEpisode.episodeNumber.formatEpisodeNumber()}",
            progress = 0f,
        )
    }
    val mangaNew = mangaList
        .filter { it.unreadCount > 0 }
        .map { it.toHomeEntry(pendingLabel = newReleaseLabel(maxOf(it.chapterFetchedAt, it.latestUpload), "${it.unreadCount} sin leer")) }

    val newReleases = (animeNew + mangaNew)
        .sortedByDescending { it.latestUpload }
        .distinctBy { "${it.id}_${it.isAnime}" }
        .take(20)

    val categoryRows = buildCategoryRows(
        animeEntries = animeEntries,
        mangaEntries = mangaEntries,
        animeList = animeList,
        mangaList = mangaList,
        animeCategories = animeCategories,
        mangaCategories = mangaCategories,
    )

    val hero = listItems
        .filter { !it.imageUrl.isNullOrBlank() }
        .sortedWith(compareByDescending<HomeEntry> { it.hasUpdates }.thenByDescending { it.latestUpload })
        .take(6)

    DesktopHomeState(
        heroBannerItems = if (showHeroBanner) hero else emptyList(),
        continueWatching = continueWatching,
        continueReading = continueReading,
        seasonalAnime = seasonalAnime,
        newReleases = if (showRecommendations) newReleases else emptyList(),
        categories = if (showRecommendations) categoryRows else emptyList(),
        isLoading = false,
    )
}

private fun buildCategoryRows(
    animeEntries: List<HomeEntry>,
    mangaEntries: List<HomeEntry>,
    animeList: List<LibraryAnime>,
    mangaList: List<LibraryManga>,
    animeCategories: List<Category>,
    mangaCategories: List<Category>,
): List<HomeRow> {
    val rows = mutableListOf<HomeRow>()
    val allItems = (animeEntries + mangaEntries).sortedBy { it.title.lowercase() }
    if (allItems.isNotEmpty()) rows += HomeRow("Mi Lista", allItems)
    if (animeEntries.isNotEmpty()) rows += HomeRow("Anime", animeEntries.sortedBy { it.title.lowercase() })
    if (mangaEntries.isNotEmpty()) rows += HomeRow("Manga", mangaEntries.sortedBy { it.title.lowercase() })

    val animeCategoryNames = animeCategories.associate { it.id to it.name }
    val mangaCategoryNames = mangaCategories.associate { it.id to it.name }
    val grouped = linkedMapOf<String, MutableList<HomeEntry>>()

    animeList.forEach { item ->
        val name = animeCategoryNames[item.category].toHomeCategoryName()
        if (name != "Mi Lista") grouped.getOrPut(name) { mutableListOf() } += item.toHomeEntry()
    }
    mangaList.forEach { item ->
        val name = mangaCategoryNames[item.category].toHomeCategoryName()
        if (name != "Mi Lista") grouped.getOrPut(name) { mutableListOf() } += item.toHomeEntry()
    }

    grouped.toSortedMap(String.CASE_INSENSITIVE_ORDER).forEach { (name, items) ->
        rows += HomeRow(name, items.sortedBy { it.title.lowercase() })
    }
    return rows.distinctBy { it.name }
}

private suspend fun loadContinueItems(
    histories: List<AnimeHistoryWithRelations>,
    episodeRepository: EpisodeRepository,
): List<HomeEntry> = withContext(Dispatchers.IO) {
    histories.mapNotNull { history ->
        val episodes = episodeRepository.getEpisodeByAnimeId(history.animeId).sortedBy { it.episodeNumber }
        val historyEpisode = episodeRepository.getEpisodeById(history.episodeId) ?: return@mapNotNull null
        val resumeEpisode = when {
            !historyEpisode.seen && historyEpisode.lastSecondSeen > 0L -> historyEpisode
            historyEpisode.seen -> episodes.firstOrNull { !it.seen && it.episodeNumber > historyEpisode.episodeNumber }
            else -> null
        } ?: return@mapNotNull null
        val remainingSeconds = (resumeEpisode.totalSeconds - resumeEpisode.lastSecondSeen)
            .takeIf { it > 0 }
            ?.let { it / 1000 }
        val progress = if (resumeEpisode.totalSeconds > 0) {
            (resumeEpisode.lastSecondSeen.toFloat() / resumeEpisode.totalSeconds.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        HomeEntry(
            id = history.animeId,
            title = history.title,
            imageUrl = history.coverData.url,
            subtitle = resumeSubtitle(resumeEpisode, remainingSeconds),
            description = null,
            genres = emptyList(),
            isAnime = true,
            sourceId = history.coverData.sourceId,
            entryUrl = "",
            hasStarted = true,
            pendingCount = 0,
            latestUpload = history.seenAt?.time ?: 0L,
            badgeText = remainingSeconds?.let { "Faltan ${minutesRemaining(it)} min" } ?: "Continuar",
            progressText = remainingSeconds?.let { "${minutesRemaining(it)} min" } ?: "Ep ${resumeEpisode.episodeNumber.formatEpisodeNumber()}",
            resumeEpisodeUrl = resumeEpisode.url,
            resumeSecond = resumeEpisode.lastSecondSeen,
            episodes = episodes,
            progress = progress,
        )
    }.take(15)
}

private suspend fun loadContinueReadingItems(
    histories: List<MangaHistoryWithRelations>,
    chapterRepository: ChapterRepository,
): List<HomeEntry> = withContext(Dispatchers.IO) {
    histories.mapNotNull { history ->
        val chapters = chapterRepository.getChapterByMangaId(history.mangaId).sortedBy { it.chapterNumber }
        val historyChapter = chapterRepository.getChapterById(history.chapterId) ?: return@mapNotNull null
        val resumeChapter = when {
            !historyChapter.read -> historyChapter
            historyChapter.read -> chapters.firstOrNull { !it.read && it.chapterNumber > historyChapter.chapterNumber }
            else -> null
        } ?: return@mapNotNull null
        val progress = if (!resumeChapter.read && resumeChapter.lastPageRead > 0L) {
            // Chapter page totals are only known while loaded; this still gives a useful partial cue.
            0.35f
        } else {
            0f
        }
        HomeEntry(
            id = history.mangaId,
            title = history.title,
            imageUrl = history.coverData.url,
            subtitle = resumeChapterSubtitle(resumeChapter),
            description = null,
            genres = emptyList(),
            isAnime = false,
            sourceId = history.coverData.sourceId,
            entryUrl = "",
            hasStarted = true,
            pendingCount = 0,
            latestUpload = history.readAt?.time ?: 0L,
            badgeText = resumeChapterBadge(resumeChapter),
            progressText = resumeChapterProgressText(resumeChapter),
            resumeChapterUrl = resumeChapter.url,
            resumeChapterTitle = resumeChapter.name,
            chapters = chapters,
            progress = progress,
        )
    }.take(15)
}

private fun LibraryAnime.toHomeEntry(
    pendingLabel: String = pendingBadge(unseenCount, "sin ver"),
    episodes: List<Episode> = emptyList(),
    resumeEpisode: Episode? = null,
    progressText: String = pendingLabel.ifBlank { "Anime" },
    progress: Float = 0f,
): HomeEntry {
    return HomeEntry(
        id = anime.id,
        title = anime.title,
        imageUrl = anime.thumbnailUrl,
        subtitle = progressSubtitle(totalCount, seenCount, unseenCount, "Anime", "sin ver"),
        description = anime.description,
        genres = anime.genre ?: emptyList(),
        isAnime = true,
        sourceId = anime.source,
        entryUrl = anime.url,
        hasStarted = hasStarted,
        pendingCount = unseenCount,
        latestUpload = maxOf(latestUpload, episodeFetchedAt),
        badgeText = pendingLabel,
        progressText = progressText,
        resumeEpisodeUrl = resumeEpisode?.url,
        resumeSecond = resumeEpisode?.lastSecondSeen ?: 0L,
        episodes = episodes,
        progress = progress,
    )
}

private fun LibraryManga.toHomeEntry(pendingLabel: String = pendingBadge(unreadCount, "sin leer")): HomeEntry {
    return HomeEntry(
        id = manga.id,
        title = manga.title,
        imageUrl = manga.thumbnailUrl,
        subtitle = progressSubtitle(totalChapters, readCount, unreadCount, "Manga", "sin leer"),
        description = manga.description,
        genres = manga.genre ?: emptyList(),
        isAnime = false,
        sourceId = manga.source,
        entryUrl = manga.url,
        hasStarted = hasStarted,
        pendingCount = unreadCount,
        latestUpload = maxOf(latestUpload, chapterFetchedAt),
        badgeText = pendingLabel,
        progressText = pendingLabel.ifBlank { "Manga" },
    )
}

private fun progressSubtitle(total: Long, completed: Long, pending: Long, contentType: String, pendingLabel: String): String {
    return when {
        total <= 0 -> contentType
        pending > 0 -> "$pending $pendingLabel"
        completed >= total -> "Completado"
        else -> "$completed/$total"
    }
}

private fun pendingBadge(count: Long, label: String): String = if (count > 0) "$count $label" else ""

private fun itemResumeKey(item: HomeEntry): String {
    return item.resumeEpisodeUrl ?: item.resumeChapterUrl ?: "details"
}

private fun resumeSubtitle(episode: Episode, remainingSeconds: Long?): String {
    val epLabel = if (episode.episodeNumber >= 0) "Ep ${episode.episodeNumber.formatEpisodeNumber()}" else episode.name
    return remainingSeconds?.let { "$epLabel · faltan ${minutesRemaining(it)} min" } ?: "$epLabel · continuar"
}

private fun resumeChapterSubtitle(chapter: Chapter): String {
    return "${chapterLabel(chapter)} · continuar"
}

private fun resumeChapterBadge(chapter: Chapter): String {
    return if (chapter.lastPageRead > 0L) "Página ${chapter.lastPageRead + 1}" else "Continuar"
}

private fun resumeChapterProgressText(chapter: Chapter): String {
    return if (chapter.lastPageRead > 0L) "Pág. ${chapter.lastPageRead + 1}" else chapterLabel(chapter)
}

private fun chapterLabel(chapter: Chapter): String {
    return if (chapter.chapterNumber >= 0) "Cap ${chapter.chapterNumber.formatEpisodeNumber()}" else chapter.name
}

private fun minutesRemaining(seconds: Long): Long = (seconds / 60).coerceAtLeast(1)

private fun newReleaseLabel(timestamp: Long, fallback: String): String {
    if (timestamp <= 0L) return fallback
    val now = System.currentTimeMillis()
    val ageMs = now - timestamp
    val dayMs = 24L * 60L * 60L * 1000L
    return when {
        ageMs in 0 until dayMs -> "Hoy"
        ageMs in dayMs until 2 * dayMs -> "Ayer"
        ageMs in 2 * dayMs until 7 * dayMs -> "Hace ${ageMs / dayMs} dias"
        else -> fallback
    }
}

private fun String?.toHomeCategoryName(): String {
    return if (isNullOrBlank() || equals("Default", ignoreCase = true)) "Mi Lista" else this
}

private fun Double.formatEpisodeNumber(): String {
    return if (this == toLong().toDouble()) toLong().toString() else toString()
}

private fun JikanSeasonAnime.toHomeEntry(): HomeEntry {
    return HomeEntry(
        id = url.hashCode().toLong(),
        title = title,
        imageUrl = imageUrl,
        subtitle = "En emision",
        description = description,
        genres = genres,
        isAnime = true,
        sourceId = 0L,
        entryUrl = url,
        hasStarted = false,
        pendingCount = 0L,
        latestUpload = System.currentTimeMillis(),
        badgeText = "Temporada",
        progressText = score?.let { "★ %.1f".format(it) } ?: "En emision",
        rating = score?.let { "%.1f".format(it) } ?: "N/A",
    )
}

private data class DesktopHomeState(
    val heroBannerItems: List<HomeEntry> = emptyList(),
    val continueWatching: List<HomeEntry> = emptyList(),
    val continueReading: List<HomeEntry> = emptyList(),
    val seasonalAnime: List<HomeEntry> = emptyList(),
    val newReleases: List<HomeEntry> = emptyList(),
    val categories: List<HomeRow> = emptyList(),
    val isLoading: Boolean = true,
) {
    val isEmpty: Boolean
        get() = heroBannerItems.isEmpty() && continueWatching.isEmpty() && continueReading.isEmpty() && seasonalAnime.isEmpty() && newReleases.isEmpty() && categories.isEmpty()
}

private data class HomeRow(
    val name: String,
    val items: List<HomeEntry>,
)

private data class HomeEntry(
    val id: Long,
    val title: String,
    val imageUrl: String?,
    val subtitle: String,
    val description: String?,
    val genres: List<String>,
    val isAnime: Boolean,
    val sourceId: Long,
    val entryUrl: String,
    val hasStarted: Boolean,
    val pendingCount: Long,
    val latestUpload: Long,
    val badgeText: String,
    val progressText: String,
    val rating: String = "8.8",
    val resumeEpisodeUrl: String? = null,
    val resumeSecond: Long = 0L,
    val episodes: List<Episode> = emptyList(),
    val resumeChapterUrl: String? = null,
    val resumeChapterTitle: String? = null,
    val chapters: List<Chapter> = emptyList(),
    val progress: Float = 0f,
) {
    val hasUpdates: Boolean
        get() = pendingCount > 0
}

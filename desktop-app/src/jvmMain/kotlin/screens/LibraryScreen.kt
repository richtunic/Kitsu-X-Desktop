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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import downloads.DesktopDownloadManager
import extensions.ContentMode
import extensions.JvmExtensionManager
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private val LibraryRed = Color(0xFFE50914)
private val LibraryCard = Color(0xFF111111)

class LibraryScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val getLibraryAnime = remember { Injekt.get<GetLibraryAnime>() }
        val getLibraryManga = remember { Injekt.get<GetLibraryManga>() }

        val animeList by getLibraryAnime.subscribe().collectAsState(initial = emptyList())
        val mangaList by getLibraryManga.subscribe().collectAsState(initial = emptyList())
        val downloadItems by DesktopDownloadManager.items.collectAsState()
        val prefs = remember { JvmExtensionManager.loadPrefs() }
        val onlyDownloaded = prefs.onlyDownloaded
        val allowAnime = prefs.contentMode != ContentMode.MANGA
        val allowManga = prefs.contentMode != ContentMode.ANIME

        var selectedTab by remember { mutableStateOf(if (allowAnime) 0 else 1) }
        var filterCategory by remember { mutableStateOf("Todos") }

        val currentItems = remember(selectedTab, animeList, mangaList, downloadItems, onlyDownloaded) {
            if (selectedTab == 0 && allowAnime) {
                val base = animeList.distinctBy { it.anime.id }.map {
                    UIEntry(
                        id = it.anime.id,
                        title = it.anime.title,
                        thumbnailUrl = it.anime.thumbnailUrl,
                        genre = it.anime.genre?.firstOrNull(),
                        description = it.anime.description,
                        isAnime = true,
                        sourceId = it.anime.source,
                        entryUrl = it.anime.url,
                        pendingCount = it.unseenCount,
                        totalCount = it.totalCount,
                        completedCount = it.seenCount,
                        hasStarted = it.hasStarted,
                        contentType = "Anime",
                    )
                }
                base.filter { item ->
                    !onlyDownloaded || DesktopDownloadManager.hasDownloadedAnime(item.sourceId, item.title)
                }
            } else if (selectedTab == 1 && allowManga) {
                mangaList.distinctBy { it.manga.id }.map {
                    UIEntry(
                        id = it.manga.id,
                        title = it.manga.title,
                        thumbnailUrl = it.manga.thumbnailUrl,
                        genre = it.manga.genre?.firstOrNull(),
                        description = it.manga.description,
                        isAnime = false,
                        sourceId = it.manga.source,
                        entryUrl = it.manga.url,
                        pendingCount = it.unreadCount,
                        totalCount = it.totalChapters,
                        completedCount = it.readCount,
                        hasStarted = it.hasStarted,
                        contentType = "Manga",
                    )
                }.filter { item ->
                    !onlyDownloaded || DesktopDownloadManager.hasDownloadedMangaEntry(item.sourceId, item.title)
                }
            } else {
                emptyList()
            }
        }

        val filteredItems = remember(currentItems, filterCategory) {
            currentItems.filter { item ->
                when (filterCategory) {
                    "En curso" -> item.hasStarted && item.pendingCount > 0
                    "Completados" -> item.totalCount > 0 && item.pendingCount == 0L
                    "Pendientes" -> item.pendingCount > 0
                    else -> true
                }
            }
        }

        val categories = listOf("Todos", "En curso", "Completados", "Pendientes")

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF000000))
                .padding(24.dp)
        ) {
            // Header with tabs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(
                        text = "Biblioteca",
                        fontSize = 24.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            allowAnime && allowManga -> if (selectedTab == 0) "Anime" else "Manga"
                            allowAnime -> "Solo anime"
                            else -> "Solo manga"
                        },
                        fontSize = 13.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.Gray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Anime / Manga Tabs
                if (allowAnime && allowManga) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF111111))
                            .padding(4.dp)
                    ) {
                        TabButton("Anime", selectedTab == 0) { selectedTab = 0 }
                        TabButton("Manga", selectedTab == 1) { selectedTab = 1 }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Categories horizontal list
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                categories.forEach { category ->
                    val isSelected = filterCategory == category
                    LibraryFilterChip(category, isSelected) { filterCategory = category }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Grid Layout
            if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (onlyDownloaded) {
                            "No hay títulos descargados disponibles."
                        } else {
                            emptyLibraryMessage(filterCategory)
                        },
                        color = Color.Gray,
                        fontSize = 16.sp
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize().weight(1f)
                ) {
                    items(filteredItems, key = { "${it.contentType}_${it.id}" }) { item ->
                        LibraryCard(
                            title = item.title,
                            thumbnailUrl = item.thumbnailUrl,
                            genre = item.genre ?: if (item.isAnime) "Anime" else "Manga",
                            pendingCount = item.pendingCount,
                            contentType = item.contentType,
                            onClick = {
                                navigator.push(
                                    EntryDetailsScreen(
                                        entryId = item.id,
                                        title = item.title,
                                        thumbnailUrl = item.thumbnailUrl,
                                        description = item.description,
                                        isAnime = item.isAnime,
                                        sourceId = item.sourceId,
                                        sourceName = if (item.isAnime) "Anime" else "Manga",
                                        entryUrl = item.entryUrl,
                                    )
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun TabButton(text: String, isSelected: Boolean, onClick: () -> Unit) {
        Box(
            modifier = Modifier
                .height(36.dp)
                .widthIn(min = 92.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(if (isSelected) LibraryRed else Color.Transparent)
                .clickable { onClick() }
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                color = if (isSelected) Color.White else Color.Gray,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                lineHeight = 14.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    private fun LibraryFilterChip(text: String, selected: Boolean, onClick: () -> Unit) {
        Box(
            modifier = Modifier
                .height(34.dp)
                .widthIn(min = 86.dp, max = 132.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(if (selected) LibraryRed else LibraryCard)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = if (selected) Color.White else Color.Gray,
                fontSize = 12.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    private fun LibraryCard(
        title: String,
        thumbnailUrl: String?,
        genre: String,
        pendingCount: Long,
        contentType: String,
        onClick: () -> Unit,
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        val isHovered by interactionSource.collectIsHoveredAsState()

        val scale by animateFloatAsState(
            targetValue = if (isHovered) 1.05f else 1.0f,
            animationSpec = tween(durationMillis = 200)
        )

        Column(
            modifier = Modifier
                .width(160.dp)
                .scale(scale)
                .hoverable(interactionSource)
                .clickable { onClick() }
        ) {
            Box(
                modifier = Modifier
                    .aspectRatio(0.71f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(LibraryCard)
                    .border(
                        width = 1.dp,
                        color = if (isHovered) LibraryRed else Color.Transparent,
                        shape = RoundedCornerShape(12.dp)
                    )
            ) {
                if (!thumbnailUrl.isNullOrEmpty()) {
                    AsyncImage(
                        model = thumbnailUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Sin portada", color = Color.Gray, fontSize = 13.sp)
                    }
                }

                // Hover Gradient overlay
                if (isHovered) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))
                                )
                            )
                    )
                }
                LibraryBadge(
                    text = contentType,
                    modifier = Modifier.align(Alignment.TopStart).padding(7.dp),
                    background = Color.Black.copy(alpha = 0.72f),
                    foreground = Color.White,
                )
                if (pendingCount > 0) {
                    LibraryBadge(
                        text = pendingCount.toString(),
                        modifier = Modifier.align(Alignment.TopEnd).padding(7.dp),
                        background = LibraryRed,
                        foreground = Color.White,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = if (isHovered) Color(0xFFFF4D4D) else Color.White,
                lineHeight = 17.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.height(36.dp),
            )

            Text(
                text = genre,
                fontSize = 12.sp,
                color = Color.Gray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    private fun LibraryBadge(text: String, modifier: Modifier, background: Color, foreground: Color) {
        Box(
            modifier = modifier
                .height(22.dp)
                .widthIn(min = 30.dp, max = 72.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(background)
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = foreground,
                fontSize = 9.sp,
                lineHeight = 9.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    private fun emptyLibraryMessage(filterCategory: String): String {
        return when (filterCategory) {
            "En curso" -> "No hay títulos en curso."
            "Completados" -> "No hay títulos completados."
            "Pendientes" -> "No hay títulos pendientes."
            else -> "Tu biblioteca está vacía. Agrega títulos desde Explorar."
        }
    }
}

data class UIEntry(
    val id: Long,
    val title: String,
    val thumbnailUrl: String?,
    val genre: String?,
    val description: String?,
    val isAnime: Boolean,
    val sourceId: Long,
    val entryUrl: String,
    val pendingCount: Long,
    val totalCount: Long,
    val completedCount: Long,
    val hasStarted: Boolean,
    val contentType: String,
)

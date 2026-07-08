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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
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
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.FilterList
import extensions.BuiltInSources
import extensions.JvmExtensionLoader
import extensions.SourceEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SourceBrowseMode(val label: String) {
    Popular("Populares"),
    Latest("Recientes"),
    Search("Buscar"),
}

class SourceBrowseScreen(
    private val sourceId: Long,
    private val sourceName: String,
    private val isAnime: Boolean,
    private val baseUrl: String = ""
) : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val scope     = rememberCoroutineScope()

        var query    by remember { mutableStateOf("") }
        var browseMode by remember { mutableStateOf(SourceBrowseMode.Popular) }
        var results  by remember { mutableStateOf<List<SourceEntry>>(emptyList()) }
        var isLoading by remember { mutableStateOf(true) }
        var errorMsg by remember { mutableStateOf<String?>(null) }
        var searchJob by remember { mutableStateOf<Job?>(null) }

        // Find native source
        val nativeMangaSource = remember {
            if (!isAnime) JvmExtensionLoader.getAllMangaSources().find { it.id == sourceId } as? CatalogueSource
            else null
        }
        val nativeAnimeSource = remember {
            if (isAnime) JvmExtensionLoader.getAllAnimeSources().find { it.id == sourceId } as? AnimeCatalogueSource
            else null
        }

        val hasNativeSource = nativeMangaSource != null || nativeAnimeSource != null
        val supportsLatest = if (isAnime) {
            nativeAnimeSource?.supportsLatest == true
        } else {
            nativeMangaSource?.supportsLatest == true
        }

        // Fetch with debounce on mode/query change.
        LaunchedEffect(query, browseMode) {
            searchJob?.cancel()
            searchJob = scope.launch {
                if (browseMode == SourceBrowseMode.Search) delay(400)
                isLoading = true
                errorMsg  = null
                results   = withContext(Dispatchers.IO) {
                    try {
                        if (isAnime) {
                            if (nativeAnimeSource != null) {
                                val page = when (browseMode) {
                                    SourceBrowseMode.Popular -> nativeAnimeSource.getPopularAnime(1)
                                    SourceBrowseMode.Latest -> {
                                        if (nativeAnimeSource.supportsLatest) {
                                            nativeAnimeSource.getLatestUpdates(1)
                                        } else {
                                            nativeAnimeSource.getPopularAnime(1)
                                        }
                                    }
                                    SourceBrowseMode.Search -> nativeAnimeSource.getSearchAnime(1, query.trim(), AnimeFilterList())
                                }
                                page.animes.map { item ->
                                    SourceEntry(
                                        title = item.title,
                                        description = item.description ?: "",
                                        thumbnailUrl = item.thumbnail_url,
                                        genre = item.getGenres() ?: emptyList(),
                                        url = item.url,
                                        author = item.author ?: ""
                                    )
                                }
                            } else {
                                BuiltInSources.searchAnime(query)
                            }
                        } else {
                            if (nativeMangaSource != null) {
                                val page = when (browseMode) {
                                    SourceBrowseMode.Popular -> nativeMangaSource.getPopularManga(1)
                                    SourceBrowseMode.Latest -> {
                                        if (nativeMangaSource.supportsLatest) {
                                            nativeMangaSource.getLatestUpdates(1)
                                        } else {
                                            nativeMangaSource.getPopularManga(1)
                                        }
                                    }
                                    SourceBrowseMode.Search -> nativeMangaSource.getSearchManga(1, query.trim(), FilterList())
                                }
                                page.mangas.map { item ->
                                    SourceEntry(
                                        title = item.title,
                                        description = item.description ?: "",
                                        thumbnailUrl = item.thumbnail_url,
                                        genre = item.getGenres() ?: emptyList(),
                                        url = item.url,
                                        author = item.author ?: ""
                                    )
                                }
                            } else {
                                BuiltInSources.searchManga(query)
                            }
                        }
                    } catch (e: Throwable) {
                        e.printStackTrace()
                        errorMsg = "No se pudo cargar $sourceName: ${e.message ?: e::class.simpleName}"
                        emptyList()
                    }
                }
                isLoading = false
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(24.dp)
        ) {
            // Header
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { navigator.pop() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White)
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(sourceName, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(
                        if (hasNativeSource) "Extensión instalada · Datos en vivo"
                        else if (isAnime) "AniList · Datos en vivo"
                        else "MangaDex · Datos en vivo",
                        fontSize = 11.sp,
                        color = Color(0xFFFF4D4D)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            SourceModeSelector(
                selected = browseMode,
                supportsLatest = supportsLatest || !hasNativeSource,
                onSelect = { mode ->
                    browseMode = mode
                    if (mode != SourceBrowseMode.Search) query = ""
                },
            )

            Spacer(Modifier.height(12.dp))

            // Search bar
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    browseMode = SourceBrowseMode.Search
                },
                placeholder = { Text("Buscar ${if (isAnime) "anime" else "manga"}...", color = Color.Gray) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = Color.Gray) },
                singleLine  = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor      = Color(0xFFE50914),
                    unfocusedBorderColor    = Color(0xFF222222),
                    focusedContainerColor   = Color(0xFF111111),
                    unfocusedContainerColor = Color(0xFF111111),
                    focusedTextColor        = Color.White,
                    unfocusedTextColor      = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(56.dp)
            )

            Spacer(Modifier.height(16.dp))

            // Content area
            when {
                isLoading -> Box(Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color(0xFFE50914))
                        Spacer(Modifier.height(12.dp))
                        Text("Cargando desde $sourceName...", color = Color.Gray, fontSize = 13.sp)
                    }
                }
                errorMsg != null -> Box(Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No se pudo cargar contenido", color = Color(0xFFFF4D4D), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(errorMsg!!, color = Color.Gray, fontSize = 12.sp)
                    }
                }
                results.isEmpty() -> Box(Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                    Text("No se encontraron resultados.", color = Color.Gray, fontSize = 16.sp)
                }
                else -> {
                    val resultScope = if (browseMode == SourceBrowseMode.Search) "Búsqueda" else browseMode.label
                    Text("${results.size} resultados · $resultScope", color = Color.Gray, fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 8.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 155.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement   = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize().weight(1f)
                    ) {
                        items(results) { item ->
                            CatalogCard(item) {
                                navigator.push(
                                    EntryDetailsScreen(
                                        entryId      = item.url.hashCode().toLong(),
                                        title        = item.title,
                                        thumbnailUrl = item.thumbnailUrl,
                                        description  = item.description,
                                        isAnime      = isAnime,
                                        sourceId     = sourceId,
                                        sourceName   = sourceName,
                                        entryUrl     = item.url
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SourceModeSelector(
        selected: SourceBrowseMode,
        supportsLatest: Boolean,
        onSelect: (SourceBrowseMode) -> Unit,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SourceModeChip(
                label = SourceBrowseMode.Popular.label,
                selected = selected == SourceBrowseMode.Popular,
                enabled = true,
                onClick = { onSelect(SourceBrowseMode.Popular) },
            )
            SourceModeChip(
                label = SourceBrowseMode.Latest.label,
                selected = selected == SourceBrowseMode.Latest,
                enabled = supportsLatest,
                onClick = { onSelect(SourceBrowseMode.Latest) },
            )
        }
    }

    @Composable
    private fun SourceModeChip(
        label: String,
        selected: Boolean,
        enabled: Boolean,
        onClick: () -> Unit,
    ) {
        Box(
            modifier = Modifier
                .width(116.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(19.dp))
                .background(
                    when {
                        selected -> Color(0xFFE50914)
                        enabled -> Color(0xFF171717)
                        else -> Color(0xFF101010)
                    }
                )
                .border(
                    1.dp,
                    if (selected) Color(0xFFE50914) else Color(0xFF2A2A2A),
                    RoundedCornerShape(19.dp),
                )
                .clickable(enabled = enabled) { onClick() }
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = when {
                    selected -> Color.White
                    enabled -> Color(0xFFE7D6DC)
                    else -> Color(0xFF675C62)
                },
                fontSize = 12.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    @Composable
    private fun CatalogCard(item: SourceEntry, onClick: () -> Unit) {
        val interactionSource = remember { MutableInteractionSource() }
        val isHovered by interactionSource.collectIsHoveredAsState()
        val scale by animateFloatAsState(
            targetValue  = if (isHovered) 1.04f else 1f,
            animationSpec = tween(200)
        )

        Column(
            modifier = Modifier
                .scale(scale)
                .hoverable(interactionSource)
                .clickable { onClick() }
        ) {
            Box(
                modifier = Modifier
                    .aspectRatio(0.71f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF111111))
                    .border(
                        width = 1.5.dp,
                        color = if (isHovered) Color(0xFFE50914) else Color.Transparent,
                        shape = RoundedCornerShape(10.dp)
                    )
            ) {
                if (!item.thumbnailUrl.isNullOrEmpty()) {
                    AsyncImage(
                        model = item.thumbnailUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No Cover", color = Color.Gray, fontSize = 13.sp)
                    }
                }

                // Gradient overlay on hover
                if (isHovered) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))
                        )
                    )
                }

                // Author/score badge
                if (item.author.isNotBlank() && item.author != "Unknown") {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.7f))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(item.author, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            Text(
                text = item.title,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = if (isHovered) Color(0xFFFF4D4D) else Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (item.genre.isNotEmpty()) {
                Text(
                    text = item.genre.take(2).joinToString(", "),
                    fontSize = 11.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

package screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.NavigateBefore
import androidx.compose.material.icons.filled.NavigateNext
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import app.LocalDesktopWindowController
import downloads.DesktopDownloadManager
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.online.HttpSource
import extensions.JvmExtensionLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import okhttp3.Request
import tachiyomi.domain.history.manga.interactor.UpsertMangaHistory
import tachiyomi.domain.history.manga.model.MangaHistoryUpdate
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.chapter.model.ChapterUpdate
import tachiyomi.domain.items.chapter.repository.ChapterRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.util.Date

class ReaderScreen(
    private val chapterTitle: String,
    private val chapterUrl: String,
    private val sourceId: Long,
    private val entryTitle: String = "",
    private val chaptersList: List<Chapter> = emptyList(),
) : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val desktopWindowController = LocalDesktopWindowController.current
        val coroutineScope = rememberCoroutineScope()
        val chapterRepository = remember { Injekt.get<ChapterRepository>() }
        val upsertMangaHistory = remember { Injekt.get<UpsertMangaHistory>() }
        val listState = rememberLazyListState()

        var activeChapterUrl by remember { mutableStateOf(chapterUrl) }
        var activeChapterTitle by remember { mutableStateOf(chapterTitle) }
        val currentChapter = remember(activeChapterUrl, chaptersList) {
            chaptersList.firstOrNull { it.url == activeChapterUrl }
        }
        val currentChapterIndex = remember(activeChapterUrl, chaptersList) {
            chaptersList.indexOfFirst { it.url == activeChapterUrl }
        }
        val previousChapter = remember(chaptersList, currentChapterIndex) {
            currentChapterIndex.takeIf { it >= 0 }?.let { chaptersList.getOrNull(it + 1) }
        }
        val nextChapter = remember(chaptersList, currentChapterIndex) {
            currentChapterIndex.takeIf { it >= 0 }?.let { chaptersList.getOrNull(it - 1) }
        }

        var pages by remember { mutableStateOf<List<Page>>(emptyList()) }
        var isLoading by remember { mutableStateOf(true) }
        var errorMessage by remember { mutableStateOf<String?>(null) }
        var retryCount by remember { mutableStateOf(0) }
        var isOfflineChapter by remember { mutableStateOf(false) }
        var isFullscreen by remember { mutableStateOf(false) }
        val focusRequester = remember { FocusRequester() }

        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }
        LaunchedEffect(isFullscreen) {
            desktopWindowController?.setFullscreen(isFullscreen)
        }
        DisposableEffect(Unit) {
            onDispose {
                desktopWindowController?.setFullscreen(false)
            }
        }
        fun openChapter(chapter: Chapter?) {
            if (chapter == null) return
            activeChapterUrl = chapter.url
            activeChapterTitle = chapter.name
            coroutineScope.launch {
                listState.scrollToItem(0)
                focusRequester.requestFocus()
            }
        }

        // Find manga source
        val mangaSource = remember(sourceId) {
            JvmExtensionLoader.getAllMangaSources().find { it.id == sourceId }
        }

        // Fetch pages list and resolve image URLs in background
        LaunchedEffect(sourceId, activeChapterUrl, retryCount) {
            val downloadedChapter = DesktopDownloadManager.downloadedMangaChapter(sourceId, activeChapterUrl)
            val localPages = downloadedChapter?.let { DesktopDownloadManager.downloadedPages(it) }.orEmpty()
            if (localPages.isNotEmpty()) {
                pages = localPages.mapIndexed { index, file -> Page(index, imageUrl = file.toURI().toString()) }
                isOfflineChapter = true
                errorMessage = null
                isLoading = false
                return@LaunchedEffect
            }

            if (mangaSource == null) {
                errorMessage = "Source not found"
                isLoading = false
                return@LaunchedEffect
            }
            isLoading = true
            isOfflineChapter = false
            errorMessage = null
            val loadedPages = withContext(Dispatchers.IO) {
                try {
                    val sChapter = SChapter.create().also { it.url = activeChapterUrl }
                    val pageList = if (mangaSource is HttpSource && mangaSource.name.equals("Ikigai Mangas", ignoreCase = true)) {
                        loadIkigaiPagesFromHtml(mangaSource, activeChapterUrl).ifEmpty {
                            mangaSource.getPageList(sChapter)
                        }
                    } else {
                        mangaSource.getPageList(sChapter)
                    }
                    
                    // Pre-resolve imageUrl if it needs fetchImageUrl / getImageUrl call
                    pageList.map { page ->
                        if (page.imageUrl.isNullOrBlank() && mangaSource is HttpSource) {
                            try {
                                val imgUrl = mangaSource.getImageUrl(page)
                                page.imageUrl = imgUrl
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                        page
                    }
                } catch (e: Throwable) {
                    e.printStackTrace()
                    errorMessage = e.message ?: "Unknown error fetching pages"
                    emptyList()
                } finally {
                    isLoading = false
                }
            }
            pages = loadedPages
        }

        val visibleItemIndex by remember {
            derivedStateOf { listState.firstVisibleItemIndex }
        }
        val visiblePageIndex by remember {
            derivedStateOf { (visibleItemIndex - 1).coerceAtLeast(0) }
        }

        LaunchedEffect(pages.size, currentChapter?.id, currentChapter?.lastPageRead) {
            val chapter = currentChapter ?: return@LaunchedEffect
            if (pages.isEmpty() || chapter.read || chapter.lastPageRead <= 0L) return@LaunchedEffect
            val targetPage = chapter.lastPageRead.coerceIn(0L, (pages.size - 1).toLong()).toInt()
            listState.scrollToItem(targetPage + 1)
        }

        LaunchedEffect(currentChapter?.id, visiblePageIndex, pages.size) {
            val chapter = currentChapter ?: return@LaunchedEffect
            if (pages.isEmpty()) return@LaunchedEffect
            val page = visiblePageIndex.coerceIn(0, pages.lastIndex)
            val reachedEnd = page >= pages.lastIndex
            withContext(Dispatchers.IO) {
                upsertMangaHistory.await(
                    MangaHistoryUpdate(
                        chapterId = chapter.id,
                        readAt = Date(),
                        sessionReadDuration = 0L,
                    ),
                )
                chapterRepository.updateChapter(
                    ChapterUpdate(
                        id = chapter.id,
                        read = if (reachedEnd) true else null,
                        lastPageRead = if (reachedEnd) 0L else page.toLong(),
                    ),
                )
            }
        }

        val httpSource = mangaSource as? HttpSource

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.F -> {
                            isFullscreen = !isFullscreen
                            true
                        }
                        Key.Escape -> {
                            if (isFullscreen) {
                                isFullscreen = false
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
                }
        ) {
            if (isLoading) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = Color(0xFFFF4D4D))
                    Spacer(Modifier.height(16.dp))
                    Text("Loading chapter pages...", color = Color.Gray, fontSize = 14.sp)
                }
            } else if (errorMessage != null) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Error: $errorMessage", color = Color.Red, fontSize = 14.sp)
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { retryCount++ },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF4D4D))
                    ) {
                        Text("Retry", color = Color.White)
                    }
                }
            } else if (pages.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("No pages found in this chapter.", color = Color.Gray, fontSize = 14.sp)
                }
            } else {
                // Scrollable Pages
                LazyColumn(
                    state = listState,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Spacer(Modifier.height(if (isFullscreen) 58.dp else 70.dp))
                    }
                    items(pages.size) { index ->
                        val page = pages[index]
                        PageImage(
                            page = page,
                            httpSource = httpSource,
                            referer = httpSource?.baseUrl?.trimEnd('/')?.plus(activeChapterUrl),
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .wrapContentHeight()
                                .padding(vertical = 8.dp)
                        )
                    }
                    item { Spacer(Modifier.height(88.dp)) }
                }
            }

            // Top Header Overlay
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.85f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { navigator.pop() }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Reader",
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = activeChapterTitle,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                ReaderNavButton(
                    enabled = previousChapter != null,
                    label = "Anterior",
                    onClick = { openChapter(previousChapter) },
                ) {
                    Icon(Icons.Default.NavigateBefore, contentDescription = "Capítulo anterior", tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(6.dp))
                ReaderNavButton(
                    enabled = nextChapter != null,
                    label = "Siguiente",
                    onClick = { openChapter(nextChapter) },
                ) {
                    Icon(Icons.Default.NavigateNext, contentDescription = "Siguiente capítulo", tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(8.dp))
                if (mangaSource is HttpSource) {
                    IconButton(
                        onClick = {
                            DesktopDownloadManager.enqueueMangaChapter(
                                title = entryTitle.ifBlank { activeChapterTitle },
                                chapterTitle = activeChapterTitle,
                                chapterUrl = activeChapterUrl,
                                sourceId = sourceId,
                            )
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Descargar capítulo",
                            tint = Color.White
                        )
                    }
                }
                IconButton(onClick = { retryCount++ }) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh",
                        tint = Color.White
                    )
                }
                IconButton(onClick = { isFullscreen = !isFullscreen }) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        contentDescription = if (isFullscreen) "Salir de pantalla completa" else "Pantalla completa",
                        tint = Color.White
                    )
                }
            }

            // Bottom Progress Tracker Overlay
            if (pages.isNotEmpty() && !isLoading) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF111111).copy(alpha = 0.9f))
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (isOfflineChapter) {
                            "Offline · Página ${visiblePageIndex + 1} de ${pages.size}"
                        } else {
                            "Página ${visiblePageIndex + 1} de ${pages.size}"
                        },
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    @Composable
    private fun ReaderNavButton(
        enabled: Boolean,
        label: String,
        onClick: () -> Unit,
        icon: @Composable () -> Unit,
    ) {
        Row(
            modifier = Modifier
                .height(36.dp)
                .widthIn(min = 42.dp, max = 118.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (enabled) Color(0xFF1E1E1E) else Color(0xFF141414))
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            icon()
            Spacer(Modifier.width(4.dp))
            Text(
                label,
                color = if (enabled) Color.White else Color(0xFF666666),
                fontSize = 12.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }

    @Composable
    private fun PageImage(
        page: Page,
        httpSource: HttpSource?,
        referer: String?,
        modifier: Modifier = Modifier
    ) {
        var imageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
        var isLoading by remember { mutableStateOf(true) }
        var isError by remember { mutableStateOf(false) }

        LaunchedEffect(page.imageUrl) {
            val url = page.imageUrl
            if (url.isNullOrBlank()) {
                isError = true
                isLoading = false
                return@LaunchedEffect
            }
            isLoading = true
            isError = false
            withContext(Dispatchers.IO) {
                try {
                    val bytes = if (url.startsWith("file:")) {
                        File(java.net.URI(url)).readBytes()
                    } else {
                        val source = httpSource ?: error("HTTP Source required to display images")
                        val request = okhttp3.Request.Builder()
                            .url(url)
                            .headers(source.headers)
                            .apply { referer?.let { header("Referer", it) } }
                            .build()

                        source.client.newCall(request).execute().use { response ->
                            if (response.isSuccessful) response.body?.bytes() else null
                        }
                    }

                    if (bytes != null) {
                        val skiaImage = Image.makeFromEncoded(bytes)
                        imageBitmap = skiaImage.toComposeImageBitmap()
                    } else {
                        isError = true
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    isError = true
                } finally {
                    isLoading = false
                }
            }
        }

        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(400.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color(0xFFFF4D4D))
                }
            } else if (isError || imageBitmap == null) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(200.dp).background(Color(0xFF111111)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Failed to load page image", color = Color.Gray, fontSize = 13.sp)
                }
            } else {
                androidx.compose.foundation.Image(
                    bitmap = imageBitmap!!,
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth()
                )
            }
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
            val imageRegex = Regex(
                "https://image\\d+\\.ikigaimangas\\.cloud/series/[^\"'<>\\\\\\s]+/$chapterId/[^\"'<>\\\\\\s]+?\\.(?:webp|jpg|jpeg|png)",
                RegexOption.IGNORE_CASE,
            )
            imageRegex.findAll(html)
                .map { it.value }
                .distinct()
                .mapIndexed { index, imageUrl -> Page(index, imageUrl = imageUrl) }
                .toList()
        }
    }
}

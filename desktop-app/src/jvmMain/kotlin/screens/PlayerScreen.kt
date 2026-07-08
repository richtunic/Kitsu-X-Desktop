package screens

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import extensions.JvmExtensionLoader
import extensions.JvmExtensionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.history.anime.interactor.UpsertAnimeHistory
import tachiyomi.domain.history.anime.model.AnimeHistoryUpdate
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.player.component.CallbackMediaPlayerComponent
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent
import java.io.File
import java.util.Date

private val KitsuRed = Color(0xFFE50914)
private val KitsuRedBright = Color(0xFFFF2A36)

// ─────────────────────────────────────────────────────────────────────────────
// PlayerScreen — Aniyomi-style embedded player using VLC (CallbackMediaPlayer)
// ─────────────────────────────────────────────────────────────────────────────

class PlayerScreen(
    private val animeTitle: String,
    private val episodeUrl: String,
    private val sourceId: Long,
    private val episodesList: List<Episode> = emptyList(),
    private val resumeSecond: Long = 0L,
) : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val desktopWindowController = LocalDesktopWindowController.current
        val coroutineScope = rememberCoroutineScope()
        val snackbarHostState = remember { SnackbarHostState() }
        val episodeRepository = remember { Injekt.get<EpisodeRepository>() }
        val upsertAnimeHistory = remember { Injekt.get<UpsertAnimeHistory>() }

        // Track active episode URL
        var activeEpisodeUrl by remember { mutableStateOf(episodeUrl) }
        val currentEpisode = remember(activeEpisodeUrl, episodesList) {
            episodesList.find { it.url == activeEpisodeUrl }
        }
        val episodeTitle = currentEpisode?.name ?: "Episodio"

        var videos by remember { mutableStateOf<List<Video>>(emptyList()) }
        var isLoading by remember { mutableStateOf(true) }
        var errorMessage by remember { mutableStateOf<String?>(null) }
        var retryCount by remember { mutableStateOf(0) }
        var resolvedSourceName by remember { mutableStateOf<String?>(null) }
        var resolvedSourceId by remember { mutableStateOf(sourceId) }
        var resolvedSourcePkg by remember { mutableStateOf<String?>(null) }
        var preferredPlayerName by remember { mutableStateOf("") }
        val openingSkipSeconds = remember { JvmExtensionManager.loadPrefs().openingSkipSeconds.coerceIn(5, 300) }

        // Fetch video list from extension
        LaunchedEffect(sourceId, activeEpisodeUrl, retryCount) {
            DesktopDownloadManager.downloadedAnimeEpisode(sourceId, activeEpisodeUrl)
                ?.folderPath
                ?.let(::File)
                ?.takeIf { it.exists() && it.isFile }
                ?.let { file ->
                    isLoading = false
                    errorMessage = null
                    resolvedSourceName = "Offline"
                    resolvedSourceId = sourceId
                    resolvedSourcePkg = null
                    preferredPlayerName = ""
                    videos = listOf(Video(videoUrl = file.toURI().toString(), videoTitle = "Descargado", preferred = true))
                    return@LaunchedEffect
                }

            isLoading = true
            errorMessage = null
            videos = emptyList()
            resolvedSourceName = null
            resolvedSourcePkg = null
            preferredPlayerName = ""

            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val sEpisode = SEpisode.create().also { it.url = activeEpisodeUrl }
                    val sources = JvmExtensionLoader.getAllAnimeSources()
                    val exactSource = sources.find { it.id == sourceId }
                    val exactResult = exactSource?.let { source ->
                        runCatching { source.getVideoList(sEpisode) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let {
                            Triple(source.name, source.id, it)
                        }
                    }

                    exactResult ?: run {
                        sources.firstNotNullOfOrNull { source ->
                            if (source.id == exactSource?.id) return@firstNotNullOfOrNull null
                            val candidateVideos = runCatching { source.getVideoList(sEpisode) }.getOrNull()
                            if (candidateVideos.isNullOrEmpty()) null else Triple(source.name, source.id, candidateVideos)
                        } ?: throw IllegalStateException(
                            if (exactSource != null) {
                                "No se encontraron servidores compatibles para ${exactSource.name}"
                            } else {
                                "Fuente de anime no encontrada"
                            }
                        )
                    }
                }
            }

            result
                .onSuccess { (sourceName, actualSourceId, resolvedVideos) ->
                    resolvedSourceName = sourceName
                    resolvedSourceId = actualSourceId
                    resolvedSourcePkg = JvmExtensionLoader.getAnimeSourcePackage(actualSourceId)
                    preferredPlayerName = JvmExtensionManager.getPreferredPlayer(resolvedSourcePkg, actualSourceId)
                    videos = resolvedVideos
                    if (resolvedVideos.isEmpty()) errorMessage = "No se encontraron servidores disponibles"
                }
                .onFailure { e ->
                    e.printStackTrace()
                    errorMessage = e.message ?: "Error desconocido al resolver servidores"
                }
            isLoading = false
        }

        var selectedVideoIndex by remember { mutableStateOf(-1) }
        var serverMenuExpanded by remember { mutableStateOf(false) }
        LaunchedEffect(videos, preferredPlayerName) {
            if (videos.isNotEmpty()) {
                val savedPreferred = preferredPlayerName.takeIf { it.isNotBlank() }?.let { saved ->
                    videos.indexOfFirst { videoMatchesPreference(it, saved) }
                } ?: -1
                val extensionPreferred = videos.indexOfFirst { it.preferred }
                selectedVideoIndex = when {
                    savedPreferred >= 0 -> savedPreferred
                    extensionPreferred >= 0 -> extensionPreferred
                    else -> 0
                }
            } else {
                selectedVideoIndex = -1
                serverMenuExpanded = false
            }
        }

        val currentVideo = remember(videos, selectedVideoIndex) {
            if (selectedVideoIndex in videos.indices) videos[selectedVideoIndex] else null
        }
        val downloadItems by DesktopDownloadManager.items.collectAsState()
        val downloadedEpisode = remember(resolvedSourceId, activeEpisodeUrl, downloadItems) {
            DesktopDownloadManager.downloadedAnimeEpisode(resolvedSourceId, activeEpisodeUrl)
        }
        val directDownloadAvailable = currentVideo?.videoUrl?.let { DesktopDownloadManager.isDirectVideoUrl(it) } == true

        // ── VLC setup ─────────────────────────────────────────────────────────
        val isVlcAvailable = remember {
            try { NativeDiscovery().discover() } catch (_: Throwable) { false }
        }

        val mediaPlayerComponent = remember(isVlcAvailable) {
            if (isVlcAvailable) {
                try { CallbackMediaPlayerComponent() } catch (_: Throwable) { null }
            } else null
        }

        DisposableEffect(mediaPlayerComponent) {
            onDispose {
                val comp = mediaPlayerComponent ?: return@onDispose
                // Must release on a separate thread; clearing equalizer first
                // prevents the libvlccore crash in AudioApi.release()
                Thread({
                    try {
                        val mp = comp.mediaPlayer()
                        mp.controls().stop()
                        // Clear equalizer to avoid libvlccore tfind crash
                        try { mp.audio().setEqualizer(null) } catch (_: Throwable) {}
                        Thread.sleep(100)
                    } catch (_: Throwable) {}
                    try { comp.release() } catch (_: Throwable) {}
                }, "vlcj-release").also { it.isDaemon = true }.start()
            }
        }

        // ── Playback state ────────────────────────────────────────────────────
        var isPlaying by remember { mutableStateOf(false) }
        var currentTimeMs by remember { mutableStateOf(0L) }
        var totalDurationMs by remember { mutableStateOf(0L) }
        var isDraggingSlider by remember { mutableStateOf(false) }
        var dragPositionMs by remember { mutableStateOf(0L) }
        var volume by remember { mutableStateOf(100) }
        var rate by remember { mutableStateOf(1.0f) }
        var isFullscreen by remember { mutableStateOf(false) }
        var controlsVisible by remember { mutableStateOf(true) }
        var didSeekToResume by remember(activeEpisodeUrl) { mutableStateOf(false) }
        var lastSavedPositionMs by remember(activeEpisodeUrl) { mutableStateOf(-1L) }

        fun wakeControls() {
            controlsVisible = true
        }

        LaunchedEffect(isFullscreen) {
            desktopWindowController?.setFullscreen(isFullscreen)
            wakeControls()
        }
        LaunchedEffect(isPlaying, controlsVisible, isDraggingSlider, serverMenuExpanded, currentVideo, isLoading) {
            if (!isPlaying || !controlsVisible || isDraggingSlider || serverMenuExpanded || currentVideo == null || isLoading) return@LaunchedEffect
            delay(3_000L)
            if (isPlaying && !isDraggingSlider && !serverMenuExpanded) {
                controlsVisible = false
            }
        }
        LaunchedEffect(isPlaying, isDraggingSlider, serverMenuExpanded) {
            if (!isPlaying || isDraggingSlider || serverMenuExpanded) {
                wakeControls()
            }
        }
        DisposableEffect(Unit) {
            onDispose {
                desktopWindowController?.setFullscreen(false)
            }
        }

        // Polling loop for playback position
        LaunchedEffect(mediaPlayerComponent) {
            if (mediaPlayerComponent != null) {
                while (true) {
                    try {
                        val mp = mediaPlayerComponent.mediaPlayer()
                        val status = mp.status()
                        if (!isDraggingSlider) currentTimeMs = status.time()
                        totalDurationMs = status.length()
                        isPlaying = status.isPlaying()
                        val currentPositionMs = status.time().coerceAtLeast(0)
                        val durationMs = status.length().coerceAtLeast(0)
                        val episodeId = currentEpisode?.id ?: -1L
                        if (episodeId > 0 && currentPositionMs > 0) {
                            val shouldSave = kotlin.math.abs(currentPositionMs - lastSavedPositionMs) >= 5_000
                            val isAlmostDone = durationMs - currentPositionMs <= 45_000 && durationMs > 60_000
                            if (shouldSave || isAlmostDone) {
                                lastSavedPositionMs = currentPositionMs
                                coroutineScope.launch(Dispatchers.IO) {
                                    episodeRepository.updateEpisode(
                                        EpisodeUpdate(
                                            id = episodeId,
                                            lastSecondSeen = currentPositionMs,
                                            totalSeconds = durationMs.takeIf { it > 0 },
                                            seen = if (isAlmostDone) true else null,
                                        ),
                                    )
                                    upsertAnimeHistory.await(AnimeHistoryUpdate(episodeId, Date()))
                                }
                            }
                        }
                    } catch (_: Exception) {}
                    delay(250)
                }
            }
        }

        // Play new video whenever selection changes
        LaunchedEffect(currentVideo, mediaPlayerComponent, downloadedEpisode) {
            val mp = mediaPlayerComponent?.mediaPlayer() ?: return@LaunchedEffect
            val video = currentVideo ?: return@LaunchedEffect
            try {
                isPlaying = false
                currentTimeMs = 0L
                totalDurationMs = 0L
                val opts = mutableListOf<String>()
                val localFile = downloadedEpisode?.folderPath?.let(::File)?.takeIf { it.exists() && it.isFile }
                val playbackUrl = localFile?.toURI()?.toString() ?: video.videoUrl
                if (localFile == null) {
                    video.headers?.let { h ->
                        h.names().forEach { name ->
                            val v = h.get(name)
                            if (name.equals("user-agent", ignoreCase = true)) opts += ":http-user-agent=$v"
                            if (name.equals("referer", ignoreCase = true)) opts += ":http-referrer=$v"
                        }
                    }
                }
                mp.media().play(playbackUrl, *opts.toTypedArray())
                isPlaying = true
                mp.audio().setVolume(volume)
                mp.controls().setRate(rate)
                val resumePositionMs = currentEpisode?.lastSecondSeen?.takeIf { it > 0 }
                    ?: resumeSecond.takeIf { activeEpisodeUrl == episodeUrl && it > 0 }
                    ?: 0L
                if (!didSeekToResume && resumePositionMs > 0) {
                    delay(350)
                    mp.controls().setTime(resumePositionMs)
                    currentTimeMs = resumePositionMs
                    didSeekToResume = true
                }
            } catch (e: Exception) {
                e.printStackTrace()
                coroutineScope.launch { snackbarHostState.showSnackbar("Error VLC: ${e.localizedMessage}") }
            }
        }

        // Episode navigation
        val nextEpisode = remember(episodesList, currentEpisode) {
            currentEpisode?.let { cur ->
                episodesList.filter { it.episodeNumber > cur.episodeNumber }.minByOrNull { it.episodeNumber }
            }
        }
        val prevEpisode = remember(episodesList, currentEpisode) {
            currentEpisode?.let { cur ->
                episodesList.filter { it.episodeNumber < cur.episodeNumber }.maxByOrNull { it.episodeNumber }
            }
        }

        fun togglePlayPause() {
            val mp = mediaPlayerComponent?.mediaPlayer() ?: return
            if (mp.status().isPlaying()) {
                mp.controls().pause()
                isPlaying = false
            } else {
                mp.controls().play()
                isPlaying = true
            }
        }

        fun seekBy(milliseconds: Long) {
            mediaPlayerComponent?.mediaPlayer()?.controls()?.skipTime(milliseconds)
        }

        fun setPlayerVolume(newVolume: Int) {
            volume = newVolume.coerceIn(0, 150)
            mediaPlayerComponent?.mediaPlayer()?.audio()?.setVolume(volume)
        }

        fun skipOpening() {
            seekBy(openingSkipSeconds * 1_000L)
        }

        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }
        fun closeServerMenu() {
            serverMenuExpanded = false
            focusRequester.requestFocus()
        }

        fun savePreferredPlayer(video: Video) {
            val idx = videos.indexOf(video).takeIf { it >= 0 } ?: selectedVideoIndex
            val label = serverLabel(video, idx)
            JvmExtensionManager.savePreferredPlayer(resolvedSourcePkg, resolvedSourceId, label)
            preferredPlayerName = label
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Servidor predeterminado: $label")
            }
            closeServerMenu()
        }

        DisposableEffect(mediaPlayerComponent, volume, isFullscreen, serverMenuExpanded) {
            val dispatcher = java.awt.KeyEventDispatcher { event ->
                if (event.id == KeyEvent.KEY_PRESSED || event.id == KeyEvent.KEY_RELEASED) {
                    wakeControls()
                }
                if (event.keyCode == KeyEvent.VK_SPACE) {
                    if (event.id == KeyEvent.KEY_RELEASED) {
                        togglePlayPause()
                        return@KeyEventDispatcher true
                    }
                    return@KeyEventDispatcher event.id == KeyEvent.KEY_PRESSED
                }
                if (event.id != KeyEvent.KEY_PRESSED) return@KeyEventDispatcher false
                when (event.keyCode) {
                    KeyEvent.VK_LEFT -> {
                        seekBy(-10_000)
                        true
                    }
                    KeyEvent.VK_RIGHT -> {
                        seekBy(10_000)
                        true
                    }
                    KeyEvent.VK_UP -> {
                        setPlayerVolume(volume + 10)
                        true
                    }
                    KeyEvent.VK_DOWN -> {
                        setPlayerVolume(volume - 10)
                        true
                    }
                    KeyEvent.VK_M -> {
                        setPlayerVolume(if (volume > 0) 0 else 100)
                        true
                    }
                    KeyEvent.VK_F -> {
                        isFullscreen = !isFullscreen
                        true
                    }
                    KeyEvent.VK_ESCAPE -> {
                        when {
                            serverMenuExpanded -> {
                                closeServerMenu()
                                true
                            }
                            isFullscreen -> {
                                isFullscreen = false
                                true
                            }
                            else -> false
                        }
                    }
                    else -> false
                }
            }
            val focusManager = KeyboardFocusManager.getCurrentKeyboardFocusManager()
            focusManager.addKeyEventDispatcher(dispatcher)
            val awtListener = java.awt.event.AWTEventListener { event ->
                when (event.id) {
                    java.awt.event.MouseEvent.MOUSE_MOVED,
                    java.awt.event.MouseEvent.MOUSE_DRAGGED,
                    java.awt.event.MouseEvent.MOUSE_PRESSED,
                    java.awt.event.MouseEvent.MOUSE_RELEASED,
                    -> wakeControls()
                }
            }
            java.awt.Toolkit.getDefaultToolkit().addAWTEventListener(
                awtListener,
                java.awt.AWTEvent.MOUSE_EVENT_MASK or java.awt.AWTEvent.MOUSE_MOTION_EVENT_MASK,
            )
            onDispose {
                focusManager.removeKeyEventDispatcher(dispatcher)
                java.awt.Toolkit.getDefaultToolkit().removeAWTEventListener(awtListener)
            }
        }

        // ─────────────────────────────────────────────────────────────────────
        // Layout
        // ─────────────────────────────────────────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown || event.type == KeyEventType.KeyUp) {
                        wakeControls()
                    }
                    if (event.key == Key.Spacebar) {
                        if (event.type == KeyEventType.KeyUp) {
                            togglePlayPause()
                            return@onPreviewKeyEvent true
                        }
                        return@onPreviewKeyEvent event.type == KeyEventType.KeyDown
                    }
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> {
                            seekBy(-10_000)
                            true
                        }
                        Key.DirectionRight -> {
                            seekBy(10_000)
                            true
                        }
                        Key.DirectionUp -> {
                            setPlayerVolume(volume + 10)
                            true
                        }
                        Key.DirectionDown -> {
                            setPlayerVolume(volume - 10)
                            true
                        }
                        Key.M -> {
                            setPlayerVolume(if (volume > 0) 0 else 100)
                            true
                        }
                        Key.F -> {
                            isFullscreen = !isFullscreen
                            true
                        }
                        Key.Escape -> {
                            if (serverMenuExpanded) {
                                closeServerMenu()
                                true
                            } else if (isFullscreen) {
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
            Column(modifier = Modifier.fillMaxSize()) {

                // Top bar
                if (!isFullscreen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0A0A0A))
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { navigator.pop() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Volver",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(animeTitle, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(
                                listOfNotNull(episodeTitle, resolvedSourceName).joinToString(" · "),
                                color = KitsuRed,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // ── Video Viewport ────────────────────────────────────────────
                Box(
                    modifier = Modifier
                        .weight(1.3f)
                        .fillMaxWidth()
                        .background(Color.Black)
                        .clickable {
                            if (isFullscreen && !controlsVisible) {
                                wakeControls()
                            } else {
                                wakeControls()
                                isFullscreen = !isFullscreen
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isLoading -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = KitsuRed, modifier = Modifier.size(36.dp))
                                Spacer(Modifier.height(12.dp))
                                Text("Resolviendo servidores...", color = Color.Gray, fontSize = 13.sp)
                            }
                        }
                        errorMessage != null -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(32.dp)
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = Color.Red, modifier = Modifier.size(40.dp))
                                Spacer(Modifier.height(12.dp))
                                Text("Error al cargar stream", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(6.dp))
                                Text(errorMessage ?: "", color = Color(0xFFCCCCCC), fontSize = 12.sp, textAlign = TextAlign.Center)
                                Spacer(Modifier.height(20.dp))
                                Button(
                                    onClick = { retryCount++ },
                                    colors = ButtonDefaults.buttonColors(containerColor = KitsuRed)
                                ) { Text("Reintentar") }
                            }
                        }
                        !isVlcAvailable -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF111111))
                                    .padding(40.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = KitsuRed, modifier = Modifier.size(52.dp))
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    "Motor de video no disponible",
                                    color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Esta compilación no incluye el motor interno de reproducción.\nInstala el paquete completo de Kitsu X Desktop o vuelve a intentarlo si el motor acaba de cargarse.",
                                    color = Color.Gray, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 20.sp
                                )
                                Spacer(Modifier.height(24.dp))
                                Button(
                                    onClick = { retryCount++ },
                                    colors = ButtonDefaults.buttonColors(containerColor = KitsuRed),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        "Reintentar",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                        mediaPlayerComponent != null -> {
                            SwingPanel(
                                factory = { mediaPlayerComponent },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        else -> {
                            CircularProgressIndicator(color = KitsuRed, modifier = Modifier.size(36.dp))
                        }
                    }
                }

                // ── Progress + Controls ───────────────────────────────────────
                AnimatedVisibility(
                    visible = controlsVisible && currentVideo != null && !isLoading && isVlcAvailable,
                    enter = fadeIn(animationSpec = tween(durationMillis = 180)) +
                        slideInVertically(animationSpec = tween(durationMillis = 180)) { it / 2 },
                    exit = fadeOut(animationSpec = tween(durationMillis = 220)) +
                        slideOutVertically(animationSpec = tween(durationMillis = 220)) { it / 2 },
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().background(Color(0xFF0F0F0F))
                    ) {
                        // Timeline slider
                        Slider(
                            value = (if (isDraggingSlider) dragPositionMs else currentTimeMs).toFloat(),
                            onValueChange = { isDraggingSlider = true; dragPositionMs = it.toLong() },
                            onValueChangeFinished = {
                                isDraggingSlider = false
                                mediaPlayerComponent?.mediaPlayer()?.controls()?.setTime(dragPositionMs)
                            },
                            valueRange = 0f..totalDurationMs.toFloat().coerceAtLeast(1f),
                            colors = SliderDefaults.colors(
                                activeTrackColor = KitsuRed,
                                inactiveTrackColor = Color(0xFF333333),
                                thumbColor = KitsuRed
                            ),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 0.dp).height(20.dp)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                                .padding(bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Left: skip back / play-pause / skip forward / volume / time
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                // Skip prev episode
                                if (prevEpisode != null) {
                                    PlayerIconButton(onClick = { activeEpisodeUrl = prevEpisode.url }) {
                                        Icon(Icons.Default.SkipPrevious, contentDescription = "Episodio anterior", tint = Color.White, modifier = Modifier.size(22.dp))
                                    }
                                }
                                // Skip back 10s
                                PlayerIconButton(onClick = { seekBy(-10_000) }) {
                                    SkipBackIcon()
                                }
                                // Play / Pause
                                PlayerIconButton(onClick = { togglePlayPause() }) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                // Skip forward 10s
                                PlayerIconButton(onClick = { seekBy(10_000) }) {
                                    SkipForwardIcon()
                                }
                                // Skip next episode
                                if (nextEpisode != null) {
                                    PlayerIconButton(onClick = { activeEpisodeUrl = nextEpisode.url }) {
                                        Icon(Icons.Default.SkipNext, contentDescription = "Siguiente episodio", tint = Color.White, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Spacer(Modifier.width(6.dp))
                                // Volume icon + slider
                                Icon(
                                    imageVector = if (volume == 0) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                    contentDescription = "Volumen",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp).clickable {
                                        setPlayerVolume(if (volume > 0) 0 else 100)
                                    }
                                )
                                Slider(
                                    value = volume.toFloat(),
                                    onValueChange = { setPlayerVolume(it.toInt()) },
                                    valueRange = 0f..150f,
                                    colors = SliderDefaults.colors(
                                        activeTrackColor = Color.White,
                                        inactiveTrackColor = Color(0xFF444444),
                                        thumbColor = Color.White
                                    ),
                                    modifier = Modifier.width(72.dp).height(24.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "${formatTime(currentTimeMs)} / ${formatTime(totalDurationMs)}",
                                    color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium
                                )
                            }

                            // Right: speed / fullscreen
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Plus85Button(openingSkipSeconds) {
                                    skipOpening()
                                    focusRequester.requestFocus()
                                }
                                if (directDownloadAvailable) {
                                    PlayerIconButton(onClick = {
                                        val video = currentVideo ?: return@PlayerIconButton
                                        DesktopDownloadManager.enqueueAnimeEpisode(
                                            title = animeTitle,
                                            episodeTitle = episodeTitle,
                                            episodeUrl = activeEpisodeUrl,
                                            sourceId = resolvedSourceId,
                                            videoUrl = video.videoUrl,
                                            videoTitle = serverLabel(video, selectedVideoIndex),
                                            headers = video.headersMap(),
                                        )
                                        coroutineScope.launch { snackbarHostState.showSnackbar("Episodio agregado a descargas") }
                                        focusRequester.requestFocus()
                                    }) {
                                        Icon(Icons.Default.Download, contentDescription = "Descargar episodio", tint = Color.White, modifier = Modifier.size(21.dp))
                                    }
                                }
                                Box {
                                    PlayerIconButton(onClick = { serverMenuExpanded = true }) {
                                        Icon(
                                            imageVector = Icons.Default.Settings,
                                            contentDescription = "Servidores",
                                            tint = Color.White,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                    ServerDropdownMenu(
                                        expanded = serverMenuExpanded,
                                        videos = videos,
                                        selectedVideoIndex = selectedVideoIndex,
                                        onDismiss = { closeServerMenu() },
                                        onSelect = { idx ->
                                            selectedVideoIndex = idx
                                            closeServerMenu()
                                        },
                                        preferredPlayerName = preferredPlayerName,
                                        onSetDefault = { video -> savePreferredPlayer(video) }
                                    )
                                }
                                // Speed
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF2A2A2A))
                                        .clickable {
                                            rate = when (rate) {
                                                0.5f -> 0.75f; 0.75f -> 1.0f; 1.0f -> 1.25f
                                                1.25f -> 1.5f; 1.5f -> 2.0f; else -> 0.5f
                                            }
                                            mediaPlayerComponent?.mediaPlayer()?.controls()?.setRate(rate)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        "${if (rate == rate.toLong().toFloat()) "${rate.toLong()}x" else "${rate}x"}",
                                        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold
                                    )
                                }
                                // Fullscreen
                                PlayerIconButton(onClick = { isFullscreen = !isFullscreen }) {
                                    Icon(
                                        imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                        contentDescription = "Pantalla completa",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // ── Metadata + Playlist ───────────────────────────────────────
                if (!isFullscreen) {
                    Row(
                        modifier = Modifier
                            .weight(0.7f)
                            .fillMaxWidth()
                            .background(Color(0xFF080808))
                            .padding(20.dp)
                            .verticalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        // Left column: title + playback metadata
                        Column(modifier = Modifier.weight(1.3f)) {
                            Text(animeTitle, color = KitsuRed, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                            Spacer(Modifier.height(2.dp))
                            Text(episodeTitle, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Badge(containerColor = Color(0xFF1E1E1E)) {
                                    Text("HD", color = KitsuRed, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 4.dp))
                                }
                                Text("Subtitulado • Español", color = Color(0xFF999999), fontSize = 11.sp)
                            }
                            if (currentVideo != null) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Servidor: ${serverLabel(currentVideo, selectedVideoIndex)}",
                                    color = Color(0xFF777777),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Right column: next episode card
                        if (nextEpisode != null) {
                            Column(modifier = Modifier.weight(0.8f).widthIn(max = 280.dp)) {
                                Text(
                                    "SIGUIENTE EPISODIO",
                                    color = Color(0xFF666666), fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold, letterSpacing = 1.sp
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF121212))
                                        .border(1.dp, Color(0xFF222222), RoundedCornerShape(8.dp))
                                        .clickable { activeEpisodeUrl = nextEpisode.url }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 80.dp, height = 50.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(0xFF1A1A1A)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = KitsuRed, modifier = Modifier.size(24.dp))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(nextEpisode.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Spacer(Modifier.height(2.dp))
                                        Text("Ep. ${nextEpisode.episodeNumber}", color = Color(0xFF666666), fontSize = 10.sp)
                                    }
                                    Icon(Icons.Default.NavigateNext, contentDescription = null, tint = Color(0xFF444444), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Fullscreen overlay controls
            if (false && isFullscreen && currentVideo != null && !isLoading && isVlcAvailable) {
                var showControls by remember { mutableStateOf(true) }

                // Auto-hide controls
                LaunchedEffect(isPlaying) {
                    if (isPlaying) {
                        delay(3000)
                        showControls = false
                    } else {
                        showControls = true
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize().clickable { showControls = !showControls },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    // Fullscreen control bar
                    AnimatedVisibility(visible = showControls, enter = fadeIn(), exit = fadeOut()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    androidx.compose.ui.graphics.Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f))
                                    )
                                )
                                .padding(16.dp)
                        ) {
                            // Title
                            Text(
                                "$animeTitle · $episodeTitle",
                                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(8.dp))
                            // Seek bar
                            Slider(
                                value = (if (isDraggingSlider) dragPositionMs else currentTimeMs).toFloat(),
                                onValueChange = { isDraggingSlider = true; dragPositionMs = it.toLong() },
                                onValueChangeFinished = {
                                    isDraggingSlider = false
                                    mediaPlayerComponent?.mediaPlayer()?.controls()?.setTime(dragPositionMs)
                                },
                                valueRange = 0f..totalDurationMs.toFloat().coerceAtLeast(1f),
                                colors = SliderDefaults.colors(activeTrackColor = KitsuRed, inactiveTrackColor = Color(0xFF555555), thumbColor = KitsuRed),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    PlayerIconButton(onClick = { seekBy(-10_000) }) {
                                        Icon(Icons.Default.Replay10, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                                    }
                                    PlayerIconButton(onClick = { togglePlayPause() }) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    PlayerIconButton(onClick = { seekBy(10_000) }) {
                                        Icon(Icons.Default.Forward10, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text("${formatTime(currentTimeMs)} / ${formatTime(totalDurationMs)}", color = Color.White, fontSize = 12.sp)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Plus85Button(openingSkipSeconds) {
                                        skipOpening()
                                        focusRequester.requestFocus()
                                    }
                                    if (directDownloadAvailable) {
                                        PlayerIconButton(onClick = {
                                            val video = currentVideo ?: return@PlayerIconButton
                                            DesktopDownloadManager.enqueueAnimeEpisode(
                                                title = animeTitle,
                                                episodeTitle = episodeTitle,
                                                episodeUrl = activeEpisodeUrl,
                                                sourceId = resolvedSourceId,
                                                videoUrl = video.videoUrl,
                                                videoTitle = serverLabel(video, selectedVideoIndex),
                                                headers = video.headersMap(),
                                            )
                                            coroutineScope.launch { snackbarHostState.showSnackbar("Episodio agregado a descargas") }
                                            focusRequester.requestFocus()
                                        }) {
                                            Icon(Icons.Default.Download, contentDescription = "Descargar episodio", tint = Color.White, modifier = Modifier.size(23.dp))
                                        }
                                    }
                                    Box {
                                        PlayerIconButton(onClick = { serverMenuExpanded = true }) {
                                            Icon(Icons.Default.Settings, contentDescription = "Servidores", tint = Color.White, modifier = Modifier.size(23.dp))
                                        }
                                        ServerDropdownMenu(
                                            expanded = serverMenuExpanded,
                                            videos = videos,
                                            selectedVideoIndex = selectedVideoIndex,
                                            onDismiss = { closeServerMenu() },
                                            onSelect = { idx ->
                                                selectedVideoIndex = idx
                                                closeServerMenu()
                                            },
                                            preferredPlayerName = preferredPlayerName,
                                            onSetDefault = { video -> savePreferredPlayer(video) }
                                        )
                                    }
                                    PlayerIconButton(onClick = { isFullscreen = false }) {
                                        Icon(Icons.Default.FullscreenExit, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
            )
        }
    }

    // ── Reusable composables ──────────────────────────────────────────────────

    @Composable
    private fun Plus85Button(seconds: Int, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .widthIn(min = 58.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
            .background(KitsuRed)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "+${seconds} s",
            color = Color.White,
            fontSize = 11.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    private fun ServerDropdownMenu(
        expanded: Boolean,
        videos: List<Video>,
        selectedVideoIndex: Int,
        onDismiss: () -> Unit,
        onSelect: (Int) -> Unit,
        preferredPlayerName: String,
        onSetDefault: (Video) -> Unit
    ) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss,
            modifier = Modifier
                .widthIn(min = 220.dp, max = 320.dp)
                .background(Color(0xFF161616))
        ) {
            if (videos.isEmpty()) {
                DropdownMenuItem(
                    text = {
                        Text("Sin servidores disponibles", color = Color(0xFFAAAAAA), fontSize = 13.sp)
                    },
                    onClick = onDismiss,
                    enabled = false
                )
            } else {
                Text(
                    "Servidores",
                    color = Color(0xFF888888),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                videos.forEachIndexed { index, video ->
                    val selected = index == selectedVideoIndex
                    val savedDefault = preferredPlayerName.isNotBlank() && videoMatchesPreference(video, preferredPlayerName)
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    serverLabel(video, index),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (savedDefault || video.preferred) {
                                    Text(
                                        if (savedDefault) "Predeterminado" else "Preferido por la fuente",
                                        color = KitsuRed,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (selected) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (selected) KitsuRed else Color(0xFF777777),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = { onSelect(index) }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (savedDefault) "Usando como predeterminado" else "Usar como predeterminado",
                                color = if (savedDefault) Color(0xFFAAAAAA) else KitsuRed,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Done,
                                contentDescription = null,
                                tint = if (savedDefault) Color(0xFF777777) else KitsuRed,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        onClick = { if (!savedDefault) onSetDefault(video) },
                        enabled = !savedDefault
                    )
                }
            }
        }
    }

    @Composable
    private fun PlayerIconButton(onClick: () -> Unit, content: @Composable () -> Unit) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }

    @Composable
    private fun SkipBackIcon() {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(22.dp)) {
            Icon(Icons.Default.Replay10, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }

    @Composable
    private fun SkipForwardIcon() {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(22.dp)) {
            Icon(Icons.Default.Forward10, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private fun formatTime(ms: Long): String {
        if (ms <= 0) return "0:00"
        val totalSecs = ms / 1000
        val hours = totalSecs / 3600
        val minutes = (totalSecs % 3600) / 60
        val seconds = totalSecs % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    private fun serverLabel(video: Video, index: Int): String {
        return video.videoTitle.ifBlank { "Servidor ${index + 1}" }
    }

    private fun videoMatchesPreference(video: Video, preference: String): Boolean {
        val saved = preference.trim()
        if (saved.isBlank()) return false
        val title = video.videoTitle.trim()
        if (title.isBlank()) return false
        return title.equals(saved, ignoreCase = true) ||
            title.contains(saved, ignoreCase = true) ||
            saved.contains(title, ignoreCase = true)
    }

    private fun Video.headersMap(): Map<String, String> {
        val headers = headers ?: return emptyMap()
        return headers.names().associateWith { name -> headers.get(name).orEmpty() }
    }
}

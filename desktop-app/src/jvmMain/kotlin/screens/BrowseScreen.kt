package screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.window.Dialog
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import extensions.ContentMode
import extensions.AppPreferences
import extensions.ExtensionRepo
import extensions.ExtensionWithMeta
import extensions.JvmExtensionManager
import extensions.JvmExtensionLoader
import extensions.RepoType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val BrowseRed = Color(0xFFE50914)
private val BrowsePink = Color(0xFFFF2D7A)
private val BrowseCard = Color(0xFF111111)

// All known language codes with display names for the dialog
private val LANGUAGES = listOf(
    "all" to "All Languages",
    "en"  to "English",
    "es"  to "Español",
    "pt"  to "Português",
    "pt-br" to "Português (Brasil)",
    "fr"  to "Français",
    "de"  to "Deutsch",
    "it"  to "Italiano",
    "ja"  to "日本語",
    "ko"  to "한국어",
    "zh"  to "中文",
    "ar"  to "العربية",
    "ru"  to "Русский",
    "id"  to "Bahasa Indonesia",
    "tr"  to "Türkçe",
    "th"  to "ภาษาไทย",
    "vi"  to "Tiếng Việt",
    "pl"  to "Polski",
    "nl"  to "Nederlands",
    "sv"  to "Svenska",
    "no"  to "Norsk",
    "da"  to "Dansk",
    "fi"  to "Suomi",
    "cs"  to "Čeština",
    "hu"  to "Magyar",
    "ro"  to "Română",
    "bg"  to "Български",
    "uk"  to "Ukrainska",
    "he"  to "עברית",
    "hi"  to "हिंदी",
    "ms"  to "Bahasa Melayu",
    "tl"  to "Filipino",
    "ta"  to "தமிழ்",
    "bn"  to "বাংলা"
)

class BrowseScreen : Screen {

    @Composable
    override fun Content() {
        val navigator  = LocalNavigator.currentOrThrow
        val scope      = rememberCoroutineScope()

        // ── Persistent preferences ────────────────────────────────────────
        var prefs by remember { mutableStateOf(JvmExtensionManager.loadPrefs()) }
        val allowAnime = prefs.contentMode != ContentMode.MANGA
        val allowManga = prefs.contentMode != ContentMode.ANIME

        // ── Tabs ──────────────────────────────────────────────────────────
        var mainTab  by remember { mutableStateOf(0) }   // 0=Sources 1=Extensions 2=Repos
        var typeTab  by remember { mutableStateOf(if (allowAnime) 0 else 1) }   // 0=Anime   1=Manga  (Extensions)

        // ── Sources tab state ─────────────────────────────────────────────
        var installedExts    by remember { mutableStateOf(JvmExtensionManager.loadInstalledExtensions()) }
        var globalSearch     by remember { mutableStateOf("") }
        var nativeAnimeSources by remember { mutableStateOf(JvmExtensionLoader.getAllAnimeSources()) }
        var nativeMangaSources by remember { mutableStateOf(JvmExtensionLoader.getAllMangaSources()) }

        // ── Extensions tab state ──────────────────────────────────────────
        var allExtensions    by remember { mutableStateOf<List<ExtensionWithMeta>>(emptyList()) }
        var isLoadingExt     by remember { mutableStateOf(false) }
        var extSearch        by remember { mutableStateOf("") }
        var installedPkgs    by remember { mutableStateOf(JvmExtensionManager.loadInstalled()) }
        var downloadProgress by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
        var showLangDialog   by remember { mutableStateOf(false) }

        // ── Repos tab state ───────────────────────────────────────────────
        var repos            by remember { mutableStateOf(JvmExtensionManager.loadRepos()) }
        var showAddDialog    by remember { mutableStateOf(false) }
        var editRepo         by remember { mutableStateOf<ExtensionRepo?>(null) }
        var deleteRepo       by remember { mutableStateOf<ExtensionRepo?>(null) }

        // ── Extension settings ────────────────────────────────────────────
        var settingsExt      by remember { mutableStateOf<ExtensionWithMeta?>(null) }

        // Collect loading state of JvmExtensionLoader to refresh UI when background compilation completes
        val isExtensionLoaderLoaded by JvmExtensionLoader.isLoaded.collectAsState()

        // Refresh installed when entering Sources tab or when loader completes
        LaunchedEffect(mainTab, isExtensionLoaderLoaded) {
            if (mainTab == 0) {
                installedExts = JvmExtensionManager.loadInstalledExtensions()
                nativeAnimeSources = JvmExtensionLoader.getAllAnimeSources()
                nativeMangaSources = JvmExtensionLoader.getAllMangaSources()
            }
        }

        // Fetch extensions when entering Extensions tab or switching type
        LaunchedEffect(mainTab, typeTab) {
            if (mainTab == 1) {
                isLoadingExt = true
                allExtensions = withContext(Dispatchers.IO) {
                    if (typeTab == 0) JvmExtensionManager.getAnimeExtensions()
                    else             JvmExtensionManager.getMangaExtensions()
                }
                installedPkgs = JvmExtensionManager.loadInstalled()
                isLoadingExt  = false
            }
        }

        // Derived: filter extensions by language pref + search query
        val currentTypeRepos = remember(repos, typeTab) {
            repos.filter { it.type == if (typeTab == 0) RepoType.ANIME else RepoType.MANGA }
        }

        val filteredExtensions = remember(allExtensions, prefs.extensionLang, prefs.showNsfw, extSearch) {
            var list = if (prefs.extensionLang == "all") allExtensions
                       else allExtensions.filter { it.ext.lang.lowercase() == prefs.extensionLang }
            if (!prefs.showNsfw) {
                list = list.filter { it.ext.nsfw != 1 }
            }
            if (extSearch.isNotBlank())
                list = list.filter { it.ext.name.contains(extSearch, ignoreCase = true) }
            list
        }

        // Derived: Native loaded sources from extensions combined with metadata
        val filteredSources = remember(nativeAnimeSources, nativeMangaSources, installedExts, globalSearch, allowAnime, allowManga) {
            val base = mutableListOf<SourceDisplayItem>()

            // Map native anime sources
            if (allowAnime) {
                nativeAnimeSources.forEach { src ->
                    val meta = installedExts.find { it.ext.sources.any { s -> s.name == src.name } || it.ext.name.contains(src.name, ignoreCase = true) }
                    base.add(
                        SourceDisplayItem(
                            name = src.name,
                            lang = src.lang,
                            iconUrl = meta?.iconUrl ?: "",
                            baseUrl = (src as? eu.kanade.tachiyomi.source.online.HttpSource)?.baseUrl ?: "",
                            parentExt = meta,
                            id = src.id,
                            isAnime = true
                        )
                    )
                }
            }

            // Map native manga sources
            if (allowManga) {
                nativeMangaSources.forEach { src ->
                    val meta = installedExts.find { it.ext.sources.any { s -> s.name == src.name } || it.ext.name.contains(src.name, ignoreCase = true) }
                    base.add(
                        SourceDisplayItem(
                            name = src.name,
                            lang = src.lang,
                            iconUrl = meta?.iconUrl ?: "",
                            baseUrl = (src as? eu.kanade.tachiyomi.source.online.HttpSource)?.baseUrl ?: "",
                            parentExt = meta,
                            id = src.id,
                            isAnime = false
                        )
                    )
                }
            }

            // Fallback for extensions whose classes failed compilation/load but are installed:
            installedExts.forEach { ext ->
                val hasLoadedManga = nativeMangaSources.any { src -> ext.ext.sources.any { s -> s.name == src.name } || ext.ext.name.contains(src.name, ignoreCase = true) }
                val hasLoadedAnime = nativeAnimeSources.any { src -> ext.ext.sources.any { s -> s.name == src.name } || ext.ext.name.contains(src.name, ignoreCase = true) }
                
                if (!hasLoadedManga && !hasLoadedAnime) {
                    val fallbackIsAnime = ext.ext.pkg.contains(".animeextension.", ignoreCase = true) ||
                        ext.ext.pkg.contains("animeextension", ignoreCase = true)
                    if ((fallbackIsAnime && !allowAnime) || (!fallbackIsAnime && !allowManga)) {
                        return@forEach
                    }
                    if (ext.ext.sources.isEmpty()) {
                        base.add(SourceDisplayItem(ext.ext.name, ext.ext.lang, ext.iconUrl, "", ext, id = ext.ext.pkg.hashCode().toLong(), isAnime = fallbackIsAnime))
                    } else {
                        ext.ext.sources.forEach { s ->
                            base.add(SourceDisplayItem(s.name, s.lang, ext.iconUrl, s.baseUrl, ext, id = s.id.toLongOrNull() ?: s.name.hashCode().toLong(), isAnime = fallbackIsAnime))
                        }
                    }
                }
            }

            if (globalSearch.isBlank()) base
            else base.filter { it.name.contains(globalSearch, ignoreCase = true) }
        }

        // ── Layout ────────────────────────────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(start = 16.dp, top = 28.dp, end = 24.dp, bottom = 20.dp)
        ) {
            // Header + main tabs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Explorar", fontSize = 24.sp, fontWeight = FontWeight.Medium, color = Color.White)

                IconButton(onClick = {
                    scope.launch {
                        isLoadingExt = true
                        allExtensions = withContext(Dispatchers.IO) {
                            if (typeTab == 0) JvmExtensionManager.getAnimeExtensions()
                            else             JvmExtensionManager.getMangaExtensions()
                        }
                        installedPkgs = JvmExtensionManager.loadInstalled()
                        isLoadingExt  = false
                    }
                }) {
                    Icon(Icons.Default.Refresh, null, tint = Color(0xFFE7D6DC))
                }
            }

            Row(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .padding(top = 18.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                listOf("Fuentes", "Extensiones", "Repos").forEachIndexed { i, label ->
                    TabChip(label, mainTab == i) { mainTab = i }
                }
            }
            HorizontalDivider(color = Color(0xFF262026), thickness = 1.dp, modifier = Modifier.widthIn(max = 520.dp))

            Spacer(modifier = Modifier.height(16.dp))

            when (mainTab) {

                // ── SOURCES ───────────────────────────────────────────────
                0 -> {
                    // Global search bar
                    OutlinedTextField(
                        value = globalSearch,
                        onValueChange = { globalSearch = it },
	                        placeholder = { Text(if (allowAnime && allowManga) "Buscar fuentes" else if (allowAnime) "Buscar anime" else "Buscar manga", color = Color.Gray) },
                        leadingIcon  = { Icon(Icons.Default.Search, null, tint = Color(0xFFC2185B)) },
                        singleLine   = true,
                        colors = textFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    if (installedExts.isEmpty() && nativeAnimeSources.isEmpty() && nativeMangaSources.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Aún no hay extensiones instaladas.", color = Color.Gray, fontSize = 16.sp)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    "Instala una extensión para que sus fuentes aparezcan aquí.",
                                    color = Color(0xFF444444), fontSize = 13.sp
                                )
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (filteredSources.isNotEmpty()) {
                                item { SectionLabel("Fuentes (${filteredSources.size})") }
                                items(filteredSources, key = { "${it.name}-${it.id}-${it.isAnime}" }) { src ->
                                    SourceRow(src, onSettings = src.parentExt?.let { ext -> { settingsExt = ext } }) {
                                        navigator.push(
                                            SourceBrowseScreen(
                                                sourceId = src.id,
                                                sourceName = src.name,
                                                isAnime = src.isAnime,
                                                baseUrl = src.baseUrl
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // ── EXTENSIONS ────────────────────────────────────────────
                1 -> {
                    Column {
                        // Anime/Manga + search bar + filter button row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
	                            if (allowAnime && allowManga) {
	                                BrowseSegmentChip("Anime", typeTab == 0) { typeTab = 0 }
	                                Spacer(modifier = Modifier.width(8.dp))
	                                BrowseSegmentChip("Manga", typeTab == 1) { typeTab = 1 }
	                                Spacer(modifier = Modifier.width(8.dp))
	                            } else {
	                                BrowseSegmentChip(if (allowAnime) "Anime" else "Manga", true) {}
	                                Spacer(modifier = Modifier.width(8.dp))
	                            }

                            // Language filter chip (shows current selection)
                            val langLabel = LANGUAGES.find { it.first == prefs.extensionLang }?.second ?: prefs.extensionLang.uppercase()
                            val isLangFiltering = prefs.extensionLang != "all"
                            AssistChip(
                                onClick = { showLangDialog = true },
                                label = {
                                    Text(
                                        "Idioma: $langLabel",
                                        color = if (isLangFiltering) Color.White else Color.Gray,
                                        fontSize = 12.sp,
                                        lineHeight = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (isLangFiltering) BrowseRed else Color(0xFF1C1C1C)
                                ),
                                border = null,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.height(36.dp).widthIn(min = 132.dp, max = 220.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            BrowseSegmentChip("NSFW", prefs.showNsfw) {
                                prefs = prefs.copy(showNsfw = !prefs.showNsfw)
                                JvmExtensionManager.savePrefs(prefs)
                            }

                            Spacer(modifier = Modifier.weight(1f))
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Search bar
                        OutlinedTextField(
                            value = extSearch,
                            onValueChange = { extSearch = it },
                            placeholder = { Text("Buscar extensiones", color = Color.Gray) },
                            leadingIcon  = { Icon(Icons.Default.Search, null, tint = Color(0xFFC2185B)) },
                            singleLine   = true,
                            colors = textFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        if (!isLoadingExt && filteredExtensions.isNotEmpty()) {
                            Text(
                                "${filteredExtensions.size} extensiones",
                                color = Color.Gray, fontSize = 12.sp,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }

                        if (isLoadingExt) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = Color(0xFFE50914))
                                    Spacer(Modifier.height(12.dp))
                                    Text("Cargando extensiones…", color = Color.Gray, fontSize = 13.sp)
                                }
                            }
                        } else if (currentTypeRepos.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    if (typeTab == 0) {
                                        "Aún no hay repositorios de anime agregados."
                                    } else {
                                        "Aún no hay repositorios de manga agregados."
                                    },
                                    color = Color.Gray,
                                    fontSize = 15.sp,
                                    lineHeight = 17.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else if (filteredExtensions.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    "No se encontraron extensiones.",
                                    color = Color.Gray,
                                    fontSize = 15.sp,
                                    lineHeight = 17.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(filteredExtensions, key = { it.ext.pkg }) { ext ->
                                    val progress  = downloadProgress[ext.ext.pkg]
                                    val installed = ext.ext.pkg in installedPkgs || JvmExtensionManager.isInstalled(ext.ext.pkg)
                                    ExtensionRow(
                                        ext = ext,
                                        installed = installed,
                                        downloadProgress = progress,
                                        onInstall = {
                                            downloadProgress = downloadProgress + (ext.ext.pkg to 0f)
                                            JvmExtensionManager.install(ext,
                                                onProgress = { dl, total ->
                                                    val pct = if (total > 0) dl.toFloat() / total else 0f
                                                    downloadProgress = downloadProgress + (ext.ext.pkg to pct)
                                                },
                                                onDone = { success ->
                                                    if (success) {
                                                        val apkFile = File(JvmExtensionManager.baseDir, "extensions/${ext.ext.pkg}/${ext.ext.apk}")
                                                        if (apkFile.exists()) {
                                                            JvmExtensionLoader.loadExtension(ext.ext.pkg, apkFile)
                                                        }
                                                    }
                                                    downloadProgress = downloadProgress - ext.ext.pkg
                                                    installedPkgs = JvmExtensionManager.loadInstalled()
                                                    installedExts = JvmExtensionManager.loadInstalledExtensions()
                                                }
                                            )
                                        },
                                        onUninstall = {
                                            JvmExtensionManager.uninstall(ext.ext.pkg)
                                            installedPkgs = JvmExtensionManager.loadInstalled()
                                            installedExts = JvmExtensionManager.loadInstalledExtensions()
                                            nativeAnimeSources = JvmExtensionLoader.getAllAnimeSources()
                                            nativeMangaSources = JvmExtensionLoader.getAllMangaSources()
                                        },
                                        onSettings = { settingsExt = ext }
                                    )
                                }
                            }
                        }
                    }
                }

                // ── REPOS ─────────────────────────────────────────────────
                2 -> {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Repositorios de extensiones",
                                color = Color.White,
                                fontWeight = FontWeight.Medium,
                                fontSize = 22.sp,
                                lineHeight = 24.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 16.dp),
                            )
                            Button(
                                onClick = { showAddDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = BrowseRed),
                                shape  = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.height(40.dp).width(128.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        "Añadir",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        lineHeight = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(22.dp))
                        if (repos.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    "Aún no hay repositorios agregados.",
                                    color = Color.Gray,
                                    fontSize = 15.sp,
                                    lineHeight = 17.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(repos, key = { it.url }) { repo ->
                                    RepoRow(
                                        repo = repo,
                                        onEdit = { editRepo = repo },
                                        onDelete = { deleteRepo = repo },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── Dialogs ───────────────────────────────────────────────────────────

        if (showLangDialog) {
            LangDialog(
                current  = prefs.extensionLang,
                available = (listOf("all") + allExtensions.map { it.ext.lang.lowercase() }.distinct().sorted()),
                onSelect = { lang ->
                    prefs = prefs.copy(extensionLang = lang)
                    JvmExtensionManager.savePrefs(prefs)
                    showLangDialog = false
                },
                onDismiss = { showLangDialog = false }
            )
        }

        if (showAddDialog) {
            RepoEditorDialog(
                title = "Añadir repositorio",
                initialRepo = null,
                existingUrls = repos.map { it.url }.toSet(),
                onDismiss = { showAddDialog = false },
                onSave    = { url ->
                    JvmExtensionManager.addRepo(url)
                    repos = JvmExtensionManager.loadRepos()
                    showAddDialog = false
                }
            )
        }

        editRepo?.let { repo ->
            RepoEditorDialog(
                title = "Editar repositorio",
                initialRepo = repo,
                existingUrls = repos.map { it.url }.filter { it != repo.url }.toSet(),
                onDismiss = { editRepo = null },
                onSave = { url ->
                    JvmExtensionManager.updateRepo(repo.url, url)
                    repos = JvmExtensionManager.loadRepos()
                    editRepo = null
                },
            )
        }

        deleteRepo?.let { repo ->
            AlertDialog(
                onDismissRequest = { deleteRepo = null },
                containerColor = Color(0xFF111111),
                title = {
                    Text(
                        "Eliminar repositorio",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                text = {
                    Text(
                        "Se eliminará \"${repo.label}\". Las extensiones ya instaladas no se borran.",
                        color = Color(0xFFB8AAB0),
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            JvmExtensionManager.removeRepo(repo.url)
                            repos = JvmExtensionManager.loadRepos()
                            deleteRepo = null
                        },
                    ) {
                        Text("Eliminar", color = BrowseRed, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deleteRepo = null }) {
                        Text("Cancelar", color = Color.Gray, fontWeight = FontWeight.Bold)
                    }
                },
            )
        }

        settingsExt?.let { ext ->
            ExtensionSettingsDialog(
                ext = ext,
                onDismiss = { settingsExt = null },
                onUninstall = {
                    JvmExtensionManager.uninstall(ext.ext.pkg)
                    installedPkgs = JvmExtensionManager.loadInstalled()
                    installedExts = JvmExtensionManager.loadInstalledExtensions()
                    nativeAnimeSources = JvmExtensionLoader.getAllAnimeSources()
                    nativeMangaSources = JvmExtensionLoader.getAllMangaSources()
                    settingsExt = null
                }
            )
        }
    }

    // ── UI Helpers ────────────────────────────────────────────────────────────

    @Composable
    private fun TabChip(text: String, selected: Boolean, onClick: () -> Unit) {
        Column(
            modifier = Modifier
                .widthIn(min = 116.dp, max = 172.dp)
                .clickable { onClick() }
                .padding(horizontal = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text,
                color = if (selected) Color(0xFFFF4D8D) else Color.White,
                fontSize = 13.sp,
                lineHeight = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .height(3.dp)
                    .fillMaxWidth()
                    .background(if (selected) Color(0xFFFF2D7A) else Color.Transparent)
            )
        }
    }

    @Composable
    private fun SectionLabel(text: String) {
        Text(text, color = Color(0xFFFF4D4D), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(vertical = 4.dp))
    }

    @Composable
    private fun SourceRow(src: SourceDisplayItem, onSettings: (() -> Unit)? = null, onClick: () -> Unit) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF101010))
                .clickable { onClick() }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon: extension icon or lang badge fallback
            if (src.iconUrl.isNotEmpty()) {
                AsyncImage(
                    model = src.iconUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1C1C1C))
                )
            } else {
                LangBadge(src.lang.uppercase().take(3))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(src.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (src.baseUrl.isNotEmpty()) src.baseUrl else src.lang, color = Color(0xFFB8AAB0), fontSize = 12.sp, maxLines = 1)
            }
            if (onSettings != null) {
                IconButton(onClick = onSettings) {
                    Icon(Icons.Default.Settings, null, tint = Color.Gray, modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    @Composable
    private fun ExtensionRow(
        ext: ExtensionWithMeta,
        installed: Boolean,
        downloadProgress: Float?,
        onInstall: () -> Unit,
        onUninstall: () -> Unit,
        onSettings: () -> Unit
    ) {
        val isDownloading = downloadProgress != null && downloadProgress >= 0f

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF111111))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = ext.iconUrl,
                    contentDescription = ext.ext.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1C1C1C))
                )
                Spacer(Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        ext.ext.name,
                        color = Color.White,
                        fontSize = 14.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        LangBadge(ext.ext.lang.uppercase().take(3))
                        Text(
                            "v${ext.ext.version} · ${ext.ext.sources.size} fuente(s)",
                            color = Color.Gray,
                            fontSize = 11.sp,
                            lineHeight = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (ext.ext.nsfw == 1) {
                            Badge("18+", Color(0xFF7F1D1D), Color(0xFFFFDAD6))
                        }
                        if (installed) {
                            Badge("Instalada", Color(0xFF0D2D1B), Color(0xFF4ADE80))
                        }
                    }
                }

                // Settings icon for installed extensions
                if (installed) {
                    IconButton(onClick = onSettings, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Settings, null, tint = Color.Gray, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                }

                when {
                    isDownloading -> Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { downloadProgress!! },
                            modifier = Modifier.size(30.dp),
                            color = Color(0xFFE50914), strokeWidth = 3.dp
                        )
                    }
                    installed -> OutlinedButton(
                        onClick = onUninstall,
                        contentPadding = PaddingValues(0.dp),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.height(34.dp).width(112.dp),
                    ) {
                        ActionText("Desinstalar", Color.Gray)
                    }
                    else -> Button(
                        onClick = onInstall,
                        colors = ButtonDefaults.buttonColors(containerColor = BrowseRed),
                        contentPadding = PaddingValues(0.dp),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.height(34.dp).width(94.dp),
                    ) {
                        ActionText("Instalar", Color.White)
                    }
                }
            }

            if (isDownloading) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { downloadProgress!! },
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).height(4.dp),
                    color = Color(0xFFE50914), trackColor = Color(0xFF2D2D2D)
                )
                Text("${(downloadProgress!! * 100).toInt()}% descargando…", color = Color.Gray, fontSize = 10.sp)
            }
        }
    }

    @Composable
    private fun RepoRow(repo: ExtensionRepo, onEdit: () -> Unit, onDelete: () -> Unit) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF101010))
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.PushPin, null, tint = Color(0xFFE7D6DC), modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(verticalArrangement = Arrangement.Center, modifier = Modifier.weight(1f)) {
                    Text(
                        repo.label,
                        color = Color(0xFFE7D6DC),
                        fontSize = 16.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (repo.type == RepoType.ANIME) "Anime" else "Manga",
                        color = Color(0xFF8F8086),
                        fontSize = 12.sp,
                        lineHeight = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        repo.url,
                        color = Color(0xFF5F565C),
                        fontSize = 11.sp,
                        lineHeight = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Edit, null, tint = Color(0xFFE7D6DC), modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Delete, null, tint = Color(0xFFE7D6DC), modifier = Modifier.size(20.dp))
            }
        }
    }

    @Composable
    private fun BrowseSegmentChip(text: String, selected: Boolean, onClick: () -> Unit) {
        Box(
            modifier = Modifier
                .height(36.dp)
                .widthIn(min = 86.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (selected) BrowseRed else Color(0xFF1C1C1C))
                .border(
                    width = 1.dp,
                    color = if (selected) BrowseRed else Color(0xFF2A2A2A),
                    shape = RoundedCornerShape(18.dp),
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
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

    @Composable
    private fun ActionText(text: String, color: Color) {
        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = color,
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
    private fun Badge(text: String, bg: Color, fg: Color) {
        Box(
            Modifier
                .height(22.dp)
                .widthIn(min = 32.dp, max = 92.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(bg)
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                color = fg,
                fontSize = 9.sp,
                lineHeight = 9.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    private fun LangBadge(lang: String) {
        Box(
            Modifier
                .height(22.dp)
                .widthIn(min = 36.dp, max = 54.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color(0xFF450005))
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                lang,
                color = Color(0xFFFFDAD6),
                fontSize = 10.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// Helper data class for the Sources tab list
data class SourceDisplayItem(
    val name: String,
    val lang: String,
    val iconUrl: String,
    val baseUrl: String,
    val parentExt: ExtensionWithMeta?,
    val id: Long,
    val isAnime: Boolean
)

// ── Language Selection Dialog ─────────────────────────────────────────────────
@Composable
private fun LangDialog(
    current: String,
    available: List<String>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    // Merge known languages with any extra ones from the loaded extensions
    val displayList = remember(available) {
        val known = LANGUAGES.map { it.first }
        val extras = available.filter { it !in known }.map { it to it.uppercase() }
        (LANGUAGES + extras).filter { it.first == "all" || it.first in available }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape  = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111111)),
            modifier = Modifier.width(360.dp).wrapContentHeight()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Filtrar por idioma", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(16.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    items(displayList) { (code, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (current == code) Color(0xFF1C0000) else Color.Transparent)
                                .clickable { onSelect(code) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = current == code,
                                onClick  = { onSelect(code) },
                                colors   = RadioButtonDefaults.colors(selectedColor = Color(0xFFE50914))
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(label, color = if (current == code) Color.White else Color.Gray, fontSize = 14.sp)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("Cancelar", color = Color.Gray)
                }
            }
        }
    }
}

// ── Repo Dialog ───────────────────────────────────────────────────────────────
@Composable
private fun RepoEditorDialog(
    title: String,
    initialRepo: ExtensionRepo?,
    existingUrls: Set<String>,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var url by remember(initialRepo) { mutableStateOf(initialRepo?.url.orEmpty()) }
    val normalizedUrl = remember(url) {
        if (url.isBlank()) "" else JvmExtensionManager.normalizeRepoUrl(url)
    }
    val isInvalidUrl = url.isNotBlank() && !JvmExtensionManager.isValidRepoUrl(url)
    val isDuplicate = normalizedUrl.isNotBlank() && normalizedUrl in existingUrls
    val errorText = when {
        isInvalidUrl -> "Ingresa una URL http(s) válida."
        isDuplicate -> "Ese repositorio ya existe."
        else -> null
    }
    val canSave = url.trim().isNotBlank() && errorText == null

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape  = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111111)),
            modifier = Modifier.width(480.dp).wrapContentHeight()
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    title,
                    fontSize = 20.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(20.dp))
                RepoTextField(
                    label = "URL del index (…/index.min.json)",
                    value = url,
                    isError = errorText != null,
                    onChange = { url = it },
                )
                errorText?.let {
                    Text(
                        it,
                        color = Color(0xFFE50914),
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                Text(
                    "El nombre y el tipo se detectan automaticamente desde el index.",
                    color = Color.Gray,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancelar", color = Color.Gray) }
                    Spacer(Modifier.width(12.dp))
                    Button(
                        onClick  = { if (canSave) onSave(normalizedUrl) },
                        enabled  = canSave,
                        colors   = ButtonDefaults.buttonColors(containerColor = Color(0xFFE50914)),
                        shape    = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.height(38.dp).width(96.dp),
                    ) {
                        Text(
                            if (initialRepo == null) "Añadir" else "Guardar",
                            color = Color.White,
                            fontSize = 13.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RepoTextField(
    label: String,
    value: String,
    isError: Boolean,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange,
        label = { Text(label, color = Color.Gray) },
        singleLine = true,
        isError = isError,
        colors = textFieldColors(),
        shape  = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun textFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor      = Color.Transparent,
    unfocusedBorderColor    = Color.Transparent,
    focusedContainerColor   = Color(0xFF101010),
    unfocusedContainerColor = Color(0xFF101010),
    focusedTextColor        = Color.White,
    unfocusedTextColor      = Color.White
)

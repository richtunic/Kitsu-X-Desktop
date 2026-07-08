package screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VideoSettings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import extensions.AppPreferences
import extensions.ContentMode
import extensions.JvmExtensionManager
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import services.DesktopLibraryUpdater
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private val MoreRed = Color(0xFFE50914)
private val MorePink = Color(0xFFFF2D7A)
private val MoreSurface = Color(0xFF101010)

private data class InfoDialogState(
    val title: String,
    val lines: List<String>,
    val actionLabel: String? = null,
    val action: (() -> Unit)? = null,
    val actions: List<DialogAction> = emptyList(),
)

private data class DialogAction(
    val label: String,
    val action: () -> Unit,
)

class SettingsScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val listState = rememberLazyListState()

        var prefs by remember { mutableStateOf(JvmExtensionManager.loadPrefs()) }
        var showLangMenu by remember { mutableStateOf(false) }
        var infoDialog by remember { mutableStateOf<InfoDialogState?>(null) }
        var showPlayerSettings by remember { mutableStateOf(false) }
        var backupBusy by remember { mutableStateOf(false) }

        fun updatePrefs(transform: (AppPreferences) -> AppPreferences) {
            prefs = transform(prefs)
            JvmExtensionManager.savePrefs(prefs)
        }

        val languages = listOf(
            "all" to "Todos",
            "en" to "English",
            "es" to "Español",
            "pt-br" to "Português (Brasil)",
            "fr" to "Français",
            "de" to "Deutsch",
            "it" to "Italiano",
            "ja" to "日本語",
            "ko" to "한국어",
            "zh" to "中文",
            "ar" to "العربية",
            "ru" to "Русский",
        )
        val selectedLangLabel = languages.firstOrNull { it.first == prefs.extensionLang }?.second
            ?: prefs.extensionLang.uppercase()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(start = 16.dp, top = 28.dp, end = 24.dp, bottom = 20.dp)
        ) {
            Text("Más", fontSize = 24.sp, fontWeight = FontWeight.Medium, color = Color.White)
            Spacer(modifier = Modifier.height(26.dp))

            LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(0.dp)) {

                item {
                    SettingSwitchRow(
                        title = "Sólo ya descargados",
                        subtitle = "Filtra tu biblioteca para ver solo lo disponible sin conexión",
                        icon = Icons.Default.VisibilityOff,
                        checked = prefs.onlyDownloaded,
                        onCheckedChange = { value -> updatePrefs { it.copy(onlyDownloaded = value) } }
                    )
                }

                item {
                    SettingSwitchRow(
                        title = "Modo incógnito",
                        subtitle = "Pausa el historial de lectura",
                        icon = Icons.Default.Security,
                        checked = prefs.incognitoMode,
                        onCheckedChange = { value -> updatePrefs { it.copy(incognitoMode = value) } }
                    )
                }

                item { HorizontalDivider(color = Color(0xFF242024), modifier = Modifier.padding(vertical = 12.dp)) }

                item { MoreRow("Historial", Icons.Default.History) { navigator.push(HistoryScreen()) } }
                item {
                    MoreRow("Cola de descargas", Icons.Default.Download) {
                        navigator.push(DownloadQueueScreen())
                    }
                }
                item {
                    MoreRow("Categorías", Icons.Default.Category) {
                        navigator.push(CategoriesScreen())
                    }
                }
                item {
                    MoreRow("Estadísticas", Icons.Default.BarChart) {
                        navigator.push(StatsScreen())
                    }
                }
                if (prefs.contentMode != ContentMode.MANGA) {
                    item {
                        MoreRow("Anime de temporada", Icons.Default.VideoSettings) {
                            navigator.push(SeasonalAnimeScreen())
                        }
                    }
                }
                item {
                    MoreRow("Seguimiento", Icons.Default.Sync) {
                        navigator.push(TrackingScreen())
                    }
                }
                item {
                    MoreRow("Datos y almacenamiento", Icons.Default.Storage) {
                        infoDialog = InfoDialogState(
                            title = "Datos y almacenamiento",
                            lines = listOf(
                                "Ruta: ${JvmExtensionManager.baseDir.absolutePath}",
                                "Extensiones: ${formatBytes(File(JvmExtensionManager.baseDir, "extensions").folderSize())}",
                                "Datos locales: ${formatBytes(JvmExtensionManager.baseDir.folderSize())}",
                            ),
                            actionLabel = "Abrir carpeta",
                            action = { openFile(JvmExtensionManager.baseDir) },
                        )
                    }
                }
                item {
                    MoreRow("Backup y restauración", Icons.Default.Storage) {
                        infoDialog = InfoDialogState(
                            title = "Backup y restauración",
                            lines = listOf(
                                "Exporta biblioteca, historial, repos y preferencias.",
                                "No incluye descargas ni APKs de extensiones.",
                                "Al restaurar, reinicia la app para recargar las bases de datos.",
                            ),
                            actions = listOf(
                                DialogAction("Exportar") {
                                    if (backupBusy) return@DialogAction
                                    backupBusy = true
                                    scope.launch {
                                        val result = withContext(kotlinx.coroutines.Dispatchers.IO) {
                                            runCatching {
                                                val target = chooseBackupSaveFile() ?: return@runCatching null
                                                exportDesktopBackup(target)
                                                target
                                            }
                                        }
                                        backupBusy = false
                                        val file = result.getOrNull()
                                        infoDialog = if (file != null) {
                                            InfoDialogState(
                                                title = "Backup creado",
                                                lines = listOf(
                                                    "Archivo: ${file.name}",
                                                    "Ubicación: ${file.parentFile?.absolutePath.orEmpty()}",
                                                ),
                                                actionLabel = "Abrir carpeta",
                                                action = { openFile(file.parentFile ?: file) },
                                            )
                                        } else if (result.isFailure) {
                                            InfoDialogState(
                                                title = "No se pudo crear el backup",
                                                lines = listOf(result.exceptionOrNull()?.message ?: "Error desconocido"),
                                            )
                                        } else {
                                            null
                                        }
                                    }
                                },
                                DialogAction("Restaurar") {
                                    if (backupBusy) return@DialogAction
                                    backupBusy = true
                                    scope.launch {
                                        val result = withContext(kotlinx.coroutines.Dispatchers.IO) {
                                            runCatching {
                                                val source = chooseBackupOpenFile() ?: return@runCatching null
                                                restoreDesktopBackup(source)
                                                source
                                            }
                                        }
                                        backupBusy = false
                                        val file = result.getOrNull()
                                        infoDialog = if (file != null) {
                                            InfoDialogState(
                                                title = "Backup restaurado",
                                                lines = listOf(
                                                    "Archivo: ${file.name}",
                                                    "Reinicia Kitsu X Desktop para cargar todos los datos restaurados.",
                                                ),
                                            )
                                        } else if (result.isFailure) {
                                            InfoDialogState(
                                                title = "No se pudo restaurar",
                                                lines = listOf(result.exceptionOrNull()?.message ?: "Backup inválido"),
                                            )
                                        } else {
                                            null
                                        }
                                    }
                                },
                            ),
                        )
                    }
                }

                item { HorizontalDivider(color = Color(0xFF242024), modifier = Modifier.padding(vertical = 12.dp)) }

                item { MoreRow("Ajustes", Icons.Default.Settings) { scope.launch { listState.animateScrollToItem(14) } } }
                item { MoreRow("Ajustes del reproductor", Icons.Default.VideoSettings) { showPlayerSettings = true } }
                item {
                    MoreRow("Acerca de", Icons.Default.Info) {
                        navigator.push(AboutScreen())
                    }
                }
                item {
                    MoreRow("Ayuda", Icons.AutoMirrored.Filled.Help) {
                        infoDialog = InfoDialogState(
                            title = "Ayuda",
                            lines = listOf(
                                "Instala extensiones desde Explorar.",
                                "Configura el servidor preferido desde el engrane del reproductor o ajustes de extensión.",
                                "El progreso se guarda automáticamente al reproducir anime.",
                            ),
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(22.dp)) }

                item { SectionHeader("Preferencias rápidas") }

                item {
                    SettingRow("Pantalla inicial") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("home" to "Home", "anime" to "Biblioteca", "explore" to "Explorar").forEach { (key, label) ->
                                QuickChip(label, prefs.defaultStartScreen == key) {
                                    updatePrefs { it.copy(defaultStartScreen = key) }
                                }
                            }
                        }
                    }
                }

                item {
                    SettingRow("Contenido") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                ContentMode.BOTH to "Ambos",
                                ContentMode.ANIME to "Anime",
                                ContentMode.MANGA to "Manga",
                            ).forEach { (mode, label) ->
                                QuickChip(label, prefs.contentMode == mode) {
                                    updatePrefs { it.copy(contentMode = mode) }
                                }
                            }
                        }
                    }
                }

                item {
                    SettingRow("Banner hero") {
                        Switch(
                            checked = prefs.showHeroBanner,
                            onCheckedChange = { value -> updatePrefs { it.copy(showHeroBanner = value) } },
                            colors = switchColors()
                        )
                    }
                }

                item {
                    SettingRow("Recomendaciones") {
                        Switch(
                            checked = prefs.showRecommendations,
                            onCheckedChange = { value -> updatePrefs { it.copy(showRecommendations = value) } },
                            colors = switchColors()
                        )
                    }
                }

                item {
                    SettingRow("Autocategorizar con Jikan") {
                        Switch(
                            checked = prefs.autoCategorizeLibrary,
                            onCheckedChange = { value -> updatePrefs { it.copy(autoCategorizeLibrary = value) } },
                            colors = switchColors()
                        )
                    }
                }

                item {
                    SettingRow("Actualizar extensiones automáticamente") {
                        Switch(
                            checked = prefs.autoUpdateExtensions,
                            onCheckedChange = { value -> updatePrefs { it.copy(autoUpdateExtensions = value) } },
                            colors = switchColors()
                        )
                    }
                }

                item {
                    SettingRow("Actualizar biblioteca automáticamente") {
                        Switch(
                            checked = prefs.autoUpdateLibrary,
                            onCheckedChange = { value -> updatePrefs { it.copy(autoUpdateLibrary = value) } },
                            colors = switchColors()
                        )
                    }
                }

                item {
                    SettingRow("Actualizar biblioteca al abrir") {
                        Switch(
                            checked = prefs.updateLibraryOnStartup,
                            onCheckedChange = { value -> updatePrefs { it.copy(updateLibraryOnStartup = value) } },
                            colors = switchColors()
                        )
                    }
                }

                item {
                    SettingRow("Intervalo de actualización") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            listOf(6, 12, 24, 48).forEach { hours ->
                                QuickChip("${hours}h", prefs.libraryUpdateIntervalHours == hours) {
                                    updatePrefs { it.copy(libraryUpdateIntervalHours = hours) }
                                }
                            }
                        }
                    }
                }

                item {
                    SettingRow("Buscar actualizaciones ahora") {
                        Button(
                            onClick = { DesktopLibraryUpdater.runNow() },
                            colors = ButtonDefaults.buttonColors(containerColor = MoreRed),
                            shape = RoundedCornerShape(17.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.width(118.dp).height(34.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(Icons.Default.Refresh, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Actualizar",
                                    color = Color.White,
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
                }

                item {
                    SettingRow("Mostrar contenido NSFW") {
                        Switch(
                            checked = prefs.showNsfw,
                            onCheckedChange = { value -> updatePrefs { it.copy(showNsfw = value) } },
                            colors = switchColors()
                        )
                    }
                }

                item {
                    SettingRow("Idioma del contenido") {
                        Box {
                            Row(
                                modifier = Modifier
                                    .height(34.dp)
                                    .widthIn(min = 78.dp, max = 132.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF222222))
                                    .clickable { showLangMenu = true }
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    selectedLangLabel,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("▾", color = Color.Gray, fontSize = 12.sp)
                            }
                            DropdownMenu(
                                expanded = showLangMenu,
                                onDismissRequest = { showLangMenu = false }
                            ) {
                                languages.forEach { lang ->
                                    DropdownMenuItem(
                                        text = { Text(lang.second, color = if (prefs.extensionLang == lang.first) Color(0xFFFF4D4D) else Color.White) },
                                        onClick = {
                                            updatePrefs { it.copy(extensionLang = lang.first) }
                                            showLangMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(8.dp)); SectionHeader("Información") }

                item {
                    SettingRow("Versión") {
                        SettingValueText("1.0.0-alpha (Fase 4)")
                    }
                }
                item {
                    SettingRow("Platform") {
                        SettingValueText("Compose Multiplatform Desktop")
                    }
                }
                item {
                    SettingRow("Basado en") {
                        SettingValueText("Aniyomi / Mihon (Tachiyomi fork)", color = Color(0xFFFF4D4D), bold = true)
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }

        infoDialog?.let { dialog ->
            InfoDialog(dialog, onDismiss = { infoDialog = null })
        }

        if (showPlayerSettings) {
            PlayerSettingsDialog(
                skipSeconds = prefs.openingSkipSeconds,
                onSkipSecondsChange = { seconds ->
                    updatePrefs { it.copy(openingSkipSeconds = seconds.coerceIn(5, 300)) }
                },
                onDismiss = { showPlayerSettings = false },
            )
        }
    }

    @Composable
    private fun SectionHeader(text: String) {
        Text(
            text,
            color = MorePink,
            fontSize = 13.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(vertical = 4.dp)
        )
    }

    @Composable
    private fun MoreRow(label: String, icon: ImageVector, onClick: () -> Unit) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = Color(0xFFFF2D7A), modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(22.dp))
            Text(
                label,
                color = Color.White,
                fontSize = 16.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }

    @Composable
    private fun SettingSwitchRow(
        title: String,
        subtitle: String,
        icon: ImageVector,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = Color(0xFFFF2D7A), modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    color = Color.White,
                    fontSize = 16.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    color = Color(0xFFB8AAB0),
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(14.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = switchColors()
            )
        }
    }

    @Composable
    private fun SettingRow(label: String, trailing: @Composable () -> Unit) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MoreSurface)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                color = Color.White,
                fontSize = 14.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            trailing()
        }
    }

    @Composable
    private fun QuickChip(text: String, selected: Boolean, onClick: () -> Unit) {
        Box(
            modifier = Modifier
                .height(34.dp)
                .widthIn(min = 82.dp, max = 118.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(if (selected) MoreRed else Color(0xFF222222))
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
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
    private fun SettingValueText(text: String, color: Color = Color.Gray, bold: Boolean = false) {
        Text(
            text,
            color = color,
            fontSize = 13.sp,
            lineHeight = 15.sp,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 260.dp),
        )
    }

    @Composable
    private fun switchColors() = SwitchDefaults.colors(
        checkedThumbColor = Color.White,
        checkedTrackColor = MoreRed,
        uncheckedThumbColor = Color(0xFFB8AAB0),
        uncheckedTrackColor = Color(0xFF3A3035)
    )
}

@Composable
private fun InfoDialog(dialog: InfoDialogState, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF111111),
        title = {
            Text(
                dialog.title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                dialog.lines.forEach { line ->
                    Text(
                        line,
                        color = Color(0xFFB8AAB0),
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dialog.actions.forEach { action ->
                    DialogActionButton(action.label, color = MoreRed) {
                        action.action()
                        onDismiss()
                    }
                }
                dialog.actionLabel?.let { label ->
                    DialogActionButton(label, color = MoreRed) {
                        dialog.action?.invoke()
                        onDismiss()
                    }
                }
                DialogActionButton("Cerrar", color = Color.Gray, onClick = onDismiss)
            }
        },
    )
}

@Composable
private fun DialogActionButton(text: String, color: Color, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier.heightIn(min = 36.dp).widthIn(min = 72.dp, max = 128.dp),
    ) {
        Text(
            text,
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            lineHeight = 13.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PlayerSettingsDialog(
    skipSeconds: Int,
    onSkipSecondsChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF111111),
        title = {
            Text("Ajustes del reproductor", color = Color.White, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    "Salto de opening/ending",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StepButton("-10") { onSkipSecondsChange(skipSeconds - 10) }
                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .width(84.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MoreRed),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "+${skipSeconds} s",
                            color = Color.White,
                            fontSize = 13.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    StepButton("+10") { onSkipSecondsChange(skipSeconds + 10) }
                }
                Text(
                    "Este valor cambia el botón rojo del reproductor.",
                    color = Color(0xFFB8AAB0),
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Listo", color = MoreRed, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
private fun StepButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .width(62.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(Color(0xFF222222))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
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

private fun File.folderSize(): Long {
    if (!exists()) return 0L
    if (isFile) return length()
    return walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes / 1024.0
    var unit = units.first()
    for (next in units) {
        unit = next
        if (value < 1024 || next == units.last()) break
        value /= 1024.0
    }
    return "%.1f %s".format(value, unit)
}

private fun openFile(file: File) {
    runCatching {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().open(file)
        }
    }
}

private fun chooseBackupSaveFile(): File? {
    val defaultName = "kitsu-x-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))}.tachibk"
    return FileDialog(null as Frame?, "Exportar backup", FileDialog.SAVE).run {
        file = defaultName
        isVisible = true
        val selectedFile = file ?: return@run null
        val selectedDir = directory ?: return@run null
        File(selectedDir, selectedFile).let { if (it.extension == "tachibk") it else File(it.parentFile, "${it.name}.tachibk") }
    }
}

private fun chooseBackupOpenFile(): File? {
    return FileDialog(null as Frame?, "Restaurar backup", FileDialog.LOAD).run {
        file = "*.tachibk"
        isVisible = true
        val selectedFile = file ?: return@run null
        val selectedDir = directory ?: return@run null
        File(selectedDir, selectedFile)
    }
}

private fun exportDesktopBackup(target: File) {
    val baseDir = JvmExtensionManager.baseDir
    target.parentFile?.mkdirs()
    ZipOutputStream(FileOutputStream(target)).use { zip ->
        addBackupFile(zip, File(baseDir, "db/tachiyomi.db"), "db/tachiyomi.db")
        addBackupFile(zip, File(baseDir, "db/tachiyomi.animedb"), "db/tachiyomi.animedb")
        addBackupFile(zip, File(baseDir, "prefs.json"), "prefs.json")
        addBackupFile(zip, File(baseDir, "repos.json"), "repos.json")
        addBackupFile(zip, File(baseDir, "installed.json"), "installed.json")
        addBackupDir(zip, File(baseDir, "ext-meta"), "ext-meta")
        addBackupDir(zip, File(baseDir, "ext-settings"), "ext-settings")
        addBackupDir(zip, File(baseDir, "shared_prefs"), "shared_prefs")
    }
}

private fun restoreDesktopBackup(source: File) {
    require(source.exists() && source.isFile) { "El archivo de backup no existe." }
    require(source.extension == "tachibk") { "Selecciona un archivo .tachibk válido." }

    val baseDir = JvmExtensionManager.baseDir.canonicalFile
    ZipInputStream(FileInputStream(source)).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
            if (!entry.isDirectory) {
                val output = File(baseDir, entry.name).canonicalFile
                require(output.path.startsWith(baseDir.path + File.separator)) { "Backup inválido: ruta insegura." }
                output.parentFile?.mkdirs()
                FileOutputStream(output).use { out -> zip.copyTo(out) }
            }
            zip.closeEntry()
            entry = zip.nextEntry
        }
    }
}

private fun addBackupDir(zip: ZipOutputStream, dir: File, entryPrefix: String) {
    if (!dir.exists()) return
    dir.walkTopDown()
        .filter { it.isFile }
        .forEach { file ->
            val relative = file.relativeTo(dir).invariantSeparatorsPath
            addBackupFile(zip, file, "$entryPrefix/$relative")
        }
}

private fun addBackupFile(zip: ZipOutputStream, file: File, entryName: String) {
    if (!file.exists() || !file.isFile) return
    zip.putNextEntry(ZipEntry(entryName))
    FileInputStream(file).use { input -> input.copyTo(zip) }
    zip.closeEntry()
}

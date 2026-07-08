package screens

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import coil3.compose.AsyncImage
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.source.PreferenceScreen
import extensions.ExtensionWithMeta
import extensions.JvmExtensionLoader
import extensions.JvmExtensionManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import androidx.preference.*

sealed interface SettingsDialogScreen {
    object ExtensionInfo : SettingsDialogScreen
    data class SourcePreferences(val extPkg: String, val sourceName: String, val source: Any) : SettingsDialogScreen
}

private val KitsuSettingsRed = Color(0xFFE50914)
@Composable
fun ExtensionSettingsDialog(
    ext: ExtensionWithMeta,
    onDismiss: () -> Unit,
    onUninstall: () -> Unit
) {
    var currentScreen by remember { mutableStateOf<SettingsDialogScreen>(SettingsDialogScreen.ExtensionInfo) }
    
    // Loaded instances of this extension package
    val animeSources = remember(ext.ext.pkg) { JvmExtensionLoader.getAnimeSources(ext.ext.pkg) }
    val mangaSources = remember(ext.ext.pkg) { JvmExtensionLoader.getMangaSources(ext.ext.pkg) }
    val totalSources = remember(animeSources, mangaSources) { animeSources + mangaSources }

    // Dialog card layout
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F0F0F)),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF222222)),
            modifier = Modifier.width(460.dp).height(580.dp)
        ) {
            when (val screen = currentScreen) {
                is SettingsDialogScreen.ExtensionInfo -> {
                    ExtensionInfoView(
                        ext = ext,
                        sources = totalSources,
                        onUninstall = onUninstall,
                        onClose = onDismiss,
                        onOpenSettings = { name, src ->
                            currentScreen = SettingsDialogScreen.SourcePreferences(ext.ext.pkg, name, src)
                        }
                    )
                }
                is SettingsDialogScreen.SourcePreferences -> {
                    SourcePreferencesView(
                        extPkg = screen.extPkg,
                        sourceName = screen.sourceName,
                        source = screen.source,
                        onBack = { currentScreen = SettingsDialogScreen.ExtensionInfo }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtensionInfoView(
    ext: ExtensionWithMeta,
    sources: List<Any>,
    onUninstall: () -> Unit,
    onClose: () -> Unit,
    onOpenSettings: (String, Any) -> Unit
) {
    val globalPrefs = remember { getGlobalPrefs() }
    var incognito by remember(ext.ext.pkg) {
        mutableStateOf(globalPrefs.getBoolean("incognito_${ext.ext.pkg}", false))
    }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        // Top Close Title
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Información de la extensión",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onClose) {
                Text("Cerrar", color = KitsuSettingsRed)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Center Profile / Icon
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AsyncImage(
                model = ext.iconUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1E1E1E))
                    .border(1.dp, Color(0xFF333333), RoundedCornerShape(12.dp))
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = ext.ext.name,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = ext.ext.pkg,
                color = Color.Gray,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            
            // Version & Language Badge Row
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("v${ext.ext.version}", color = Color.LightGray, fontSize = 13.sp)
                Box(modifier = Modifier.width(1.dp).height(12.dp).background(Color(0xFF333333)))
                Text(
                    text = when (ext.ext.lang.lowercase()) {
                        "es" -> "Español"
                        "en" -> "Inglés"
                        "all" -> "Multilingüe"
                        else -> ext.ext.lang.uppercase()
                    },
                    color = Color.LightGray,
                    fontSize = 13.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Uninstall and App Info buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onUninstall,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF4D4D)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFF4D4D).copy(alpha = 0.5f)),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Desinstalar", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF4D4D), contentColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1.2f)
            ) {
                Text("Información de la aplicación", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = Color(0xFF222222))
        Spacer(modifier = Modifier.height(12.dp))

        // Incognito Mode Spects Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    val newIncognito = !incognito
                    incognito = newIncognito
                    globalPrefs.edit().putBoolean("incognito_${ext.ext.pkg}", newIncognito).apply()
                }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Chrome Incognito spectacles shape drawn via Canvas
            Canvas(modifier = Modifier.size(24.dp)) {
                // Two circle lenses
                drawCircle(color = Color(0xFFFF4D4D), radius = 5f, center = androidx.compose.ui.geometry.Offset(6f, 14f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
                drawCircle(color = Color(0xFFFF4D4D), radius = 5f, center = androidx.compose.ui.geometry.Offset(18f, 14f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
                // Bridge
                drawLine(color = Color(0xFFFF4D4D), start = androidx.compose.ui.geometry.Offset(9f, 14f), end = androidx.compose.ui.geometry.Offset(15f, 14f), strokeWidth = 2f)
                // Sides
                drawLine(color = Color(0xFFFF4D4D), start = androidx.compose.ui.geometry.Offset(2f, 14f), end = androidx.compose.ui.geometry.Offset(4f, 10f), strokeWidth = 2f)
                drawLine(color = Color(0xFFFF4D4D), start = androidx.compose.ui.geometry.Offset(22f, 14f), end = androidx.compose.ui.geometry.Offset(20f, 10f), strokeWidth = 2f)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Modo incógnito", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "Pausa el historial de lectura para el contenido de la extensión",
                    color = Color.Gray,
                    fontSize = 11.sp,
                    lineHeight = 14.sp
                )
            }
            Switch(
                checked = incognito,
                onCheckedChange = { value ->
                    incognito = value
                    globalPrefs.edit().putBoolean("incognito_${ext.ext.pkg}", value).apply()
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Color(0xFFFF4D4D)
                )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = Color(0xFF222222))
        Spacer(modifier = Modifier.height(10.dp))

        // Sources list
        Text(
            text = "FUENTES",
            color = Color.Gray,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(sources) { src ->
                val sourceId = getSourceId(src)
                val sourceName = getSourceName(src)
                val sourceLang = getSourceLang(src)
                val isConfigurable = (src is ConfigurableSource || src is ConfigurableAnimeSource)
                val hasKitsuPlayerSettings = src is eu.kanade.tachiyomi.animesource.AnimeSource

                var isSourceEnabled by remember(sourceId) {
                    mutableStateOf(globalPrefs.getBoolean("source_enabled_$sourceId", true))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = sourceName,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = sourceLang.uppercase(),
                            color = Color.Gray,
                            fontSize = 11.sp
                        )
                    }

                    if (isConfigurable || hasKitsuPlayerSettings) {
                        IconButton(onClick = { onOpenSettings(sourceName, src) }) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = KitsuSettingsRed
                            )
                        }
                    }

                    Switch(
                        checked = isSourceEnabled,
                        onCheckedChange = { valState ->
                            isSourceEnabled = valState
                            globalPrefs.edit().putBoolean("source_enabled_$sourceId", valState).apply()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = KitsuSettingsRed
                        )
                    )
                }
            }
        }
    }
}

sealed interface SettingItem {
    data class CategoryHeader(val title: String) : SettingItem
    data class PrefItem(val pref: Preference) : SettingItem
}

@Composable
private fun SourcePreferencesView(
    extPkg: String,
    sourceName: String,
    source: Any,
    onBack: () -> Unit
) {
    val context = remember { Injekt.get<Application>() }
    val prefs = remember(source) { getSourcePrefs(source) }
    
    // Track token to force reload all states on saving in dialogs
    var reloadPrefsToken by remember { mutableStateOf(0) }

    // Dialog state for dialog preferences
    var activeListPref by remember { mutableStateOf<ListPreference?>(null) }
    var activeTextPref by remember { mutableStateOf<EditTextPreference?>(null) }
    var showPreferredPlayerDialog by remember { mutableStateOf(false) }
    val sourceId = remember(source) { getSourceId(source) }
    val isAnimeSource = source is eu.kanade.tachiyomi.animesource.AnimeSource
    var preferredPlayer by remember(extPkg, sourceId, reloadPrefsToken) {
        mutableStateOf(JvmExtensionManager.getPreferredPlayer(extPkg, sourceId))
    }

    // Populate PreferenceScreen from the extension's functional code!
    val itemsToRender = remember(source, reloadPrefsToken) {
        val screen = PreferenceScreen(context)
        try {
            if (source is ConfigurableSource) {
                source.setupPreferenceScreen(screen)
            } else if (source is ConfigurableAnimeSource) {
                source.setupPreferenceScreen(screen)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        val list = mutableListOf<SettingItem>()
        for (pref in screen.getPreferences()) {
            if (pref is PreferenceCategory) {
                list.add(SettingItem.CategoryHeader(pref.title?.toString() ?: "Categoría"))
                for (child in pref.getPreferences()) {
                    list.add(SettingItem.PrefItem(child))
                }
            } else {
                list.add(SettingItem.PrefItem(pref))
            }
        }
        list
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Back toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF141414))
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = sourceName,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            if (isAnimeSource) {
                item {
                    PreferenceLikeRow(
                        title = "Reproductor preferido",
                        summary = "Se usará por defecto si ese servidor aparece al resolver el episodio.",
                        value = preferredPlayer.ifBlank { "Automático" },
                        onClick = { showPreferredPlayerDialog = true }
                    )
                    HorizontalDivider(color = Color(0xFF1C1C1C))
                }
            }
            items(itemsToRender) { item ->
                when (item) {
                    is SettingItem.CategoryHeader -> {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = item.title.uppercase(),
                            color = KitsuSettingsRed,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                    is SettingItem.PrefItem -> {
                        val pref = item.pref
                        val key = pref.key ?: ""
                        
                        val currentValue = remember(key, reloadPrefsToken) {
                            if (pref is CheckBoxPreference || pref is SwitchPreferenceCompat) {
                                prefs.getBoolean(key, pref.getDefaultValue() as? Boolean ?: false)
                            } else {
                                prefs.getString(key, pref.getDefaultValue() as? String ?: "") ?: ""
                            }
                        }

                        PreferenceRow(
                            pref = pref,
                            currentValue = currentValue,
                            onClick = {
                                if (pref is ListPreference) {
                                    activeListPref = pref
                                } else if (pref is EditTextPreference) {
                                    activeTextPref = pref
                                } else if (pref is CheckBoxPreference || pref is SwitchPreferenceCompat) {
                                    val newBool = !(currentValue as? Boolean ?: false)
                                    val ok = pref.onPreferenceChangeListener?.onPreferenceChange(pref, newBool) ?: true
                                    if (ok) {
                                        prefs.edit().putBoolean(key, newBool).apply()
                                        reloadPrefsToken++
                                    }
                                }
                            },
                            onToggle = { newBool ->
                                val ok = pref.onPreferenceChangeListener?.onPreferenceChange(pref, newBool) ?: true
                                if (ok) {
                                    prefs.edit().putBoolean(key, newBool).apply()
                                    reloadPrefsToken++
                                }
                            }
                        )
                        HorizontalDivider(color = Color(0xFF1C1C1C))
                    }
                }
            }
        }
    }

    // ListPreference single-select Dialog
    activeListPref?.let { pref ->
        val key = pref.key ?: ""
        val entries = pref.entries ?: emptyArray()
        val entryValues = pref.entryValues ?: emptyArray()
        val currentValue = prefs.getString(key, pref.getDefaultValue() as? String ?: "") ?: ""

        Dialog(onDismissRequest = { activeListPref = null }) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2D2D2D)),
                modifier = Modifier.fillMaxWidth(0.9f).padding(16.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = pref.title?.toString() ?: "Seleccionar opción",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                        items(entries.size) { index ->
                            val entryLabel = entries[index].toString()
                            val entryValue = entryValues[index].toString()
                            val isSelected = (entryValue == currentValue)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val ok = pref.onPreferenceChangeListener?.onPreferenceChange(pref, entryValue) ?: true
                                        if (ok) {
                                            prefs.edit().putString(key, entryValue).apply()
                                            reloadPrefsToken++
                                        }
                                        activeListPref = null
                                    }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        val ok = pref.onPreferenceChangeListener?.onPreferenceChange(pref, entryValue) ?: true
                                        if (ok) {
                                            prefs.edit().putString(key, entryValue).apply()
                                            reloadPrefsToken++
                                        }
                                        activeListPref = null
                                    },
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = KitsuSettingsRed,
                                        unselectedColor = Color.Gray
                                    )
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = entryLabel,
                                    color = Color.White,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { activeListPref = null }) {
                            Text("Cancelar", color = KitsuSettingsRed, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // EditTextPreference edit Dialog
    activeTextPref?.let { pref ->
        val key = pref.key ?: ""
        val currentValue = prefs.getString(key, pref.getDefaultValue() as? String ?: "") ?: ""
        var textInput by remember { mutableStateOf(currentValue) }

        Dialog(onDismissRequest = { activeTextPref = null }) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2D2D2D)),
                modifier = Modifier.fillMaxWidth(0.9f).padding(16.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = pref.title?.toString() ?: "Editar valor",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = KitsuSettingsRed,
                            unfocusedBorderColor = Color.Gray,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { activeTextPref = null }) {
                            Text("Cancelar", color = Color.Gray)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(
                            onClick = {
                                val ok = pref.onPreferenceChangeListener?.onPreferenceChange(pref, textInput) ?: true
                                if (ok) {
                                    prefs.edit().putString(key, textInput).apply()
                                    reloadPrefsToken++
                                }
                                activeTextPref = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = KitsuSettingsRed)
                        ) {
                            Text("Aceptar", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showPreferredPlayerDialog) {
        var input by remember(showPreferredPlayerDialog) { mutableStateOf(preferredPlayer) }
        Dialog(onDismissRequest = { showPreferredPlayerDialog = false }) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2D2D2D)),
                modifier = Modifier.fillMaxWidth(0.9f).padding(16.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Reproductor preferido",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Escribe el nombre del servidor tal como aparece en el reproductor. Si no está disponible, se usará el preferido de la fuente.",
                        color = Color.Gray,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        placeholder = { Text("Automático", color = Color(0xFF777777)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = KitsuSettingsRed,
                            unfocusedBorderColor = Color.Gray,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                JvmExtensionManager.savePreferredPlayer(extPkg, sourceId, "")
                                preferredPlayer = ""
                                reloadPrefsToken++
                                showPreferredPlayerDialog = false
                            }
                        ) {
                            Text("Limpiar", color = Color.Gray)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(onClick = { showPreferredPlayerDialog = false }) {
                            Text("Cancelar", color = Color.Gray)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                JvmExtensionManager.savePreferredPlayer(extPkg, sourceId, input)
                                preferredPlayer = input.trim()
                                reloadPrefsToken++
                                showPreferredPlayerDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = KitsuSettingsRed)
                        ) {
                            Text("Guardar", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreferenceLikeRow(
    title: String,
    summary: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = summary,
                color = Color.Gray,
                fontSize = 12.sp,
                lineHeight = 15.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                color = KitsuSettingsRed,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Default.Settings,
            contentDescription = null,
            tint = KitsuSettingsRed,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun PreferenceRow(
    pref: Preference,
    currentValue: Any?,
    onClick: () -> Unit,
    onToggle: ((Boolean) -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = pref.title?.toString() ?: "",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            
            val summary = pref.summary?.toString()
            if (!summary.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = summary,
                    color = Color.Gray,
                    fontSize = 12.sp,
                    lineHeight = 15.sp
                )
            }
            
            // Under-title value display
            if (pref is ListPreference) {
                val entries = pref.entries
                val entryValues = pref.entryValues
                val label = remember(currentValue, entries, entryValues) {
                    if (entries != null && entryValues != null) {
                        val idx = entryValues.indexOfFirst { it.toString() == currentValue?.toString() }
                        if (idx in entries.indices) entries[idx].toString() else null
                    } else null
                } ?: currentValue?.toString() ?: ""
                
                if (label.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = label,
                        color = KitsuSettingsRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else if (pref is EditTextPreference) {
                val txt = currentValue?.toString() ?: ""
                if (txt.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = txt,
                        color = KitsuSettingsRed,
                        fontSize = 12.sp
                    )
                }
            }
        }

        if (onToggle != null && (pref is CheckBoxPreference || pref is SwitchPreferenceCompat)) {
            val isChecked = currentValue as? Boolean ?: false
            Switch(
                checked = isChecked,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = KitsuSettingsRed
                )
            )
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────
// Internal Helper Methods to parse types and fetch preferences
// ──────────────────────────────────────────────────────────────────────────

private fun getSourcePrefs(source: Any): SharedPreferences {
    val appContext = Injekt.get<Application>()
    val key = when (source) {
        is ConfigurableSource -> "source_${source.id}"
        is ConfigurableAnimeSource -> "source_${source.id}"
        else -> "source_default"
    }
    return appContext.getSharedPreferences(key, Context.MODE_PRIVATE)
}

private fun getGlobalPrefs(): SharedPreferences {
    return Injekt.get<Application>().getSharedPreferences("extension_global_settings", Context.MODE_PRIVATE)
}

private fun getSourceId(src: Any): Long {
    return when (src) {
        is ConfigurableSource -> src.id
        is ConfigurableAnimeSource -> src.id
        is eu.kanade.tachiyomi.source.MangaSource -> src.id
        is eu.kanade.tachiyomi.animesource.AnimeSource -> src.id
        else -> 0L
    }
}

private fun getSourceName(src: Any): String {
    return when (src) {
        is eu.kanade.tachiyomi.source.MangaSource -> src.name
        is eu.kanade.tachiyomi.animesource.AnimeSource -> src.name
        else -> "Unknown Source"
    }
}

private fun getSourceLang(src: Any): String {
    return when (src) {
        is eu.kanade.tachiyomi.source.MangaSource -> src.lang
        is eu.kanade.tachiyomi.animesource.AnimeSource -> src.lang
        else -> "all"
    }
}

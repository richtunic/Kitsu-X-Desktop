package screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import java.awt.Desktop
import java.net.URI

private val AboutPink = Color(0xFFFF2D7A)
private val AboutRed = Color(0xFFE50914)
private val AboutSurface = Color(0xFF101010)
private val AboutMuted = Color(0xFFB8AAB0)

class AboutScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        var dialog by remember { mutableStateOf<Pair<String, List<String>>?>(null) }

        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(88.dp).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { navigator.pop() }, modifier = Modifier.size(42.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(14.dp))
                Text("Acerca de", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Medium)
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 34.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(
                            painter = painterResource("kitsux-logo.png"),
                            contentDescription = "Kitsu X",
                            modifier = Modifier
                                .width(260.dp)
                                .height(210.dp),
                            contentScale = ContentScale.Fit,
                        )
                        Text(
                            "Desktop",
                            color = AboutRed,
                            fontSize = 14.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                item { HorizontalDivider(color = Color(0xFF242024)) }
                item {
                    AboutRow(
                        title = "Versión",
                        subtitle = "1.0.0-alpha",
                        icon = Icons.Default.Info,
                        trailing = "Desktop",
                    )
                }
                item {
                    AboutRow(
                        title = "Buscar actualizaciones",
                        subtitle = "Abrir releases del proyecto",
                        icon = Icons.Default.Refresh,
                    ) {
                        openUrl("https://github.com/richtunic/Kitsu-X/releases")
                    }
                }
                item {
                    AboutRow(
                        title = "Novedades",
                        subtitle = "Historial de cambios y versiones",
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                    ) {
                        openUrl("https://github.com/richtunic/Kitsu-X/releases")
                    }
                }
                item {
                    AboutRow(
                        title = "Ayudar a traducir",
                        subtitle = "Colaborar desde GitHub",
                        icon = Icons.Default.Favorite,
                    ) {
                        openUrl("https://github.com/richtunic/Kitsu-X")
                    }
                }
                item {
                    AboutRow(
                        title = "Licencias de código abierto",
                        subtitle = "Componentes principales usados por Desktop",
                        icon = Icons.Default.Code,
                    ) {
                        dialog = "Licencias de código abierto" to listOf(
                            "Compose Multiplatform",
                            "Voyager",
                            "SQLDelight",
                            "OkHttp",
                            "Coil",
                            "VLCJ",
                            "Aniyomi / Mihon extension APIs",
                        )
                    }
                }
                item {
                    AboutRow(
                        title = "Ayuda y FAQ de GitHub",
                        subtitle = "Reportar errores o revisar documentación",
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                    ) {
                        openUrl("https://github.com/richtunic/Kitsu-X/issues")
                    }
                }
                item {
                    AboutRow(
                        title = "Política de privacidad",
                        subtitle = "Abrir información del proyecto",
                        icon = Icons.Default.PrivacyTip,
                    ) {
                        openUrl("https://github.com/richtunic/Kitsu-X")
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LinkPill("GitHub") { openUrl("https://github.com/richtunic/Kitsu-X") }
                        Spacer(Modifier.width(12.dp))
                        LinkPill("Issues") { openUrl("https://github.com/richtunic/Kitsu-X/issues") }
                    }
                }
            }
        }

        dialog?.let { (title, lines) ->
            AlertDialog(
                onDismissRequest = { dialog = null },
                containerColor = AboutSurface,
                title = { Text(title, color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        lines.forEach { line ->
                            Text(line, color = AboutMuted, fontSize = 13.sp, lineHeight = 15.sp)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { dialog = null }) {
                        Text("Cerrar", color = AboutRed, fontWeight = FontWeight.Bold)
                    }
                },
            )
        }
    }
}

@Composable
private fun AboutRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    trailing: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = AboutPink, modifier = Modifier.size(23.dp))
        Spacer(Modifier.width(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = Color.White,
                fontSize = 15.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                color = AboutMuted,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.let {
            Text(
                it,
                color = AboutMuted,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 160.dp),
            )
        } ?: Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = Color(0xFFE7D6DC), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun LinkPill(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(38.dp)
            .width(104.dp)
            .clip(RoundedCornerShape(19.dp))
            .background(AboutSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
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

private fun openUrl(url: String) {
    runCatching {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().browse(URI(url))
        }
    }
}

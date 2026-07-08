package screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import downloads.DesktopDownloadItem
import downloads.DesktopDownloadKind
import downloads.DesktopDownloadManager
import downloads.DesktopDownloadStatus
import java.awt.Desktop

private val DownloadRed = Color(0xFFE50914)
private val DownloadPink = Color(0xFFFF2D7A)
private val DownloadSurface = Color(0xFF101010)

class DownloadQueueScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val items by DesktopDownloadManager.items.collectAsState()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(Color.Black)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { navigator.pop() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    "Cola de descargas",
                    color = Color.White,
                    fontSize = 24.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            if (items.isEmpty()) {
                EmptyDownloads()
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 24.dp, top = 18.dp, end = 24.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items, key = { it.id }) { item ->
                        DownloadRow(item)
                    }
                }
            }
        }
    }

    @Composable
    private fun EmptyDownloads() {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                "No hay descargas en cola.",
                color = Color(0xFFD7CDD2),
                fontSize = 16.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Abre un capítulo y usa el botón de descarga.",
                color = Color(0xFF8F858A),
                fontSize = 13.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            )
        }
    }

    @Composable
    private fun DownloadRow(item: DesktopDownloadItem) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 112.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(DownloadSurface)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.title,
                    color = Color.White,
                    fontSize = 17.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    item.subtitle,
                    color = Color(0xFFB8AAB0),
                    fontSize = 13.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(item.status)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        progressText(item),
                        color = Color(0xFF8F858A),
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { item.progress.coerceIn(0f, 1f) },
                    color = DownloadRed,
                    trackColor = Color(0xFF303030),
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                )
                item.error?.takeIf { item.status == DesktopDownloadStatus.FAILED }?.let { error ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        error,
                        color = Color(0xFFFF8A8A),
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                when (item.status) {
                    DesktopDownloadStatus.DOWNLOADING, DesktopDownloadStatus.QUEUED -> {
                        QueueIconButton(Icons.Default.Cancel, "Cancelar") {
                            DesktopDownloadManager.cancel(item.id)
                        }
                    }
                    DesktopDownloadStatus.FAILED, DesktopDownloadStatus.CANCELED -> {
                        QueueIconButton(Icons.Default.Refresh, "Reintentar") {
                            DesktopDownloadManager.retry(item.id)
                        }
                        QueueIconButton(Icons.Default.Delete, "Eliminar") {
                            DesktopDownloadManager.remove(item.id)
                        }
                    }
                    DesktopDownloadStatus.COMPLETED -> {
                        QueueIconButton(Icons.Default.FolderOpen, "Abrir") {
                            DesktopDownloadManager.itemFolder(item)?.let(::openFolder)
                        }
                        QueueIconButton(Icons.Default.Delete, "Eliminar") {
                            DesktopDownloadManager.remove(item.id)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun StatusBadge(status: DesktopDownloadStatus) {
        val label = when (status) {
            DesktopDownloadStatus.QUEUED -> "En cola"
            DesktopDownloadStatus.DOWNLOADING -> "Descargando"
            DesktopDownloadStatus.COMPLETED -> "Completa"
            DesktopDownloadStatus.FAILED -> "Error"
            DesktopDownloadStatus.CANCELED -> "Cancelada"
        }
        val color = when (status) {
            DesktopDownloadStatus.COMPLETED -> Color(0xFF22A06B)
            DesktopDownloadStatus.FAILED, DesktopDownloadStatus.CANCELED -> Color(0xFFD64545)
            else -> DownloadPink
        }

        Box(
            modifier = Modifier
                .height(26.dp)
                .widthIn(min = 82.dp, max = 118.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(color.copy(alpha = 0.18f))
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                color = color,
                fontSize = 11.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    @Composable
    private fun QueueIconButton(icon: ImageVector, label: String, onClick: () -> Unit) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF1E1E1E))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = Color(0xFFE7D6DC), modifier = Modifier.size(20.dp))
        }
    }

    private fun progressText(item: DesktopDownloadItem): String {
        return when {
            item.kind == DesktopDownloadKind.MANGA_CHAPTER && item.total > 0 -> "${item.downloaded}/${item.total} páginas"
            item.kind == DesktopDownloadKind.ANIME_EPISODE && item.total > 1 -> "${formatBytes(item.downloaded.toLong())} / ${formatBytes(item.total.toLong())}"
            item.kind == DesktopDownloadKind.ANIME_EPISODE && item.status == DesktopDownloadStatus.COMPLETED -> "Archivo descargado"
            item.status == DesktopDownloadStatus.QUEUED -> "Esperando turno"
            else -> "Preparando descarga"
        }
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = listOf("B", "KB", "MB", "GB")
        var value = bytes.toDouble()
        var index = 0
        while (value >= 1024 && index < units.lastIndex) {
            value /= 1024.0
            index++
        }
        return if (index == 0) "${value.toLong()} ${units[index]}" else "%.1f %s".format(value, units[index])
    }

    private fun openFolder(file: java.io.File) {
        runCatching {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(file)
            }
        }
    }
}

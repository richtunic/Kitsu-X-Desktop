package screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import cafe.adriel.voyager.core.screen.Screen
import coil3.compose.AsyncImage
import services.DesktopLibraryUpdater
import services.LibraryUpdateItem
import services.LibraryUpdateItemStatus
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

private val UpdateRed = Color(0xFFE50914)
private val UpdateSurface = Color(0xFF101010)

class UpdateStatusScreen : Screen {

    @Composable
    override fun Content() {
        val report by DesktopLibraryUpdater.lastReport.collectAsState()
        val newItems = report.items
            .filter { it.status == LibraryUpdateItemStatus.SUCCESS && !it.contentTitle.isNullOrBlank() }
            .sortedByDescending { it.updateDate }
        val groupedItems = newItems.groupBy { itemDate(it.updateDate) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Actualizaciones",
                        color = Color.White,
                        fontSize = 28.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = reportSubtitle(report.startedAt, report.finishedAt, report.reason, report.isRunning),
                        color = Color.Gray,
                        fontSize = 13.sp,
                        lineHeight = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    onClick = { DesktopLibraryUpdater.runNow() },
                    enabled = !report.isRunning,
                    colors = ButtonDefaults.buttonColors(containerColor = UpdateRed),
                    contentPadding = PaddingValues(0.dp),
                    shape = RoundedCornerShape(17.dp),
                    modifier = Modifier.width(124.dp).height(34.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Default.Refresh, null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (report.isRunning) "Corriendo" else "Actualizar",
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

            Spacer(Modifier.height(18.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SummaryTile("Nuevos", newItems.size, Color(0xFF16A34A), modifier = Modifier.weight(1f))
                SummaryTile("Fallidas", report.failedCount, Color(0xFFDC2626), modifier = Modifier.weight(1f))
                SummaryTile("Omitidas", report.skippedCount, Color(0xFFF59E0B), modifier = Modifier.weight(1f))
            }

            if (report.isRunning) {
                Spacer(Modifier.height(14.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                    color = UpdateRed,
                    trackColor = Color(0xFF222222),
                )
            }

            Spacer(Modifier.height(18.dp))

            if (newItems.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No hay capítulos o episodios nuevos.",
                        color = Color.Gray,
                        fontSize = 15.sp,
                        lineHeight = 17.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                    groupedItems.forEach { (date, itemsForDate) ->
                        item(key = "header-${date}") {
                            DateHeader(dateLabel(date))
                        }
                        items(itemsForDate, key = { "${it.type}-${it.title}-${it.contentTitle}-${it.updateDate}" }) { item ->
                            UpdateResultRow(item)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun DateHeader(text: String) {
        Text(
            text = text,
            color = UpdateRed,
            fontSize = 13.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
        )
    }

    @Composable
    private fun SummaryTile(label: String, count: Int, color: Color, modifier: Modifier = Modifier) {
        Column(
            modifier = modifier
                .height(72.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(UpdateSurface)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = count.toString(),
                color = color,
                fontSize = 22.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = label,
                color = Color(0xFFB8B8B8),
                fontSize = 12.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    private fun UpdateResultRow(item: LibraryUpdateItem) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(UpdateSurface)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverThumb(item.coverUrl, item.title)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.contentTitle ?: item.message,
                    color = Color.White,
                    fontSize = 14.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.title,
                    color = Color.Gray,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${item.type} · ${item.sourceName}",
                    color = Color(0xFFB8B8B8),
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            TypePill(if (item.type == "Anime") "Episodio" else "Capítulo")
        }
    }

    @Composable
    private fun CoverThumb(coverUrl: String?, title: String) {
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(60.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF181818)),
            contentAlignment = Alignment.Center,
        ) {
            if (!coverUrl.isNullOrBlank()) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = "Sin\nportada",
                    color = Color(0xFF666666),
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    @Composable
    private fun TypePill(text: String) {
        Box(
            modifier = Modifier
                .height(28.dp)
                .width(82.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(UpdateRed.copy(alpha = 0.18f))
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = Color(0xFFFF8A8A),
                fontSize = 11.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    private fun itemDate(timestamp: Long): LocalDate {
        val safeTimestamp = timestamp.takeIf { it > 0L } ?: System.currentTimeMillis()
        return Instant.ofEpochMilli(safeTimestamp).atZone(ZoneId.systemDefault()).toLocalDate()
    }

    private fun dateLabel(date: LocalDate): String {
        val today = LocalDate.now()
        return when {
            date.isEqual(today) -> "Hoy"
            date.isEqual(today.minusDays(1)) -> "Ayer"
            else -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(
                Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant()),
            )
        }
    }

    private fun reportSubtitle(startedAt: Long, finishedAt: Long?, reason: String, running: Boolean): String {
        if (startedAt == 0L) return "Sin ejecución registrada"
        val format = SimpleDateFormat("HH:mm", Locale.getDefault())
        val whenText = if (finishedAt != null) format.format(Date(finishedAt)) else format.format(Date(startedAt))
        val state = if (running) "en curso" else "finalizada"
        val reasonText = reason.takeIf { it.isNotBlank() } ?: "manual"
        return "Última ejecución $state · $reasonText · $whenText"
    }
}

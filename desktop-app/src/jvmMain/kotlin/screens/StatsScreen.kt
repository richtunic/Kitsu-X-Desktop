package screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private val StatsPink = Color(0xFFFF2D7A)
private val StatsSurface = Color(0xFF101010)
private val StatsMuted = Color(0xFFB8AAB0)

class StatsScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val getLibraryAnime = remember { Injekt.get<GetLibraryAnime>() }
        val getLibraryManga = remember { Injekt.get<GetLibraryManga>() }
        val animeList by getLibraryAnime.subscribe().collectAsState(initial = emptyList())
        val mangaList by getLibraryManga.subscribe().collectAsState(initial = emptyList())
        var selectedTab by remember { mutableStateOf(0) }

        val animeStats = remember(animeList) {
            MediaStats(
                following = animeList.size.toLong(),
                started = animeList.count { it.hasStarted }.toLong(),
                totalItems = animeList.sumOf { it.totalCount },
                completedItems = animeList.sumOf { it.seenCount },
                pendingItems = animeList.sumOf { it.unseenCount.coerceAtLeast(0) },
                bookmarked = animeList.count { it.hasBookmarks }.toLong(),
            )
        }
        val mangaStats = remember(mangaList) {
            MediaStats(
                following = mangaList.size.toLong(),
                started = mangaList.count { it.hasStarted }.toLong(),
                totalItems = mangaList.sumOf { it.totalChapters },
                completedItems = mangaList.sumOf { it.readCount },
                pendingItems = mangaList.sumOf { it.unreadCount.coerceAtLeast(0) },
                bookmarked = mangaList.count { it.hasBookmarks }.toLong(),
            )
        }
        val stats = if (selectedTab == 0) animeStats else mangaStats
        val itemLabel = if (selectedTab == 0) "Episodios" else "Capítulos"
        val doneLabel = if (selectedTab == 0) "Vistos" else "Leídos"

        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(88.dp).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { navigator.pop() }, modifier = Modifier.size(42.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(14.dp))
                Text("Estadísticas", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Medium)
            }

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Black,
                contentColor = StatsPink,
                indicator = { positions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(positions[selectedTab]).height(3.dp),
                        color = StatsPink,
                    )
                },
            ) {
                listOf("Anime", "Manga").forEachIndexed { index, label ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                label,
                                color = if (selectedTab == index) StatsPink else Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
            HorizontalDivider(color = Color(0xFF2A252A))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 24.dp,
                    end = 24.dp,
                    top = 8.dp,
                    bottom = 32.dp,
                ),
            ) {
                item { SectionTitle("Resumen") }
                item {
                    StatsPanel {
                        StatItem(stats.following.asLabel(), "Siguiendo", Icons.Default.Bookmark)
                        StatItem("N/D", "Duración de reproducción", Icons.Default.AccessTime)
                        StatItem(stats.completedItems.asLabel(), doneLabel, Icons.AutoMirrored.Filled.MenuBook)
                    }
                }
                item { SectionTitle("Títulos") }
                item {
                    StatsPanel {
                        StatText(stats.following.asLabel(), "Actualizados de forma global")
                        StatText(stats.started.asLabel(), "Empezados")
                        StatText("0", "En el dispositivo")
                    }
                }
                item { SectionTitle(itemLabel) }
                item {
                    StatsPanel {
                        StatText(stats.totalItems.asLabel(), "En total")
                        StatText(stats.completedItems.asLabel(), doneLabel)
                        StatText(stats.pendingItems.asLabel(), "Pendientes")
                    }
                }
                item { SectionTitle("Con seguimiento") }
                item {
                    StatsPanel {
                        StatText("0", "En servicios de seguimiento")
                        StatText("N/D", "Puntuación media")
                        StatText(stats.bookmarked.asLabel(), "Marcados")
                    }
                }
            }
        }
    }
}

private data class MediaStats(
    val following: Long,
    val started: Long,
    val totalItems: Long,
    val completedItems: Long,
    val pendingItems: Long,
    val bookmarked: Long,
)

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        color = Color.White,
        fontSize = 18.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun StatsPanel(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(116.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(StatsSurface)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
        content = content,
    )
}

@Composable
private fun RowScope.StatItem(value: String, label: String, icon: ImageVector) {
    Column(
        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            value,
            color = Color(0xFFE7D6DC),
            fontSize = 25.sp,
            lineHeight = 27.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            label,
            color = StatsMuted,
            fontSize = 14.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(12.dp))
        Icon(icon, null, tint = StatsPink, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun RowScope.StatText(value: String, label: String) {
    Column(
        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            value,
            color = Color(0xFFE7D6DC),
            fontSize = 18.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            label,
            color = StatsMuted,
            fontSize = 13.sp,
            lineHeight = 15.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun Long.asLabel(): String = if (this < 0) "0" else toString()

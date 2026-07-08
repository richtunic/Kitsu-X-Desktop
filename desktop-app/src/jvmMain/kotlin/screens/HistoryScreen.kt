package screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.entries.manga.repository.MangaRepository
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlinx.coroutines.flow.collectLatest

data class HistoryEntry(
    val id: Long,
    val title: String,
    val thumbnailUrl: String?,
    val description: String?,
    val isAnime: Boolean,
    val sourceId: Long,
    val entryUrl: String,
    val subtitle: String
)

class HistoryScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val animeRepo = remember { Injekt.get<AnimeRepository>() }
        val mangaRepo = remember { Injekt.get<MangaRepository>() }

        var animeList by remember { mutableStateOf<List<Anime>>(emptyList()) }
        var mangaList by remember { mutableStateOf<List<Manga>>(emptyList()) }
        var searchQuery by remember { mutableStateOf("") }

        // Collect library items as history proxies (favorited = in library)
        LaunchedEffect(Unit) {
            animeRepo.getLibraryAnimeAsFlow().collectLatest { list ->
                animeList = list.map { it.anime }
            }
        }
        LaunchedEffect(Unit) {
            mangaRepo.getLibraryMangaAsFlow().collectLatest { list ->
                mangaList = list.map { it.manga }
            }
        }

        val allEntries = remember(animeList, mangaList) {
            val a = animeList.map { anime ->
                HistoryEntry(
                    id = anime.id,
                    title = anime.title,
                    thumbnailUrl = anime.thumbnailUrl,
                    description = anime.description,
                    isAnime = true,
                    sourceId = anime.source,
                    entryUrl = anime.url,
                    subtitle = "Anime · ${anime.genre?.take(2)?.joinToString(", ") ?: "Unknown"}"
                )
            }
            val m = mangaList.map { manga ->
                HistoryEntry(
                    id = manga.id,
                    title = manga.title,
                    thumbnailUrl = manga.thumbnailUrl,
                    description = manga.description,
                    isAnime = false,
                    sourceId = manga.source,
                    entryUrl = manga.url,
                    subtitle = "Manga · ${manga.genre?.take(2)?.joinToString(", ") ?: "Unknown"}"
                )
            }
            (a + m).sortedBy { it.title }
        }

        val filtered = remember(allEntries, searchQuery) {
            if (searchQuery.isBlank()) allEntries
            else allEntries.filter { it.title.contains(searchQuery, ignoreCase = true) }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(24.dp)
        ) {
            Text("History", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search history...", color = Color.Gray) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFFE50914),
                    unfocusedBorderColor = Color(0xFF222222),
                    focusedContainerColor = Color(0xFF111111),
                    unfocusedContainerColor = Color(0xFF111111),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(20.dp))

            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (searchQuery.isBlank()) "Nothing here yet.\nAdd items to your library to see them."
                        else "No results for \"$searchQuery\"",
                        color = Color.Gray, fontSize = 15.sp
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(filtered, key = { "${it.isAnime}-${it.id}" }) { entry ->
                        HistoryRow(entry) {
                            navigator.push(
                                EntryDetailsScreen(
                                    entryId = entry.id,
                                    title = entry.title,
                                    thumbnailUrl = entry.thumbnailUrl,
                                    description = entry.description,
                                    isAnime = entry.isAnime,
                                    sourceId = entry.sourceId,
                                    sourceName = if (entry.isAnime) "Anime" else "Manga",
                                    entryUrl = entry.entryUrl,
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun HistoryRow(entry: HistoryEntry, onClick: () -> Unit) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF111111))
                .clickable { onClick() }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = entry.thumbnailUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1C1C1C))
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    entry.title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(entry.subtitle, color = Color.Gray, fontSize = 12.sp)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (entry.isAnime) Color(0xFF0D1B4B) else Color(0xFF1B0A0A))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    if (entry.isAnime) "ANIME" else "MANGA",
                    color = if (entry.isAnime) Color(0xFF93C5FD) else Color(0xFFFF4D4D),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

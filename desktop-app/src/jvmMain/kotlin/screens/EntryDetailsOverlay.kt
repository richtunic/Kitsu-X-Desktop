package screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import extensions.SourceEntry
import kotlinx.coroutines.launch
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.repository.MangaRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun EntryDetailsOverlay(
    entry: SourceEntry,
    isAnime: Boolean,
    onDismiss: () -> Unit
) {
    val animeRepository = remember { Injekt.get<AnimeRepository>() }
    val mangaRepository = remember { Injekt.get<MangaRepository>() }
    val scope = rememberCoroutineScope()

    var isFavorite by remember { mutableStateOf(false) }
    var dbId by remember { mutableStateOf<Long?>(null) }

    // Load initial favorite status from database
    LaunchedEffect(entry.url) {
        if (isAnime) {
            val dbEntry = animeRepository.getAnimeByUrlAndSourceId(entry.url, 0L)
            isFavorite = dbEntry?.favorite == true
            dbId = dbEntry?.id
        } else {
            val dbEntry = mangaRepository.getMangaByUrlAndSourceId(entry.url, 0L)
            isFavorite = dbEntry?.favorite == true
            dbId = dbEntry?.id
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111111)),
            modifier = Modifier
                .width(500.dp)
                .wrapContentHeight()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Thumbnail
                    AsyncImage(
                        model = entry.thumbnailUrl,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(110.dp)
                            .aspectRatio(0.71f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black)
                    )

                    // Title and details
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.title,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isAnime) "Anime Source" else "Manga Source",
                            fontSize = 13.sp,
                            color = Color(0xFFFF4D4D),
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = entry.author,
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Genres
                if (entry.genre.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        entry.genre.take(3).forEach { g ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF221112))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(g, color = Color(0xFFFF4D4D), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Description
                Text(
                    text = "Description",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = entry.description,
                    fontSize = 13.sp,
                    color = Color.Gray,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = Color.Gray)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                if (isAnime) {
                                    val currentId = dbId
                                    if (isFavorite && currentId != null) {
                                        // Unfavorite
                                        val dbEntry = animeRepository.getAnimeById(currentId)
                                        animeRepository.updateAnime(
                                            tachiyomi.domain.entries.anime.model.AnimeUpdate(
                                                id = currentId,
                                                favorite = false
                                            )
                                        )
                                        isFavorite = false
                                    } else {
                                        // Insert or Favorite
                                        if (currentId != null) {
                                            animeRepository.updateAnime(
                                                tachiyomi.domain.entries.anime.model.AnimeUpdate(
                                                    id = currentId,
                                                    favorite = true
                                                )
                                            )
                                        } else {
                                            val newAnime = Anime.create().copy(
                                                url = entry.url,
                                                title = entry.title,
                                                source = 0L,
                                                favorite = true,
                                                genre = entry.genre,
                                                thumbnailUrl = entry.thumbnailUrl,
                                                description = entry.description
                                            )
                                            val insertedId = animeRepository.insertAnime(newAnime)
                                            dbId = insertedId
                                        }
                                        isFavorite = true
                                    }
                                } else {
                                    val currentId = dbId
                                    if (isFavorite && currentId != null) {
                                        // Unfavorite
                                        val dbEntry = mangaRepository.getMangaById(currentId)
                                        mangaRepository.updateManga(
                                            tachiyomi.domain.entries.manga.model.MangaUpdate(
                                                id = currentId,
                                                favorite = false
                                            )
                                        )
                                        isFavorite = false
                                    } else {
                                        // Insert or Favorite
                                        if (currentId != null) {
                                            mangaRepository.updateManga(
                                                tachiyomi.domain.entries.manga.model.MangaUpdate(
                                                    id = currentId,
                                                    favorite = true
                                                )
                                            )
                                        } else {
                                            val newManga = Manga.create().copy(
                                                url = entry.url,
                                                title = entry.title,
                                                source = 0L,
                                                favorite = true,
                                                genre = entry.genre,
                                                thumbnailUrl = entry.thumbnailUrl,
                                                description = entry.description
                                            )
                                            val insertedId = mangaRepository.insertManga(newManga)
                                            dbId = insertedId
                                        }
                                        isFavorite = true
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isFavorite) Color(0xFFEF4444) else Color(0xFFE50914)
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (isFavorite) "Remove from Library" else "Add to Library",
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

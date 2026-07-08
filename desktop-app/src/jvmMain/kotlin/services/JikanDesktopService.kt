package services

import extensions.JvmExtensionManager
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import tachiyomi.domain.category.anime.repository.AnimeCategoryRepository
import tachiyomi.domain.category.manga.repository.MangaCategoryRepository
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.entries.manga.repository.MangaRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.net.URLEncoder
import java.util.Locale

object JikanDesktopService {
    private const val API_BASE = "https://api.jikan.moe/v4"
    private const val CACHE_TTL_MS = 6 * 60 * 60 * 1000L
    private val client = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val cacheFile by lazy { File(JvmExtensionManager.baseDir, "jikan-season-now.json") }

    suspend fun autoCategorizeAnime(animeId: Long, title: String): Boolean {
        if (!JvmExtensionManager.loadPrefs().autoCategorizeLibrary) return false
        val genres = fetchGenres(title, isAnime = true)
        if (genres.isEmpty()) return false

        val categoryRepository = Injekt.get<AnimeCategoryRepository>()
        val animeRepository = Injekt.get<AnimeRepository>()
        val categories = genres.mapNotNull { getOrCreateAnimeCategory(categoryRepository, it) }
        if (categories.isEmpty()) return false
        animeRepository.setAnimeCategories(animeId, categories.map { it.id })
        return true
    }

    suspend fun autoCategorizeManga(mangaId: Long, title: String): Boolean {
        if (!JvmExtensionManager.loadPrefs().autoCategorizeLibrary) return false
        val genres = fetchGenres(title, isAnime = false)
        if (genres.isEmpty()) return false

        val categoryRepository = Injekt.get<MangaCategoryRepository>()
        val mangaRepository = Injekt.get<MangaRepository>()
        val categories = genres.mapNotNull { getOrCreateMangaCategory(categoryRepository, it) }
        if (categories.isEmpty()) return false
        mangaRepository.setMangaCategories(mangaId, categories.map { it.id })
        return true
    }

    fun fetchSeasonalAnime(forceRefresh: Boolean = false): List<JikanSeasonAnime> {
        if (!forceRefresh) {
            readSeasonCache()?.takeIf { System.currentTimeMillis() - it.savedAt < CACHE_TTL_MS }?.let {
                return it.items
            }
        }

        return runCatching {
            val body = request("$API_BASE/seasons/now?limit=18&sfw=true")
            val parsed = json.decodeFromString<JikanAnimeListResponse>(body)
            val items = parsed.data.mapNotNull { it.toSeasonAnime() }
            cacheFile.writeText(json.encodeToString(JikanSeasonCache(System.currentTimeMillis(), items)))
            items
        }.getOrElse {
            readSeasonCache()?.items ?: emptyList()
        }
    }

    private fun fetchGenres(title: String, isAnime: Boolean): List<String> {
        val normalizedTitle = title.trim()
        if (normalizedTitle.isBlank()) return emptyList()
        return runCatching {
            val typePath = if (isAnime) "anime" else "manga"
            val encodedTitle = URLEncoder.encode(normalizedTitle, "UTF-8")
            val body = request("$API_BASE/$typePath?q=$encodedTitle&limit=1")
            json.decodeFromString<JikanMediaSearchResponse>(body)
                .data
                .firstOrNull()
                ?.genres
                ?.mapNotNull { normalizeGenre(it.name) }
                ?.distinctBy { it.lowercase() }
                ?: emptyList()
        }.getOrElse {
            println("Jikan genre lookup failed for '$title': ${it.message}")
            emptyList()
        }
    }

    private fun request(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            return response.body?.string().orEmpty()
        }
    }

    private suspend fun getOrCreateAnimeCategory(repository: AnimeCategoryRepository, name: String): Category? {
        val existing = repository.getAllAnimeCategories().firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (existing != null) return existing
        val current = repository.getAllAnimeCategories()
        repository.insertAnimeCategory(Category(0L, name, nextOrder(current), 0L, false))
        return repository.getAllAnimeCategories().firstOrNull { it.name.equals(name, ignoreCase = true) }
    }

    private suspend fun getOrCreateMangaCategory(repository: MangaCategoryRepository, name: String): Category? {
        val existing = repository.getAllMangaCategories().firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (existing != null) return existing
        val current = repository.getAllMangaCategories()
        repository.insertMangaCategory(Category(0L, name, nextOrder(current), 0L, false))
        return repository.getAllMangaCategories().firstOrNull { it.name.equals(name, ignoreCase = true) }
    }

    private fun nextOrder(categories: List<Category>): Long {
        return (categories.maxOfOrNull { it.order } ?: -1L) + 1L
    }

    private fun readSeasonCache(): JikanSeasonCache? {
        return runCatching {
            if (cacheFile.exists()) json.decodeFromString<JikanSeasonCache>(cacheFile.readText()) else null
        }.getOrNull()
    }

    private fun JikanAnimeItem.toSeasonAnime(): JikanSeasonAnime? {
        val title = titleEnglish?.takeIf { it.isNotBlank() } ?: title.takeIf { it.isNotBlank() } ?: return null
        return JikanSeasonAnime(
            title = title,
            imageUrl = images?.jpg?.largeImageUrl ?: images?.jpg?.imageUrl,
            description = synopsis,
            url = url.orEmpty(),
            score = score,
            genres = genres.mapNotNull { normalizeGenre(it.name) },
        )
    }

    private fun normalizeGenre(genre: String): String? {
        val normalized = genre.trim()
            .lowercase()
            .replace("-", " ")
            .replace(Regex("\\s+"), " ")
        return localizedGenreName(normalized)
    }

    private fun localizedGenreName(normalizedGenre: String): String? {
        val english = jikanCategoryGenresEn[normalizedGenre] ?: return null
        return when (currentUserLanguage()) {
            "es" -> jikanCategoryGenresEs[normalizedGenre] ?: english
            "pt" -> jikanCategoryGenresPt[normalizedGenre] ?: english
            "fr" -> jikanCategoryGenresFr[normalizedGenre] ?: english
            "de" -> jikanCategoryGenresDe[normalizedGenre] ?: english
            "it" -> jikanCategoryGenresIt[normalizedGenre] ?: english
            else -> english
        }
    }

    private fun currentUserLanguage(): String {
        val preferredLanguage = JvmExtensionManager.loadPrefs().extensionLang
            .takeUnless { it.equals("all", ignoreCase = true) }
            ?: Locale.getDefault().toLanguageTag()
        return preferredLanguage
            .lowercase()
            .substringBefore("-")
            .takeIf { it.isNotBlank() }
            ?: "en"
    }

    private val jikanCategoryGenresEn = mapOf(
        "action" to "Action",
        "adventure" to "Adventure",
        "avant garde" to "Avant Garde",
        "award winning" to "Award Winning",
        "boys love" to "Boys Love",
        "comedy" to "Comedy",
        "drama" to "Drama",
        "fantasy" to "Fantasy",
        "girls love" to "Girls Love",
        "gourmet" to "Gourmet",
        "horror" to "Horror",
        "mystery" to "Mystery",
        "romance" to "Romance",
        "sci fi" to "Sci-Fi",
        "slice of life" to "Slice of Life",
        "sports" to "Sports",
        "supernatural" to "Supernatural",
        "suspense" to "Suspense",
    )

    private val jikanCategoryGenresEs = mapOf(
        "action" to "Acción",
        "adventure" to "Aventura",
        "avant garde" to "Vanguardia",
        "award winning" to "Premiados",
        "boys love" to "Boys Love",
        "comedy" to "Comedia",
        "drama" to "Drama",
        "fantasy" to "Fantasía",
        "girls love" to "Girls Love",
        "gourmet" to "Gourmet",
        "horror" to "Terror",
        "mystery" to "Misterio",
        "romance" to "Romance",
        "sci fi" to "Ciencia ficción",
        "slice of life" to "Recuentos de la vida",
        "sports" to "Deportes",
        "supernatural" to "Sobrenatural",
        "suspense" to "Suspenso",
    )

    private val jikanCategoryGenresPt = mapOf(
        "action" to "Ação",
        "adventure" to "Aventura",
        "avant garde" to "Vanguarda",
        "award winning" to "Premiados",
        "boys love" to "Boys Love",
        "comedy" to "Comédia",
        "drama" to "Drama",
        "fantasy" to "Fantasia",
        "girls love" to "Girls Love",
        "gourmet" to "Gourmet",
        "horror" to "Terror",
        "mystery" to "Mistério",
        "romance" to "Romance",
        "sci fi" to "Ficção científica",
        "slice of life" to "Slice of Life",
        "sports" to "Esportes",
        "supernatural" to "Sobrenatural",
        "suspense" to "Suspense",
    )

    private val jikanCategoryGenresFr = mapOf(
        "action" to "Action",
        "adventure" to "Aventure",
        "avant garde" to "Avant-garde",
        "award winning" to "Primés",
        "boys love" to "Boys Love",
        "comedy" to "Comédie",
        "drama" to "Drame",
        "fantasy" to "Fantasy",
        "girls love" to "Girls Love",
        "gourmet" to "Gourmet",
        "horror" to "Horreur",
        "mystery" to "Mystère",
        "romance" to "Romance",
        "sci fi" to "Science-fiction",
        "slice of life" to "Tranche de vie",
        "sports" to "Sports",
        "supernatural" to "Surnaturel",
        "suspense" to "Suspense",
    )

    private val jikanCategoryGenresDe = mapOf(
        "action" to "Action",
        "adventure" to "Abenteuer",
        "avant garde" to "Avantgarde",
        "award winning" to "Ausgezeichnet",
        "boys love" to "Boys Love",
        "comedy" to "Komödie",
        "drama" to "Drama",
        "fantasy" to "Fantasy",
        "girls love" to "Girls Love",
        "gourmet" to "Gourmet",
        "horror" to "Horror",
        "mystery" to "Mystery",
        "romance" to "Romantik",
        "sci fi" to "Science-Fiction",
        "slice of life" to "Slice of Life",
        "sports" to "Sport",
        "supernatural" to "Übernatürlich",
        "suspense" to "Suspense",
    )

    private val jikanCategoryGenresIt = mapOf(
        "action" to "Azione",
        "adventure" to "Avventura",
        "avant garde" to "Avanguardia",
        "award winning" to "Premiati",
        "boys love" to "Boys Love",
        "comedy" to "Commedia",
        "drama" to "Dramma",
        "fantasy" to "Fantasy",
        "girls love" to "Girls Love",
        "gourmet" to "Gourmet",
        "horror" to "Horror",
        "mystery" to "Mistero",
        "romance" to "Romance",
        "sci fi" to "Fantascienza",
        "slice of life" to "Slice of Life",
        "sports" to "Sport",
        "supernatural" to "Soprannaturale",
        "suspense" to "Suspense",
    )
}

@Serializable
data class JikanSeasonAnime(
    val title: String,
    val imageUrl: String?,
    val description: String?,
    val url: String,
    val score: Double?,
    val genres: List<String> = emptyList(),
)

@Serializable
private data class JikanSeasonCache(
    val savedAt: Long,
    val items: List<JikanSeasonAnime>,
)

@Serializable
private data class JikanMediaSearchResponse(
    val data: List<JikanMediaItem>,
)

@Serializable
private data class JikanAnimeListResponse(
    val data: List<JikanAnimeItem>,
)

@Serializable
private data class JikanMediaItem(
    val genres: List<JikanGenre> = emptyList(),
)

@Serializable
private data class JikanAnimeItem(
    val title: String = "",
    @SerialName("title_english") val titleEnglish: String? = null,
    val synopsis: String? = null,
    val url: String? = null,
    val score: Double? = null,
    val images: JikanImages? = null,
    val genres: List<JikanGenre> = emptyList(),
)

@Serializable
private data class JikanImages(
    val jpg: JikanImageSet? = null,
)

@Serializable
private data class JikanImageSet(
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("large_image_url") val largeImageUrl: String? = null,
)

@Serializable
private data class JikanGenre(
    val name: String,
)

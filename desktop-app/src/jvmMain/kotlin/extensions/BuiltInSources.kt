package extensions

import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

data class SourceEntry(
    val title: String,
    val author: String = "Unknown",
    val description: String = "No description available.",
    val thumbnailUrl: String? = null,
    val genre: List<String> = emptyList(),
    val url: String
)

object BuiltInSources {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            // Common browser headers to avoid blocks
            val req = chain.request().newBuilder()
                .header("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                .header("Accept", "application/json, text/html, */*")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            chain.proceed(req)
        }
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    // ── AniList GraphQL API — real anime data ─────────────────────────────────
    fun searchAnime(query: String): List<SourceEntry> {
        val gql = if (query.isBlank()) {
            // Popular / trending anime
            """
            { Page(page: 1, perPage: 30) { media(sort: TRENDING_DESC, type: ANIME, isAdult: false) {
                id title { romaji english } description coverImage { large } genres averageScore
                episodes status startDate { year }
            } } }
            """.trimIndent()
        } else {
            """
            { Page(page: 1, perPage: 30) { media(search: "$query", type: ANIME, isAdult: false) {
                id title { romaji english } description coverImage { large } genres averageScore
                episodes status
            } } }
            """.trimIndent()
        }

        return try {
            val body = buildJsonObject {
                put("query", gql)
            }.toString().toRequestBody("application/json".toMediaType())

            val request = Request.Builder()
                .url("https://graphql.anilist.co")
                .post(body)
                .header("Content-Type", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val text = response.body?.string() ?: return emptyList()
                val root = json.parseToJsonElement(text).jsonObject
                val mediaList = root["data"]?.jsonObject
                    ?.get("Page")?.jsonObject
                    ?.get("media")?.jsonArray
                    ?: return emptyList()

                mediaList.mapNotNull { el ->
                    val obj = el.jsonObject
                    val id = obj["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                    val titleObj = obj["title"]?.jsonObject
                    val title = titleObj?.get("english")?.jsonPrimitive?.contentOrNull
                        ?: titleObj?.get("romaji")?.jsonPrimitive?.contentOrNull
                        ?: "Unknown"
                    val desc = obj["description"]?.jsonPrimitive?.contentOrNull
                        ?.replace(Regex("<[^>]*>"), "")  // strip HTML tags
                        ?: "No description."
                    val thumb = obj["coverImage"]?.jsonObject?.get("large")?.jsonPrimitive?.contentOrNull
                    val genres = obj["genres"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
                    val score = obj["averageScore"]?.jsonPrimitive?.intOrNull ?: 0
                    val eps = obj["episodes"]?.jsonPrimitive?.intOrNull

                    SourceEntry(
                        title = title,
                        description = desc,
                        thumbnailUrl = thumb,
                        genre = genres,
                        url = "anilist/$id",
                        author = buildString {
                            if (score > 0) append("★ ${score / 10.0}")
                            if (eps != null) append(" · $eps eps")
                        }
                    )
                }
            }
        } catch (e: Exception) {
            println("AniList fetch error: ${e.message}")
            // Fallback to Jikan (MyAnimeList) API
            searchAnimeJikan(query)
        }
    }

    // Jikan v4 (MyAnimeList) fallback
    private fun searchAnimeJikan(query: String): List<SourceEntry> {
        return try {
            val url = if (query.isBlank())
                "https://api.jikan.moe/v4/top/anime?filter=airing&limit=25"
            else
                "https://api.jikan.moe/v4/anime?q=${query.encodeUrl()}&limit=25&sfw=true"

            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val text = response.body?.string() ?: return emptyList()
                val root = json.parseToJsonElement(text).jsonObject
                val data = root["data"]?.jsonArray ?: return emptyList()

                data.mapNotNull { el ->
                    val obj = el.jsonObject
                    val malId = obj["mal_id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                    val title = obj["title_english"]?.jsonPrimitive?.contentOrNull
                        ?: obj["title"]?.jsonPrimitive?.contentOrNull ?: "Unknown"
                    val desc = obj["synopsis"]?.jsonPrimitive?.contentOrNull ?: "No description."
                    val thumb = obj["images"]?.jsonObject?.get("jpg")?.jsonObject
                        ?.get("large_image_url")?.jsonPrimitive?.contentOrNull
                    val genres = obj["genres"]?.jsonArray?.mapNotNull {
                        it.jsonObject["name"]?.jsonPrimitive?.contentOrNull
                    } ?: emptyList()
                    val score = obj["score"]?.jsonPrimitive?.floatOrNull ?: 0f
                    val eps = obj["episodes"]?.jsonPrimitive?.intOrNull

                    SourceEntry(
                        title = title,
                        description = desc,
                        thumbnailUrl = thumb,
                        genre = genres,
                        url = "mal/$malId",
                        author = buildString {
                            if (score > 0) append("★ $score")
                            if (eps != null) append(" · $eps eps")
                        }
                    )
                }
            }
        } catch (e: Exception) {
            println("Jikan fallback error: ${e.message}")
            emptyList()
        }
    }

    // ── MangaDex REST API — real manga data ───────────────────────────────────
    fun searchManga(query: String): List<SourceEntry> {
        val urlBuilder = StringBuilder("https://api.mangadex.org/manga?limit=30&includes[]=cover_art&includes[]=author")
        if (query.isNotBlank()) urlBuilder.append("&title=${query.encodeUrl()}")
        else urlBuilder.append("&order[followedCount]=desc")

        return try {
            val request = Request.Builder().url(urlBuilder.toString()).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val text = response.body?.string() ?: return emptyList()
                val root = json.parseToJsonElement(text).jsonObject
                val data = root["data"]?.jsonArray ?: return emptyList()

                data.mapNotNull { el ->
                    val obj = el.jsonObject
                    val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val attrs = obj["attributes"]?.jsonObject ?: return@mapNotNull null

                    val title = attrs["title"]?.jsonObject?.let { t ->
                        t["en"]?.jsonPrimitive?.contentOrNull
                            ?: t["ja-ro"]?.jsonPrimitive?.contentOrNull
                            ?: t["ja"]?.jsonPrimitive?.contentOrNull
                            ?: t.keys.firstOrNull()?.let { t[it]?.jsonPrimitive?.contentOrNull }
                    } ?: "Unknown"

                    val desc = attrs["description"]?.jsonObject
                        ?.get("en")?.jsonPrimitive?.contentOrNull ?: "No description."

                    val rels = obj["relationships"]?.jsonArray ?: JsonArray(emptyList())
                    var coverFile = ""
                    var authorName = "Unknown"

                    for (rel in rels) {
                        val r = rel.jsonObject
                        when (r["type"]?.jsonPrimitive?.contentOrNull) {
                            "cover_art" -> coverFile = r["attributes"]?.jsonObject
                                ?.get("fileName")?.jsonPrimitive?.contentOrNull ?: ""
                            "author"    -> authorName = r["attributes"]?.jsonObject
                                ?.get("name")?.jsonPrimitive?.contentOrNull ?: "Unknown"
                        }
                    }

                    val thumb = if (coverFile.isNotEmpty())
                        "https://uploads.mangadex.org/covers/$id/$coverFile.256.jpg"
                    else null

                    val genres = attrs["tags"]?.jsonArray?.mapNotNull { tag ->
                        tag.jsonObject["attributes"]?.jsonObject
                            ?.get("name")?.jsonObject
                            ?.get("en")?.jsonPrimitive?.contentOrNull
                    } ?: emptyList()

                    val status = attrs["status"]?.jsonPrimitive?.contentOrNull?.replaceFirstChar { it.uppercase() } ?: ""

                    SourceEntry(
                        title = title,
                        author = buildString { append(authorName); if (status.isNotEmpty()) append(" · $status") },
                        description = desc,
                        thumbnailUrl = thumb,
                        genre = genres,
                        url = "mangadex/$id"
                    )
                }
            }
        } catch (e: Exception) {
            println("MangaDex fetch error: ${e.message}")
            emptyList()
        }
    }

    // ── Generic Jsoup scraper for installed extension baseUrls ─────────────────
    /**
     * Attempts to scrape real content from a source's baseUrl using Jsoup.
     * Tries common card/item CSS patterns found in anime/manga sites.
     */
    fun scrapeSource(baseUrl: String, searchQuery: String = ""): List<SourceEntry> {
        if (baseUrl.isBlank()) return emptyList()

        val targetUrl = if (searchQuery.isNotBlank()) {
            // Common search URL patterns
            listOf(
                "$baseUrl/?s=${searchQuery.encodeUrl()}",
                "$baseUrl/search?q=${searchQuery.encodeUrl()}",
                "$baseUrl/search/${searchQuery.encodeUrl()}",
                "$baseUrl/anime?search=${searchQuery.encodeUrl()}",
                "$baseUrl/filter?keyword=${searchQuery.encodeUrl()}"
            ).first()   // try the first; Jsoup will redirect if needed
        } else baseUrl

        return try {
            val doc = Jsoup.connect(targetUrl)
                .userAgent("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36")
                .timeout(10_000)
                .get()

            // Try various common CSS selectors used by anime/manga sites
            val cardSelectors = listOf(
                "article.anime-card", ".anime-card", ".manga-card",
                ".item-anime", ".item-manga", ".item",
                ".series-card", ".entry-card",
                "li.video-block", "li.manga-item",
                "div.card", "article.card",
                ".post-thumbnail", ".media-item",
                "article", ".content-item"
            )

            var items = emptyList<org.jsoup.nodes.Element>()
            for (sel in cardSelectors) {
                val found = doc.select(sel)
                if (found.size >= 3) { items = found.toList(); break }
            }

            if (items.isEmpty()) {
                // Last resort: all <a> tags with an <img> child
                items = doc.select("a:has(img)").take(30)
            }

            items.take(30).mapNotNull { el ->
                // Title: prefer alt text, then heading text, then link text
                val title = el.selectFirst("h3, h2, h4, .title, .name, [class*='title']")?.text()
                    ?: el.selectFirst("img")?.attr("alt")
                    ?: el.selectFirst("a")?.text()
                if (title.isNullOrBlank()) return@mapNotNull null

                // Thumbnail
                val imgEl = el.selectFirst("img")
                val thumb = imgEl?.let {
                    it.attr("data-src").ifBlank { null }
                        ?: it.attr("data-lazy-src").ifBlank { null }
                        ?: it.attr("data-original").ifBlank { null }
                        ?: it.attr("src").ifBlank { null }
                }?.let { src ->
                    if (src.startsWith("http")) src
                    else if (src.startsWith("//")) "https:$src"
                    else "$baseUrl/${src.trimStart('/')}"
                }

                // URL
                val href = el.selectFirst("a")?.attr("href")?.let { href ->
                    if (href.startsWith("http")) href
                    else if (href.startsWith("/")) "$baseUrl$href"
                    else "$baseUrl/$href"
                } ?: return@mapNotNull null

                SourceEntry(
                    title = title.trim(),
                    thumbnailUrl = thumb,
                    url = href,
                    genre = emptyList()
                )
            }
        } catch (e: Exception) {
            println("Jsoup scrape error for $baseUrl: ${e.message}")
            emptyList()
        }
    }

    private fun String.encodeUrl(): String =
        java.net.URLEncoder.encode(this, "UTF-8")
}

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.mi.data.AnimeDatabase
import okhttp3.OkHttpClient
import dataanime.Animes
import dataanime.Animehistory
import tachiyomi.data.AnimeUpdateStrategyColumnAdapter
import tachiyomi.data.Database
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.FetchTypeColumnAdapter
import tachiyomi.data.MangaUpdateStrategyColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import data.History
import data.Mangas
import tachiyomi.data.category.anime.AnimeCategoryRepositoryImpl
import tachiyomi.data.category.manga.MangaCategoryRepositoryImpl
import tachiyomi.data.entries.anime.AnimeRepositoryImpl
import tachiyomi.data.entries.manga.MangaRepositoryImpl
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.handlers.manga.AndroidMangaDatabaseHandler
import tachiyomi.data.handlers.manga.MangaDatabaseHandler
import tachiyomi.data.history.anime.AnimeHistoryRepositoryImpl
import tachiyomi.data.history.manga.MangaHistoryRepositoryImpl
import tachiyomi.data.items.chapter.ChapterRepositoryImpl
import tachiyomi.data.items.episode.EpisodeRepositoryImpl
import tachiyomi.data.track.anime.AnimeTrackRepositoryImpl
import tachiyomi.data.track.manga.MangaTrackRepositoryImpl
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.anime.repository.AnimeCategoryRepository
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.category.manga.repository.MangaCategoryRepository
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.entries.manga.repository.MangaRepository
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.history.anime.interactor.UpsertAnimeHistory
import tachiyomi.domain.history.anime.repository.AnimeHistoryRepository
import tachiyomi.domain.history.manga.interactor.GetMangaHistory
import tachiyomi.domain.history.manga.interactor.UpsertMangaHistory
import tachiyomi.domain.history.manga.repository.MangaHistoryRepository
import tachiyomi.domain.items.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.items.chapter.repository.ChapterRepository
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.storage.service.StoragePreferences
import tachiyomi.domain.storage.service.StorageManager
import tachiyomi.domain.track.anime.interactor.DeleteAnimeTrack
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.GetTracksPerAnime
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import tachiyomi.domain.track.anime.repository.AnimeTrackRepository
import tachiyomi.domain.track.manga.interactor.DeleteMangaTrack
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import tachiyomi.domain.track.manga.interactor.GetTracksPerManga
import tachiyomi.domain.track.manga.interactor.InsertMangaTrack
import tachiyomi.domain.track.manga.repository.MangaTrackRepository
import tachiyomi.core.common.storage.FolderProvider
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.InjektRegistrar
import uy.kohesive.injekt.api.addSingletonFactory
import uy.kohesive.injekt.api.get
import android.app.Application
import android.content.Context
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.NetworkPreferences
import extensions.JvmApplication
import extensions.JvmExtensionLoader
import java.io.File

class DesktopFolderProvider : FolderProvider {
    override fun path(): String {
        return File(System.getProperty("user.home"), ".local/share/kitsu-x/storage").absolutePath
    }
    override fun directory(): File {
        return File(System.getProperty("user.home"), ".local/share/kitsu-x/storage")
    }
}

fun setupDesktopInjekt() {
    val userHome = System.getProperty("user.home")
    val appDataDir = File(userHome, ".local/share/kitsu-x/db")
    appDataDir.mkdirs()

    val mangaDbFile = File(appDataDir, "tachiyomi.db")
    val animeDbFile = File(appDataDir, "tachiyomi.animedb")

    val isNewMangaDb = !mangaDbFile.exists()
    val isNewAnimeDb = !animeDbFile.exists()

    val sqlDriverManga = JdbcSqliteDriver("jdbc:sqlite:${mangaDbFile.absolutePath}")
    if (isNewMangaDb) {
        Database.Schema.create(sqlDriverManga)
    }

    val sqlDriverAnime = JdbcSqliteDriver("jdbc:sqlite:${animeDbFile.absolutePath}")
    if (isNewAnimeDb) {
        AnimeDatabase.Schema.create(sqlDriverAnime)
    }

    Injekt.importModule(object : uy.kohesive.injekt.api.InjektModule {
        override fun InjektRegistrar.registerInjectables() {
            // Android stub app and context
            val app = JvmApplication()
            addSingletonFactory<Application> { app }
            addSingletonFactory<Context> { app }

            // Preferences
            val prefStore = InMemoryPreferenceStore()
            addSingletonFactory<PreferenceStore> { prefStore }
            addSingletonFactory { LibraryPreferences(get()) }
            addSingletonFactory<FolderProvider> { DesktopFolderProvider() }
            addSingletonFactory { StoragePreferences(get(), get()) }

            // Network
            addSingletonFactory { NetworkPreferences(get()) }
            addSingletonFactory { NetworkHelper(get<Application>(), get()) }
            addSingletonFactory<OkHttpClient> { get<NetworkHelper>().client }

            // JSON
            addSingletonFactory {
                kotlinx.serialization.json.Json {
                    ignoreUnknownKeys = true
                    explicitNulls = false
                    coerceInputValues = true
                }
            }

            // Storage
            // Configure base storage directory to ~/.local/share/kitsu-x/storage
            val storagePref = get<StoragePreferences>()
            val defaultStorageDir = File(userHome, ".local/share/kitsu-x/storage")
            defaultStorageDir.mkdirs()
            storagePref.baseStorageDirectory().set(defaultStorageDir.absolutePath)
            addSingletonFactory { StorageManager(get()) }

            // Databases
            addSingletonFactory {
                Database(
                    driver = sqlDriverManga,
                    historyAdapter = History.Adapter(
                        last_readAdapter = DateColumnAdapter,
                    ),
                    mangasAdapter = Mangas.Adapter(
                        genreAdapter = StringListColumnAdapter,
                        update_strategyAdapter = MangaUpdateStrategyColumnAdapter,
                    ),
                )
            }

            addSingletonFactory {
                AnimeDatabase(
                    driver = sqlDriverAnime,
                    animehistoryAdapter = Animehistory.Adapter(
                        last_seenAdapter = DateColumnAdapter,
                    ),
                    animesAdapter = Animes.Adapter(
                        genreAdapter = StringListColumnAdapter,
                        update_strategyAdapter = AnimeUpdateStrategyColumnAdapter,
                        fetch_typeAdapter = FetchTypeColumnAdapter,
                    ),
                )
            }

            // Handlers
            addSingletonFactory<MangaDatabaseHandler> {
                AndroidMangaDatabaseHandler(get(), sqlDriverManga)
            }
            addSingletonFactory<AnimeDatabaseHandler> {
                AndroidAnimeDatabaseHandler(get(), sqlDriverAnime)
            }

            // Repositories
            addSingletonFactory<AnimeRepository> { AnimeRepositoryImpl(get()) }
            addSingletonFactory<MangaRepository> { MangaRepositoryImpl(get()) }
            addSingletonFactory<AnimeCategoryRepository> { AnimeCategoryRepositoryImpl(get()) }
            addSingletonFactory<MangaCategoryRepository> { MangaCategoryRepositoryImpl(get()) }
            addSingletonFactory<AnimeHistoryRepository> { AnimeHistoryRepositoryImpl(get()) }
            addSingletonFactory<MangaHistoryRepository> { MangaHistoryRepositoryImpl(get()) }
            addSingletonFactory<ChapterRepository> { ChapterRepositoryImpl(get()) }
            addSingletonFactory<EpisodeRepository> { EpisodeRepositoryImpl(get()) }
            addSingletonFactory<AnimeTrackRepository> { AnimeTrackRepositoryImpl(get()) }
            addSingletonFactory<MangaTrackRepository> { MangaTrackRepositoryImpl(get()) }

            // Use cases / Interactors
            addSingletonFactory { GetLibraryAnime(get()) }
            addSingletonFactory { GetLibraryManga(get()) }
            addSingletonFactory { GetAnimeHistory(get()) }
            addSingletonFactory { UpsertAnimeHistory(get()) }
            addSingletonFactory { GetMangaHistory(get()) }
            addSingletonFactory { UpsertMangaHistory(get()) }
            addSingletonFactory { GetAnimeCategories(get()) }
            addSingletonFactory { GetMangaCategories(get()) }
            addSingletonFactory { GetChaptersByMangaId(get()) }
            addSingletonFactory { GetEpisodesByAnimeId(get()) }
            addSingletonFactory { GetAnimeTracks(get()) }
            addSingletonFactory { GetTracksPerAnime(get()) }
            addSingletonFactory { InsertAnimeTrack(get()) }
            addSingletonFactory { DeleteAnimeTrack(get()) }
            addSingletonFactory { GetMangaTracks(get()) }
            addSingletonFactory { GetTracksPerManga(get()) }
            addSingletonFactory { InsertMangaTrack(get()) }
            addSingletonFactory { DeleteMangaTrack(get()) }
        }
    })

    // Load installed extensions at startup
    try {
        JvmExtensionLoader.loadInstalledExtensions()
    } catch (e: Exception) {
        println("Error loading extensions at startup: ${e.message}")
    }

}

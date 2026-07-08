# HANDOFF

## Última tarea completada
**Fase UI tablet desktop** — La shell de Compose Desktop se acercó a la referencia tablet Android.

## Archivos modificados / creados
- `desktop-app/src/jvmMain/kotlin/Main.kt` — Rail lateral compacto con fondo granate, indicadores tipo pill y etiquetas en español.
- `desktop-app/src/jvmMain/kotlin/screens/HomeScreen.kt` — Nueva pantalla inicial tipo tablet con filas horizontales: Continuar viendo, Nuevos episodios y Mi Lista.
- `desktop-app/src/jvmMain/kotlin/screens/BrowseScreen.kt` — Título Explorar, tabs subrayadas, campos oscuros sin borde, repositorios en filas amplias y botón Añadir tipo FAB/pill.
- `desktop-app/src/jvmMain/kotlin/screens/LibraryScreen.kt` — Vista Anime/Manga mantiene la biblioteca, con etiquetas más cortas y textos vacíos en español.
- `desktop-app/src/jvmMain/kotlin/screens/EntryDetailsScreen.kt` — Detalle de anime/manga alineado a tablet Android con top bar, portada grande, acciones compactas, lista derecha y botón Continuar.
- `desktop-app/src/jvmMain/kotlin/screens/SettingsScreen.kt` — Pantalla Más con toggles superiores y filas de menú estilo Android tablet.
- `desktop-app/src/jvmMain/kotlin/screens/CategoriesScreen.kt` — Pantalla completa de categorías tipo tablet con tabs Anime/Manga, crear, renombrar, ocultar, eliminar y reordenar.
- `desktop-app/src/jvmMain/kotlin/screens/StatsScreen.kt` — Pantalla completa de estadísticas usando biblioteca real de anime/manga.
- `desktop-app/src/jvmMain/kotlin/screens/AboutScreen.kt` — Pantalla completa Acerca de con versión, enlaces de releases/issues y licencias.
- `desktop-app/src/jvmMain/kotlin/extensions/JvmExtensionManager.kt` — Repositorios ahora son solo datos persistidos por el usuario; sin defaults inyectados.
- `desktop-app/src/jvmMain/kotlin/DesktopModules.kt` — Eliminado seed mock de contenido en bases nuevas.
- `desktop-stubs/src/main/kotlin/android/app/Activity.kt` — Stub JVM mínimo para extensiones que referencian actividades Android.
- `desktop-stubs/src/main/kotlin/android/os/Bundle.kt` — Stub JVM mínimo requerido por `Activity`.

## Validación reciente
- `./gradlew :desktop-app:compileKotlinJvm` completó correctamente.
- `./gradlew :desktop-app:jvmRun` levantó la app para visualizar la nueva Home.
- `./gradlew :desktop-app:compileKotlinJvm` completó correctamente tras conectar Categorías/Estadísticas/Acerca de como pantallas reales.
- `./gradlew :desktop-app:jvmRun` levantó la app con las nuevas pantallas; la captura automática del entorno falló por permiso de display (`could not create image from display`), no por fallo de la app.
- `./gradlew :desktop-app:compileKotlinJvm` completó correctamente tras eliminar repos mock/defaults, añadir edición de repos y quitar seed mock.
- `./gradlew :desktop-app:jvmRun` levantó la app sin el 404 de Mihon durante esta ejecución; solo cargó extensiones instaladas localmente.
- `./gradlew :desktop-app:compileKotlinJvm` completó correctamente tras validar repos y agregar stubs `Activity`/`Bundle`.
- `./gradlew :desktop-app:jvmRun` levantó la app y `animeytes` dejó de fallar por `android/app/Activity`.
- `./gradlew :desktop-app:compileKotlinJvm` completó correctamente tras corregir el loader/fallback de extensiones manga.
- `./gradlew :desktop-app:jvmRun` levantó la app y confirmó en logs `Loaded 1 MangaSource(s)` para `Olympus Scanlation` e `Ikigai Mangas`.
- `./gradlew :desktop-app:compileKotlinJvm` completó correctamente tras agregar fallback del reader para capítulos de `Ikigai Mangas`.
- `./gradlew :desktop-app:compileKotlinJvm` completó correctamente tras agregar Backup/Restore desktop.
- `./gradlew :desktop-app:jvmRun` levantó la app con `Backup y restauración` disponible en Más.
- `./gradlew :desktop-app:compileKotlinJvm` completó correctamente tras agregar cola real de descargas manga.
- `./gradlew :desktop-app:jvmRun` levantó la app y confirmó carga de extensiones tras la fase de descargas.
- `./gradlew :desktop-app:compileKotlinJvm` completó correctamente tras conectar lectura offline de manga y filtro `Sólo ya descargados`.
- `./gradlew :desktop-app:compileKotlinJvm` completó correctamente tras agregar descargas offline de anime para streams directos.
- `./gradlew :desktop-app:compileKotlinJvm` completó correctamente tras renombrar navegación `Anime` a `Biblioteca`.
- `./gradlew :desktop-app:compileKotlinJvm` completó correctamente tras agregar onboarding Desktop funcional y preferencias de contenido/Home.
- `./gradlew :desktop-app:compileKotlinJvm` completó correctamente tras quitar selector de tipo en repos, agregar detección automática de repos, autocategorización con Jikan y fila de anime de temporada en Home.
- `./gradlew :desktop-app:compileKotlinJvm` completó correctamente tras agregar portadas de proveedor al reporte de actualizaciones.

## Funcionalidad UI reciente
- Home ya no usa badges falsos: muestra pendientes reales (`sin ver` / `sin leer`) desde los agregados de biblioteca.
- Detalle de obra conecta acciones a datos reales: favorito, filtro de pendientes, WebView si hay URL, marcar terminado y apertura de episodio/capítulo marcando visto/leído.
- Reproductor actualizado: el engrane muestra los servidores reales de la fuente, permite cambiar de stream, soporta atajos de teclado (`Espacio`, flechas, `M`, `F`, `Esc`) y tiene un botón rojo `+85 s` para salto manual de opening/ending. El selector antiguo bajo la metadata fue retirado y el foco vuelve al player al cerrar el menú.
- Ajustes de extensiones: las fuentes de anime ahora tienen preferencia funcional de servidor/reproductor. Se puede escribir en ajustes o guardar desde el engrane del player; si el servidor existe al resolver el episodio, se selecciona por defecto.
- Home/Continuar viendo: el player persiste progreso real en episodios (`lastSecondSeen`/`totalSeconds`), Home calcula minutos restantes y abre directo el episodio con `PlayerScreen(..., resumeSecond)`. Los badges fueron estabilizados para evitar descentrado.
- Corrección adicional: Home refresca `Continuar viendo` periódicamente con episodios reales, el player guarda avance aunque la duración total aún venga en `0`, y los atajos del reproductor se capturan también vía AWT para que `Espacio` haga play/pause con una pulsación normal cuando el foco está en el video.
- Corrección de sincronización: el Desktop player ahora guarda `lastSecondSeen`/`totalSeconds` en milisegundos como Kitsu X Android, también actualiza `animehistory` con `UpsertAnimeHistory`, y Home escucha `GetAnimeHistory.subscribe("")` para refrescar `Continuar viendo` en tiempo real. La tarjeta landscape usa overlay de play y barra roja de progreso siguiendo `HomeScreenContent.kt` de Android.
- Alineación con repo original: Home fue rehecha contra `HomeScreenContent.kt`/`KitsuXHomeScreenModel.kt` usando solo datos reales de biblioteca, historial, categorías y episodios/capítulos locales.
- Detalle de obra: el botón inferior ya no abre el último episodio/capítulo por número; selecciona primero progreso parcial, luego el primer pendiente, y como fallback el último disponible. Las filas muestran `Visto`, `Pendiente` o progreso `mm:ss / mm:ss`.
- Player: `Espacio` se maneja en `KeyUp` para evitar el problema donde solo pausaba/reanudaba al dejar la tecla presionada. El botón `+85 s` se dejó como cápsula roja más proporcionada.
- Home: el CTA del hero (`Continuar viendo/leyendo`) y los badges/chips tienen contrato visual explícito: alto, ancho mínimo, padding, centrado y overflow definidos.
- Detalle: acciones laterales, chips de género y FAB inferior fueron ajustados con medidas estables y centrado explícito para evitar textos mal formados.
- Explorar: tabs, filtros Anime/Manga/Idioma, acciones de instalación y badges de extensión fueron normalizados con medidas estables y texto centrado.
- Biblioteca: tarjetas de Anime/Manga muestran tipo y pendientes reales con badges estables; tabs/filtros y títulos largos usan centrado, dimensiones fijas y overflow controlado.
- Más/Ajustes: filas, switches, chips rápidos, selector de idioma y valores informativos fueron normalizados para evitar desbordes y textos mal centrados.
- Explorar corregido: la fila de extensión ya no puede colapsar el título en letras verticales ni estirar el botón `Desinstalar`; icono, texto, badges y acciones quedan en una composición compacta inspirada en `AnimeExtensionsScreen.kt` del repo original.
- Más funcional: las filas ya no son decorativas. Historial navega a `HistoryScreen`, Ajustes desplaza a preferencias, Ajustes del reproductor persiste el salto del botón rojo, y los paneles de Categorías/Estadísticas/Datos/Descargas muestran información real o rutas accionables.
- Explorar limpio: se eliminó la sección mock `Fuentes integradas`, se retiró el fallback fake de extensiones manga, y los nombres de extensiones se normalizan sin prefijos `Aniyomi:`/`Tachiyomi:`/`Mihon:`.
- Extensiones reactivas: `JvmExtensionLoader.unloadExtension(pkg)` se ejecuta al desinstalar, permitiendo que las fuentes desaparezcan sin reiniciar.
- Repos: `AddRepoDialog` pide solo URL y tipo; `JvmExtensionManager.addRepo(url, type)` normaliza `/index.min.json` e infiere el label desde la URL.
- Repos UI: el botón `Añadir` ya no se estira; la cabecera usa `weight` en el título y ancho fijo para el botón, y las filas de repos se compactaron con iconos/textos centrados.
- Más alineado a Android: Categorías dejó de ser un popup y ahora permite editar, ocultar, borrar y reordenar categorías de Anime/Manga con datos reales.
- Estadísticas dejó de ser un popup y ahora muestra secciones tipo tablet (`Resumen`, `Títulos`, `Episodios/Capítulos`, `Con seguimiento`) desde `GetLibraryAnime`/`GetLibraryManga`.
- Acerca de dejó de ser un popup y ahora tiene pantalla propia con bloque de marca, versión y acciones que abren releases/issues/GitHub.
- Repositorios ya no se rellenan automáticamente con Yuzono/Aniyomi/Mihon. Si no hay repos guardados, la pantalla muestra estado vacío y el usuario agrega URL.
- Repositorios pueden editarse y eliminarse desde la UI; el nombre se vuelve a inferir desde la URL.
- Categorías vacías muestran solo `Aún no hay categorías existentes.` y conservan el FAB `Añadir`.
- Bases nuevas ya no reciben `Kitsu Adventure`, `Chills & Thrills`, `Grand Voyage` ni `Mystic Quest`.
- Repos valida URL http(s), evita duplicados, normaliza `/index.min.json`, confirma eliminación y muestra nombre/tipo/URL sin romper texto.
- Extensiones muestra estados vacíos específicos si no hay repos de Anime/Manga agregados.
- Stubs Desktop: `android.app.Activity` y `android.os.Bundle` evitan que extensiones con actividades auxiliares fallen al cargarse en JVM.
- `Ikigai Mangas` existe en Keiyoushi pero viene con `nsfw = 1`; ahora se muestra activando `NSFW` en Explorar > Extensiones o `Mostrar contenido NSFW` en Más > Preferencias rápidas.
- Corrección manga: `JvmExtensionLoader` ya no descarta clases fuente válidas por sufijo de nombre, deduplica fuentes por `id` y el fallback de `BrowseScreen` infiere anime/manga por paquete (`animeextension` vs `extension`) en lugar de idioma.
- Reader manga: si `Ikigai Mangas` devuelve una lista vacía de páginas, Desktop extrae las URLs `image*.ikigaimangas.cloud/series/.../{chapterId}/...` del HTML del capítulo y las carga con `Referer`.
- Backup/Restore desktop: `Más > Backup y restauración` exporta/importa `.tachibk` con `db/tachiyomi.db`, `db/tachiyomi.animedb`, `prefs.json`, `repos.json`, `installed.json`, `ext-meta`, `ext-settings` y `shared_prefs`; no incluye descargas ni APKs. Tras restaurar, reiniciar la app para recargar bases abiertas.
- Descargas manga: `ReaderScreen` permite encolar el capítulo abierto; `DownloadQueueScreen` muestra progreso real por páginas, estados `En cola/Descargando/Completa/Error/Cancelada`, reintento, cancelación, eliminación y apertura de carpeta. La cola persiste en `download-queue.json` y los archivos quedan en `storage/downloads/manga/{obra}/{capítulo}`.
- Offline manga: `ReaderScreen` revisa la cola completada y abre páginas locales `file://` antes de resolver la fuente por red. `LibraryScreen` respeta `Sólo ya descargados` mostrando mangas con capítulos offline completos; anime queda fuera del filtro hasta implementar descargas de video directas.
- Offline anime directo: `PlayerScreen` muestra descarga solo si `videoUrl` es archivo directo (`mp4`, `mkv`, `webm`, `mov`, `avi`), encola `ANIME_EPISODE`, descarga con headers serializados y reproduce desde disco antes de resolver servidores si el episodio ya existe localmente. HLS (`m3u8`) y DASH (`mpd`) siguen excluidos.
- Navegación: la pantalla mixta de biblioteca ya no aparece como `Anime`; el rail y la preferencia de pantalla inicial muestran `Biblioteca`, manteniendo tabs internas `Anime`/`Manga`.
- Migración de fuente: `EntryDetailsScreen` agrega la acción `Migrar fuente`, busca coincidencias en fuentes instaladas del mismo tipo, actualiza la obra a la nueva URL/source y reemplaza capítulos/episodios conservando visto/leído, bookmarks y progreso cuando coinciden por número o nombre.
- Fuentes: `SourceBrowseScreen` ahora permite cambiar entre `Populares` y `Recientes` usando `getPopular...` y `getLatestUpdates` reales de la extensión; `Recientes` se deshabilita si la fuente no soporta latest. La barra superior sigue usando `getSearch...` sin presentarse como filtro separado.
- Actualización de biblioteca: `DesktopLibraryUpdater` corre al abrir la app si la preferencia está activa y luego cada 6/12/24/48 horas según configuración. Actualiza anime y manga desde fuentes instaladas, agrega episodios/capítulos nuevos y refresca metadata existente sin borrar contenido local si una fuente falla.
- Más/Ajustes: se agregaron preferencias funcionales para actualizar biblioteca automáticamente, actualizar al abrir, intervalo en horas y ejecución manual inmediata.
- Seguimiento fase 1: Desktop registra repositorios/interactors reales de `anime_sync` y `manga_sync`, agrega `Más > Seguimiento` y permite conectar/desconectar cuentas de MyAnimeList, AniList, Kitsu, MangaUpdates, Shikimori, Simkl y Bangumi validando contra APIs reales. Los servicios OAuth usan access token pegado por el usuario; MangaUpdates usa usuario/contraseña y guarda el token de sesión.
- Reproductor interno: Kitsu X Desktop ahora busca LibVLC bundleado dentro del paquete (`libvlc/{os-arch}` o `compose.application.resources.dir`) antes de usar rutas locales de desarrollo. La UI ya no pide instalar VLC al usuario; si falta el motor, indica que la compilación no incluye el paquete completo.
- Home separa progreso por tipo: `Continuar viendo` usa historial/progreso de anime y `Continuar leyendo` usa historial/progreso de manga. Ambas filas pueden mostrar entradas no favoritas si existen en BD con historial real. El reader de manga ya no marca capítulos como leídos al abrir; guarda `history` y `last_page_read` durante la lectura y marca leído solo al llegar al final.
- Detalle de obra refresca la lista remota al abrir desde fuentes instaladas, incluso si ya había capítulos/episodios locales. El merge agrega entradas nuevas y actualiza metadata existente sin borrar leído/visto, bookmarks ni progreso.
- Sincronización Desktop: capítulos y episodios ahora pasan por el mismo contrato base que Android (`prepareNewChapter`/`prepareNewEpisode`, sanitización, reconocimiento de número y deduplicación por URL) antes de escribir BD.
- Actualizaciones: el rail `Actualiz.` muestra el último reporte de actualización con correctas, fallidas y omitidas por series finalizadas/`ONLY_FETCH_ONCE`; cada fila incluye tipo, fuente, mensaje y conteo agregado/actualizado.
- Biblioteca: los chips `Todos`, `En curso`, `Completados` y `Pendientes` ya filtran usando progreso real de episodios/capítulos vistos/leídos y pendientes.
- Biblioteca: la UI deduplica obras por `id` antes de pintar Anime/Manga para evitar repetidos cuando la consulta devuelve una fila por categoría o relación local.
- Onboarding Desktop: al primer arranque aparece un flujo funcional inspirado en Android para elegir modo de contenido (`Anime y Manga`, `Solo Anime`, `Solo Manga`), activar/desactivar banner hero, activar/desactivar recomendaciones y agregar opcionalmente un repositorio de extensiones. Las preferencias se guardan en `prefs.json`, el repo se valida/normaliza y Home/Biblioteca/Explorar respetan el modo elegido. Más > Preferencias rápidas permite cambiar las opciones de experiencia, pero el onboarding no se relanza desde la UI.
- Repositorios: al añadir o editar un repo ya no se pide Anime/Manga; Desktop lee el `index.min.json` para detectar si corresponde a anime o manga y conserva heurística por URL si la red falla.
- Jikan: al agregar una obra a biblioteca, Desktop busca géneros en Jikan, crea categorías faltantes y asigna la obra si `Autocategorizar con Jikan` está activo. Si Jikan falla, la obra se agrega igual sin bloquear el flujo.
- Home: se agregó `Anime de temporada`, alimentado por `https://api.jikan.moe/v4/seasons/now`, con caché local de 6 horas en `jikan-season-now.json`. La fila solo aparece si el modo permite anime y las recomendaciones están activas.
- Más: se agregó la pantalla `Anime de temporada` para consultar manualmente los animes en emisión actualmente. Usa el mismo servicio de Jikan, muestra portada/sinopsis/géneros/score y permite refrescar forzando una consulta nueva.
- Actualizaciones: cada fila del reporte ahora incluye la portada asignada por la fuente/extensión. En sincronizaciones correctas usa `thumbnail_url` recién devuelto por el proveedor; en fallidas u omitidas usa la portada local existente.
- Actualizaciones: la lista visible ahora funciona como feed de novedades reales. Solo muestra capítulos/episodios nuevos, agrupados por `Hoy`, `Ayer` o fecha; obras sin contenido nuevo no generan fila ni se tratan como error. Internamente se conservan fallos para el contador.

## Nota reciente
- Jikan/autocategorías: los nombres de categorías generadas se localizan con el idioma elegido en la app cuando no está en `Todos`; si está en `Todos`, usan el idioma del sistema. Soporta español, portugués, francés, alemán e italiano para los géneros conocidos de Jikan; cualquier idioma no cubierto cae a inglés de forma segura.

## Riesgos / notas recientes
- Instalaciones existentes pueden conservar repos viejos en `~/.local/share/kitsu-x/repos.json`; ahora se pueden editar o eliminar desde Explorar > Repos.
- Los stubs de Activity no implementan navegación Android real; solo permiten cargar clases de extensiones. Si una extensión requiere ejecutar una Activity, necesitará adaptación desktop específica.
- La migración depende de que la fuente destino implemente búsqueda y detalle/capítulos/episodios correctamente; si una extensión devuelve resultados incompletos, se muestra error y no cambia la fuente.
- Los filtros avanzados propios de cada fuente (`getFilterList`) siguen pendientes como fase separada porque cada extensión define controles distintos.
- La actualización de biblioteca es no destructiva: no elimina episodios/capítulos que desaparezcan de una fuente. Esto evita pérdida accidental, pero puede conservar entradas obsoletas hasta que se implemente un reconciliador más fino.
- Seguimiento aún no hace OAuth con callback propio ni sincronización automática por obra; esta fase evita copiar secretos OAuth al cliente Desktop y deja cuentas validadas/persistidas como base segura para la siguiente fase.
- Para distribución final, el paquete nativo debe incluir las librerías LibVLC por plataforma en `libvlc/macos-aarch64`, `libvlc/macos-x64`, `libvlc/windows-x64` o `libvlc/linux-x64` según corresponda. En desarrollo se permite fallback a `/Applications/VLC.app/...` solo para pruebas locales.
- Las extensiones siguen siendo dependientes de terceros: cambios de dominio, HTML, Cloudflare o respuestas incompletas pueden fallar, pero esos fallos ahora quedan visibles en el reporte de `Actualiz.` en lugar de ocultarse solo en logs.

## Contexto anterior
**Fase 4** — Historial con datos reales de BD, Ajustes funcionales, y gestión completa de repositorios de extensiones.

## Archivos modificados / creados anteriores
- `extensions/JvmExtensionManager.kt` — Repos persistidos en disco (`~/.local/share/kitsu-x/repos.json`), añadir/eliminar repos custom, fetch multi-repo, fallback a repos por defecto.
- `screens/BrowseScreen.kt` — 3 pestañas: **Sources** (catálogos), **Extensions** (lista de extensiones desde repos con badge 18+), **Repos** (CRUD de repositorios).
- `screens/HistoryScreen.kt` — Flow reactivo desde `getLibraryAnimeAsFlow` + `getLibraryMangaAsFlow`, búsqueda en tiempo real, click navega a `EntryDetailsScreen`.
- `screens/SettingsScreen.kt` — Toggle NSFW, selector de idioma, auto-update switch, sección About, botones de datos.

## Repositorios de extensiones
- No hay repositorios incluidos por defecto.
- `~/.local/share/kitsu-x/repos.json` es la fuente persistida.
- Explorar > Repos permite añadir, editar y eliminar URLs de `index.min.json`.

## Estado actual
- App corriendo en JVM sin errores críticos.
- Flujo completo: Library → Details → Reader/Player.
- Browse: Sources → SourceBrowseScreen → MangaDex live search → EntryDetails → add to library.
- Browse: Extensions → carga extensiones reales de todos los repos configurados con badge NSFW.
- Browse: Repos → añadir URL custom de `index.min.json`, eliminar, persistido en disco.
- History: muestra todos los items en biblioteca con búsqueda live.
- Settings: preferencias funcionales con toggle/dropdown/switch.

## Siguiente paso recomendado
- Fase 5C: distribución con packaging nativo (`.dmg` / `.exe`).

# CHANGELOG AI

## [1.0.0] - 2026-07-01

### Changed - 2026-07-02
- Ajustada la interfaz desktop para acercarla al layout tablet Android: rail lateral compacto granate, acento rosa, tabs subrayadas en Explorar, filas oscuras amplias para repositorios y pantalla Más tipo menú.
- Se mantuvo el cambio en la capa Compose Desktop sin agregar dependencias ni tocar lógica de datos.
- Agregada pantalla inicial `HomeScreen` con secciones horizontales `Continuar viendo`, `Nuevos episodios` y `Mi Lista`, usando tarjetas con dimensiones estables y ellipsis para títulos largos.
- Acortadas etiquetas de navegación, pestañas y categorías para evitar cortes visuales en la interfaz desktop.
- Rediseñada la pantalla de detalle de obra (`EntryDetailsScreen`) con layout tablet: barra superior granate, panel de portada/información a la izquierda, episodios/capítulos a la derecha, botón flotante Continuar y textos controlados con ellipsis.
- Eliminada mockdata visual en Home/Detalle: se retiraron badges falsos (`NUEVO`, `Ep 1`, `Cap 1`) y ahora se muestran conteos reales de pendientes desde `LibraryAnime`/`LibraryManga`.
- Conectadas acciones reales en detalle: seguir/desseguir actualiza `favorite`, filtrar pendientes usa `seen/read`, abrir un ítem marca visto/leído y `Terminar` marca episodios/capítulos como completados.
- Movida la selección de servidor al reproductor: el engrane abre un menú con los streams reales disponibles, marca el preferido y cambia el video activo sin mockdata.
- Agregados atajos de teclado al reproductor: espacio play/pause, flechas izquierda/derecha para saltar 10s, arriba/abajo para volumen, `M` mute, `F` pantalla completa y `Esc` para cerrar menú/salir de pantalla completa.
- Ajustado el salto de opening/ending a una cápsula roja `+85 s` dentro de los controles del reproductor, funcional en modo normal y pantalla completa.
- Endurecido el resolver del player para intentar fuentes alternativas cuando la fuente exacta no existe o no devuelve servidores compatibles en Desktop.
- Corregido el foco del menú de servidores para que `Espacio` vuelva a pausar/reanudar tras cerrar el engrane, y eliminado el selector antiguo de servidores bajo la metadata.
- Armonizados los acentos del reproductor y ajustes de extensiones a rojo Kitsu X, retirando los tonos anaranjados del flujo tocado.
- Agregada preferencia funcional de servidor/reproductor por fuente de anime: puede editarse en ajustes de la extensión, guardarse desde el engrane del player y se aplica automáticamente si el servidor está disponible.
- Corregido `Continuar viendo`: el reproductor guarda `lastSecondSeen`/`totalSeconds`, Home muestra minutos restantes reales y abre directo el episodio en la posición guardada.
- Ajustados badges de Home con dimensiones estables y centrado correcto; el botón `+85 s` del reproductor se redujo para integrarse mejor con los controles.
- Reforzado `Continuar viendo` para refrescar el progreso de episodios mientras Home está abierta, guardar avance aunque VLC aún no reporte duración total y capturar atajos del player desde AWT para que `Espacio` funcione con una pulsación normal sobre el video.
- Corregida la sincronización real de `Continuar viendo` para anime: Desktop ahora replica el flujo Android de Kitsu X guardando progreso en milisegundos, haciendo upsert de `animehistory` y alimentando Home desde `GetAnimeHistory.subscribe("")`; las tarjetas de continuar muestran barra de progreso roja y overlay de play como la composición original.
- Agregados stubs Desktop de `android.webkit` y clases relacionadas para evitar fallos de extensiones Android como AnimeAv1 por `NoClassDefFoundError: android/webkit/WebViewClient`.
- Documentado el plan de alineación Desktop contra el repo Android original en `docs/DESKTOP_ORIGINAL_ALIGNMENT.md`, separando funciones aplicables a escritorio de funciones Android irrelevantes.
- Rehecha la Home Desktop tomando como referencia `HomeScreenContent.kt`: hero con datos reales, filas landscape para continuar/novedades, filas poster para biblioteca/categorías, badges centrados y sin mockdata.
- Ajustado `EntryDetailsScreen` para que el FAB `Continuar/Iniciar` use el siguiente episodio/capítulo pendiente real y las filas muestren estado/progreso sin textos largos desbordados.
- Ajustado el reproductor para que `Espacio` haga play/pause al soltar la tecla con una pulsación normal y el chip `+85 s` tenga proporción tipo cápsula.
- Corregido el CTA del hero de Home: `Continuar viendo/leyendo` ahora es un componente con ancho/alto estables, texto centrado, icono alineado y overflow controlado; badges/chips de Home también quedan con centrado explícito.
- Fase detalle: acciones compactas, chips de género y FAB `Continuar/Iniciar` ahora cumplen la regla de UI con dimensiones, centrado, bordes y overflow definidos.
- Fase Explorar: tabs, chips Anime/Manga/Idioma, botones `Instalar`/`Desinstalar`/`Añadir` y badges de extensiones ahora tienen dimensiones, centrado y overflow definidos.
- Fase Biblioteca: tabs, filtros, tarjetas y badges de tipo/pendientes usan dimensiones estables, textos centrados y títulos de dos líneas con overflow controlado.
- Fase Más/Ajustes: filas, switches, chips rápidos, selector de idioma y valores informativos usan pesos, anchos máximos y overflow controlado.
- Corrección Explorar: las filas de extensiones ahora usan altura compacta, columna de texto con ancho real, metadata en una sola línea, badges estables y acciones fijas a la derecha para evitar textos verticales o botones estirados.
- Fase funcionalidad general: la pantalla Más dejó de tener filas vacías; Historial navega, Ajustes desplaza a preferencias, Reproductor edita el salto de opening/ending, y Categorías/Estadísticas/Datos/Descargas muestran datos reales o rutas locales accionables.
- Explorar ya no muestra `Fuentes integradas` ni fallback mock de manga; las fuentes salen solo de extensiones reales instaladas.
- Al desinstalar una extensión se descarga también del loader JVM en memoria, por lo que sus fuentes desaparecen sin reiniciar la app.
- El diálogo de repositorios ahora pide solo URL y tipo; el nombre del repo se infiere automáticamente desde el enlace.
- Los nombres de extensiones remotas se normalizan al estilo Mihon/Aniyomi removiendo prefijos como `Aniyomi:`, `Tachiyomi:` o `Mihon:`.
- Corrección visual Repos: la cabecera de repositorios usa título con peso y botón `Añadir` de ancho fijo, evitando que el botón se estire; las filas de repo quedan más compactas con textos/íconos centrados.
- Más: `Categorías`, `Estadísticas` y `Acerca de` dejaron de abrir popups informativos y ahora navegan a pantallas completas estilo tablet Android.
- Agregada `CategoriesScreen` con datos reales de repositorios de categorías: tabs Anime/Manga, crear, renombrar, ocultar, borrar y reordenar con controles de escritorio.
- Agregada `StatsScreen` con métricas reales de biblioteca para anime/manga: siguiendo, empezados, totales, vistos/leídos, pendientes y marcados.
- Agregada `AboutScreen` con bloque de marca Kitsu X Desktop, versión, releases, issues, licencias y enlaces útiles.
- Repositorios de extensiones: eliminados los repos default/mock inyectados por código; ahora la lista es solo la persistida por el usuario.
- Repositorios de extensiones: agregada edición real de URL/tipo con nombre inferido automáticamente, y eliminación efectiva sin restaurar defaults.
- Categorías: el estado vacío ahora solo indica que aún no hay categorías existentes y mantiene el botón `Añadir`.
- Arranque Desktop: eliminado el seed de animes/mangas/capítulos/episodios mock en bases nuevas.
- Fase 1 Explorar/Extensiones: el editor de repos valida URL http(s), bloquea duplicados, normaliza `/index.min.json` y mantiene botones/chips con dimensiones fijas.
- Fase 1 Explorar/Extensiones: la pestaña Extensiones distingue entre “no hay repos de anime/manga” y “no se encontraron extensiones”.
- Fase 1 Explorar/Extensiones: eliminar un repo ahora pide confirmación y aclara que no borra extensiones ya instaladas.
- Fase 1 Explorar/Extensiones: las filas de repos muestran nombre, tipo y URL con alto/overflow controlado.
- Compatibilidad extensiones Desktop: agregados stubs JVM mínimos `android.app.Activity` y `android.os.Bundle` para evitar fallos de classloader en extensiones que declaran actividades auxiliares.
- Explorar/Extensiones: agregado chip visible `NSFW` junto al filtro de idioma para alternar `prefs.showNsfw` y mostrar extensiones marcadas como adultas, como `Ikigai Mangas`.
- Más/Ajustes: agregado switch `Mostrar contenido NSFW` en preferencias rápidas.
- Corrección extensiones manga: el loader JVM ya no descarta fuentes reales por terminar en `Source`, deduplica por `id` y los fallbacks de extensiones manga dejan de marcarse como anime por idioma.
- Reader manga: agregado fallback Desktop para `Ikigai Mangas` cuando la extensión devuelve 0 páginas; extrae las imágenes del HTML SSR del capítulo y carga imágenes con `Referer`.
- Fase 5A Backup/Restore: agregado acceso `Backup y restauración` en Más para exportar/importar `.tachibk` con bases SQLite, preferencias, repos y metadata/settings de extensiones.
- Fase 5B Descargas manga: agregada cola persistente de descargas Desktop, pantalla `Cola de descargas`, descarga real de páginas de capítulos manga con progreso, reintento, cancelación, eliminación y apertura de carpeta.
- Fase 5B.2 Offline manga: el reader abre capítulos manga descargados desde disco antes de pedir red, y el filtro `Sólo ya descargados` en Biblioteca muestra mangas con capítulos offline completos.
- Fase 5B.3 Offline anime directo: el player permite encolar episodios solo cuando el servidor entrega archivo directo (`mp4`/`mkv`/`webm`/etc.), descarga con headers de la fuente, reproduce desde archivo local si existe y conecta `Sólo ya descargados` para anime con episodios offline reales.
- Navegación: renombrada la sección lateral `Anime` a `Biblioteca` porque la pantalla contiene Anime y Manga; la pantalla inicial de preferencias también muestra `Biblioteca`.
- Detalle de obra: al abrir una obra desde fuentes de anime/manga, `EntryDetailsScreen` refresca capítulos/episodios desde la extensión aunque ya existan registros locales, agregando novedades y actualizando metadata sin perder leído/visto, bookmarks ni progreso.

### Added
- Created `desktop-app` Compose Multiplatform module for Kitsu-X Desktop.
- Implemented `setupDesktopInjekt()` in `DesktopModules.kt` for database and DI configuration.
- Added Voyager navigation routing, Sidebar layout shell, and theme colors matching the Kitsu-X original red/black style.
- Created `LibraryScreen` displaying Anime and Manga grids with responsive adaptive columns and hover transitions.
- Created `BrowseScreen` and `SourceBrowseScreen` featuring remote extension listing downloads and live MangaDex API searches.
- Created `EntryDetailsOverlay` dialog to view details and toggle "Add to Library" directly in the SQLDelight DB.

### Changed
- Converted core modules (`core-metadata`, `:source-local`) to multiplatform target configurations.
- Renamed Gradle version catalog configurations to avoid JetBrains Compose plugin clashes.
- Excluded `kotlinx-coroutines-android` from the desktop compile paths to prevent JVM Main dispatcher crash.

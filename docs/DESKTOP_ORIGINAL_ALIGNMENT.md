# Desktop Alignment With Kitsu X Android

## Objetivo

Kitsu X Desktop debe reutilizar el criterio visual y funcional del repo Android original, aplicando solo funciones relevantes para escritorio.

## Referencias base

- Home: `app/src/main/java/eu/kanade/presentation/home/HomeScreenContent.kt`
- Home data/model: `app/src/main/java/eu/kanade/tachiyomi/ui/home/KitsuXHomeScreenModel.kt`
- Player progress/history: `app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerViewModel.kt`
- Anime history: `app/src/main/java/eu/kanade/tachiyomi/ui/history/anime/AnimeHistoryScreenModel.kt`
- Library anime: `app/src/main/java/eu/kanade/presentation/library/anime/*`
- Browse/source cards: `app/src/main/java/eu/kanade/presentation/browse/*`

## Desktop scope

Aplicar:
- Layout tablet/desktop: rail lateral, filas horizontales, cards landscape/poster, hero opcional si hay datos reales.
- Continuar viendo con historial real, progreso real y apertura directa del episodio.
- Reproductor con progreso, selección de servidor, atajos de teclado, skip `+85s` y preferencias de servidor.
- Extensiones, repositorios, biblioteca, explorar, historial y ajustes necesarios para escritorio.

No aplicar por ahora:
- Funciones Android puras: widgets, intents móviles, notificaciones Android, WorkManager móvil, descarga offline Android, permisos de almacenamiento Android, onboarding móvil completo.
- WebView Android real. En Desktop solo hay stubs de compatibilidad; retos interactivos requieren una fase propia con browser embebido o flujo externo.

## Regla de implementación

Antes de rediseñar una pantalla Desktop, revisar primero el archivo Android equivalente y portar solo el patrón útil. Si un componente requiere servicios Android no disponibles, definir fallback Desktop explícito.

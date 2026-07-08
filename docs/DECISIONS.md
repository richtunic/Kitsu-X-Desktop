# DECISIONS

Fecha: 2026-07-01
Decisión: Guardar las bases de datos de SQLDelight en la ruta local del usuario (~/.local/share/kitsu-x/db/) en la JVM y excluir kotlinx-coroutines-android.
Motivo: Persistencia nativa entre arranques de la aplicación de escritorio y evitar fallos de inicialización del Main Dispatcher en la JVM.
Alternativas descartadas: Guardar en memoria (se perdían los favoritos) o inyectar stubs de Android (complicaba el compilador).
Impacto: Estabilidad absoluta en lanzamientos y compatibilidad KMP multiplataforma limpia.

Fecha: 2026-07-03
Decisión: Agregar stubs JVM de `android.webkit` y dependencias mínimas (`Bitmap`, `Message`, `SslError`) para Kitsu X Desktop.
Motivo: Algunas extensiones Android, como AnimeAv1, referencian clases WebView aunque se ejecuten desde Desktop; sin stubs fallaban con `NoClassDefFoundError` durante carga/uso de fuente.
Alternativas descartadas: Incluir un WebView Android real en JVM (inviable) o ignorar extensiones con referencias WebView (rompe compatibilidad de fuentes).
Impacto: Mejora compatibilidad de extensiones que solo necesitan resolver referencias Android. No implementa un motor WebView real ni bypass completo de Cloudflare; fuentes que dependan de challenge interactivo requerirán fase separada con browser embebido o flujo externo.

Fecha: 2026-07-03
Decisión: El loader JVM de extensiones identifica fuentes instanciables por tipo e ignora clases abstractas por reflection, no por sufijos de nombre como `Source`.
Motivo: Extensiones manga modernas de Keiyoushi pueden generar clases `ExtensionGenerated` que heredan de fuentes obfuscadas; filtrar por nombre podía ocultar fuentes válidas o clasificar fallbacks manga como anime.
Alternativas descartadas: Mantener heurísticas por nombre de clase o depender del idioma para inferir anime/manga.
Impacto: Mejora compatibilidad de manga en Desktop y evita regresiones en extensiones instaladas como `Ikigai Mangas` y `Olympus Scanlation`.

Fecha: 2026-07-05
Decisión: Implementar seguimiento Desktop por fases, empezando por persistencia/validación de cuentas y repositorios de track, sin copiar secretos OAuth hardcodeados del módulo Android.
Motivo: MyAnimeList, AniList, Kitsu, MangaUpdates, Shikimori, Simkl y Bangumi requieren flujos de autenticación distintos; copiar secretos al cliente Desktop sería inseguro y difícil de mantener.
Alternativas descartadas: Arrastrar el módulo Android completo al Desktop o duplicar credenciales OAuth privadas en código JVM.
Impacto: Desktop puede conectar/desconectar cuentas con tokens/credenciales reales y queda listo para sincronización por obra; OAuth con callback propio queda como fase posterior.

Fecha: 2026-07-05
Decisión: Mantener un reproductor interno integrado para Desktop usando LibVLC bundleado con la app, sin pedir al usuario instalar VLC como requisito.
Motivo: La experiencia esperada es instalar Kitsu X Desktop y reproducir anime sin pasos externos. LibVLC permite conservar los controles propios del reproductor y compatibilidad amplia de formatos/streams.
Alternativas descartadas: Depender de VLC instalado por el usuario o migrar ahora a otro motor de video. Lo primero rompe la experiencia de instalación; lo segundo implica mayor riesgo y más código en una fase sensible.
Impacto: El runtime busca primero LibVLC empaquetado por plataforma. El fallback a VLC local queda solo como ayuda de desarrollo; el paquete distribuible debe incluir el motor nativo.

Fecha: 2026-07-07
Decisión: Refrescar detalles de obras desde la fuente al abrir `EntryDetailsScreen` con merge no destructivo de episodios/capítulos.
Motivo: Las fuentes pueden mostrar obras actualizadas en `Recientes`, pero el detalle reutilizaba listas locales si ya existía contenido, ocultando capítulos/episodios nuevos.
Alternativas descartadas: Refrescar solo cuando la lista local está vacía (mantiene contenido viejo) o reemplazar toda la lista local (arriesga progreso, leído/visto y bookmarks).
Impacto: Al abrir una obra de anime o manga, Desktop agrega novedades y actualiza metadata remota conservando estado local del usuario.

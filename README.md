# Kitsu X Desktop

Kitsu X Desktop is the desktop companion to [Kitsu X for Android](https://github.com/richtunic/Kitsu-X). It is a Kotlin/Compose Desktop app for watching anime and reading manga with extension-based sources, local library management, updates, downloads, history, categories, tracking, and a desktop-first player/reader experience.

> Status: alpha. The app is usable for development and testing, but packaging and cross-platform release automation are still being finalized.

## Why a Separate Repository?

The Android app and the Desktop app share the Kitsu X product identity, but the Desktop build has different runtime requirements, packaging, source compatibility layers, filesystem paths, video engine handling, and release flow. Keeping Desktop in this repository makes releases, issues, CI, and platform-specific work easier to manage.

Android repository: <https://github.com/richtunic/Kitsu-X>

## Features

- Anime and manga library with progress, pending items, completed filters, and category support.
- Extension repository support with automatic anime/manga repo categorization.
- Desktop-compatible extension loading with JVM stubs for selected Android APIs.
- Anime player with resume, keyboard shortcuts, server selection, fullscreen controls, and configurable skip seconds.
- Manga reader with local/offline page support.
- Library updater that reports successful updates, failed sources, skipped finished titles, and new content only.
- Onboarding flow for first launch: content mode, hero banner, recommendations, and optional repository setup.
- Jikan integration for seasonal anime and optional automatic category assignment.
- Backup and restore for local desktop data.
- Tracking account setup foundation for MAL, AniList, Kitsu, MangaUpdates, Shikimori, Simkl, and Bangumi.

## Requirements

- macOS, Windows, or Linux desktop environment.
- JDK 17.
- Internet access for extension repositories, Jikan metadata, and source content.
- For video playback, packaged builds should include LibVLC for the target platform. Development builds can use a local VLC installation as a fallback where supported.

## Development

Clone the repository:

```bash
git clone https://github.com/richtunic/Kitsu-X-Desktop.git
cd Kitsu-X-Desktop
```

Run the desktop app:

```bash
./gradlew :desktop-app:jvmRun
```

Compile the Desktop target:

```bash
./gradlew :desktop-app:compileKotlinJvm
```

Useful local data paths:

- App data: `~/.local/share/kitsu-x`
- Databases: `~/.local/share/kitsu-x/db`
- Extensions: `~/.local/share/kitsu-x/extensions`
- Downloads: `~/.local/share/kitsu-x/storage/downloads`

## Extension Repositories

Kitsu X Desktop does not ship with extension repositories enabled by default. Add repositories from **Explore > Repos** or during onboarding.

When adding a repository, Desktop reads `index.min.json` and automatically detects whether the repository contains anime or manga extensions.

## Current Limitations

- Third-party sources can break when websites change domains, HTML, Cloudflare behavior, or API responses.
- WebView-dependent extensions may still need desktop-specific handling beyond the current JVM stubs.
- Native packaging is not final. Release builds should bundle LibVLC per platform before being distributed.
- Advanced source filters are still pending because each extension defines its own filter controls.

## Project Layout

- `desktop-app/` - Compose Desktop app, screens, desktop services, player, reader, updater, and extension UI.
- `desktop-stubs/` - Minimal JVM stubs for Android classes referenced by extensions.
- `core/`, `data/`, `domain/`, `source-api/`, `source-local/` - Shared Aniyomi/Mihon-derived modules adapted for desktop.
- `docs/` - StaffOS notes, handoff, decisions, and development context.

## Releases

Desktop releases should live in this repository, separate from Android APK releases. Recommended artifacts:

- macOS: `.dmg` or `.pkg`
- Windows: `.exe` or `.msi`
- Linux: `.AppImage`, `.deb`, or `.rpm`

Until packaging is finalized, use `./gradlew :desktop-app:jvmRun` for testing.

## Español

Kitsu X Desktop es la version de escritorio de [Kitsu X para Android](https://github.com/richtunic/Kitsu-X). Usa Kotlin y Compose Desktop para ofrecer biblioteca de anime/manga, extensiones, actualizaciones, descargas, historial, categorias, seguimiento, lector y reproductor adaptados a escritorio.

Este repo esta separado del Android porque Desktop tiene runtime, empaquetado, rutas locales, compatibilidad de extensiones y flujo de releases distintos. Android sigue en `richtunic/Kitsu-X`; Desktop vive aqui.

Comandos principales:

```bash
./gradlew :desktop-app:jvmRun
./gradlew :desktop-app:compileKotlinJvm
```

## License

Licensed under the Apache License 2.0. See [LICENSE](./LICENSE).

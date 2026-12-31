# Changelog

## Unreleased

- Simplified navigation to Search and Bookmarks across all platforms.
- Centered Android home search and grouped sorting and filtering into two menus.

- Added session-only Torznab, connection testing and retries for failed providers.
- Added custom upload dates, separate sort preferences, result limits and richer detail panels.
- Added Android share-in, wallpaper colors, pure black and grouped settings.

- Added title, provider, viewed and calendar filters from the original project.
- Added optional BangumiMoe and improved category detection.
- Added Android result details, sharing, provider search and desktop-compatible bookmark transfers.
- Added history controls and clearer provider failure messages on both platforms.

## 1.0.0 — First public release

The first public version brings the desktop prototype and a new Android client into one Kotlin project. Earlier 2.x labels referred to private Mac previews. The public release sequence starts at 1.0.0.

- Search 24 provider adapters with per-source controls, error reports and duplicate filtering.
- Sort by peer count or upload date and save bookmarks.
- Open magnets with the system client or save verified torrent metadata.
- Switch between dark and light themes. Control autocomplete and local search history.
- Build desktop packages and Android APKs from a shared Gradle project.

### Known limitations

- Availability depends on third-party sites. Some providers publish incomplete counts or change their layouts.
- The app reads one page per provider. Some mirror detail pages expose multiple magnets.
- Bookmark JSON import and export are desktop features. There is no cross-device sync.
- The macOS glass styling is custom Swing rendering. System dialogs and window decorations may use the operating system’s selected appearance.

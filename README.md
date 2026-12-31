<div align="center">

<img src="icon.png" alt="" width="86">

# TorrentSearch

Search across torrent indexes, compare releases and open a magnet in your preferred client.

**Kotlin · macOS · Windows · Linux · Android**

[Get started](#get-started) · [Screenshots](#screenshots) · [Build from source](#build-from-source) · [How it works](docs/ARCHITECTURE.md) · [Release notes](CHANGELOG.md)

</div>

![Gentoo Linux results on macOS sorted by upload date, with Magnet and Torrent actions](docs/screenshots/macos-results.webp)

## Get started

Choose a build from the repository’s **Releases** section. The [release checklist](docs/RELEASING.md) explains how maintainers prepare each package.

| Platform | Package | Launch |
| --- | --- | --- |
| macOS on Apple silicon | Mac arm64 ZIP with bundled runtime | Extract the ZIP and open TorrentSearch.app. The local build also includes Start.command. |
| Windows | Portable desktop ZIP | Extract the entire folder and run the TorrentSearch.bat file inside bin. |
| Linux | Portable desktop ZIP | Extract the folder and run `sh bin/TorrentSearch` from inside it. Install xdg-utils for external links. |
| Android 10 or later | Signed APK | Install the APK and open TorrentSearch. A debug APK is intended for testing. |

The portable ZIP needs Java 17 or newer with desktop support. Keep the **bin** and **lib** directories together. Native app images built by GitHub Actions bundle a runtime. Local Mac builds are unsigned and unnotarized.

### Your first search

1. Enter a title such as **Ubuntu**. Press Return or select a suggestion.
2. On Android, tap **Sort**, choose **Seeders**, **Upload date** or **Peers**, select a direction and tap **Apply**. On desktop, select **Peers** or **Upload date** twice to reverse the order. Missing values stay at the bottom.
3. Select **Magnet** to open the link in the system’s default torrent client, or **Torrent** to save the metadata file to Downloads.
4. Save results for later using the bookmark icon on desktop or **Save** on Android.

TorrentSearch finds and verifies torrent metadata. Your torrent client handles the transfer of the underlying files. Use it only for material you have permission to access and share.

## Screenshots

### Android

| Home | Search results | Bookmarks |
| :---: | :---: | :---: |
| [![Centered search bar and recent searches](docs/screenshots/android-home.webp)](docs/screenshots/android-home.webp) | [![Gentoo Linux results with filters and sorting](docs/screenshots/android-results.webp)](docs/screenshots/android-results.webp) | [![Saved Gentoo Linux torrents](docs/screenshots/android-bookmarks.webp)](docs/screenshots/android-bookmarks.webp) |

| General settings | Search settings | Providers |
| :---: | :---: | :---: |
| [![Dark mode, pure black and safe mode switches](docs/screenshots/android-general.webp)](docs/screenshots/android-general.webp) | [![Search limits, suggestions and history](docs/screenshots/android-search.webp)](docs/screenshots/android-search.webp) | [![Provider selection and Torznab connection](docs/screenshots/android-providers.webp)](docs/screenshots/android-providers.webp) |

### Desktop

[View the full macOS search screenshot](docs/screenshots/macos-results.webp)

| Search suggestions | Light appearance |
| --- | --- |
| ![Suggestions aligned with the search field](docs/autocomplete.png) | ![Bookmarks in the light desktop theme](docs/light.png) |

## Explore the app

- **Search** combines one page from each enabled source. The app includes 25 adapters, including mirrors. BangumiMoe is opt-in. It enables 21 on a fresh installation. If one site fails, other results can still appear.
- **Categories** let you narrow a search. Choose a category or enable **Seeded only** to narrow the list. A missing seed count is excluded by this filter.
- **Settings** lets you switch between light and dark mode. The choice persists across launches. Android uses Jetpack Compose with Material 3, expressive shapes and spring motion. macOS uses a custom glass effect drawn in Kotlin. Windows uses restrained surfaces and Segoe UI. Linux uses the system’s logical sans-serif font.
- **Providers** shows individual results and errors. On Android, find this list inside Settings. Safe mode hides known adult labels and disables both Pirate Bay entries. Unlabelled content can still appear.
- **Bookmarks** stay on your device. Use **File** on desktop or **Settings → Library** on Android to transfer JSON between devices. Imports merge with existing bookmarks and skip duplicates.
- **Filter results** from the desktop category menu or the Android **Filters** chip. Limit results to specific providers or a calendar period, hide items viewed in this search, or match every search word. For example, `Cafe S02E01` matches `Café.2x01`. Bookmarks also support filtering by title.
- **Details** opens when you select a result title. Android can copy or share the source URL or magnet from this panel. Descriptions appear when supplied by the index.

### Search controls

Choose **Filters** for an inclusive upload date range or a calendar preset. Search and Bookmarks remember their sort orders separately. Search settings let you cap the displayed results after filtering and sorting. Choose **Retry failed** to keep the successful results and request only the sources that failed.

On Android, share plain text to TorrentSearch to prepare a query. Tap **Go** to submit it. Quick search focuses the field automatically. General settings include pure black in dark mode and wallpaper colors on Android 12 or newer.

### Connect Jackett or Prowlarr

1. Open **Providers → Torznab** on desktop or **Settings → Providers → Connect indexer** on Android.
2. Enter your HTTPS Torznab endpoint and API key in separate fields. Choose **Test and connect**.
3. New searches include the connected indexer. Reconnect after restarting the app.

One custom connection is supported per session. It requires a trusted HTTPS certificate. The API key stays in memory, and the app discards authenticated result links. Only entries with a usable BitTorrent v1 hash appear. For these entries the Torrent button uses the public iTorrents cache, which receives the hash. Use Magnet if you prefer to skip that request.

### Details and previews

Select a title to inspect the file size, swarm counts and info hash. **Load description** requests plain text from supported Nyaa, DMHY, LinuxTracker and 1337x pages. **Load movie preview** requests YTS details and available images on demand. Availability depends on the provider. Turn off in-app details to open the source by default.

### Desktop shortcuts

| Action | macOS | Windows and Linux |
| --- | --- | --- |
| Focus search | ⌘ F | Ctrl F |
| Start a new search | ⌘ N | Ctrl N |
| Search or Bookmarks | ⌘ 1–2 | Ctrl 1–2 |
| Provider status | ⌘ P | Ctrl P |
| Search history | ⌘ Y | Ctrl Y |
| Settings | ⌘ , | Ctrl , |

Use the arrow keys to move through suggestions, Return to select and Escape to dismiss.

## Privacy and network requests

**Google suggestions are enabled by default.** After two characters and a short pause, the app sends partial text to Google’s unofficial suggestions endpoint. Switch this off in Settings to use only matching local history. Submitted searches go to the providers you enable. Academic Torrents uses a locally cached catalogue when enabled.

Some sites require a second request for a magnet. If a result has no direct torrent URL, the Torrent action requests the info hash from iTorrents. A missing or mismatched file is rejected. A matching hash identifies the metadata and says nothing about the safety of its contents.

The app keeps up to 20 recent searches, bookmarks and preferences in local storage. Turn off **Save new searches to history** to pause recording. Use **History → Clear history** on desktop or **Settings → Library → Clear search history** on Android. There is no account, analytics service or hosted search backend.

## Build from source

Use JDK 21 and the included Gradle wrapper. The first build downloads dependencies from the configured repositories. On Windows use `gradlew.bat` in place of `./gradlew`.

### Desktop

The desktop-only flag lets you build without installing the Android SDK.

```sh
./gradlew -PdesktopOnly :desktop:check :desktop:installDist
./gradlew -PdesktopOnly :desktop:run
```

The runnable folder is `desktop/build/install/TorrentSearch`. The checks run offline fixtures and render both themes in `desktop/build/preview`. Run `./gradlew -PdesktopOnly :desktop:distZip` to create a portable archive.

### Android

Install Android SDK Platform 37.0 and Build Tools 36.0.0. Set ANDROID_HOME or configure the SDK location in Android Studio.

```sh
./gradlew -PandroidOnly :android:assembleDebug
```

Find the test build at `android/build/outputs/apk/debug/android-debug.apk`. For distribution, run the release checks and sign the release APK with your own key. See [Releasing](docs/RELEASING.md).

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| A provider returns no matches | Check its report, remove category filters or disable Seeded only. A site may have changed its layout or require JavaScript. |
| A magnet does nothing | Set a default handler for the magnet protocol in your operating system. On Linux, check that xdg-open is installed. |
| A torrent file is unavailable | Try Magnet or open the original source page. Some files are absent from the cache. |
| A result has several versions | Open the source page to choose a specific variant. For some mirrors, the app can resolve only the first magnet on a detail page. |

## Contributing

Start with the [code walkthrough](docs/ARCHITECTURE.md). Include a small offline fixture with parser changes. For UI changes, check both themes and narrow windows. Please omit private search history, credentials and personal links from bug reports.

## Credits and license

This app was created using **vibe coding via ChatGPT**. Rahul Duhan directed the product design, reviewed the interface and guided the iterations.

This is an independent adaptation of [Prajwal Chapagain’s TorrentSearch](https://github.com/prajwalch/TorrentSearch). The original icon, search filters and provider work are credited under the [MIT license](LICENSE). See [NOTICE](NOTICE) for third-party acknowledgements.

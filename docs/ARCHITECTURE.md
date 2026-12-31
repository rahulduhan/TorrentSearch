# How TorrentSearch works

Start with [Search.kt](../core/Search.kt). It contains the rules used by both interfaces. The desktop and Android modules compile the same Kotlin files from the core directory. The core has no Swing or Android imports.

## Follow one search

1. **Capture the query.** [Suggestions.kt](../desktop/Suggestions.kt) manages keyboard navigation on desktop. [SearchModel.kt](../android/src/main/kotlin/SearchModel.kt) owns Android search state. Both wait 260 milliseconds before requesting optional Google suggestions. Selecting a suggestion submits the query.
2. **Choose providers.** State.activeSources applies the saved selection, safe mode and the browsing capability of each source. Search uses all eligible sources. Top and Latest use the browse subset.
3. **Run requests concurrently.** The desktop assigns a generation number to each search. When a late response arrives, [Main.kt](../desktop/Main.kt) checks that number before updating the view. Android cancels the previous coroutine job and checks for cancellation after each request. This prevents a slow response from overwriting a newer search.
4. **Parse the response.** [Providers.kt](../core/Providers.kt) defines Hit and dispatches requests. [Indexes.kt](../core/Indexes.kt), [MoreProviders.kt](../core/MoreProviders.kt) and [Mirrors.kt](../core/Mirrors.kt) convert different JSON and HTML layouts into that common type.
5. **Build the list.** prepareResults filters rows, groups them by info hash or unresolved page URL and prefers a row that contains the selected sort field. [Sorting.kt](../core/Sorting.kt) keeps missing values last. Zero peers is a known count. Minus one means unknown.
6. **Hand off the result.** A mirror may need a details request to resolve a magnet. [Platform.kt](../desktop/Platform.kt) opens links through the desktop environment. Android uses an ACTION_VIEW intent. Neither frontend selects a particular client.

## Optional indexer and details

[Indexer.kt](../core/Indexer.kt) checks the capabilities endpoint before adding an in-memory search source. The app snapshots this connection for each search. Bookmarks store the name, hash and public metadata without authenticated URLs. [Details.kt](../core/Details.kt) restricts optional requests to known HTTPS providers. Movie previews require matching IDs and hashes, and the two frontends bound image dimensions before decoding.

## Result filters

[ProviderCategories.kt](../core/ProviderCategories.kt) translates site-specific category IDs into shared labels. [TorrentFilters.kt](../core/TorrentFilters.kt) builds the title matcher once per filter pass. The provider and date checks run before duplicate removal so a matching copy can survive when another source is hidden. Viewed IDs stay in memory for the current search. The two interfaces use the same JSON bookmark reader, which validates the complete import before merging it.

## What the Torrent button verifies

[Network.kt](../core/Network.kt) limits the amount of data read after gzip decompression. [TorrentFile.kt](../core/TorrentFile.kt) locates the original encoded info dictionary and compares its BitTorrent v1 info hash with the selected result. Re-encoding the dictionary could change its bytes. Only matching metadata is passed to the Downloads writer. The app does not support v2-only hashes.

## Appearance and persistence

[State.kt](../core/State.kt) reads preferences, recent searches and saved hits. It writes a temporary file before replacing the previous copy. The settings schema has its own version number so early Mac preferences survive the change to public version 1.0.0.

| Platform | Storage |
| --- | --- |
| macOS | ~/Library/Application Support/TorrentSearch/state.json |
| Windows | %APPDATA%/TorrentSearch/state.json |
| Linux | $XDG_CONFIG_HOME/torrentsearch/state.json, defaulting to ~/.config/torrentsearch/state.json |
| Android | state.json in private app storage |

[Glass.kt](../desktop/Glass.kt) contains the desktop palette, custom buttons and vector icons. Changing the desktop theme recreates the view, retains the completed results and stops pending requests. [Expressive.kt](../android/src/main/kotlin/Expressive.kt) uses public Material 3 typography, shape and animation APIs. Compose recomposes when the saved preference changes.

## Add a provider

Choose a source that permits the planned use. Add its name and query mapping in MoreProviders.kt or a dedicated adapter. Use encoded query values and keep HTTP work outside UI callbacks. Return only valid Hit objects. Leave dates empty if the source does not supply a reliable upload date.

Add a small synthetic response to [Checks.kt](../desktop/Checks.kt). Test an empty response, missing fields and a valid magnet. Run the desktop checks and compile Android before submitting a change. Fixtures exercise parser assumptions. A separate live test is needed to check each site.

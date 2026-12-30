# Preparing v1.0.0 for GitHub

## 1. Put the source in a repository

Extract the source archive. The folder containing README.md, gradlew, core, desktop, android and .github is the repository root. Keep the hidden .github directory. Do not commit distribution ZIPs, signing keys or the build folders. Use Git or GitHub Desktop so the executable bit on gradlew and the workflow directory are preserved.

For a new, empty GitHub repository, run the following from this folder after replacing OWNER and REPOSITORY with the actual names. Skip initialization and remote setup if you already have a checkout.

```sh
git init -b main
git add .
git status --short
git commit -m "Prepare TorrentSearch 1.0.0"
git remote add origin https://github.com/OWNER/REPOSITORY.git
git push -u origin main
```

## 2. Verify the builds

The [build workflow](../.github/workflows/build.yml) runs on pushes to main, pull requests, version tags and manual dispatch. It uploads workflow artifacts and has read-only repository permissions. It never publishes a release or signs an APK with your personal key.

- Review the runs for Windows, Linux, macOS and Android in the Actions tab.
- The desktop jobs use the JDK packaging tool to make app images with a runtime. Download and extract the workflow artifact to get the platform archive inside.
- Android produces a debug APK and an unsigned release APK. The debug package is for local testing. Installations signed with a different key cannot update it in place. Preserve any data you need before uninstalling a test build.
- Rebuild using the normal dependency repositories. The local development builds used cached libraries and the local unsigned Android candidate skipped the unavailable offline Lint task. Require a successful normal release build before distributing it.
- Keep release signing material outside the checkout. Use Android Studio’s Generate Signed Bundle / APK action with the Android module and release variant. Use a backed-up private release key you control. Keep the same signing identity and increase versionCode for updates. See [Android app signing](https://developer.android.com/studio/publish/app-signing).
- For macOS and Windows, sign the packaged applications with your own distribution credentials if available. Disclose unsigned builds. The CI app images are not notarized.

## 3. Run a short test on each target

- Launch a fresh installation and switch themes. Restart and check that the choice persists.
- Search for Ubuntu. Sort by peers and upload date in both directions. Switch providers and confirm the reports update.
- Start a second search before the first finishes. Check that earlier results do not reappear.
- Save a result, restart, and remove it. On desktop, export and re-import a small bookmark file.
- Test a permitted magnet with a registered client, then try a verified .torrent download.
- Test offline behavior, an unavailable provider and disabled Google suggestions.
- On Android, rotate the screen during a search and check the compact layout with the keyboard open.

## 4. Publish after review

Create tag v1.0.0 on the tested commit, push it and inspect that tag’s workflow artifacts. In GitHub Releases, create a draft for the tag and use [CHANGELOG.md](../CHANGELOG.md) for the description. Attach the platform archives and the signed Android release APK. Include the OS and CPU in each desktop filename. Generate checksums after signing. GitHub automatically creates a source archive for the tag.

A readable release title is **TorrentSearch 1.0.0 — First public release**. Mark it as a prerelease while any platform still needs testing.

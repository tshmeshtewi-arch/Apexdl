# ApexDL

Lightweight, fast Android downloader (Kotlin + Jetpack Compose) powered by yt-dlp.
Dark blue/black theme. Downloads videos (with quality choice), MP3 audio, images and GIFs.

- Paste a link on the home screen and tap Search → preview → **Download** → options sheet.
- Or open a site in the built-in browser (YouTube, TikTok, ...), open a video and tap the **Download** button.
- The app never opens the download sheet by itself from the clipboard.

Tabs: Home · Downloads · Settings (download folder, vault with PIN, language, share app, support links, about).

## Build

**GitHub Actions:** push to `main` (or a tag like `v1.0.0`) → open *Actions* → download the `ApexDL-arm64-v8a` artifact (one artifact per APK).
Tag pushes also create a GitHub Release with the APKs attached.

**Android Studio:** open the folder, let Gradle sync (JDK 17), then *Build → Build APK(s)*, or run
`./gradlew assembleRelease`. APKs are in `app/build/outputs/apk/release/`:

- `ApexDL-arm64-v8a-release.apk` – most modern phones (smallest)
- `ApexDL-armeabi-v7a-release.apk` – older 32-bit phones
- `ApexDL-universal-release.apk` – works everywhere (largest)

## Optional signing

Add these repository secrets to sign with your own key (otherwise the debug key is used):
`APEXDL_KEYSTORE_BASE64`, `APEXDL_KEYSTORE_PASSWORD`, `APEXDL_KEY_ALIAS`, `APEXDL_KEY_PASSWORD`.

## Versions

Gradle 8.11.1 · AGP 8.9.3 · Kotlin 2.2.20 · compileSdk 35 · minSdk 29 · JDK 17 ·
youtubedl-android (junkfood02) 0.18.1.

## Notes

- yt-dlp updates itself in the background (on launch if older than 12 h, plus a daily WorkManager job).
- Downloads are saved to `Downloads/ApexDL`, or to the folder chosen in Settings.
- Vault: files moved there live in app storage (hidden from the gallery) behind a PIN. Uninstalling the app deletes them.
- Only download content you have the right to download.

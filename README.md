# TVTV

Simple IPTV player for Fire TV / Android TV, built on AndroidX Media3 (ExoPlayer).

- Login with Xtream Codes (server URL, username, password) or an M3U playlist URL
- Category list, channel search, live playback with HLS (falls back to MPEG-TS)
- Remote control: Up/Down (or Channel +/-) switches channel while watching, OK pauses, Back returns to the list

ExoPlayer now lives in https://github.com/androidx/media and is pulled in as a Maven dependency
(`androidx.media3:media3-exoplayer`).

## Download

Latest APK: https://github.com/andre-bismara/TVTV/releases/latest/download/TVTV.apk
(release page: https://github.com/andre-bismara/TVTV/releases/tag/latest).
The repository is private, so you must be signed in to GitHub to download it.

## Build

GitHub Actions builds `app-debug.apk` on every push to `main`
(Actions tab, workflow "Build APK", artifact `TVTV-debug-apk`).

Locally: JDK 17, Android SDK 34 and Gradle 8.9, then `gradle assembleDebug`.

## Install on Fire TV

Enable Developer options, then ADB debugging and Apps from unknown sources, and run
`adb connect <firetv-ip>` followed by `adb install app-debug.apk`, or use the Downloader app.

The app plays only the content you supply; it includes no channels.

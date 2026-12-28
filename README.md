# TVTV

Simple IPTV player for Fire TV / Android TV, built on AndroidX Media3 (ExoPlayer).

- Login with Xtream Codes (server URL, username, password) or an M3U playlist URL
- Live TV, Movies and Series (series open an episode list; episodes auto-advance)
- Category list and search; live playback with HLS (falls back to MPEG-TS)
- Built for 16:9 TVs and the Fire TV remote, and adapts to phones and tablets (portrait and landscape)
- Splash screen with the TVTV logo, launcher icon and Fire TV banner
- Saved login: the login screen only appears on first use or when the saved login fails
- Lists are cached on the device; they are refreshed once a week (or from Settings)
- Six color schemes (Dark default, Light, Black AMOLED, Ocean, Forest, Sunset); the selected tab uses the scheme accent color
- Compact list text on TVs so more items fit on screen
- Global search (live, movies, series) with sort A-Z / Z-A, also available inside each list
- Favorites (hold OK on the remote, long-press on touch, or Menu) and Continue watching with automatic resume
- Settings (gear icon on the login and home screens): language (English, Espanol, Portugues-Brasil, Korean, Chinese, Japanese), live stream format HLS or MPEG-TS, sort order, clear history/favorites, logout
- Live: Up/Right = next channel, Left = previous, OK pauses, Down (or tap the screen) opens the bar with the program guide, previous/next, pause and favorite
- Program guide (EPG): now/next shows when you zap and when you highlight a channel in the list (Xtream Codes only)
- Movies/episodes: tap the screen or press any D-pad key (Down) for the controls bar (seek bar, play/pause, -10 s/+10 s, next/previous episode); Back returns to the list

ExoPlayer now lives in https://github.com/androidx/media and is pulled in as a Maven dependency
(`androidx.media3:media3-exoplayer`).

## Download

Latest APK: https://github.com/andre-bismara/TVTV/releases/latest/download/TVTV.apk
(release page: https://github.com/andre-bismara/TVTV/releases/tag/latest).
Histórico de mudanças: [CHANGELOG.md](CHANGELOG.md)

Versioned releases: https://github.com/andre-bismara/TVTV/releases (current: v1.10.0).
The repository is private, so you must be signed in to GitHub to download it.

## Build

GitHub Actions builds `app-debug.apk` on every push to `main`
(Actions tab, workflow "Build APK", artifact `TVTV-debug-apk`).

Locally: JDK 17, Android SDK 34 and Gradle 8.9, then `gradle assembleDebug`.

## Install on Fire TV

Enable Developer options, then ADB debugging and Apps from unknown sources, and run
`adb connect <firetv-ip>` followed by `adb install app-debug.apk`, or use the Downloader app.

The app plays only the content you supply; it includes no channels.

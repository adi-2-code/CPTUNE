# CPTUNE 0.1: music player core

**Status: never compiled or run.** No APK is included. Dependency versions were chosen from memory and are not checked as latest.

## Build
1. Open this folder in Android Studio and let it sync (JDK 17+, Android SDK 35, Gradle 8.9).
2. Build > Build APK(s). Output: `app/build/outputs/apk/debug/app-debug.apk`.
3. Signed release: Build > Generate Signed App Bundle / APK > APK, create a keystore (keep it safe), choose release.

The Gradle wrapper scripts are not included. Run `gradle wrapper` if you want command-line builds.

## Implemented
MediaStore library (songs, albums, artists, recently added, favourites), background playback with system controls, mini-player, Now Playing, shuffle, repeat, resume, light/dark following the system.

## Not implemented
Home, bottom navigation, Downloads, downloader, audio tools, recorder, file tools, QR, Settings, folder import, recently played, queue view, volume control, track-number ordering, track animations, unit tests. Uses SharedPreferences rather than DataStore/Room.

## Check on the phone
Screen off, notification and Bluetooth controls, unplugging headphones, close and reopen (resume), denying permission. Shuffle and repeat are not saved after the service stops.

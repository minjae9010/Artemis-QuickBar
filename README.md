# Artemis QuickBar

An Android streaming client based on [Moonlight Android v12.2](https://github.com/moonlight-stream/moonlight-android/releases/tag/v12.2) (b48494c), retaining the [Artemis v20.2.6](https://github.com/ClassicOldSong/moonlight-android/releases/tag/v20.2.6) (4de0227) inputs and Apollo integrations. The quick bar, touch gestures and zoomed pointer mapping are adapted from 4had45's [Moonlit Artemis v20.2.6-moonlit.1](https://github.com/4had45/moonlit-artemis/releases/tag/v20.2.6-moonlit.1), specifically [8b1f8a10](https://github.com/4had45/moonlit-artemis/commit/8b1f8a109a85db1528a770d350dcd66935bda72b).

## Install and update

Download the signed non-root APK from [GitHub Releases](https://github.com/minjae9010/Artemis-QuickBar/releases/latest). The release package is `com.limelight.artemisquickbar`, separate from Moonlight, Artemis, Moonlit Artemis, and this project's debug build. Pair again if you are moving from the debug build.

The release app checks GitHub at most once per day when you open the computer list. Settings also has a manual check and a switch to turn automatic checks off. If a newer release is available, the app offers to download it, then verifies the GitHub asset checksum, package ID, version code, and APK signer before opening Android's installer. You approve the installation in Android. Debug and root builds do not use the update feed.

## Quick bar and touch

- Drag any quick bar button to move the bar. Tap the monitor button for the next display, hold it to choose one, or use **Switch Monitor** from the in-stream menu. The keyboard button toggles the Android on-screen keyboard.
- Set **Host Monitor Count** to 1?12 and use the display order shown in the Sunshine or Apollo host log. The client sends Ctrl+Alt+Shift+F1 through F12. It tracks the last display requested by this client and cannot query the host's current display.
- With **Two-finger pinch to zoom** enabled in multi-touch mode, pinch or move two fingers to zoom and pan. Hold one finger still for about 300 ms before placing the second finger to scroll instead. Disable the setting to pass two-finger gestures to the host.
- The quick bar may be hidden in Settings. The existing dedicated pan/zoom toggle remains optional.

## Local debug build

Use JDK 21, Android SDK Platform 37.0, NDK 29.0.14206865 and the included Gradle 9.7.1 wrapper. Set `ANDROID_HOME` or set `sdk.dir` in your local `local.properties`. Build-Tools 36.0.0 is the AGP default.

```sh
git submodule update --init --recursive
./gradlew :app:testNonRoot_gameDebugUnitTest :app:assembleNonRoot_gameDebug
```

On Windows, use `gradlew.bat`. The standard non-root APK is generated at `app/build/outputs/apk/nonRoot_game/debug/app-nonRoot_game-debug.apk`. Its Android application ID is `com.limelight.artemisquickbar.debug`. It keeps separate settings and pairing data from the original distributions.

The merge uses only the upstream release tags. Artemis v20.2.6 is the merge base for the Moonlit release. The two best common ancestors of official Moonlight v12.2 and Artemis v20.2.6 are `27ded2ad` and `f10085f5`. Artemis's development branch and Moonlit's release signing and package changes are excluded. The native core and recursive submodules are pinned to the versions used by v12.2, with a separate Apollo server-command adapter derived from the Artemis core.

## Maintainer releases

Increase both the version name and `versionCode` in `app/build.gradle`. Build with `./gradlew :app:assembleNonRoot_gameRelease`, zip-align the unsigned APK, and sign and verify it with Android SDK Build-Tools. Keep using the same release signing certificate and keep the private key backed up outside the repository. A different certificate cannot update existing installations.

Publish a stable GitHub Release at the matching source tag (for example, `v12.2-quickbar.2`), with the universal APK named `Artemis-QuickBar-<versionCode>.apk` (for example, `Artemis-QuickBar-316.apk`). The updater uses GitHub's SHA-256 asset digest and only accepts a code greater than the installed one. For this repository the feed is [the latest stable release](https://github.com/minjae9010/Artemis-QuickBar/releases/latest). Forks should update the feed location in `UpdateRelease.java`.

## License and source credits

This project retains the [GNU GPL v3 license](LICENSE.txt) and credits the Moonlight contributors, ClassicOldSong (Yukino Song) and the Artemis contributors, and 4had45 (4had), author of the Moonlit Artemis changes. This is a separate local fork and is not an official distribution of any of those projects.

## Authors

* [Cameron Gutman](https://github.com/cgutman)  
* [Diego Waxemberg](https://github.com/dwaxemberg)  
* [Aaron Neyer](https://github.com/Aaronneyer)  
* [Andrew Hennessy](https://github.com/yetanothername)

Moonlight is the work of students at [Case Western](http://case.edu) and was
started as a project at [MHacks](http://mhacks.org).
